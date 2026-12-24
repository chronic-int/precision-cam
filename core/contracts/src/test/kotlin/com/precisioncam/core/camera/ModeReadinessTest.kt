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
    @Test fun safetyOverridesNavigationAndPlannedModesRemainPlanned() {
        for (state in listOf(live.copy(permissionGranted=false),live.copy(foreground=false),live.copy(thermalBlocked=true),live.copy(video=VideoState(id="test",phase=com.precisioncam.core.video.RecordingState.RECORDING))))
            assertEquals(ModeReadiness.BLOCKED,ModeReadinessPolicy.resolve(CameraMode.PHOTO,state,false))
        assertEquals(ModeReadiness.BLOCKED,ModeReadinessPolicy.resolve(CameraMode.VIDEO,live,true))
        for (mode in CameraMode.entries.filter { it !in setOf(CameraMode.PHOTO,CameraMode.VIDEO) }) assertEquals(ModeReadiness.PLANNED,ModeReadinessPolicy.resolve(mode,live,false))
    }
}
