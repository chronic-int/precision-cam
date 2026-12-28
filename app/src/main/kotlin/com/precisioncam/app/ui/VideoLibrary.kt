package com.precisioncam.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.precisioncam.app.R
import com.precisioncam.core.video.VideoFinish

@Composable internal fun finishingText(kind: VideoFinish?): String = stringResource(when (kind) {
    VideoFinish.TIME_LAPSE -> R.string.video_finishing_lapse; VideoFinish.SLOW_MOTION -> R.string.video_finishing_slow; VideoFinish.PANORAMA -> R.string.video_finishing_panorama; VideoFinish.FILM -> R.string.video_finishing_film; VideoFinish.STEADY, VideoFinish.CUT, null -> R.string.video_finishing_steady })
