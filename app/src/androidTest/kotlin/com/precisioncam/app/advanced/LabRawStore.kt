package com.precisioncam.app

import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import org.json.JSONObject

/** Test APK only. A durable sensor-byte original precedes an unqualified private DNG. */
internal class LabRawStore(val directory:File) {
    val sensor=File(directory,"original.sensor.raw")
    val partial=File(directory,"capture.dng.partial")
    val dng=File(directory,"capture.dng")
    private val journal=AtomicFile(File(directory,"journal.json"))
    init { check(directory.mkdirs() || directory.isDirectory) }
    private fun record(state:String,hash:String?=null) {
        val out=journal.startWrite()
        try {out.write(JSONObject().put("schema",1).put("state",state).put("sensor_sha256",hash ?: JSONObject.NULL).put("published",false).toString().toByteArray());journal.finishWrite(out)}
        catch(error:Exception) {journal.failWrite(out);throw error}
    }
    fun state()=JSONObject(journal.openRead().bufferedReader().use {it.readText()}).getString("state")
    private fun hash(file:File):String {val digest=MessageDigest.getInstance("SHA-256");file.inputStream().use {input->val buffer=ByteArray(65536);while(true) {val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n)}};return digest.digest().joinToString("") {"%02x".format(it)}}
    fun write(bytes:ByteBuffer,verify:(File)->Unit,writer:(OutputStream)->Unit):File {
        check(!sensor.exists() && !partial.exists() && !dng.exists())
        val deadline=android.os.SystemClock.elapsedRealtime()+10_000
        record("PREPARED")
        var originalHash:String?=null
        try {
            val input=bytes.duplicate();check(input.remaining() in 1..64*1024*1024)
            val expected=MessageDigest.getInstance("SHA-256")
            FileOutputStream(sensor).use {out->val chunk=ByteArray(65536);while(input.hasRemaining()) {
                check(android.os.SystemClock.elapsedRealtime()<deadline);val n=minOf(input.remaining(),chunk.size);input.get(chunk,0,n);expected.update(chunk,0,n);out.write(chunk,0,n)
            };out.fd.sync()}
            originalHash=expected.digest().joinToString("") {"%02x".format(it)};check(hash(sensor)==originalHash)
            record("SENSOR_RETAINED",originalHash)
            FileOutputStream(partial).use {out->writer(out);out.flush();out.fd.sync()}
            check(android.os.SystemClock.elapsedRealtime()<deadline)
            verify(partial);check(partial.renameTo(dng));record("PRIVATE_DNG_WRITTEN",originalHash)
            return dng
        } catch(error:Exception) {record("FAILED_ORIGINAL_RETAINED",originalHash);throw error}
    }
    fun cleanupFixture() { // Only a newly created disposable-emulator test directory.
        listOf(sensor,partial,dng,File(directory,"journal.json"),File(directory,"journal.json.bak"),File(directory,"journal.json.new")).forEach {it.delete()};directory.delete()
    }
}
