package co.palmasdetumaco.sanidadvegetal;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Bandeja de envío de la APK (envío obligatorio a la plataforma de datos Azure).
 * Al finalizar la jornada, la App deja aquí los archivos ya armados (geojson y fotos). Quedan en el almacenamiento
 * privado de la App y se suben con PUT {url}/{app}/archivo?ruta=..., en el orden en que se agregaron (fotos primero,
 * jornada al final). Sobrevive al cierre de la App y al reinicio del celular; solo se borra cuando la plataforma confirma.
 * Estructura: files/bandeja/<jornada>/manifiesto.json + <orden>.bin
 */
final class Bandeja {
    static final String PREFS = "envio_bandeja";
    private static final ReentrantLock PASADA = new ReentrantLock();
    private static final Object ESCRITURA = new Object();

    interface Oyente { void cambio(Context c); }
    static volatile Oyente oyente;

    private Bandeja() { }

    static File raiz(Context c) { File d = new File(c.getFilesDir(), "bandeja"); if (!d.exists()) d.mkdirs(); return d; }
    static String seguro(String id) { return String.valueOf(id).replaceAll("[^A-Za-z0-9_\\-]", "_"); }
    private static File dirJornada(Context c, String id) { return new File(raiz(c), seguro(id)); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static void configurar(Context c, String url, String app, String clave) {
        if (url == null || app == null || clave == null || url.isEmpty() || app.isEmpty() || clave.isEmpty()) return;
        prefs(c).edit().putString("url", url.replaceAll("/+$", "")).putString("app", app).putString("clave", clave).apply();
    }

    static boolean configurada(Context c) { SharedPreferences p = prefs(c); return p.contains("url") && p.contains("app") && p.contains("clave"); }

    // ---------- Escritura (desde la App) ----------

    static JSONObject leerManifiesto(File d) {
        try {
            File f = new File(d, "manifiesto.json");
            if (!f.exists()) return null;
            byte[] b = leer(f);
            return new JSONObject(new String(b, StandardCharsets.UTF_8));
        } catch (Exception e) { return null; }
    }

    private static void guardarManifiesto(File d, JSONObject m) throws Exception {
        File tmp = new File(d, "manifiesto.tmp");
        try (OutputStream o = new FileOutputStream(tmp)) { o.write(m.toString().getBytes(StandardCharsets.UTF_8)); }
        File f = new File(d, "manifiesto.json");
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw new Exception("no se pudo guardar el manifiesto"); }
    }

    /** Agrega (o continúa por partes) un archivo de la jornada. parte=0 empieza el archivo; las siguientes se anexan. */
    static void agregar(Context c, String id, int orden, String ruta, byte[] datos, int parte) throws Exception {
        synchronized (ESCRITURA) {
            File d = dirJornada(c, id);
            if (parte == 0 && d.exists()) {
                JSONObject m0 = leerManifiesto(d);
                if (m0 != null && m0.optBoolean("listo")) borrarDir(d); // se vuelve a armar: reemplaza la anterior
            }
            if (!d.exists()) d.mkdirs();
            JSONObject m = leerManifiesto(d);
            if (m == null) { m = new JSONObject(); m.put("id", id); m.put("archivos", new JSONArray()); m.put("listo", false); }
            File f = new File(d, orden + ".bin");
            try (OutputStream o = new FileOutputStream(f, parte > 0)) { o.write(datos); }
            JSONArray a = m.getJSONArray("archivos");
            JSONObject x = null;
            for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getInt("orden") == orden) x = a.getJSONObject(i);
            if (x == null) { x = new JSONObject(); x.put("orden", orden); a.put(x); }
            x.put("ruta", ruta); x.put("enviado", false); x.put("bytes", f.length());
            guardarManifiesto(d, m);
        }
    }

    static void cerrar(Context c, String id, String mensaje) throws Exception {
        synchronized (ESCRITURA) {
            File d = dirJornada(c, id);
            JSONObject m = leerManifiesto(d);
            if (m == null) throw new Exception("la jornada no tiene archivos en la bandeja");
            m.put("listo", true); m.put("mensaje", mensaje == null ? "" : mensaje); m.put("creado", System.currentTimeMillis());
            guardarManifiesto(d, m);
        }
        avisar(c);
    }

    /** Jornadas listas para enviar, de la más antigua a la más nueva. */
    static List<JSONObject> pendientes(Context c) {
        List<JSONObject> l = new ArrayList<>();
        File[] ds = raiz(c).listFiles();
        if (ds == null) return l;
        for (File d : ds) {
            if (!d.isDirectory()) continue;
            JSONObject m = leerManifiesto(d);
            if (m != null && m.optBoolean("listo")) l.add(m);
        }
        Collections.sort(l, (x, y) -> Long.compare(x.optLong("creado"), y.optLong("creado")));
        return l;
    }

    static int cantidad(Context c) { return pendientes(c).size(); }

    // ---------- Envío ----------

    static boolean hayRed(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return false; }
    }

    static String tipoRed(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc == null || !nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "sin";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "wifi";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "datos";
            return "otra";
        } catch (Exception e) { return "sin"; }
    }

    static boolean tarde() { return Calendar.getInstance().get(Calendar.HOUR_OF_DAY) >= 12; }

    /**
     * Intenta enviar todo lo pendiente. Devuelve true si la bandeja quedó vacía.
     * Solo corre una pasada a la vez (servicio y WorkManager pueden coincidir).
     */
    static boolean pasada(Context c) {
        if (!PASADA.tryLock()) return cantidad(c) == 0;
        SharedPreferences p = prefs(c);
        try {
            List<JSONObject> l = pendientes(c);
            if (l.isEmpty()) return true;
            if (!configurada(c)) { anotar(c, "La App aún no tiene la clave de envío: abra la App e inicie sesión."); return false; }
            p.edit().putLong("ultimoIntento", System.currentTimeMillis()).putInt("intentosHoy", intentosHoy(p) + 1)
                .putString("diaIntentos", hoy()).apply();
            for (JSONObject m : l) {
                String id = m.getString("id");
                File d = dirJornada(c, id);
                JSONArray a = m.getJSONArray("archivos");
                List<JSONObject> orden = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) orden.add(a.getJSONObject(i));
                Collections.sort(orden, (x, y) -> Integer.compare(x.optInt("orden"), y.optInt("orden")));
                for (JSONObject x : orden) {
                    if (x.optBoolean("enviado")) continue;
                    int st = subir(c, x.getString("ruta"), new File(d, x.getInt("orden") + ".bin"));
                    if (st >= 200 && st < 300) {
                        x.put("enviado", true);
                        synchronized (ESCRITURA) { guardarManifiesto(d, m); }
                        avisar(c);
                    } else if (st == 400 || st == 413) {
                        rechazar(c, id, d, "La plataforma rechazó el archivo " + x.getString("ruta") + " (" + st + ")");
                        orden.clear();
                        break;
                    } else {
                        anotar(c, st <= 0 ? "Sin conexión con la plataforma de datos" : "Plataforma de datos (" + st + ")");
                        return false;
                    }
                }
                if (d.exists()) { // todos los archivos llegaron
                    borrarDir(d);
                    agregarId(c, "enviados", id);
                    avisar(c);
                }
            }
            p.edit().remove("ultimoError").putLong("ultimoEnvio", System.currentTimeMillis()).apply();
            avisar(c);
            return cantidad(c) == 0;
        } catch (Exception e) {
            anotar(c, "Error al enviar: " + e.getMessage());
            return false;
        } finally {
            PASADA.unlock();
        }
    }

    private static int subir(Context c, String ruta, File f) {
        SharedPreferences p = prefs(c);
        HttpURLConnection h = null;
        try {
            String q = URLEncoder.encode(ruta, "UTF-8").replace("+", "%20");
            URL u = new URL(p.getString("url", "") + "/" + URLEncoder.encode(p.getString("app", ""), "UTF-8") + "/archivo?ruta=" + q);
            h = (HttpURLConnection) u.openConnection();
            h.setRequestMethod("PUT");
            h.setConnectTimeout(20000);
            h.setReadTimeout(180000); // la plataforma puede esperar hasta 2 min a que la base de datos despierte
            h.setDoOutput(true);
            h.setUseCaches(false);
            h.setRequestProperty("x-app-clave", p.getString("clave", ""));
            h.setRequestProperty("x-origen", "app");
            h.setRequestProperty("Content-Type", "application/octet-stream");
            h.setFixedLengthStreamingMode(f.length());
            try (InputStream i = new FileInputStream(f); OutputStream o = h.getOutputStream()) {
                byte[] buf = new byte[65536]; int n;
                while ((n = i.read(buf)) > 0) o.write(buf, 0, n);
            }
            int st = h.getResponseCode();
            try { InputStream r = st < 400 ? h.getInputStream() : h.getErrorStream(); if (r != null) { while (r.read() != -1) { } r.close(); } } catch (Exception ignored) { }
            return st;
        } catch (Exception e) {
            return -1;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    private static void rechazar(Context c, String id, File d, String motivo) {
        try {
            File destino = new File(new File(c.getFilesDir(), "bandeja_rechazada"), d.getName());
            destino.getParentFile().mkdirs();
            if (destino.exists()) borrarDir(destino);
            if (!d.renameTo(destino)) borrarDir(d);
            JSONArray r = new JSONArray(prefs(c).getString("rechazados", "[]"));
            JSONObject x = new JSONObject(); x.put("id", id); x.put("motivo", motivo); x.put("fecha", System.currentTimeMillis());
            r.put(x);
            prefs(c).edit().putString("rechazados", r.toString()).apply();
        } catch (Exception ignored) { }
        avisar(c);
    }

    private static void anotar(Context c, String error) { prefs(c).edit().putString("ultimoError", error).apply(); avisar(c); }

    static void proximo(Context c, long cuando) { prefs(c).edit().putLong("proximo", cuando).apply(); }

    // ---------- Estado para la App ----------

    static JSONObject estado(Context c) {
        JSONObject o = new JSONObject();
        try {
            SharedPreferences p = prefs(c);
            JSONArray pend = new JSONArray();
            for (JSONObject m : pendientes(c)) {
                JSONArray a = m.getJSONArray("archivos");
                int env = 0; long bytes = 0, bytesEnv = 0;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject x = a.getJSONObject(i); bytes += x.optLong("bytes");
                    if (x.optBoolean("enviado")) { env++; bytesEnv += x.optLong("bytes"); }
                }
                JSONObject j = new JSONObject();
                j.put("id", m.getString("id")); j.put("mensaje", m.optString("mensaje")); j.put("creado", m.optLong("creado"));
                j.put("archivos", a.length()); j.put("enviados", env); j.put("bytes", bytes); j.put("bytesEnviados", bytesEnv);
                pend.put(j);
            }
            o.put("pendientes", pend);
            o.put("enviados", new JSONArray(p.getString("enviados", "[]")));
            o.put("rechazados", new JSONArray(p.getString("rechazados", "[]")));
            o.put("ultimoIntento", p.getLong("ultimoIntento", 0));
            o.put("ultimoEnvio", p.getLong("ultimoEnvio", 0));
            o.put("ultimoError", p.getString("ultimoError", ""));
            o.put("proximo", p.getLong("proximo", 0));
            o.put("intentosHoy", intentosHoy(p));
            o.put("red", tipoRed(c));
            o.put("tarde", tarde());
            o.put("configurada", configurada(c));
            o.put("servicio", EnvioService.activo);
        } catch (Exception ignored) { }
        return o;
    }

    /** La App confirma que ya marcó como sincronizadas estas jornadas (o vio los rechazos): se quitan de las listas. */
    static void confirmar(Context c, JSONArray ids) {
        try {
            for (String lista : new String[]{"enviados"}) {
                JSONArray a = new JSONArray(prefs(c).getString(lista, "[]")), n = new JSONArray();
                for (int i = 0; i < a.length(); i++) { boolean quitar = false; for (int k = 0; k < ids.length(); k++) if (a.getString(i).equals(ids.getString(k))) quitar = true; if (!quitar) n.put(a.getString(i)); }
                prefs(c).edit().putString(lista, n.toString()).apply();
            }
            JSONArray r = new JSONArray(prefs(c).getString("rechazados", "[]")), nr = new JSONArray();
            for (int i = 0; i < r.length(); i++) { boolean quitar = false; for (int k = 0; k < ids.length(); k++) if (r.getJSONObject(i).optString("id").equals(ids.getString(k))) quitar = true; if (!quitar) nr.put(r.getJSONObject(i)); }
            prefs(c).edit().putString("rechazados", nr.toString()).apply();
        } catch (Exception ignored) { }
    }

    // ---------- Utilidades ----------

    private static void agregarId(Context c, String lista, String id) {
        try {
            JSONArray a = new JSONArray(prefs(c).getString(lista, "[]"));
            for (int i = 0; i < a.length(); i++) if (a.getString(i).equals(id)) return;
            a.put(id);
            prefs(c).edit().putString(lista, a.toString()).apply();
        } catch (Exception ignored) { }
    }

    private static String hoy() { Calendar k = Calendar.getInstance(); return k.get(Calendar.YEAR) + "-" + k.get(Calendar.DAY_OF_YEAR); }
    private static int intentosHoy(SharedPreferences p) { return hoy().equals(p.getString("diaIntentos", "")) ? p.getInt("intentosHoy", 0) : 0; }

    static void avisar(Context c) { Oyente o = oyente; if (o != null) try { o.cambio(c); } catch (Exception ignored) { } }

    static byte[] leer(File f) throws Exception {
        try (InputStream i = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()]; int off = 0, n;
            while (off < b.length && (n = i.read(b, off, b.length - off)) > 0) off += n;
            return b;
        }
    }

    static void borrarDir(File d) {
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) { if (f.isDirectory()) borrarDir(f); else f.delete(); }
        d.delete();
    }

    static byte[] deB64(String s) { return Base64.decode(s, Base64.DEFAULT); }
}
