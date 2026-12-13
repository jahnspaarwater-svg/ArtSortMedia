package com.example.media

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity

/**
 * Play-Policy-compliant system-wide capture triggers (zero restricted SYSTEM_ALERT_WINDOW permission!):
 * 1. Optional persistent Quick-Control Notification Bar accessible over ALL other apps (toggleable in Settings).
 * 2. Native Android Quick Settings Tile ("SwipeDeck Aufnahme") to start/stop recording from any app.
 * Neither control is ever drawn over app content, so recordings and screenshots stay 100% clean.
 */
object SystemWideCaptureActions {
    const val ACTION_QUICK_SCREEN_RECORD = "com.example.action.QUICK_SCREEN_RECORD"
    const val ACTION_QUICK_INTERNAL_AUDIO = "com.example.action.QUICK_INTERNAL_AUDIO"
    const val ACTION_QUICK_MIC_TOGGLE = "com.example.action.QUICK_MIC_TOGGLE"
    const val EXTRA_RETURN_TO_PREV_APP = "extra_return_to_prev_app"
}

object SystemWideCaptureBarController {
    private const val CHANNEL_ID = "swipedeck_quick_capture_bar"
    private const val NOTIFICATION_ID = 4201

    fun syncBar(context: Context, enabled: Boolean, isProjectionRecording: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!enabled) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(nm)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            300,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val screenPi = buildQuickActionPendingIntent(
            context,
            requestCode = 301,
            action = SystemWideCaptureActions.ACTION_QUICK_SCREEN_RECORD
        )
        val internalAudioPi = buildQuickActionPendingIntent(
            context,
            requestCode = 302,
            action = SystemWideCaptureActions.ACTION_QUICK_INTERNAL_AUDIO
        )
        val micPi = buildQuickActionPendingIntent(
            context,
            requestCode = 303,
            action = SystemWideCaptureActions.ACTION_QUICK_MIC_TOGGLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("SwipeDeck Aufnahme-Hub")
            .setContentText(
                if (isProjectionRecording) {
                    "Aufnahme aktiv – tippe auf Stoppen in der Aufnahme-Benachrichtigung"
                } else {
                    "Schnellzugriff über alle Apps (wird nicht mit aufgenommen)"
                }
            )
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (isProjectionRecording) {
            val stopIntent = Intent(context, MediaCaptureForegroundService::class.java).apply {
                action = MediaCaptureForegroundService.ACTION_STOP
            }
            val stopPi = PendingIntent.getService(
                context,
                304,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_pause, "Stoppen & Speichern", stopPi)
        } else {
            builder
                .addAction(android.R.drawable.ic_menu_camera, "Bildschirm", screenPi)
                .addAction(android.R.drawable.ic_lock_silent_mode_off, "Internes Audio", internalAudioPi)
                .addAction(android.R.drawable.ic_btn_speak_now, "Mikrofon", micPi)
        }

        runCatching { nm.notify(NOTIFICATION_ID, builder.build()) }
    }

    private fun buildQuickActionPendingIntent(
        context: Context,
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = action
            putExtra(SystemWideCaptureActions.EXTRA_RETURN_TO_PREV_APP, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "SwipeDeck Systemweite Aufnahme-Leiste",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Schnellzugriff auf Bildschirmaufnahme, internes Audio & Mikrofon über alle Apps"
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
    }
}

/**
 * Native Android Quick Settings Tile ("SwipeDeck Aufnahme"):
 * Works over ANY app on the device. Tap to start Screen Recording (auto-returns to your app)
 * or tap again while recording to immediately stop & save without leaving the other app.
 */
class CaptureQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileVisual()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val current = MediaCaptureHub.state.value
        if (current.isRecording) {
            MediaCaptureHub.stopActiveCapture(this)
            refreshTileVisual(forceInactive = true)
            return
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = SystemWideCaptureActions.ACTION_QUICK_SCREEN_RECORD
            putExtra(SystemWideCaptureActions.EXTRA_RETURN_TO_PREV_APP, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                315,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun refreshTileVisual(forceInactive: Boolean = false) {
        val tile = qsTile ?: return
        val recording = !forceInactive && MediaCaptureHub.state.value.isRecording
        tile.state = if (recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (recording) "Aufnahme stoppen" else "SwipeDeck Rec"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (recording) MediaCaptureHub.state.value.mode.label else "Bildschirm"
        }
        tile.updateTile()
    }
}
