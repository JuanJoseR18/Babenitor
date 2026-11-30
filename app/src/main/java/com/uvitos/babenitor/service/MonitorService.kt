package com.uvitos.babenitor.service

import com.uvitos.babenitor.alerts.*
import com.uvitos.babenitor.data.*
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps polling the boards and raising alerts while the app is closed or the
 * screen is off. Shows the persistent "Babenitor vigilando" notification.
 */
class MonitorService : Service() {
    private var scope: CoroutineScope? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MonitorRepository.init(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseLocks()
            MonitorRepository.stopMonitoring()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notifier = AlertNotifier(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else 0
        ServiceCompat.startForeground(
            this,
            AlertNotifier.NOTIFICATION_MONITORING,
            notifier.monitoringNotification(MonitorRepository.monitoringSummary()),
            type
        )
        MonitorRepository.startMonitoring()
        acquireLocks()

        if (scope == null) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { s ->
                s.launch {
                    MonitorRepository.connection.collect { state ->
                        notifier.updateMonitoring(MonitorRepository.monitoringSummary(state))
                    }
                }
            }
        }
        return START_STICKY
    }

    /**
     * With the screen off Android may suspend the CPU and power down Wi-Fi, which
     * would stop polling the boards. A baby monitor has to keep checking, so both
     * stay on while monitoring (the phone is expected to be charging overnight).
     */
    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Babenitor:monitor")
                ?.apply { setReferenceCounted(false); acquire() }
        }
        if (wifiLock == null) {
            wifiLock = applicationContext.getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Babenitor:monitor")
                ?.apply { setReferenceCounted(false); acquire() }
        }
    }

    private fun releaseLocks() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wifiLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        wifiLock = null
    }

    override fun onDestroy() {
        releaseLocks()
        scope?.cancel()
        scope = null
        MonitorRepository.stopMonitoring()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.uvitos.babenitor.STOP_MONITORING"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
        }
    }
}
