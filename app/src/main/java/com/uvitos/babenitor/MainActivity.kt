package com.uvitos.babenitor

import com.uvitos.babenitor.data.*
import com.uvitos.babenitor.service.*
import com.uvitos.babenitor.ui.*
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* state is re-read by the UI */ }

    /** Alert to show after the caregiver tapped its notification (HU-07 CA-3). */
    private var alertToOpen by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MonitorRepository.init(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !MonitorRepository.canPostNotifications()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // On a re-creation (rotation) the launch intent is the same one: it was already handled.
        if (savedInstanceState == null) alertToOpen = alertIdOf(intent)
        enableEdgeToEdge()
        setContent {
            BabenitorApp(
                alertToOpen = alertToOpen,
                onAlertOpened = { alertToOpen = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        alertIdOf(intent)?.let { alertToOpen = it }
    }

    override fun onStart() {
        super.onStart()
        // Opening the app (re)starts monitoring if Android stopped the service.
        MonitorService.start(this)
    }

    private fun alertIdOf(intent: Intent?): Int? =
        intent?.getIntExtra(EXTRA_ALERT_ID, NO_ALERT)?.takeIf { it != NO_ALERT }

    companion object {
        const val EXTRA_ALERT_ID = "com.uvitos.babenitor.ALERT_ID"
        private const val NO_ALERT = -1
    }
}
