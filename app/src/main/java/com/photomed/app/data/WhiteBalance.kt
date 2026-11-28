package com.photomed.app.data

import android.hardware.camera2.CaptureRequest
import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn

/**
 * Balance de blancos de la toma (panel de expertos, recomendación 22). Por defecto, automático; un protocolo puede
 * fijar uno para que el color sea el mismo entre visitas con la misma luz del consultorio.
 */
enum class WhiteBalance(val code: String, val awbMode: Int, private val labelEs: String) {
    AUTO("auto", CaptureRequest.CONTROL_AWB_MODE_AUTO, trn("Automático")),
    DAYLIGHT("luz_dia", CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT, trn("Luz de día (≈ 5500 K)")),
    CLOUDY("nublado", CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT, trn("Nublado / sombra (≈ 6500 K)")),
    FLUORESCENT("fluorescente", CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT, trn("Fluorescente / LED blanco (≈ 4000 K)")),
    INCANDESCENT("calida", CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT, trn("Luz cálida (≈ 3000 K)"));
    val label: String get() = tr(labelEs)
    companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } ?: AUTO }
}
