package com.uvitos.babenitor.ui.components

import com.uvitos.babenitor.data.*
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Refresh period of the camera image. The board produces a new frame every ~500–700 ms. */
const val CAMERA_IMAGE_REFRESH_MS = 600L

/** Image paths on the camera board. */
const val CAMERA_IMAGE_DEBUG = "/debug.jpg"   // with detections drawn
const val CAMERA_IMAGE_CLEAN = "/capture"     // plain frame, for drawing zones

/**
 * Latest camera frame, refreshed every [CAMERA_IMAGE_REFRESH_MS] only while the
 * calling screen is on display and the app is in the foreground. Leaving the
 * screen or the app stops the downloads. Keeps the last good frame on errors.
 */
@Composable
fun rememberCameraImage(path: String, enabled: Boolean): ImageBitmap? {
    var image by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(path, enabled, lifecycleOwner) {
        if (!enabled) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val started = System.currentTimeMillis()
                val bytes = MonitorRepository.bridge.fetchCameraImage(path)
                if (bytes != null) {
                    val decoded = withContext(Dispatchers.Default) {
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                    if (decoded != null) image = decoded
                }
                val elapsed = System.currentTimeMillis() - started
                delay((CAMERA_IMAGE_REFRESH_MS - elapsed).coerceAtLeast(100L))
            }
        }
    }
    return image
}
