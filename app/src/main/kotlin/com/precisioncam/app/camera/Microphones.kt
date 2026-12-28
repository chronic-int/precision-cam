package com.precisioncam.app.camera

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler

/**
 * Notices a microphone that is plugged into the phone. Wireless ones are left out: Android records with them only during a kind of phone
 * call, in the sound of one.
 */
internal class Microphones(context: Context, private val handler: Handler, private val changed: (String?) -> Unit) {
    private val manager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val watcher = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = tell()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = tell()
    }
    private var running = false
    fun follow(wanted: Boolean) { if (wanted == running) return; running = wanted; runCatching { if (wanted) manager.registerAudioDeviceCallback(watcher, handler) else manager.unregisterAudioDeviceCallback(watcher) } }
    private fun tell() { if (running) changed(now()) }
    /** The name of what is plugged in, or null. */
    fun now(): String? = runCatching { manager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.isSource && it.type in PLUGGED }?.let { it.productName?.toString()?.trim()?.take(40)?.ifEmpty { null } ?: "USB" } }.getOrNull()
    private companion object { val PLUGGED = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY) + if (Build.VERSION.SDK_INT >= 26) setOf(AudioDeviceInfo.TYPE_USB_HEADSET) else emptySet() }
}
