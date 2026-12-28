package com.precisioncam.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.processing.PhotoStyle
import com.precisioncam.core.processing.StyleFilter

/** Modes whose photo is developed by the app and may therefore have colours of its own. */
internal fun styled(mode: CameraMode) = mode in setOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.NIGHT, CameraMode.PRO_PHOTO, CameraMode.MACRO, CameraMode.HIGH_RESOLUTION)

/** The styles side by side. Each one shows a small landscape in its own colours, and the viewfinder takes them on at once. */
@Composable internal fun StyleRow(chosen: PhotoStyle, enabled: Boolean, choose: (PhotoStyle) -> Unit) {
    val title = stringResource(R.string.style_label)
    Row(Modifier.fillMaxWidth().semantics { contentDescription = title }, horizontalArrangement = Arrangement.SpaceBetween) {
        StyleFilter.LIVE.forEach { style -> val active = style == chosen; val name = stringResource(if (style == PhotoStyle.MONO) R.string.style_mono_short else style.title); val ink = (if (active) CamColors.Gold else CamColors.Ink).copy(alpha = if (enabled) 1f else 0.4f)
            Column(Modifier.weight(1f).heightIn(min = 56.dp).selectable(active, interactionSource = null, indication = null, enabled = enabled, role = Role.RadioButton) { if (!active) choose(style) }, Arrangement.Center, Alignment.CenterHorizontally) {
                Swatch(style, Modifier.size(32.dp).then(if (active) Modifier.border(2.dp, CamColors.Gold, CircleShape) else Modifier).padding(if (active) 4.dp else 1.dp).clip(CircleShape), if (enabled) 1f else 0.4f)
                Text(name, Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp), color = ink, fontSize = badgeText(11, 1.3f), lineHeight = badgeText(14, 1.3f), fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } }
    }
}
/** Sky, sun and grass as the style turns them out, with the same numbers as the viewfinder. */
@Composable private fun Swatch(style: PhotoStyle, modifier: Modifier, alpha: Float) {
    val colours = remember(style) { val m = StyleFilter.matrix(style.look); fun seen(r: Float, g: Float, b: Float): Color { if (m == null) return Color(r / 255, g / 255, b / 255)
        fun part(row: Int): Float { return ((m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4]) / 255).coerceIn(0f, 1f) }; return Color(part(0), part(1), part(2)) }
        listOf(seen(112f, 158f, 196f), seen(232f, 190f, 128f), seen(94f, 128f, 78f)) }
    Canvas(modifier) { drawRect(colours[0], alpha = alpha); drawCircle(colours[1], size.width * 0.17f, Offset(size.width * 0.64f, size.height * 0.36f), alpha = alpha)
        drawRect(colours[2], Offset(0f, size.height * 0.6f), Size(size.width, size.height * 0.4f), alpha = alpha) }
}
