package com.precisioncam.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.testPhone
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.feedback.PhoneTest

/** Measures this phone while its owner waits, says what came out in plain words, and offers the figures as a text to share. */
@Composable internal fun PhoneTestSheet(model: CameraUiState, controller: CameraCoordinator, share: (String) -> Unit, dismiss: () -> Unit) = TacticalSheet(stringResource(R.string.phone_test), dismiss) {
    val test = model.phoneTest
    if (test == null || test.step == PhoneTest.Step.FAILED) {
        Text(stringResource(if (test == null) R.string.phone_test_about else R.string.phone_test_failed), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp)
        Button(controller::testPhone, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.phone_test_start)) }
        return@TacticalSheet
    }
    if (test.running) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(24.dp), color = CamColors.Gold, strokeWidth = 3.dp); Spacer(Modifier.width(16.dp))
        Text(stringResource(when (test.step) { PhoneTest.Step.VIEWFINDER -> R.string.phone_test_viewfinder; PhoneTest.Step.SHUTTER -> R.string.phone_test_shutter; else -> R.string.phone_test_engine }), fontSize = 15.sp)
    }
    val none = stringResource(R.string.phone_test_none)
    @Composable fun seconds(millis: Long?) = millis?.let { stringResource(R.string.phone_test_seconds, it / 1000f) } ?: none
    Result(stringResource(R.string.phone_test_flow), test.flow?.let { stringResource(R.string.phone_test_flow_value, Math.round(it).toInt()) } ?: if (test.step == PhoneTest.Step.VIEWFINDER) "" else none)
    if (test.step > PhoneTest.Step.SHUTTER) { Result(stringResource(R.string.phone_test_first), seconds(test.shutter)); Result(stringResource(R.string.phone_test_next), seconds(test.shutterNext)) }
    if (test.step > PhoneTest.Step.ENGINE) Result(stringResource(R.string.phone_test_work), seconds(test.engine))
    test.started?.let { (profile, rate) -> Text(stringResource(R.string.phone_test_start_with, stringResource(photoProfiles.first { it.first == profile }.second), rate.fps), fontSize = 14.sp, lineHeight = 20.sp) }
    test.report?.let { report ->
        Text(stringResource(R.string.phone_test_privacy), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
        var shown by remember { mutableStateOf(false) }
        Button({ share(report) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.phone_test_share)) }
        TextButton({ shown = !shown }, Modifier.fillMaxWidth()) { Text(stringResource(if (shown) R.string.phone_test_hide else R.string.phone_test_show)) }
        if (shown) Text(report, style = CamTelemetry.copy(fontSize = 11.sp))
    }
}
@Composable private fun Result(name: String, value: String) = Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), color = CamColors.Secondary, fontSize = 14.sp); Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}
