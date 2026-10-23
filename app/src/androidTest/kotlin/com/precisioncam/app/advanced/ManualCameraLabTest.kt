package com.precisioncam.app

import android.Manifest
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.util.Size
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.AndroidCapabilityProbe
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.experimental.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

internal fun advancedLabLog(value:org.json.JSONObject) {
    val token=InstrumentationRegistry.getArguments().getString("labRunToken") ?: error("EXPLICIT_LAB_RUN_REQUIRED")
    check(token.matches(Regex("[0-9a-f]{16}")))
    android.util.Log.i("P25Advanced",value.put("run_token",token).toString())
}
internal fun advancedLabContext(grantCamera:Boolean=true):android.content.Context {
    val i=InstrumentationRegistry.getInstrumentation();check(BuildConfig.EXPERIMENTAL_BUILD)
    val qemu=i.uiAutomation.executeShellCommand("getprop ro.kernel.qemu").use { fd -> java.io.FileInputStream(fd.fileDescriptor).use { it.readBytes().toString(Charsets.UTF_8).trim() } }
    check(qemu=="1") { "DISPOSABLE_EMULATOR_REQUIRED" }
    val context=i.targetContext
    if(grantCamera) i.uiAutomation.executeShellCommand("pm grant ${context.packageName} ${Manifest.permission.CAMERA}").use { fd -> java.io.FileInputStream(fd.fileDescriptor).use { it.readBytes() } }
    return context
}
@RunWith(AndroidJUnit4::class)
class ManualCameraLabTest {
    @Test fun camera2ManualRequestsAreComparedWithRealResultsAndReturnToAuto() {
        val context=advancedLabContext();val manager=context.getSystemService(CameraManager::class.java)
        var executed=0
        for ((ordinal,id) in manager.cameraIdList.withIndex()) {
            val generation=SessionGeneration(id,"isolated-camera2-lab",ordinal.toLong())
            val inventory=AndroidCapabilityProbe(context).describe(generation).professional
            if(inventory.manualExposure==null || !inventory.aeOff || !inventory.manualSensorRequestKeys || WhiteBalancePreset.AUTO !in inventory.whiteBalancePresets) {
                advancedLabLog(org.json.JSONObject().put("kind","MANUAL").put("camera_ordinal",ordinal).put("status","UNSUPPORTED"));continue
            }
            val chars=manager.getCameraCharacteristics(id);val map=chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
            val size=map.getOutputSizes(ImageFormat.YUV_420_888).filter { it.width.toLong()*it.height <= 640L*480 }.maxByOrNull { it.width.toLong()*it.height } ?: continue
            Camera2Fixture(context,id,ImageFormat.YUV_420_888,size).use { fixture ->
                val control=ManualControlSession(inventory,LabSessionEvidence(generation,true,EvidenceOrigin.DEVICE_OBSERVATION))
                fun capture(request:ManualControlRequest):Pair<TotalCaptureResult,ControlConfirmation> {
                    val ticket=checkNotNull(control.prepare(request));val builder=fixture.builder()
                    builder.setTag(ticket.sequence)
                    builder.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO)
                    builder.set(CaptureRequest.CONTROL_AE_MODE,if(request.exposure==null) CaptureRequest.CONTROL_AE_MODE_ON else CaptureRequest.CONTROL_AE_MODE_OFF)
                    request.exposure?.let { builder.set(CaptureRequest.SENSOR_SENSITIVITY,it.iso);builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME,it.exposureNanos);builder.set(CaptureRequest.SENSOR_FRAME_DURATION,it.frameDurationNanos) }
                    request.focusDiopters?.let { builder.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);builder.set(CaptureRequest.LENS_FOCUS_DISTANCE,it.toFloat()) }
                    request.evCompensation?.let { builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,it) }
                    builder.set(CaptureRequest.CONTROL_AWB_MODE,CaptureRequest.CONTROL_AWB_MODE_AUTO)
                    if(inventory.aeLock) builder.set(CaptureRequest.CONTROL_AE_LOCK,request.aeLock)
                    if(inventory.awbLock) builder.set(CaptureRequest.CONTROL_AWB_LOCK,request.awbLock)
                    val result=fixture.capture(builder);assertEquals(ticket.sequence,result.request.tag)
                    val observed=ObservedControls(generation,ticket.sequence,result.get(CaptureResult.CONTROL_AE_MODE)?.let { it==CaptureResult.CONTROL_AE_MODE_OFF },result.get(CaptureResult.SENSOR_SENSITIVITY),result.get(CaptureResult.SENSOR_EXPOSURE_TIME),result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.toDouble(),result.get(CaptureResult.CONTROL_AWB_MODE)?.let { WhiteBalancePreset.entries.getOrNull(it) },result.get(CaptureResult.CONTROL_AE_LOCK),result.get(CaptureResult.CONTROL_AWB_LOCK),result.get(CaptureResult.SENSOR_FRAME_DURATION),result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION))
                    return result to control.confirm(ticket,observed)
                }
                val auto=capture(ManualControlRequest(generation));assertEquals(CaptureResult.CONTROL_AE_MODE_ON,auto.first.get(CaptureResult.CONTROL_AE_MODE))
                val bounds=inventory.manualExposure!!
                val exposure=1_000_000L.coerceIn(bounds.minExposureNanos,bounds.maxExposureNanos)
                val duration=maxOf(exposure,map.getOutputMinFrameDuration(ImageFormat.YUV_420_888,size),minOf(33_333_333L,inventory.maximumFrameDurationNanos ?: 0))
                val request=ManualControlRequest(generation,ManualExposureProposal(bounds.minIso,exposure,duration),
                    focusDiopters=inventory.maximumFocusDiopters?.takeIf { inventory.afOff && it>0 }?.div(2),awbLock=inventory.awbLock)
                val manual=capture(request)
                assertEquals(CaptureResult.CONTROL_AE_MODE_OFF,manual.first.get(CaptureResult.CONTROL_AE_MODE))
                val observedExposure=checkNotNull(manual.first.get(CaptureResult.SENSOR_EXPOSURE_TIME))
                val observedIso=checkNotNull(manual.first.get(CaptureResult.SENSOR_SENSITIVITY))
                val observedDuration=checkNotNull(manual.first.get(CaptureResult.SENSOR_FRAME_DURATION))
                assertTrue(observedExposure in bounds.minExposureNanos..exposure)
                assertTrue(observedDuration in observedExposure..checkNotNull(inventory.maximumFrameDurationNanos))
                assertTrue(observedIso in bounds.minIso..bounds.maxIso)
                assertTrue(manual.second in setOf(ControlConfirmation.MATCHED,ControlConfirmation.ADJUSTED))
                val restored=capture(ManualControlRequest(generation));assertEquals(CaptureResult.CONTROL_AE_MODE_ON,restored.first.get(CaptureResult.CONTROL_AE_MODE))
                assertEquals("Auto AE/WB and supported unlocks must be observed",ControlConfirmation.MATCHED,restored.second)
                advancedLabLog(org.json.JSONObject().put("kind","MANUAL").put("camera_ordinal",ordinal).put("status",manual.second.name)
                    .put("requested_iso",request.exposure!!.iso).put("observed_iso",manual.first.get(CaptureResult.SENSOR_SENSITIVITY))
                    .put("requested_exposure_ns",exposure).put("observed_exposure_ns",manual.first.get(CaptureResult.SENSOR_EXPOSURE_TIME))
                    .put("requested_frame_duration_ns",duration).put("observed_frame_duration_ns",observedDuration)
                    .put("focus_calibration",inventory.focusCalibration.name).put("auto_restored",true))
                control.invalidate();assertNull(control.prepare(request));executed++
            }
        }
        org.junit.Assume.assumeTrue("No eligible manual sensor on this fixture",executed>0)
    }
}
