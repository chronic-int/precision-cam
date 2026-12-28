package com.precisioncam.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.precisioncam.app.R
import com.precisioncam.app.camera.AidFrame
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.ProAid
import com.precisioncam.core.camera.CodeText
import com.precisioncam.core.processing.PhotoStyle
import com.precisioncam.core.processing.StyleFilter
import kotlin.math.roundToInt

/** The style that the viewfinder shows now, or null when the photo keeps its own colours. */
internal fun shownStyle(model: CameraUiState): PhotoStyle? = model.wishes.style.takeIf { styled(model.shownMode) && StyleFilter.matrix(it.look) != null }
/** The same colours for the pictures that stand in for the viewfinder while a camera opens. */
internal fun styleFilter(style: PhotoStyle?): ColorFilter? = style?.let { StyleFilter.matrix(it.look) }?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
/** Colours the whole viewfinder on its way to the screen. Everything that measures the picture still reads it as the camera gave it. */
internal fun wear(view: View, style: PhotoStyle?) {
    if (view.getTag(R.id.viewfinder_style) == style) return; view.setTag(R.id.viewfinder_style, style); val matrix = style?.let { StyleFilter.matrix(it.look) }
    if (matrix == null) view.setLayerType(View.LAYER_TYPE_NONE, null) else view.setLayerType(View.LAYER_TYPE_HARDWARE, android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(matrix) })
}

/** What is burnt out and what is sharp, marked on the picture itself. */
@Composable internal fun AidMarks(frame: AidFrame?) { val marks = frame?.marks ?: return
    Canvas(Modifier.fillMaxSize()) { val place = frame.place; drawImage(marks.asImageBitmap(), dstOffset = IntOffset(place.left.roundToInt(), place.top.roundToInt()), dstSize = IntSize(place.width().roundToInt(), place.height().roundToInt()), filterQuality = FilterQuality.None) }
}
/** Dark parts stand on the left and bright ones on the right. A side turns red when something is lost there. */
@Composable internal fun Histogram(frame: AidFrame?, modifier: Modifier = Modifier) { val bars = frame?.bars?.takeIf { it.isNotEmpty() } ?: return
    val name = stringResource(R.string.aid_histogram)
    Canvas(modifier.size(112.dp, 64.dp).clip(RoundedCornerShape(10.dp)).background(CamColors.Glass).padding(6.dp).clearAndSetSemantics { contentDescription = name }) {
        val wide = size.width / bars.size
        for (i in bars.indices) { val high = size.height * bars[i]; if (high > 0) drawRect(CamColors.Ink.copy(alpha = 0.85f), Offset(i * wide, size.height - high), Size(wide + 0.5f, high)) }
        val edge = 3.dp.toPx(); if (frame.black > LOST) drawRect(CamColors.RecordingRed, Offset.Zero, Size(edge, size.height)); if (frame.white > LOST) drawRect(CamColors.RecordingRed, Offset(size.width - edge, 0f), Size(edge, size.height))
    }
}
private const val LOST = 0.01f

internal fun aidName(aid: ProAid) = when (aid) { ProAid.HISTOGRAM -> R.string.aid_histogram; ProAid.BURNT -> R.string.aid_burnt; ProAid.FOCUS -> R.string.aid_focus }
private fun aidShort(aid: ProAid) = when (aid) { ProAid.HISTOGRAM -> R.string.aid_histogram; ProAid.BURNT -> R.string.aid_burnt_short; ProAid.FOCUS -> R.string.aid_focus_short }
private fun aidGlyph(aid: ProAid) = when (aid) { ProAid.HISTOGRAM -> CameraGlyph.BARS; ProAid.BURNT -> CameraGlyph.STRIPES; ProAid.FOCUS -> CameraGlyph.FOCUS }
internal fun turned(aids: Set<ProAid>, aid: ProAid) = if (aid in aids) aids - aid else aids + aid
@Composable internal fun aidTiles(model: CameraUiState, controller: CameraCoordinator): List<Tile> { val on = stringResource(R.string.settings_on); val off = stringResource(R.string.settings_off)
    return ProAid.entries.map { aid -> val active = aid in model.wishes.aids; Tile(stringResource(aidName(aid)), stringResource(aidShort(aid)), if (active) on else off, active, aidGlyph(aid)) { controller.wish { it.copy(aids = turned(it.aids, aid)) } } } }

/** Says where a code leads before anything is opened. */
@Composable internal fun CodePill(code: CodeText, open: () -> Unit, modifier: Modifier = Modifier) { val name = stringResource(R.string.code_found, code.title)
    Row(modifier.padding(horizontal = 24.dp).heightIn(min = 48.dp).clip(CircleShape).background(CamColors.Gold).clickable(role = Role.Button, onClick = open).clearAndSetSemantics { contentDescription = name }.padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        CamIcon(CameraGlyph.CODE, Modifier.size(20.dp), CamColors.Void); Text(code.title, color = CamColors.Void, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
/** The whole text, unshortened, and only then the ways to use it. */
@Composable internal fun CodeDialog(code: CodeText, dismiss: () -> Unit) { val context = LocalContext.current
    val title = stringResource(when (code) { is CodeText.Link -> R.string.code_link; is CodeText.Network -> R.string.code_network; is CodeText.Contact -> R.string.code_contact; is CodeText.Words -> R.string.code_words })
    AlertDialog(dismiss, confirmButton = {
        when (code) {
            is CodeText.Link -> TextButton({ dismiss(); launch(context, Intent(Intent.ACTION_VIEW, code.text.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)) }) { Text(stringResource(R.string.code_open)) }
            is CodeText.Contact -> TextButton({ dismiss(); launch(context, Intent(when (code.text.substringBefore(':').lowercase()) { "tel" -> Intent.ACTION_DIAL; "geo" -> Intent.ACTION_VIEW; else -> Intent.ACTION_SENDTO }, code.text.toUri())) }) { Text(stringResource(R.string.code_open)) }
            is CodeText.Network -> TextButton({ dismiss(); launch(context, Intent(Settings.ACTION_WIFI_SETTINGS)) }) { Text(stringResource(R.string.code_wifi)) }
            is CodeText.Words -> TextButton({ dismiss(); launch(context, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code.text), null)) }) { Text(stringResource(R.string.gallery_share)) }
        } }, dismissButton = { val what = if (code is CodeText.Network) code.password else code.text
        if (what != null) TextButton({ context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, what)); dismiss() }) { Text(stringResource(if (code is CodeText.Network) R.string.code_copy_password else R.string.code_copy)) } },
        title = { Text(title) }, text = { SelectionContainer { Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (code is CodeText.Link) Text(code.title, color = CamColors.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(if (code is CodeText.Network) code.title else code.text, color = if (code is CodeText.Link) CamColors.Secondary else CamColors.Ink, fontSize = 14.sp, lineHeight = 20.sp) } } })
}
private fun launch(context: Context, intent: Intent) = try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { Toast.makeText(context, R.string.code_no_app, Toast.LENGTH_LONG).show() } catch (_: SecurityException) { Toast.makeText(context, R.string.code_no_app, Toast.LENGTH_LONG).show() }
