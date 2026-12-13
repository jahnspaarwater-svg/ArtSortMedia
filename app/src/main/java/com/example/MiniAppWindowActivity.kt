package com.example

import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.example.data.MiniAppHostRegistry
import com.example.data.MiniAppId

/**
 * Standalone Android OS Window Activity for any integrated SwipeDeck Mini-App.
 *
 * Uses `android:documentLaunchMode="intoExisting"` + `FLAG_ACTIVITY_NEW_DOCUMENT` +
 * `FLAG_ACTIVITY_MULTIPLE_TASK` so multiple integrated Mini-Apps (e.g. 3D-CAD, Explorer,
 * Multi-Track Studio, Markdown, Alltag) can stay open simultaneously as independent app cards
 * in Android Recents & Split-Screen while sharing one single lightweight APK & core engine!
 */
class MiniAppWindowActivity : MainActivity() {
    private var hostedMiniApp: MiniAppId? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyHostedWindowMetadata(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyHostedWindowMetadata(intent)
    }

    override fun onDestroy() {
        hostedMiniApp?.let { MiniAppHostRegistry.markDetachedWindow(it, false) }
        super.onDestroy()
    }

    private fun applyHostedWindowMetadata(intent: Intent?) {
        val route = intent?.getStringExtra(MiniAppHostRegistry.EXTRA_MINI_APP_ROUTE)
            ?: intent?.data?.lastPathSegment
        if (route.isNullOrBlank()) return
        val app = MiniAppId.fromRouteKey(route)
        hostedMiniApp = app
        MiniAppHostRegistry.markDetachedWindow(app, true)
        runCatching {
            val label = "SwipeDeck · ${app.title}"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setTaskDescription(
                    ActivityManager.TaskDescription.Builder()
                        .setLabel(label)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                setTaskDescription(ActivityManager.TaskDescription(label))
            }
        }
    }
}
