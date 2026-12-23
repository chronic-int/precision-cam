package com.precisioncam.app

import android.graphics.ImageFormat
import android.hardware.camera2.*
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.precisioncam.core.device.*
import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.experimental.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RawCameraLabTest {
    @Test fun rawDngUsesMatchedSensorDataOrReportsUnsupported() {
        val context=advancedLabContext();val manager=context.getSystemService(CameraManager::class.java);var captured=0
        for((ordinal,id) in manager.cameraIdList.withIndex()) {
            val chars=manager.getCameraCharacteristics(id);val map=chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
            val advertised=CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in (chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf())
            val sizes=map.getOutputSizes(ImageFormat.RAW_SENSOR).orEmpty()
            if(!advertised || sizes.isEmpty()) {advancedLabLog(JSONObject().put("kind","RAW").put("camera_ordinal",ordinal).put("status","UNSUPPORTED").put("raw_size_count",sizes.size));continue}
            val generation=SessionGeneration(id,"isolated-raw-lab",ordinal.toLong())
            val inventory=RawLabInventory(generation,true,sizes.map {PhotoDimensions(it.width,it.height)}.toSet(),EvidenceOrigin.DEVICE_OBSERVATION)
            val runtime=Runtime.getRuntime();val headroom=runtime.maxMemory()-(runtime.totalMemory()-runtime.freeMemory())
            val selected=sizes.sortedBy {it.width.toLong()*it.height}.firstOrNull {RawLabPolicy.admit(inventory,generation,PhotoDimensions(it.width,it.height),headroom)!=null}
            if(selected==null) {advancedLabLog(JSONObject().put("kind","RAW").put("camera_ordinal",ordinal).put("status","NO_SAFE_SIZE").put("raw_size_count",sizes.size));continue}
            val plan=RawLabPolicy.admit(inventory,generation,PhotoDimensions(selected.width,selected.height),headroom)!!
            Camera2Fixture(context,id,ImageFormat.RAW_SENSOR,selected).use {fixture->
                val result=fixture.capture(fixture.builder().apply {setTag(generation.number)})
                fixture.rawImage().use {image->
                    assertEquals(ImageFormat.RAW_SENSOR,image.format);assertEquals(plan.size.width,image.width);assertEquals(plan.size.height,image.height)
                    assertEquals(generation.number,result.request.tag)
                    assertTrue(RawLabPolicy.matches(plan,generation,generation,image.timestamp,generation,result.get(CaptureResult.SENSOR_TIMESTAMP),false))
                    val plane=image.planes.single();assertTrue(RawLabPolicy.acquiredFits(plan,plane.rowStride,image.height,plane.buffer.remaining()))
                    val store=LabRawStore(File(context.filesDir,"advanced-camera-fixtures/${UUID.randomUUID()}"))
                    try {
                        val output=store.write(plane.buffer,verify={file->
                            val prefix=file.inputStream().use {input -> val bytes=ByteArray(65536);var n=0;while(n<bytes.size) {val read=input.read(bytes,n,bytes.size-n);if(read<0)break;n+=read};bytes.copyOf(n)}
                            assertEquals(DngHeader(image.width,image.height,1),DngHeaderReader.inspect(prefix))
                            val exif=ExifInterface(file);assertNotNull(exif.getAttribute(ExifInterface.TAG_DNG_VERSION))
                        }) {stream-> DngCreator(chars,result).use {creator->creator.setOrientation(1);creator.writeImage(stream,image)} }
                        assertTrue(store.sensor.exists());assertEquals("PRIVATE_DNG_WRITTEN",store.state())
                        advancedLabLog(JSONObject().put("kind","RAW").put("camera_ordinal",ordinal).put("status","PRIVATE_DNG_WRITTEN")
                            .put("width",image.width).put("height",image.height).put("raw_bytes",store.sensor.length()).put("dng_bytes",output.length()).put("header_matches",true).put("sensor_copy_sha_verified",true))
                        captured++
                    } finally {store.cleanupFixture()}
                }
            }
        }
        org.junit.Assume.assumeTrue("No admitted RAW_SENSOR capture on this fixture",captured>0)
    }
    @Test fun authoredByteFixtureSurvivesDngWriterFailureWithoutPublication() {
        val context=advancedLabContext();val store=LabRawStore(File(context.filesDir,"advanced-camera-fixtures/${UUID.randomUUID()}"))
        val bytes=ByteArray(1024) {it.toByte()}
        try {
            val failure=runCatching {store.write(java.nio.ByteBuffer.wrap(bytes),verify={error("Must not verify failed writer")}) {out->out.write(byteArrayOf(1,2,3));error("Authored failure control; not RAW pixels")}}
            assertTrue(failure.isFailure);assertArrayEquals(bytes,store.sensor.readBytes());assertFalse(store.dng.exists())
            assertEquals("FAILED_ORIGINAL_RETAINED",store.state());assertTrue(store.partial.exists())
        } finally {store.cleanupFixture()}
    }
}
