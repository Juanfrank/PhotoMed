package com.photomed.app.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.photomed.app.i18n.tr
import java.util.Calendar

/**
 * Recordatorio del control tras un tratamiento (recomendación 25): una notificación a las 9:00 del día del control.
 * No lleva datos del paciente (se ve en la pantalla de bloqueo): solo cuántos controles hay hoy. Se reprograma al
 * reiniciar el teléfono.
 */
object ControlReminder {
    const val CHANNEL = "controles"
    private const val ACTION = "com.photomed.app.CONTROL"
    private const val HOUR = 9

    /** Momento del aviso para un control en el día de [controlAt]: a las 9:00 de ese día. */
    fun alertAt(controlAt: Long): Long = Calendar.getInstance().apply {
        timeInMillis = controlAt; set(Calendar.HOUR_OF_DAY, HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun pending(context: Context, day: Long): PendingIntent =
        PendingIntent.getBroadcast(context, (day / 86_400_000L).toInt(), Intent(context, ControlReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Programa (una alarma por día con controles) todos los controles futuros. */
    fun scheduleAll(context: Context, repo: PhotoRepository, now: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        repo.upcomingControls(now - 86_400_000L).mapNotNull { it.second.controlAt?.let(::alertAt) }.filter { it > now }.distinct().forEach { t ->
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pending(context, t)) }
        }
    }

    fun notifyToday(context: Context, repo: PhotoRepository, now: Long = System.currentTimeMillis()) {
        val start = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
        val n = repo.upcomingControls(start - 1).count { (it.second.controlAt ?: 0L) < start + 86_400_000L }
        if (n == 0) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Controles de seguimiento"), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, context.packageManager.getLaunchIntentForPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = (if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") android.app.Notification.Builder(context))
            .setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle(tr("PhotoMed"))
            .setContentText(if (n == 1) tr("Hoy hay 1 control de seguimiento") else tr("Hoy hay %1\$d controles de seguimiento", n))
            .setContentIntent(open).setAutoCancel(true)
        runCatching { nm.notify(0xC0, b.build()) }
    }
}

/** Alarma del día del control y reinicio del teléfono (reprograma). */
class ControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = runCatching { PhotoRepository.create(context) }.getOrNull() ?: return
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> ControlReminder.scheduleAll(context, repo)
            else -> { ControlReminder.notifyToday(context, repo); ControlReminder.scheduleAll(context, repo) }
        }
    }
}
