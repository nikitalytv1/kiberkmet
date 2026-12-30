package si.um.feri.kiberkmet

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

/**
 * Ponavljajoči zajem vklopljenih virov, vsakega s svojim intervalom. Teče tudi pri ugasnjenem
 * zaslonu, zato Android zahteva stalno obvestilo.
 */
class CaptureService : Service() {

    private class Running(val intervalMillis: Long, val job: Job)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val running = mutableMapOf<DataSource, Running>()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    // Brez prebujenega procesorja bi se zajem pri ugasnjenem zaslonu ustavil. Zaklep traja,
    // dokler je vklopljen vsaj en vir, zato časovne omejitve ne nastavimo.
    @SuppressLint("WakelockTimeout")
    override fun onCreate() {
        super.onCreate()
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kiberkmet:capture")
            ?.also { it.acquire() }
        MqttPublisher.shared.keepOpen = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        )
        applySettings()
        if (running.isEmpty()) stopSelf()
        // Po ukinitvi procesa Android iz ozadja ne dovoli lokacije; zajem nadaljuje MainActivity
        return START_NOT_STICKY
    }

    /** Zažene, ustavi ali zamenja samo tiste vire, ki so se spremenili. */
    private fun applySettings() {
        val settings = CaptureSettings(this)
        for (source in DataSource.entries) {
            val interval = settings[source].takeIf { it.enabled }?.intervalMillis
            if (interval == running[source]?.intervalMillis) continue
            running.remove(source)?.job?.cancel()
            if (interval != null) running[source] = Running(interval, scope.launch { captureEvery(source, interval) })
        }
    }

    private suspend fun captureEvery(source: DataSource, intervalMillis: Long) {
        while (scope.isActive) {
            val start = SystemClock.elapsedRealtime()
            publishAndSend(source, capture(source))
            // interval šteje od začetka do začetka zajema, ne od konca
            delay(intervalMillis - (SystemClock.elapsedRealtime() - start))
        }
    }

    private fun notification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_capture)
        .setContentTitle(getString(R.string.service_title))
        .setContentText(getString(R.string.service_text))
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE
            )
        )
        .also {
            NotificationManagerCompat.from(this).createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(getString(R.string.service_channel))
                    .build()
            )
        }
        .build()

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.release()
        MqttPublisher.shared.keepOpen = false
        // Zapiranje čaka na omrežje, zato ne sme teči na glavni niti
        thread { MqttPublisher.shared.closeIfUnused() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "capture"
        private const val NOTIFICATION_ID = 1

        /** Storitev uskladi z nastavitvami. Kliči, ko je aplikacija vidna in je lokacija dovoljena. */
        fun sync(context: Context) {
            val intent = Intent(context, CaptureService::class.java)
            if (CaptureSettings(context).anyEnabled()) ContextCompat.startForegroundService(context, intent)
            else context.stopService(intent)
        }
    }
}
