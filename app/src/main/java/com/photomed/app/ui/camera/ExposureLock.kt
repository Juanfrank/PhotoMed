package com.photomed.app.ui.camera

import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import com.photomed.app.data.WhiteBalance

/**
 * Exposición y balance de blancos al disparar (panel de expertos, recomendación 22): en el momento de la toma se
 * bloquean la exposición automática y el balance de blancos con los valores ya medidos, para que las tomas
 * encadenadas (varias fotos, relieve) salgan iguales; un protocolo puede además fijar el balance de blancos.
 */
object ExposureLock {
    /** Balance de blancos pedido (el del protocolo en curso; automático si no). */
    @Volatile var whiteBalance: WhiteBalance = WhiteBalance.AUTO

    /** Opciones de la petición de captura (puras, para poder probarlas). */
    fun options(lock: Boolean, wb: WhiteBalance): Map<CaptureRequest.Key<*>, Any> = buildMap {
        if (wb != WhiteBalance.AUTO) put(CaptureRequest.CONTROL_AWB_MODE, wb.awbMode)
        if (lock) { put(CaptureRequest.CONTROL_AE_LOCK, true); put(CaptureRequest.CONTROL_AWB_LOCK, true) }
    }

    /** Aplica (o libera, con [lock] false) el bloqueo, conservando el balance de blancos fijo. */
    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun apply(camera: Camera?, lock: Boolean, wb: WhiteBalance = whiteBalance): com.google.common.util.concurrent.ListenableFuture<Void>? {
        val c = camera ?: return null
        return runCatching {
            val ctl = Camera2CameraControl.from(c.cameraControl)
            val o = options(lock, wb)
            if (o.isEmpty()) ctl.clearCaptureRequestOptions()
            else CaptureRequestOptions.Builder().apply {
                @Suppress("UNCHECKED_CAST")
                o.forEach { (k, v) -> setCaptureRequestOption(k as CaptureRequest.Key<Any>, v) }
            }.build().let { ctl.setCaptureRequestOptions(it) }
        }.getOrNull()
    }

    /** Como [apply], esperando (como mucho [timeoutMs]) a que la cámara lo aplique antes de disparar. */
    suspend fun applyAwait(camera: Camera?, lock: Boolean, timeoutMs: Long = 400) {
        val f = apply(camera, lock) ?: return
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }
        }
    }
}
