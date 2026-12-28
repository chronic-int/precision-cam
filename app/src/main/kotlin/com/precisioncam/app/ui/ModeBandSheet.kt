package com.precisioncam.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.camera.ModeBand

/** Which modes stand below the viewfinder, and in what order. */
@Composable internal fun ModeBandSheet(model: CameraUiState, change: (List<CameraMode>) -> Unit, dismiss: () -> Unit) = TacticalSheet(stringResource(R.string.band_title), dismiss) {
    val band = model.wishes.band
    Text(stringResource(R.string.band_note), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
    Column {
        band.forEachIndexed { at, mode -> val name = modeTitle(mode)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp)
                Step(stringResource(R.string.band_earlier, name), CameraGlyph.CHEVRON, at > 0, Modifier.rotate(180f)) { change(ModeBand.moved(band, mode, -1)) }
                Step(stringResource(R.string.band_later, name), CameraGlyph.CHEVRON, at < band.lastIndex) { change(ModeBand.moved(band, mode, 1)) }
                // Photo and Video are where everything starts from, so they have no way out.
                Step(stringResource(R.string.band_remove, name), if (mode in ModeBand.FIXED) CameraGlyph.LOCK else CameraGlyph.MINUS, mode !in ModeBand.FIXED) { change(ModeBand.with(band, mode, false)) }
            } }
    }
    val others = CameraMode.entries.filter { it !in band && model.offered(it) }
    if (others.isNotEmpty()) { HorizontalDivider(color = CamColors.Hairline)
        Column { others.forEach { mode -> val name = modeTitle(mode)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Text(name, Modifier.weight(1f), color = CamColors.Secondary, fontSize = 15.sp, lineHeight = 20.sp)
                Step(stringResource(R.string.band_add, name), CameraGlyph.PLUS, true) { change(ModeBand.with(band, mode, true)) } } } } }
    if (band != ModeBand.USUAL) TextButton({ change(ModeBand.USUAL) }) { Text(stringResource(R.string.band_reset)) }
}
@Composable private fun Step(label: String, glyph: CameraGlyph, enabled: Boolean, modifier: Modifier = Modifier, action: () -> Unit) =
    androidx.compose.material3.IconButton(action, Modifier.size(48.dp).semantics { contentDescription = label }, enabled) { CamIcon(glyph, modifier.size(20.dp), if (enabled) CamColors.Ink else CamColors.Muted) }
