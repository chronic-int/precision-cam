package com.precisioncam.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.core.processing.PhotoProfile
import kotlinx.coroutines.launch

/** Three short pages before the first photo. Somebody who already uses the camera of this app has no need of them. */
internal object Welcome {
    const val STORE = "welcome"; const val SEEN = "seen"
    fun wanted(context: Context) = !context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getBoolean(SEEN, false) && !allowed(context)
    fun allowed(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    fun seen(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit { putBoolean(SEEN, true) }
}

@Composable internal fun WelcomePage(requestCamera: () -> Unit, profile: PhotoProfile, choose: (PhotoProfile) -> Unit, first: Int = 0, dismiss: () -> Unit) {
    val context = LocalContext.current; val pager = rememberPagerState(first) { 3 }; val scope = rememberCoroutineScope(); val allowed = remember { Welcome.allowed(context) }
    val done = { Welcome.seen(context); dismiss() }
    Dialog({ if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else done() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                BoxWithConstraints(Modifier.fillMaxSize()) { val beside = maxWidth > 600.dp && maxWidth > maxHeight
                    val words: @Composable (Int, Int) -> Unit = { title, text -> Text(stringResource(title), Modifier.semantics { heading() }, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold); Text(stringResource(text), color = CamColors.Secondary, fontSize = 16.sp, lineHeight = 23.sp) }
                    if (page == 0 && beside) Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) { Comparison(Modifier.fillMaxHeight().aspectRatio(4f / 3, true)); Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) { words(R.string.welcome_better, R.string.welcome_better_text) } }
                    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp).wrapContentWidth().widthIn(max = 520.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                        when (page) {
                            0 -> { Comparison(Modifier.fillMaxWidth().aspectRatio(4f / 3)); words(R.string.welcome_better, R.string.welcome_better_text) }
                            1 -> { words(R.string.welcome_ways, R.string.welcome_ways_text)
                                for ((value, name) in photoProfiles) Way(stringResource(name), stringResource(when (value) { PhotoProfile.NATURAL -> R.string.profile_natural_note; PhotoProfile.PRECISION_ADAPTIVE -> R.string.profile_adaptive_note; PhotoProfile.MAXIMUM_QUALITY -> R.string.profile_maximum_note }), value == profile) { choose(value) } }
                            else -> { words(R.string.welcome_start, R.string.welcome_start_text)
                                for ((glyph, text) in listOf(CameraGlyph.CAMERA to R.string.welcome_camera, CameraGlyph.MIC to R.string.welcome_sound, CameraGlyph.LOCK to R.string.welcome_private))
                                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { CamIcon(glyph, color = CamColors.Gold); Text(stringResource(text), fontSize = 15.sp, lineHeight = 21.sp) } }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val end = pager.currentPage == 2 // Nothing is left to skip on the last page, and its button needs the room.
                val large = LocalDensity.current.fontScale > 1.4f
                if (!end) Box(Modifier.weight(if (large) 0.7f else 1f)) { TextButton(done, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.welcome_skip), fontSize = badgeText(14, 1.5f), maxLines = 1) } }
                if (!large) Row(Modifier.clearAndSetSemantics {}.padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) { repeat(3) { Box(Modifier.size(7.dp).background(if (it == pager.currentPage) CamColors.Gold else CamColors.Muted, CircleShape)) } }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { 
                    Button({ if (!end) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else { done(); if (!allowed) requestCamera() } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(if (!end) R.string.welcome_next else if (allowed) R.string.welcome_done else R.string.grant_camera), fontSize = badgeText(14, 1.5f), maxLines = 1) } }
            }
        }
    }
}
@Composable private fun Way(name: String, note: String, chosen: Boolean, choose: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CamColors.Elevated).selectable(chosen, role = Role.RadioButton, onClick = choose).padding(16.dp), Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f)) { Text(name, color = if (chosen) CamColors.Gold else CamColors.Ink, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold); Text(note, color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp) }
    if (chosen) CamIcon(CameraGlyph.CHECK, color = CamColors.Gold) else Spacer(Modifier.size(24.dp))
}
/** The same part of one scene: a single exposure to the left of the line, and to its right eight of them put together by this app's engine. */
@Composable private fun Comparison(modifier: Modifier) {
    var at by remember { mutableFloatStateOf(0.5f) }; val label = stringResource(R.string.welcome_compare)
    Box(modifier.clip(RoundedCornerShape(18.dp)).semantics(mergeDescendants = true) { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f); setProgress { at = it.coerceIn(0f, 1f); true } }
        .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume(); at = (change.position.x / size.width).coerceIn(0f, 1f) } }) {
        Image(painterResource(R.drawable.welcome_joined), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Image(painterResource(R.drawable.welcome_single), null, Modifier.fillMaxSize().drawWithContent { val edge = size.width * at; clipRect(right = edge) { this@drawWithContent.drawContent() }
            drawLine(CamColors.Ink, Offset(edge, 0f), Offset(edge, size.height), 2.dp.toPx()); drawCircle(CamColors.Ink, 11.dp.toPx(), Offset(edge, size.height / 2)) }, contentScale = ContentScale.Crop)
        Tag(stringResource(R.string.welcome_one), Modifier.align(Alignment.BottomStart)); Tag(stringResource(R.string.welcome_eight), Modifier.align(Alignment.BottomEnd))
    }
}
@Composable private fun Tag(text: String, modifier: Modifier) = Text(text, modifier.padding(10.dp).background(CamColors.Panel, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp), fontSize = badgeText(12), maxLines = 1)
