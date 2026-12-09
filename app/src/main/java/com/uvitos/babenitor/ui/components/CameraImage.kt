package com.uvitos.babenitor.ui.components

import com.uvitos.babenitor.data.*
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Plain camera frame, used to draw the zones on. */
const val CAMERA_SNAPSHOT_PATH = "/capture"

/**
 * One photo of the room, for the Zonas screen. There is no live video (spec §8):
 * a photo is requested when the screen opens, when the camera becomes available,
 * and each time [refresh] is called. A failed request keeps the previous photo.
 */
@Stable
class CameraSnapshot {
    var image by mutableStateOf<ImageBitmap?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    /** The last request returned no usable photo. */
    var failed by mutableStateOf(false)
        private set
    internal var requests by mutableIntStateOf(0)
        private set

    fun refresh() {
        requests++
    }

    internal suspend fun load() {
        loading = true
        try {
            val bytes = MonitorRepository.bridge.fetchCameraImage(CAMERA_SNAPSHOT_PATH)
            val decoded = bytes?.let {
                withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            }
            if (decoded != null) image = decoded
            failed = decoded == null
        } finally {
            loading = false
        }
    }
}

@Composable
fun rememberCameraSnapshot(enabled: Boolean): CameraSnapshot {
    val snapshot = remember { CameraSnapshot() }
    LaunchedEffect(enabled, snapshot.requests) {
        if (enabled) snapshot.load()
    }
    return snapshot
}
