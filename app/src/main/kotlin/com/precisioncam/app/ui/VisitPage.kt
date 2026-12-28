package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.precisioncam.app.R
import com.precisioncam.app.Visit
import com.precisioncam.app.media.PhotoThumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Another app has asked for this photo or video: take it, or take another one. */
@Composable internal fun VisitPage(own: Uri, film: Boolean, visit: Visit) {
    val context = LocalContext.current.applicationContext; var picture by remember(own) { mutableStateOf<Bitmap?>(null) }; var going by remember(own) { mutableStateOf(false) }
    LaunchedEffect(own) { picture = withContext(Dispatchers.IO) { PhotoThumbnail.load(context, own, 1600) } }
    Dialog({ if (!going) visit.again(own) }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(CamColors.Void).safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                picture?.let { Image(it.asImageBitmap(), stringResource(if (film) R.string.visit_film else R.string.visit_photo), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                if (going) CircularProgressIndicator(color = CamColors.Gold)
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ visit.again(own) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !going) { Text(stringResource(R.string.visit_again), color = CamColors.Ink) }
                Button({ going = true; visit.use(own) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !going) { Text(stringResource(R.string.visit_use)) }
            }
        }
    }
}
