package com.uvitos.babenitor

import com.uvitos.babenitor.data.*
import com.uvitos.babenitor.service.*
import com.uvitos.babenitor.ui.*
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* state is re-read by the UI */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MonitorRepository.init(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !MonitorRepository.canPostNotifications()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            BabenitorApp()
        }
    }

    override fun onStart() {
        super.onStart()
        // Opening the app (re)starts monitoring, also after "Detener" in the notification.
        MonitorService.start(this)
    }
}
