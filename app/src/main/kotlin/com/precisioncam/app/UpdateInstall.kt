package com.precisioncam.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.precisioncam.core.release.ReleaseFile
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Fetches a new version when the owner asks for it, never by itself. The file must be the very one that the site names, belong
 * to this app, be newer and carry the same signature. Even then Android asks the owner before it installs anything.
 */
object UpdateInstall {
    enum class Trouble { /** Trying again may help. */ CONNECTION, /** The file is not what the site promised. */ WRONG_FILE, ROOM, /** Android or the phone's maker said no. */ REFUSED }
    sealed interface State { data object Idle : State; data class Loading(val share: Float) : State; /** Android is asking the owner. */ data object Asking : State; data class Failed(val why: Trouble) : State }
    var state by mutableStateOf<State>(State.Idle); private set
    private val main = Handler(Looper.getMainLooper()); private val worker = Executors.newSingleThreadExecutor { Thread(it, "update-install").apply { isDaemon = true } }
    @Volatile private var wanted = false; private var question: Intent? = null
    private fun folder(context: Context) = File(context.cacheDir, "update")

    /** Main thread. */
    fun start(context: Context, file: ReleaseFile, open: () -> InputStream = { connect(file) }) {
        if (state is State.Loading) return
        val app = context.applicationContext; wanted = true; question = null; state = State.Loading(0f)
        worker.execute {
            val end = runCatching { val apk = fetch(app, file, open); check(app, apk); offer(app, apk) }.exceptionOrNull()
            folder(app).deleteRecursively()
            if (end != null) main.post { state = when { !wanted || end is ReleaseFile.Stopped -> State.Idle; end is Refusal -> State.Failed(end.why); end is ReleaseFile.WrongFile -> State.Failed(Trouble.WRONG_FILE)
                end is java.io.IOException -> State.Failed(Trouble.CONNECTION); else -> State.Failed(Trouble.REFUSED) }; wanted = false }
        }
    }
    fun stop() { wanted = false; if (state !is State.Loading) state = State.Idle }
    /** Android's question went away unanswered, for instance because the phone rang. */
    fun ask(context: Context) { val intent = question ?: return; if (runCatching { context.startActivity(intent) }.isFailure) { question = null; state = State.Failed(Trouble.REFUSED) } }

    private class Refusal(val why: Trouble) : Exception(why.name)
    private fun connect(file: ReleaseFile): InputStream {
        val connection = URL(UpdateCheck.SITE + "apk/" + file.name).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000; connection.readTimeout = 20_000; connection.instanceFollowRedirects = false; connection.useCaches = false
        connection.setRequestProperty("User-Agent", "PrecisionCam")
        if (connection.responseCode != 200) { connection.disconnect(); throw java.io.IOException("HTTP ${connection.responseCode}") }
        return connection.inputStream
    }
    private fun fetch(context: Context, file: ReleaseFile, open: () -> InputStream): File {
        val folder = folder(context); folder.deleteRecursively(); check(folder.mkdirs()) { "No folder" }
        // Android keeps a second copy while it installs.
        if (android.os.StatFs(folder.path).availableBytes < file.bytes * 3) throw Refusal(Trouble.ROOM)
        val into = File(folder, file.name); var shown = 0f
        open().use { from -> into.outputStream().use { to -> file.copy(from, to) { share ->
            if (share - shown >= 0.01f || share == 1f) { shown = share; main.post { if (state is State.Loading) state = State.Loading(share) } }; wanted } } }
        return into
    }
    /** Android looks at all of this once more. Asking it only for something that it will accept spares the owner a strange message. */
    internal fun check(context: Context, apk: File) {
        val packages = context.packageManager
        @Suppress("DEPRECATION") @SuppressLint("PackageManagerGetSignatures") val marks = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val own = packages.getPackageInfo(context.packageName, marks); val new = packages.getPackageArchiveInfo(apk.path, marks) ?: throw Refusal(Trouble.WRONG_FILE)
        if (new.packageName != own.packageName || PackageInfoCompat.getLongVersionCode(new) <= PackageInfoCompat.getLongVersionCode(own)) throw Refusal(Trouble.WRONG_FILE)
        // A few versions of Android cannot read the signature of a file. They still compare it when they install.
        val signed = signers(new); if (signed.isNotEmpty() && signed != signers(own)) throw Refusal(Trouble.WRONG_FILE)
    }
    @Suppress("DEPRECATION") private fun signers(of: PackageInfo): Set<String> =
        (if (Build.VERSION.SDK_INT >= 28) of.signingInfo?.apkContentsSigners else of.signatures).orEmpty().mapTo(HashSet()) { it.toCharsString() }

    internal fun offer(context: Context, apk: File, still: () -> Boolean = { wanted }) {
        val installer = context.packageManager.packageInstaller
        // What an earlier try left behind only takes up room.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(context.packageName); setSize(apk.length()) })
        try {
            installer.openSession(id).use { session ->
                session.openWrite(apk.name, 0, apk.length()).use { to -> apk.inputStream().use { it.copyTo(to) }; session.fsync(to) }
                if (!still()) throw ReleaseFile.Stopped()
                // Android writes its answer into this intent, so it has to stay open to changes. It names the receiver, so nobody else can get it.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(context, 3, Intent(context, UpdateAnswer::class.java), flags).intentSender)
            }
        } catch (failure: Exception) { runCatching { installer.abandonSession(id) }; throw failure }
    }
    /** What Android says about it. After a success the app has already been replaced, so nobody hears of it here. */
    internal fun answered(context: Context, status: Int, confirm: Intent?) {
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION && confirm != null) { question = confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); state = State.Asking; ask(context) }
        else { question = null; wanted = false; state = when (status) { PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> State.Idle; PackageInstaller.STATUS_FAILURE_STORAGE -> State.Failed(Trouble.ROOM); else -> State.Failed(Trouble.REFUSED) } }
    }
}

/** Android's answer about the installation. Not exported: only Android itself and this app can reach it. */
class UpdateAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = UpdateInstall.answered(context, intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE), IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java))
}
