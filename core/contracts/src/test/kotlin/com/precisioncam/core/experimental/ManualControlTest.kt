package com.precisioncam.core.experimental
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import org.junit.Assert.*
import org.junit.Test
class ManualControlTest {
    private val generation = SessionGeneration("fixture","process",3)
    private val inventory = ProfessionalCameraInventory(generation,ManualExposure(100,800,1000,1000000),true,true,2000000,true,5.0,FocusCalibration.UNKNOWN,setOf(WhiteBalancePreset.AUTO,WhiteBalancePreset.DAYLIGHT),true,true,false,emptyList(),EvidenceOrigin.DEVICE_OBSERVATION)
    private fun session(i: ProfessionalCameraInventory = inventory, e: LabSessionEvidence = LabSessionEvidence(generation,true,EvidenceOrigin.DEVICE_OBSERVATION)) = ManualControlSession(i,e,-2..2)
    private fun request() = ManualControlRequest(generation,ManualExposureProposal(200,100000,200000))
    @Test fun exactGenerationAndObservedResultsRequired() {
        val s=session();val ticket=s.prepare(request())!!
        val result=ObservedControls(generation,ticket.sequence,true,200,100000,null,WhiteBalancePreset.AUTO,false,false,frameDurationNanos=200000)
        assertEquals(ControlConfirmation.MATCHED,s.confirm(ticket,result))
        assertEquals(ControlConfirmation.ADJUSTED,s.confirm(ticket,result.copy(iso=201)))
        assertEquals(ControlConfirmation.MISSING_RESULT,s.confirm(ticket,result.copy(iso=null)))
        assertEquals(ControlConfirmation.STALE,s.confirm(ticket,result.copy(generation=generation.copy(cameraId="other"))))
        s.invalidate();assertNull(s.prepare(request()));assertEquals(ControlConfirmation.STALE,s.confirm(ticket,result))
    }
    @Test fun evidenceAndPerCameraBoundsCannotBeInherited() {
        assertNull(session(inventory.copy(origin=EvidenceOrigin.SYNTHETIC)).prepare(request()))
        assertNull(session(e=LabSessionEvidence(generation,true)).prepare(request()))
        assertNull(session(e=LabSessionEvidence(generation,false,EvidenceOrigin.DEVICE_OBSERVATION)).prepare(request()))
        assertNull(session().prepare(request().copy(generation=generation.copy(number=4))))
        assertNull(session(inventory.copy(manualExposure=null)).prepare(request()))
    }
    @Test fun coherentManualAeAndBoundsRejectUnsupportedCombinations() {
        val s=session()
        for (request in listOf(request().copy(evCompensation=0),request().copy(aeLock=true),request().copy(focusDiopters=Double.NaN),request().copy(focusDiopters=6.0),request().copy(whiteBalance=WhiteBalancePreset.OFF),request().copy(exposure=ManualExposureProposal(801,100000,200000)),request().copy(exposure=ManualExposureProposal(200,100000,Long.MAX_VALUE)))) assertNull(s.prepare(request))
        assertNotNull(s.prepare(request().copy(focusDiopters=0.0,whiteBalance=WhiteBalancePreset.DAYLIGHT)))
    }
    @Test fun autoTransitionDoesNotInheritSensorParametersAndOldCallbacksAreStale() {
        val s=session();val manual=s.prepare(request())!!;val auto=s.prepare(ManualControlRequest(generation,evCompensation=1))!!
        assertNull(auto.request.exposure)
        assertEquals(ControlConfirmation.STALE,s.confirm(manual,ObservedControls(generation,manual.sequence,true,200,100000,null,WhiteBalancePreset.AUTO,false,false)))
        assertEquals(ControlConfirmation.MATCHED,s.confirm(auto,ObservedControls(generation,auto.sequence,false,600,500000,null,WhiteBalancePreset.AUTO,false,false,evCompensation=1)))
        assertNull(s.prepare(ManualControlRequest(generation,evCompensation=3)))
    }
    @Test fun missingMetadataCannotBecomeAnAdjustmentAndAutoUnlockMustBeObserved() {
        val s=session();val ticket=s.prepare(request().copy(focusDiopters=1.0))!!
        val value=ObservedControls(generation,ticket.sequence,true,200,100000,1.0,WhiteBalancePreset.AUTO,false,false,200000)
        for (missing in listOf(value.copy(focusDiopters=null),value.copy(whiteBalance=null),value.copy(aeLocked=null),value.copy(awbLocked=null),value.copy(frameDurationNanos=null)))
            assertEquals(ControlConfirmation.MISSING_RESULT,s.confirm(ticket,missing))
        assertEquals(ControlConfirmation.ADJUSTED,s.confirm(ticket,value.copy(aeLocked=true)))
        assertEquals(ControlConfirmation.ADJUSTED,s.confirm(ticket,value.copy(frameDurationNanos=200001)))
        val auto=s.prepare(ManualControlRequest(generation,evCompensation=1))!!
        val result=value.copy(requestSequence=auto.sequence,aeOff=false)
        assertEquals(ControlConfirmation.MISSING_RESULT,s.confirm(auto,result))
        assertEquals(ControlConfirmation.ADJUSTED,s.confirm(auto,result.copy(evCompensation=0)))
        assertEquals(ControlConfirmation.MATCHED,s.confirm(auto,result.copy(evCompensation=1)))
    }
}
