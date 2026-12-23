package br.com.slimfit.pulse.tv

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat

/**
 * Mantém o app vivo com a aula em andamento quando se abre outro app, ex.: a música no tablet (D70). Sem isto o Android
 * congela o app fora da tela, e param os batimentos, a gravação e o espelho.
 * Quem faz o trabalho continua sendo o [AppViewModel]; o serviço só avisa o Android e deixa a notificação à vista.
 */
class ServicoAula : Service() {
    private var acordado: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, AVISO, notificacao(), tipo())
        } catch (e: Exception) {
            // Sem a permissão de Bluetooth, o Android 14 recusa: a aula segue enquanto o app estiver na tela.
            Log.w("ServicoAula", "sem segundo plano", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (acordado == null) {
            acordado = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "slimfit:aula")
                ?.apply { setReferenceCounted(false); acquire(MAXIMO_MS) }
        }
        return START_NOT_STICKY // sem o app não há aula: ao abrir de novo, ele retoma sozinho
    }

    override fun onDestroy() {
        acordado?.let { if (it.isHeld) it.release() }
        acordado = null
        super.onDestroy()
    }

    // Até o Android 11, buscar Bluetooth fora da tela conta como localização.
    private fun tipo(): Int = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        else -> 0
    }

    private fun notificacao() = run {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_LOW).setName("Aula em andamento").build(),
        )
        val abrir = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Aula em andamento")
            .setContentText("Os batimentos continuam sendo gravados. Toque para voltar.")
            .setContentIntent(abrir)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val AVISO = 1
        private const val CANAL = "aula"
        /** Se algo falhar, o aparelho não fica acordado para sempre. */
        private const val MAXIMO_MS = 4 * 60 * 60_000L

        /**
         * false: o Android não deixou (só deixa começar com o app na tela).
         * startService, e não startForegroundService: com este, uma recusa ao virar primeiro plano fecharia o app no meio da aula.
         */
        fun ligar(ctx: Context): Boolean = runCatching { ctx.startService(Intent(ctx, ServicoAula::class.java)) }.isSuccess

        fun desligar(ctx: Context) { ctx.stopService(Intent(ctx, ServicoAula::class.java)) }
    }
}
