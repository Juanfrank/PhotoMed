package com.photomed.app.ui.compare

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photomed.app.i18n.tr
import com.photomed.app.ui.privacy.AppPrivacy

/**
 * Modo presentación al paciente (panel de expertos, recomendación 33): solo las fotos de la comparación (antes y después
 * con cortina, o pasando de una a otra), con el logo de la clínica, a pantalla completa y fijada (no se puede salir a
 * otros expedientes); para salir, mantener pulsado y, si el teléfono tiene bloqueo, desbloquearlo. Se permite
 * proyectar la pantalla (sin la protección de capturas) mientras dura.
 */
@Composable
fun PresentationMode(images: List<Pair<Bitmap, String>>?, onExit: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val logo = remember { com.photomed.app.export.Watermark.logo(context) }
    DisposableEffect(Unit) {
        AppPrivacy.allowCapture = true
        // fijar la app en pantalla (Android pide confirmación la primera vez)
        runCatching { activity?.startLockTask() }
        val insets = activity?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        insets?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose {
            AppPrivacy.allowCapture = false
            runCatching { activity?.stopLockTask() }
            insets?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    var hint by remember { mutableStateOf(false) }
    fun exit() {
        if (activity != null && AppPrivacy.deviceSecure(context)) AppPrivacy.authenticate(activity) { onExit() } else onExit()
    }
    // en la ventana de la app (sin diálogo a pantalla completa), por encima de Comparar; Atrás solo recuerda cómo salir
    androidx.activity.compose.BackHandler { hint = true }
    run {
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTapGestures(onLongPress = { exit() }, onTap = { hint = !hint })
        }) {
            val list = images
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.size == 2 -> BeforeAfter(list[0], list[1])
                else -> {
                    val pager = rememberPagerState { list.size }
                    HorizontalPager(pager, Modifier.fillMaxSize()) { i -> PresentPhoto(list[i]) }
                }
            }
            logo?.let {
                Image(it.asImageBitmap(), tr("Logo"), Modifier.align(Alignment.TopStart).padding(16.dp).height(40.dp), contentScale = ContentScale.Fit)
            }
            if (hint) Text(tr("Mantenga pulsado para salir"), color = Color.White, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).background(Color(0x99000000)).padding(8.dp))
        }
    }
}

@Composable
private fun PresentPhoto(p: Pair<Bitmap, String>) = Box(Modifier.fillMaxSize()) {
    Image(p.first.asImageBitmap(), p.second, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    PresentLabel(p.second, Modifier.align(Alignment.BottomCenter))
}

@Composable
private fun PresentLabel(s: String, m: Modifier) {
    if (s.isNotBlank()) Text(s, color = Color.White, style = MaterialTheme.typography.titleMedium,
        modifier = m.padding(24.dp).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 6.dp))
}

/** Antes y después superpuestos, con una cortina que se arrastra. */
@Composable
private fun BeforeAfter(before: Pair<Bitmap, String>, after: Pair<Bitmap, String>) {
    var split by remember { mutableFloatStateOf(0.5f) }
    BoxWithConstraints(Modifier.fillMaxSize().semantics { contentDescription = tr("Antes y después: deslice para comparar") }
        .pointerInput(Unit) { detectHorizontalDragGestures { ch, d -> ch.consume(); split = (split + d / size.width).coerceIn(0f, 1f) } }) {
        val w = maxWidth
        Image(after.first.asImageBitmap(), after.second, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Box(Modifier.fillMaxHeight().width(w * split).clipToBounds()) {
            // a todo el ancho (no el de la cortina): las dos fotos coinciden píxel a píxel
            Image(before.first.asImageBitmap(), before.second, Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(w).fillMaxHeight(),
                contentScale = ContentScale.Fit, alignment = Alignment.Center)
        }
        Box(Modifier.offset(x = w * split - 1.dp).width(2.dp).fillMaxHeight().background(Color.White))
        PresentLabel(before.second, Modifier.align(Alignment.BottomStart))
        PresentLabel(after.second, Modifier.align(Alignment.BottomEnd))
    }
}
