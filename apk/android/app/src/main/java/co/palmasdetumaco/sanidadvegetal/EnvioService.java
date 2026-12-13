package co.palmasdetumaco.sanidadvegetal;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;

import androidx.core.content.ContextCompat;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Servicio en primer plano del envío obligatorio. Corre mientras haya jornadas en la bandeja, aunque la pantalla esté
 * bloqueada o la App cerrada, con una notificación fija.
 *  - Con cualquier red (WiFi o datos) intenta de inmediato; antes de las 12 m, si falla, reintenta cada minuto.
 *  - Desde las 12 m reintenta cada 30 s, haya o no red, hasta vaciar la bandeja.
 *  - Al vaciarse la bandeja se detiene solo.
 * Respaldo: un trabajo de WorkManager con condición «hay red», que Android conserva tras reiniciar el celular.
 */
public class EnvioService extends Service {
    static final String CANAL = "envio_datos";
    static final int ID_NOTIF = 7301;
    static final long CADA_TARDE_MS = 30_000, CADA_MANANA_MS = 60_000, SIN_RED_MANANA_MS = 5 * 60_000;
    static volatile boolean activo = false;

    private HandlerThread hilo;
    private Handler h;
    private PowerManager.WakeLock bloqueo;
    private ConnectivityManager.NetworkCallback redCb;
    private final Runnable ciclo = this::ciclo;

    /** Arranca el servicio si hay algo pendiente. Solo puede llamarse con la App en primer plano. */
    static void iniciar(Context c) {
        programarRespaldo(c);
        if (Bandeja.cantidad(c) == 0) return;
        try { ContextCompat.startForegroundService(c, new Intent(c, EnvioService.class)); } catch (Exception ignored) { }
    }

    /** Pide un intento inmediato (botón «Enviar ahora» o cambio de red). */
    static void ahora(Context c) {
        try { ContextCompat.startForegroundService(c, new Intent(c, EnvioService.class).setAction("ahora")); } catch (Exception ignored) { }
    }

    static void programarRespaldo(Context c) {
        if (Bandeja.cantidad(c) == 0) return;
        try {
            OneTimeWorkRequest w = new OneTimeWorkRequest.Builder(EnvioWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build();
            WorkManager.getInstance(c).enqueueUniqueWork("envio_bandeja", ExistingWorkPolicy.KEEP, w);
        } catch (Exception ignored) { }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        canal(this);
        hilo = new HandlerThread("envio");
        hilo.start();
        h = new Handler(hilo.getLooper());
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            redCb = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { h.removeCallbacks(ciclo); h.postDelayed(ciclo, 2000); }
            };
            cm.registerDefaultNetworkCallback(redCb);
        } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        // Android exige llamar startForeground de inmediato.
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID_NOTIF, notificacion("Preparando el envío…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(ID_NOTIF, notificacion("Preparando el envío…"));
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        activo = true;
        h.removeCallbacks(ciclo);
        h.post(ciclo);
        return START_STICKY;
    }

    private void ciclo() {
        int n = Bandeja.cantidad(this);
        if (n == 0) { terminar(); return; }
        boolean red = Bandeja.hayRed(this), tarde = Bandeja.tarde();
        if (red || tarde) {
            mantenerDespierto(true);
            actualizar(n, "Enviando a Azure…");
            boolean listo = Bandeja.pasada(this);
            if (listo) { terminar(); return; }
            n = Bandeja.cantidad(this);
        }
        red = Bandeja.hayRed(this);
        long espera = tarde ? CADA_TARDE_MS : (red ? CADA_MANANA_MS : SIN_RED_MANANA_MS);
        if (!tarde) mantenerDespierto(false); // en la mañana se espera la red (el aviso de red lo despierta)
        Bandeja.proximo(this, System.currentTimeMillis() + espera);
        String detalle = red ? "No se pudo enviar · nuevo intento en " + (espera / 1000) + " s"
                             : tarde ? "Sin conexión · nuevo intento en 30 s" : "Sin conexión · se enviará apenas haya red";
        actualizar(n, detalle);
        Bandeja.avisar(this);
        h.postDelayed(ciclo, espera);
    }

    private void terminar() {
        Bandeja.proximo(this, 0);
        mantenerDespierto(false);
        activo = false;
        Bandeja.avisar(this);
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Exception ignored) { }
        stopSelf();
    }

    private void mantenerDespierto(boolean on) {
        try {
            if (on) {
                if (bloqueo == null) {
                    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                    bloqueo = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":envio");
                    bloqueo.setReferenceCounted(false);
                }
                bloqueo.acquire(10 * 60_000L); // se renueva en cada ciclo
            } else if (bloqueo != null && bloqueo.isHeld()) bloqueo.release();
        } catch (Exception ignored) { }
    }

    private void actualizar(int n, String detalle) {
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID_NOTIF, notificacion(n, detalle)); } catch (Exception ignored) { }
    }

    private Notification notificacion(String detalle) { return notificacion(Bandeja.cantidad(this), detalle); }

    private Notification notificacion(int n, String detalle) {
        String titulo = n == 1 ? "1 jornada por enviar a Azure" : n + " jornadas por enviar a Azure";
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        b.setSmallIcon(icono(this)).setContentTitle(titulo).setContentText(detalle)
            .setStyle(new Notification.BigTextStyle().bigText(detalle + "\nNo cierre la App: los datos deben llegar a Azure."))
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentIntent(abrirApp(this))
            .setCategory(Notification.CATEGORY_PROGRESS);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    static void canal(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CANAL) == null) {
            NotificationChannel ch = new NotificationChannel(CANAL, "Envío de datos a Azure", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Jornadas finalizadas que aún no llegan a la plataforma de datos");
            ch.setShowBadge(true);
            nm.createNotificationChannel(ch);
        }
    }

    static int icono(Context c) {
        int id = c.getResources().getIdentifier("ic_tracking", "drawable", c.getPackageName());
        return id != 0 ? id : android.R.drawable.stat_sys_upload;
    }

    static PendingIntent abrirApp(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (i == null) i = new Intent();
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 7302, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public void onDestroy() {
        activo = false;
        try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(redCb); } catch (Exception ignored) { }
        mantenerDespierto(false);
        if (hilo != null) hilo.quitSafely();
        // Si aún queda algo (Android detuvo el servicio), el respaldo de WorkManager sigue intentando con red.
        programarRespaldo(this);
        super.onDestroy();
    }

    @Override
    public void onTimeout(int startId, int fgsType) { // Android 15: límite diario de servicios de sincronización
        programarRespaldo(this);
        stopSelf();
    }
}
