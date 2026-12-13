package co.palmasdetumaco.sanidadvegetal;

import android.app.Activity;
import android.app.ActivityManager;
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
    private boolean avisoPendiente = false;

    @Override
    public void load() {
        instancia = this;
        Bandeja.oyente = c -> avisarApp();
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
            if (a == null || !deseaFijar || fijada() || Bandeja.cantidad(getContext()) == 0) return;
            if (!a.hasWindowFocus()) return;
            long ahora = System.currentTimeMillis();
            if (ahora - ultimoPin < PAUSA_PIN_MS) return;
            ultimoPin = ahora;
            a.startLockTask();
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
