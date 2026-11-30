package com.photomed.app

import com.photomed.app.i18n.tr
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import com.photomed.app.data.PhotoRepository
import com.photomed.app.ui.AppNavigation
import com.photomed.app.ui.CrashNotice
import com.photomed.app.ui.LocalRepository
import com.photomed.app.ui.theme.PhotoMedTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleShared(intent)
    }

    /** Protocolo recibido («Abrir con» o «Compartir con» PhotoMed): se importa y se avisa. */
    private fun handleShared(intent: android.content.Intent?) {
        val i = intent ?: return
        val uri: android.net.Uri = when (i.action) {
            android.content.Intent.ACTION_VIEW -> i.data
            android.content.Intent.ACTION_SEND -> androidx.core.content.IntentCompat.getParcelableExtra(i, android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
            else -> null
        } ?: return
        lifecycleScope.launch {
            val msg = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { tr("Protocolo «%1\$s» importado: ábralo desde un expediente", com.photomed.app.data.Protocols.import(applicationContext, uri).name) }
                    .getOrElse { it.message ?: tr("No se pudo importar el archivo") }
            }
            android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_LONG).show()
        }
        // una sola vez (no al recrear la actividad)
        i.action = null
    }

    // disparador: botones de volumen o mando Bluetooth con la cámara abierta (ver ShutterKeys)
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        com.photomed.app.ui.camera.ShutterKeys.dispatch(event) || super.dispatchKeyEvent(event)

    override fun onStop() { super.onStop(); com.photomed.app.ui.privacy.AppPrivacy.onStop(System.currentTimeMillis()) }
    override fun onStart() { super.onStart(); com.photomed.app.ui.privacy.AppPrivacy.onStart(System.currentTimeMillis()) }
    @Deprecated("Solo para la pantalla de credenciales en Android 8–9")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        com.photomed.app.ui.privacy.AppPrivacy.onActivityResult(requestCode, resultCode)
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        // idioma elegido en Ajustes (antes de Android 13; después lo aplica el sistema)
        super.attachBaseContext(com.photomed.app.i18n.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.photomed.app.i18n.I18n.init(applicationContext.createConfigurationContext(resources.configuration))
        // ningún cierre silencioso: los errores se guardan y se avisan al volver a abrir
        CrashLog.install(applicationContext)
        // lectura de los volcados de cierres del sistema: fuera del hilo principal (arranque más rápido)
        lifecycleScope.launch(Dispatchers.IO) { runCatching { CrashLog.checkExitReasons(applicationContext) } }
        // versión nueva: fuera las cachés de la anterior (formatos que pueden haber cambiado)
        AppUpgrade.onStart(applicationContext)
        // sensibilidad de la detección de arrugas elegida en los ajustes
        com.photomed.app.align.WrinkleTuning.load(applicationContext)
        runCatching { com.photomed.app.data.BuiltInProtocols.seed(applicationContext) }
        com.photomed.app.ui.theme.AppTheme.load(applicationContext)
        com.photomed.app.ui.gallery.MarkLayers.load(this); com.photomed.app.ui.privacy.AppPrivacy.load(applicationContext)
        enableEdgeToEdge()
        val repository = PhotoRepository.create(applicationContext)
        // Versión 1 guardaba las fotos en almacenamiento privado: se mueven a la galería.
        PhotoRepository.legacyRoot(applicationContext)?.let { legacy ->
            if (legacy.exists()) lifecycleScope.launch(Dispatchers.IO) { runCatching { repository.migrateLegacy(legacy) } }
        }
        // datos privados de fotos que ya no existen: se apartan una vez al día (antes se acumulaban)
        lifecycleScope.launch(Dispatchers.IO) { runCatching { com.photomed.app.data.OrphanSweep.runDaily(applicationContext, repository) } }
        handleShared(intent)
        setContent {
            val privacy = com.photomed.app.ui.privacy.AppPrivacy
            // proteger la pantalla: sin capturas y en blanco en recientes (salvo el modo presentación)
            androidx.compose.runtime.LaunchedEffect(privacy.secureScreen, privacy.allowCapture) {
                if (privacy.secureScreen && !privacy.allowCapture) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
            PhotoMedTheme {
                CompositionLocalProvider(LocalRepository provides repository) {
                    AppNavigation()
                    CrashNotice()
                    if (privacy.locked) com.photomed.app.ui.privacy.LockScreen()
                }
            }
        }
    }
}
