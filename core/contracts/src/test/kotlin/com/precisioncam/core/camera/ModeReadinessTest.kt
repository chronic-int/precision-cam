package com.precisioncam.core.camera
import org.junit.Assert.*
import org.junit.Test
class ModeReadinessTest {
    private val live = CameraState(generation=com.precisioncam.core.device.SessionGeneration("fixture","process",1), foreground=true, permissionGranted=true, preview=PreviewLifecycle.ACTIVE)
    @Test fun implementedRouteIsNotSessionEvidence() {
        assertEquals(ModeReadiness.UNAVAILABLE, ModeReadinessPolicy.resolve(CameraMode.PHOTO,live.copy(generation=null),false))
        assertEquals(ModeReadiness.ACTIVE, ModeReadinessPolicy.resolve(CameraMode.PHOTO,live,false))
        assertEquals(ModeReadiness.READY_TO_SWITCH, ModeReadinessPolicy.resolve(CameraMode.VIDEO,live,false))
        assertEquals(ModeReadiness.UNAVAILABLE, ModeReadinessPolicy.resolve(CameraMode.PHOTO,live.copy(preview=PreviewLifecycle.ERROR),false))
        assertEquals(ModeReadiness.BINDING, ModeReadinessPolicy.resolve(CameraMode.PHOTO,live.copy(preview=PreviewLifecycle.BINDING),false))
    }
    @Test fun safetyOverridesNavigationAndAMissingModeSaysSo() {
        for (state in listOf(live.copy(permissionGranted=false),live.copy(foreground=false),live.copy(thermalBlocked=true),live.copy(video=VideoState(id="test",phase=com.precisioncam.core.video.RecordingState.RECORDING))))
            assertEquals(ModeReadiness.BLOCKED,ModeReadinessPolicy.resolve(CameraMode.PHOTO,state,false))
        assertEquals(ModeReadiness.BLOCKED,ModeReadinessPolicy.resolve(CameraMode.VIDEO,live,true))
        assertEquals(ModeReadiness.UNAVAILABLE,ModeReadinessPolicy.resolve(CameraMode.RAW_DNG,live,false,offered=false)); assertEquals(ModeReadiness.READY_TO_SWITCH,ModeReadinessPolicy.resolve(CameraMode.RAW_DNG,live,false))
    }
    @Test fun scenesOfThePhotoSessionOpenWithoutANewSession() {
        assertEquals(ModeReadiness.READY_TO_SWITCH, ModeReadinessPolicy.resolve(CameraMode.NIGHT, live, false))
        assertEquals(ModeReadiness.ACTIVE, ModeReadinessPolicy.resolve(CameraMode.NIGHT, live, false, CameraMode.NIGHT))
        assertEquals(ModeReadiness.READY_TO_SWITCH, ModeReadinessPolicy.resolve(CameraMode.PHOTO, live, false, CameraMode.NIGHT))
        assertEquals(ModeReadiness.ACTIVE, ModeReadinessPolicy.resolve(CameraMode.VIDEO, live.copy(mode = CameraMode.VIDEO), false, CameraMode.NIGHT))
    }
    @Test fun scenesOfTheVideoSessionTakeItsPlace() {
        val video = live.copy(mode = CameraMode.VIDEO)
        assertEquals(ModeReadiness.ACTIVE, ModeReadinessPolicy.resolve(CameraMode.TIME_LAPSE, video, false, CameraMode.TIME_LAPSE))
        assertEquals(ModeReadiness.READY_TO_SWITCH, ModeReadinessPolicy.resolve(CameraMode.VIDEO, video, false, CameraMode.TIME_LAPSE))
        assertEquals(ModeReadiness.READY_TO_SWITCH, ModeReadinessPolicy.resolve(CameraMode.PANORAMA, live, false))
    }
}
