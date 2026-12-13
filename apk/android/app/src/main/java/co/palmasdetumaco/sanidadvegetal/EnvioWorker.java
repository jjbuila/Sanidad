package co.palmasdetumaco.sanidadvegetal;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * Respaldo del envío obligatorio: Android lo ejecuta cuando hay red, también después de reiniciar el celular
 * o si el servicio en primer plano fue detenido. Reintenta hasta que la bandeja quede vacía.
 */
public class EnvioWorker extends Worker {
    public EnvioWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        if (Bandeja.cantidad(c) == 0) return Result.success();
        return Bandeja.pasada(c) ? Result.success() : Result.retry();
    }
}
