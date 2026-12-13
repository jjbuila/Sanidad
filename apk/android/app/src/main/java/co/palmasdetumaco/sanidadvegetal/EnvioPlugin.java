package co.palmasdetumaco.sanidadvegetal;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Iterator;

import java.nio.charset.StandardCharsets;

/**
 * Envío obligatorio a Azure (puente con la App web).
 *  configurar({url, app, clave})                 clave de envío de la App (la misma de la sesión)
 *  agregar({id, orden, ruta, b64|texto, parte})  archivo de la jornada (por partes si es grande)
 *  cerrar({id, mensaje})                          la jornada queda lista en la bandeja y arranca el servicio
 *  estado()                                       pendientes, enviados por confirmar, red, próximo intento...
 *  confirmar({ids})                               la App ya marcó esas jornadas como sincronizadas
 *  enviarAhora()                                  intento inmediato
 *  fijar({on})                                    fija la App (fijación de pantalla de Android) mientras haya pendientes
 * Eventos: «envio» (cambió la bandeja) y «salida» (se tocó Atrás con datos pendientes).
 */
@CapacitorPlugin(name = "Envio")
public class EnvioPlugin extends Plugin {
    private static volatile EnvioPlugin instancia;
    private static volatile boolean bloquearAtras = false, deseaFijar = false;
    private static long ultimoPin = 0;
    static final long PAUSA_PIN_MS = 20_000; // entre dos pedidos de fijación (la confirmación de Android pausa la App: nunca en ciclo)
    private final Handler ui = new Handler(Looper.getMainLooper());

    /* ---- Vigilancia de la jornada: insistir en fijar, alertar si sale de la App, contar el tiempo fuera ----
     * Cuenta solo el tiempo fuera de la App CON la pantalla encendida (bloquear el celular no cuenta) y no cuenta las
     * salidas propias de la App (cámara para fotos, ajustes de permisos, panel de WiFi): la App las marca antes con propia(). */
    private static volatile String vigId = null;
    private static long propiaHasta = 0, fueraDesde = 0;
    private static boolean detenida = false;
    private BroadcastReceiver oyentePantalla;
    static final String PREF_VIG = "vigilancia_jornada", CANAL_VIG = "vigilancia_jornada";
    static final int NOTIF_VIG = 7310;
    private boolean avisoPendiente = false;

    @Override
    public void load() {
        instancia = this;
        Bandeja.oyente = c -> avisarApp();
        registrarPantalla();
        EnvioService.iniciar(getContext()); // retoma lo pendiente al abrir la App
    }

    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        EnvioService.iniciar(getContext());
        avisarApp();
        // Al desbloquear el celular o volver a la App: si hay pendientes y no está fijada, se vuelve a fijar.
        soltarOyenteWifi();
        ui.postDelayed(this::intentarFijar, 900);
    }

    /** Fija la App si hay pendientes. Solo con la App en primer plano y con foco (con la pantalla bloqueada Android
     *  ignora el pedido: se reintenta al desbloquear). Como máximo un pedido cada 20 s. */
    private void intentarFijar() {
        try {
            Activity a = getActivity();
            if (a == null || fijada()) return;
            boolean porEnvio = deseaFijar && Bandeja.cantidad(getContext()) > 0, porJornada = vigId != null;
            if (!porEnvio && !porJornada) return;
            if (!a.hasWindowFocus()) return;
            long ahora = System.currentTimeMillis();
            if (ahora - ultimoPin < PAUSA_PIN_MS) return;
            ultimoPin = ahora;
            a.startLockTask();
            if (porJornada) {
                sumar("pedidos_fijar", 1);
                // si a los 6 s sigue sin fijar y la App está al frente, el operario tocó «No, gracias»
                ui.postDelayed(() -> { try { Activity b = getActivity(); if (vigId != null && b != null && b.hasWindowFocus() && !fijada()) { sumar("rechazos_fijar", 1); avisarVigilancia(); } } catch (Exception ignored) { } }, 6000);
            }
        } catch (Exception ignored) { }
    }

    /** Atrás con datos pendientes: no sale de la App, avisa a la App web. */
    static boolean tecla(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_BACK || !bloquearAtras) return false;
        EnvioPlugin p = instancia;
        if (p == null || Bandeja.cantidad(p.getContext()) == 0) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) p.ui.post(() -> p.notifyListeners("salida", new JSObject()));
        return true;
    }

    private void avisarApp() {
        if (avisoPendiente) return;
        avisoPendiente = true;
        ui.postDelayed(() -> {
            avisoPendiente = false;
            try { notifyListeners("envio", JSObject.fromJSONObject(Bandeja.estado(getContext()))); } catch (Exception ignored) { }
        }, 400);
    }

    @PluginMethod
    public void configurar(PluginCall call) {
        Bandeja.configurar(getContext(), call.getString("url"), call.getString("app"), call.getString("clave"));
        call.resolve(estadoJs());
    }

    @PluginMethod
    public void agregar(PluginCall call) {
        String id = call.getString("id"), ruta = call.getString("ruta");
        Integer orden = call.getInt("orden"), parte = call.getInt("parte", 0);
        if (id == null || ruta == null || orden == null) { call.reject("faltan id, ruta u orden"); return; }
        try {
            String b64 = call.getString("b64"), texto = call.getString("texto");
            byte[] datos = b64 != null ? Bandeja.deB64(b64) : (texto != null ? texto.getBytes(StandardCharsets.UTF_8) : new byte[0]);
            Bandeja.agregar(getContext(), id, orden, ruta, datos, parte == null ? 0 : parte);
            call.resolve();
        } catch (Exception e) { call.reject("No se pudo guardar en la bandeja: " + e.getMessage()); }
    }

    @PluginMethod
    public void cerrar(PluginCall call) {
        try {
            Bandeja.cerrar(getContext(), call.getString("id"), call.getString("mensaje", ""));
            EnvioService.iniciar(getContext());
            call.resolve(estadoJs());
        } catch (Exception e) { call.reject(e.getMessage()); }
    }

    @PluginMethod
    public void estado(PluginCall call) { call.resolve(estadoJs()); }

    @PluginMethod
    public void confirmar(PluginCall call) {
        JSArray ids = call.getArray("ids");
        Bandeja.confirmar(getContext(), ids == null ? new JSONArray() : ids);
        call.resolve(estadoJs());
    }

    @PluginMethod
    public void enviarAhora(PluginCall call) {
        if (Bandeja.cantidad(getContext()) > 0) EnvioService.ahora(getContext());
        call.resolve(estadoJs());
    }

    private BroadcastReceiver oyenteWifi;

    private boolean encendida() {
        try { return ((PowerManager) getContext().getSystemService(Context.POWER_SERVICE)).isInteractive(); } catch (Exception e) { return true; }
    }

    private SharedPreferences prefsVig() { return getContext().getSharedPreferences(PREF_VIG, Context.MODE_PRIVATE); }

    private JSONObject contadores(String id) {
        try { return new JSONObject(prefsVig().getString(id, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    private void sumar(String campo, long n) {
        String id = vigId;
        if (id == null) return;
        try {
            JSONObject o = contadores(id);
            o.put(campo, o.optLong(campo, 0) + n);
            if (!o.has("t")) o.put("t", System.currentTimeMillis());
            prefsVig().edit().putString(id, o.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void avisarVigilancia() {
        String id = vigId;
        if (id == null) return;
        try { JSObject o = JSObject.fromJSONObject(contadores(id)); o.put("id", id); notifyListeners("vigilancia", o); } catch (Exception ignored) { }
    }

    /** Cierra el tramo fuera de la App (si había) y suma sus segundos. */
    private void cerrarFuera() {
        if (fueraDesde > 0) { sumar("seg_fuera", Math.max(0, (System.currentTimeMillis() - fueraDesde) / 1000)); fueraDesde = 0; }
    }

    private void abrirFuera() {
        if (vigId == null || System.currentTimeMillis() < propiaHasta || !encendida()) return;
        fueraDesde = System.currentTimeMillis();
        sumar("salidas", 1);
        ui.removeCallbacks(alertaFuera);
        ui.postDelayed(alertaFuera, 30_000);
    }

    private final Runnable alertaFuera = new Runnable() {
        @Override public void run() {
            if (!detenida || fueraDesde == 0 || vigId == null) return;
            if (encendida()) { notificarFuera(); sumar("alertas", 1); }
            ui.postDelayed(this, 60_000);
        }
    };

    private void notificarFuera() {
        try {
            Context c = getContext();
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                if (nm.getNotificationChannel(CANAL_VIG) == null) {
                    NotificationChannel ch = new NotificationChannel(CANAL_VIG, "Jornada en curso", NotificationManager.IMPORTANCE_HIGH);
                    ch.setDescription("Avisa cuando se sale de la App durante la jornada");
                    ch.enableVibration(true); ch.setVibrationPattern(new long[]{0, 400, 200, 400});
                    nm.createNotificationChannel(ch);
                }
                b = new Notification.Builder(c, CANAL_VIG);
            } else {
                b = new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setVibrate(new long[]{0, 400, 200, 400});
            }
            b.setSmallIcon(EnvioService.icono(c)).setContentTitle("Jornada en curso: vuelva a la App")
             .setContentText("Salió de la App durante la jornada. Toque aquí para volver.")
             .setContentIntent(EnvioService.abrirApp(c)).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER);
            nm.notify(NOTIF_VIG, b.build());
        } catch (Exception ignored) { }
    }

    private void quitarNotificacion() {
        try { ((NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTIF_VIG); } catch (Exception ignored) { }
    }

    /** Pantalla apagada con la App fuera: se pausa el conteo. Al desbloquear (y la App sigue fuera) se reanuda. */
    private void registrarPantalla() {
        if (oyentePantalla != null) return;
        oyentePantalla = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent in) {
                String a = in.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(a)) { if (detenida) { cerrarFuera(); ui.removeCallbacks(alertaFuera); } }
                else if (Intent.ACTION_USER_PRESENT.equals(a)) { if (detenida && fueraDesde == 0) abrirFuera(); }
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        try {
            if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(oyentePantalla, f, Context.RECEIVER_EXPORTED);
            else getContext().registerReceiver(oyentePantalla, f);
        } catch (Exception ignored) { }
    }

    @Override
    protected void handleOnStop() {
        super.handleOnStop();
        detenida = true;
        abrirFuera();
    }

    @Override
    protected void handleOnStart() {
        super.handleOnStart();
        detenida = false;
        propiaHasta = 0;
        ui.removeCallbacks(alertaFuera);
        cerrarFuera();
        quitarNotificacion();
        avisarVigilancia();
    }

    /** La App inicia o termina la vigilancia de una jornada ({id} vacío = sin jornada o desbloqueada por un supervisor). */
    @PluginMethod
    public void vigilar(PluginCall call) {
        String id = call.getString("id", "");
        if (id == null || id.isEmpty()) { cerrarFuera(); vigId = null; ui.removeCallbacks(alertaFuera); quitarNotificacion(); call.resolve(); return; }
        vigId = id;
        // limpia contadores de jornadas de hace más de 15 días
        try {
            SharedPreferences p = prefsVig(); SharedPreferences.Editor e = p.edit(); long lim = System.currentTimeMillis() - 15L * 86_400_000L;
            for (String k : p.getAll().keySet()) { if (!k.equals(id) && contadores(k).optLong("t", 0) < lim) e.remove(k); }
            e.apply();
        } catch (Exception ignored) { }
        sumar("t0", 0);
        ui.postDelayed(this::intentarFijar, 600);
        call.resolve();
    }

    /** La App va a abrir algo propio (cámara, ajustes, panel de WiFi): esa salida no cuenta. */
    @PluginMethod
    public void propia(PluginCall call) { propiaHasta = System.currentTimeMillis() + 10 * 60_000L; call.resolve(); }

    @PluginMethod
    public void vigilancias(PluginCall call) {
        JSObject r = new JSObject();
        try { for (String k : prefsVig().getAll().keySet()) r.put(k, JSObject.fromJSONObject(contadores(k))); } catch (Exception ignored) { }
        if (vigId != null && fueraDesde > 0) { // tramo en curso (raro: la App está en primer plano al sincronizar)
            try { JSONObject o = contadores(vigId); o.put("seg_fuera", o.optLong("seg_fuera", 0) + (System.currentTimeMillis() - fueraDesde) / 1000); r.put(vigId, JSObject.fromJSONObject(o)); } catch (Exception ignored) { }
        }
        JSObject out = new JSObject(); out.put("items", r); call.resolve(out);
    }


    private boolean wifiOn() {
        try { WifiManager wm = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE); return wm != null && wm.isWifiEnabled(); }
        catch (Exception e) { return false; }
    }

    private void soltarOyenteWifi() {
        if (oyenteWifi != null) { try { getContext().unregisterReceiver(oyenteWifi); } catch (Exception ignored) { } oyenteWifi = null; }
    }

    /** Solo para ACTIVAR el WiFi: si ya está activo no abre nada (así no se puede apagar desde la App). Desde Android 10 una App
     *  no puede prender el WiFi sola, así que se abre el panel de WiFi de Android encima de la App; apenas el WiFi se activa,
     *  la App vuelve al frente sola (tapa el panel para que no lo vuelvan a apagar). La App se suelta un momento de la fijación
     *  (si no, Android no deja abrir el panel) y se vuelve a fijar en cuanto regresa. */
    @PluginMethod
    public void abrirRed(PluginCall call) {
        final Activity a = getActivity();
        if (a == null) { call.reject("sin actividad"); return; }
        if (wifiOn()) { JSObject r = new JSObject(); r.put("abierto", false); r.put("wifiOn", true); call.resolve(r); return; }
        a.runOnUiThread(() -> {
            try {
                soltarOyenteWifi();
                oyenteWifi = new BroadcastReceiver() {
                    @Override public void onReceive(Context c, Intent in) {
                        if (in.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1) != WifiManager.WIFI_STATE_ENABLED) return;
                        soltarOyenteWifi();
                        ui.postDelayed(() -> {
                            try {
                                Intent v = new Intent(a, a.getClass());
                                v.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                a.startActivity(v);
                            } catch (Exception ignored) { }
                            EnvioService.ahora(getContext());
                        }, 700);
                    }
                };
                IntentFilter fl = new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION);
                if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(oyenteWifi, fl, Context.RECEIVER_EXPORTED);
                else getContext().registerReceiver(oyenteWifi, fl);
                ui.postDelayed(this::soltarOyenteWifi, 5 * 60_000L);
                propiaHasta = System.currentTimeMillis() + 10 * 60_000L;
                if (fijada()) a.stopLockTask();
                ultimoPin = 0; // al volver se fija de inmediato (sin la pausa de 20 s)
                Intent i = new Intent(Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS);
                try { a.startActivity(i); } catch (Exception e) { a.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                JSObject r = new JSObject(); r.put("abierto", true); call.resolve(r);
            } catch (Exception e) {
                soltarOyenteWifi(); ultimoPin = 0; intentarFijar();
                call.reject(e.getMessage());
            }
        });
    }

    @PluginMethod
    public void fijar(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", false));
        bloquearAtras = on;
        deseaFijar = on;
        Activity a = getActivity();
        if (a == null) { call.resolve(); return; }
        a.runOnUiThread(() -> {
            try {
                if (on) intentarFijar();
                else if (fijada()) a.stopLockTask();
            } catch (Exception ignored) { }
            JSObject r = new JSObject(); r.put("fijada", fijada()); call.resolve(r);
        });
    }

    private boolean fijada() {
        try {
            ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (Build.VERSION.SDK_INT >= 23) return am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
            return am.isInLockTaskMode();
        } catch (Exception e) { return false; }
    }

    private JSObject estadoJs() {
        try { JSObject o = JSObject.fromJSONObject(Bandeja.estado(getContext())); o.put("fijada", fijada()); o.put("wifiOn", wifiOn()); return o; }
        catch (Exception e) { return new JSObject(); }
    }
}
