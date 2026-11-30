package com.photomed.app.ui.privacy

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.photomed.app.data.Zone
import com.photomed.app.i18n.tr

/**
 * Privacidad en el dispositivo (panel de expertos, recomendación 1):
 * - **Bloqueo de la app** (opcional): al abrirla y al volver tras [RELOCK_MS] fuera, se pide el bloqueo del propio
 *   dispositivo (huella, rostro, PIN o patrón). No guarda ningún PIN propio. Requiere un bloqueo de pantalla.
 * - **Proteger la pantalla** (por defecto sí): sin capturas ni grabación de pantalla, y la app aparece en blanco en
 *   recientes (FLAG_SECURE).
 * - **Miniaturas discretas** (por defecto sí): las fotos de mamas y glúteos se ven pixeladas en las listas; al abrir
 *   la foto se ve entera.
 */
object AppPrivacy {
    private const val PREFS = "photomed"
    const val PREF_LOCK = "privacy_lock"
    const val PREF_SECURE = "privacy_secure_screen"
    const val PREF_DISCREET = "privacy_discreet_thumbs"
    /** Tiempo fuera de la app tras el cual se vuelve a pedir el desbloqueo. */
    const val RELOCK_MS = 30_000L

    var lockEnabled by mutableStateOf(false); private set
    var secureScreen by mutableStateOf(true); private set
    var discreetThumbs by mutableStateOf(true); private set
    /** La app está bloqueada (se muestra la pantalla de desbloqueo). */
    var locked by mutableStateOf(false)
    /** Excepción temporal a [secureScreen] (modo presentación, que se proyecta). */
    var allowCapture by mutableStateOf(false)
    private var leftAt = 0L

    /** Zonas íntimas (miniaturas discretas). */
    /** Zonas en las que la foto puede mostrar pecho, pezones, glúteos o ingles (miniaturas pixeladas). */
    val INTIMATE = setOf(Zone.BREASTS, Zone.GLUTES, Zone.TORSO_FRONT, Zone.TORSO_SIDE, Zone.TORSO_SIDE_L, Zone.LEGS)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        lockEnabled = p.getBoolean(PREF_LOCK, false) && deviceSecure(context)
        secureScreen = p.getBoolean(PREF_SECURE, true)
        discreetThumbs = p.getBoolean(PREF_DISCREET, true)
        if (lockEnabled) locked = true
    }

    fun setLock(context: Context, on: Boolean): Boolean {
        if (on && !deviceSecure(context)) return false
        lockEnabled = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_LOCK, on).apply()
        return true
    }

    fun setSecureScreen(context: Context, on: Boolean) {
        secureScreen = on; context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_SECURE, on).apply()
    }

    fun setDiscreet(context: Context, on: Boolean) {
        discreetThumbs = on; context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_DISCREET, on).apply()
    }

    fun discreet(zone: Zone) = discreetThumbs && zone in INTIMATE

    /** El dispositivo tiene bloqueo de pantalla (sin él, el bloqueo de la app no puede activarse). */
    fun deviceSecure(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

    fun onStop(now: Long) { leftAt = now }
    fun onStart(now: Long) { if (lockEnabled && leftAt > 0 && now - leftAt > RELOCK_MS) locked = true }

    /**
     * Pide el bloqueo del dispositivo. Android 11+: huella, rostro o credencial; Android 10: huella o credencial;
     * antes: la pantalla de credenciales del sistema (resultado en [onActivityResult] con [REQUEST]).
     */
    fun authenticate(activity: Activity, onOk: () -> Unit) {
        val title = tr("Desbloquear PhotoMed")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val b = android.hardware.biometrics.BiometricPrompt.Builder(activity).setTitle(title)
                .setDescription(tr("Las fotos de los pacientes están protegidas"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
            b.build().authenticate(CancellationSignal(), activity.mainExecutor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                        locked = false; onOk()
                    }
                })
        } else {
            val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km.createConfirmDeviceCredentialIntent(title, tr("Las fotos de los pacientes están protegidas"))
            if (intent == null) { locked = false; onOk() } else @Suppress("DEPRECATION") activity.startActivityForResult(intent, REQUEST)
        }
    }

    const val REQUEST = 0x5EC
    fun onActivityResult(requestCode: Int, resultCode: Int) {
        if (requestCode == REQUEST && resultCode == Activity.RESULT_OK) locked = false
    }
}
