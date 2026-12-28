package com.precisioncam.app.media

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface

/** Where a photo was taken. It is written into the photo only when its owner has asked for that. */
data class Place(val latitude: Double, val longitude: Double, val altitude: Double? = null) {
    init { require(latitude in -90.0..90.0 && longitude in -180.0..180.0) }
    fun write(exif: ExifInterface) { exif.setLatLong(latitude, longitude); altitude?.takeIf { it.isFinite() }?.let(exif::setAltitude) }
    companion object {
        fun of(exif: ExifInterface): Place? = exif.latLong?.let { (latitude, longitude) -> runCatching { Place(latitude, longitude, exif.getAltitude(Double.NaN).takeIf { it.isFinite() }) }.getOrNull() }
    }
}

/** A finished video says the same about its place as the recording it was made from. */
internal fun carryPlace(context: Context, from: Uri, to: MediaMuxer) { runCatching {
    val reader = MediaMetadataRetriever(); val text = try { context.contentResolver.openFileDescriptor(from, "r").use { reader.setDataSource(checkNotNull(it).fileDescriptor) }; reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION) } finally { reader.release() }
    // Written as +25.9692+032.5732/ by the standard for places.
    Regex("([+-][0-9.]+)([+-][0-9.]+).*").matchEntire(text ?: return)?.let { found -> to.setLocation(found.groupValues[1].toFloat(), found.groupValues[2].toFloat()) } } }

/** Follows the phone's place while the camera is on the screen and the owner wants it in the photos. Nothing is kept once the camera has gone. */
internal class Whereabouts(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)
    @Volatile private var last: Location? = null
    private var following = false
    // Before Android 11 the system calls all four of these, and an empty one would be missing there.
    private val listener = object : LocationListener { override fun onLocationChanged(location: Location) = keep(location)
        @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit }
    /** A place that is some minutes old is not where the photo is taken. */
    fun now(): Place? = last?.takeIf { age(it) < FRESH_MILLIS }?.let { runCatching { Place(it.latitude, it.longitude, if (it.hasAltitude()) it.altitude else null) }.getOrNull() }
    /** The same as Android's own kind of place, for a recording that is just starting. */
    fun location(): Location? = last?.takeIf { age(it) < FRESH_MILLIS }
    private fun age(place: Location) = (SystemClock.elapsedRealtimeNanos() - place.elapsedRealtimeNanos) / 1_000_000
    /** A rough new place does not replace an exact one of a moment ago. */
    private fun keep(new: Location) { val old = last; if (old == null || age(old) > 30_000 || new.accuracy <= old.accuracy * 1.5f) last = new }
    @SuppressLint("MissingPermission") // Asked one line earlier; a permission taken away in between is an exception that is caught.
    fun follow(wanted: Boolean) {
        val on = wanted && allowed(context); if (on == following) return; following = on; val from = manager ?: return
        if (!on) { runCatching { from.removeUpdates(listener) }; last = null; return }
        for (provider in runCatching { from.getProviders(true) }.getOrDefault(emptyList())) runCatching {
            if (provider != LocationManager.PASSIVE_PROVIDER) from.requestLocationUpdates(provider, 5_000, 5f, listener, Looper.getMainLooper()); from.getLastKnownLocation(provider)?.let(::keep) }
    }
    companion object {
        private const val FRESH_MILLIS = 180_000L
        val asked = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        fun allowed(context: Context) = asked.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
}
