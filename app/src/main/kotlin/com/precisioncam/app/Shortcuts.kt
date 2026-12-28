package com.precisioncam.app

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.precisioncam.core.camera.CameraMode

/** What a long press on the app's icon offers. They are named anew at every start, so that they follow the phone's language. */
object Shortcuts {
    const val MODE = "mode"; const val SELFIE = "selfie"
    private var offered: String? = null
    fun offer(context: Context) {
        val app = context.applicationContext; val language = app.resources.configuration.toString(); if (offered == language) return; offered = language
        fun one(id: String, name: Int, icon: Int, rank: Int, fill: Intent.() -> Unit) = ShortcutInfoCompat.Builder(app, id).setShortLabel(app.getString(name)).setIcon(IconCompat.createWithResource(app, icon)).setRank(rank)
            .setIntent(Intent(app, MainActivity::class.java).setAction(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).apply(fill)).build()
        // The launcher reads them from Android itself, which may take a moment on a slow phone.
        Thread({ runCatching { ShortcutManagerCompat.setDynamicShortcuts(app, listOf(
            one("selfie", R.string.shortcut_selfie, R.drawable.ic_shortcut_selfie, 0) { putExtra(MODE, CameraMode.PHOTO.name).putExtra(SELFIE, true) },
            one("video", R.string.shortcut_video, R.drawable.ic_shortcut_video, 1) { putExtra(MODE, CameraMode.VIDEO.name) },
            one("night", R.string.shortcut_night, R.drawable.ic_shortcut_night, 2) { putExtra(MODE, CameraMode.NIGHT.name) },
            one("gallery", R.string.shortcut_gallery, R.drawable.ic_shortcut_gallery, 3) { putExtra(MainActivity.LIBRARY, true) })) } }, "Shortcuts").start()
    }
}
