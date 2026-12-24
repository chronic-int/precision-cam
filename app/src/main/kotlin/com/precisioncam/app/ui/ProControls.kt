package com.precisioncam.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.WhiteBalancePreset
import com.precisioncam.core.device.ExposureCompensation
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class Dial { ISO, SHUTTER, FOCUS, WHITE_BALANCE, EV }
private const val LONGEST = 1_000_000_000L
private fun shutterText(nanos: Long, locale: Locale) = if (nanos >= 300_000_000) String.format(locale, "%.1f s", nanos / 1e9) else "1/${(1e9 / nanos).roundToInt()}"
private val WhiteBalancePreset.title get() = when (this) {
    WhiteBalancePreset.INCANDESCENT -> R.string.wb_incandescent; WhiteBalancePreset.FLUORESCENT -> R.string.wb_fluorescent; WhiteBalancePreset.WARM_FLUORESCENT -> R.string.wb_warm_fluorescent
    WhiteBalancePreset.DAYLIGHT -> R.string.wb_daylight; WhiteBalancePreset.CLOUDY_DAYLIGHT -> R.string.wb_cloudy; WhiteBalancePreset.TWILIGHT -> R.string.wb_twilight; WhiteBalancePreset.SHADE -> R.string.wb_shade
    WhiteBalancePreset.OFF, WhiteBalancePreset.AUTO -> R.string.pro_auto
}

/** Only what this camera really accepts is offered. Everything starts on automatic. */
@Composable internal fun ProControls(model: CameraUiState, controller: CameraCoordinator, enabled: Boolean, ev: ExposureCompensation?, evIndex: Int, setEv: (Int) -> Unit) {
    val facts = model.professional?.takeIf { it.generation == model.camera.generation }
    val locale = LocalLocale.current.platformLocale
    val range = facts?.manualExposure?.takeIf { facts.aeOff }
    val nearest = facts?.maximumFocusDiopters?.toFloat()?.takeIf { facts.afOff && it > 0 }
    val balances = facts?.whiteBalancePresets.orEmpty().filter { it != WhiteBalancePreset.OFF && it != WhiteBalancePreset.AUTO }
    val pro = model.pro; val manual = pro.iso != null && pro.exposureNanos != null
    val dials = buildList {
        if (range != null) { add(Dial.ISO); add(Dial.SHUTTER) }
        if (nearest != null) add(Dial.FOCUS)
        if (balances.isNotEmpty()) add(Dial.WHITE_BALANCE)
        if (ev != null && !manual) add(Dial.EV)
    }
    if (dials.isEmpty()) return
    var chosen by remember { mutableStateOf<Dial?>(null) }
    val dial = chosen?.takeIf { it in dials }
    val automatic = stringResource(R.string.pro_auto)
    fun exposure(iso: Int?, nanos: Long?) {
        // The first manual value starts from what the phone was using, so the picture does not jump.
        val measured = controller.measuredExposure()
        controller.updatePro(pro.copy(iso = iso ?: pro.iso ?: measured?.first ?: 100, exposureNanos = nanos ?: pro.exposureNanos ?: measured?.second ?: 16_666_667L))
    }
    val focusText = pro.focusDiopters?.let { if (it < 0.05f) "∞" else String.format(locale, "%.2f m", 1 / it) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (dial != null) Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dial == Dial.WHITE_BALANCE) LazyRow {
                item { EditorChip(automatic, pro.whiteBalance == WhiteBalancePreset.AUTO, enabled) { controller.updatePro(pro.copy(whiteBalance = WhiteBalancePreset.AUTO)) } }
                items(balances) { value -> EditorChip(stringResource(value.title), pro.whiteBalance == value, enabled) { controller.updatePro(pro.copy(whiteBalance = value)) } }
            } else {
                val untouched = when (dial) { Dial.ISO, Dial.SHUTTER -> !manual; Dial.FOCUS -> pro.focusDiopters == null; else -> evIndex == 0 }
                EditorChip(automatic, untouched, enabled) {
                    when (dial) { Dial.ISO, Dial.SHUTTER -> controller.updatePro(pro.copy(iso = null, exposureNanos = null)); Dial.FOCUS -> controller.updatePro(pro.copy(focusDiopters = null)); else -> setEv(0) }
                }
                val label = stringResource(when (dial) { Dial.ISO -> R.string.pro_iso; Dial.SHUTTER -> R.string.pro_shutter; Dial.FOCUS -> R.string.pro_focus; else -> R.string.ev_control })
                val slider = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = label }
                // Equal steps of light get equal lengths, so light and speed run on a logarithmic scale.
                if (dial == Dial.ISO && range != null) Slider(ln((pro.iso ?: controller.measuredExposure()?.first ?: range.minIso).coerceIn(range.minIso, range.maxIso).toFloat()), { exposure(exp(it).roundToInt().coerceIn(range.minIso, range.maxIso), null) }, slider, enabled, ln(range.minIso.toFloat())..ln(range.maxIso.toFloat()))
                if (dial == Dial.SHUTTER && range != null) { val longest = range.maxExposureNanos.coerceAtMost(LONGEST)
                    Slider(ln((pro.exposureNanos ?: controller.measuredExposure()?.second ?: range.minExposureNanos).coerceIn(range.minExposureNanos, longest).toFloat()), { exposure(null, exp(it.toDouble()).roundToLong().coerceIn(range.minExposureNanos, longest)) }, slider, enabled, ln(range.minExposureNanos.toFloat())..ln(longest.toFloat())) }
                if (dial == Dial.FOCUS && nearest != null) Slider(pro.focusDiopters ?: 0f, { controller.updatePro(pro.copy(focusDiopters = it)) }, slider, enabled, 0f..nearest)
                if (dial == Dial.EV && ev != null) Slider(evIndex.toFloat(), { setEv(it.roundToInt()) }, slider, enabled, ev.minIndex.toFloat()..ev.maxIndex.toFloat(), (ev.maxIndex - ev.minIndex - 1).coerceAtLeast(0))
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(dials) { value ->
                val text = when (value) {
                    Dial.ISO -> "ISO ${if (manual) pro.iso else automatic}"; Dial.SHUTTER -> "S ${if (manual) shutterText(checkNotNull(pro.exposureNanos), locale) else automatic}"
                    Dial.FOCUS -> "MF ${focusText ?: automatic}"; Dial.WHITE_BALANCE -> "WB ${stringResource(pro.whiteBalance.title)}"; Dial.EV -> "EV ${if (evIndex > 0) "+" else ""}$evIndex"
                }
                EditorChip(text, dial == value, enabled) { chosen = if (dial == value) null else value }
            }
        }
        if (range == null) Text(stringResource(R.string.pro_limited), Modifier.padding(horizontal = 24.dp), color = CamColors.Secondary, fontSize = 12.sp)
    }
}
