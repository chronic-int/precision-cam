package com.precisioncam.app

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.*
import com.precisioncam.app.media.VideoRepository
import com.precisioncam.app.ui.*
import com.precisioncam.core.camera.*
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Actual production Compose component with controlled UI state/owned authored clips.
 * This is not execution evidence for a camera session or real recording. */
@RunWith(AndroidJUnit4::class)
class VideoGalleryTest {
    @Test fun publishedAndPrivateRecoveryAreSeparateAccessibleActions() {
        val context=advancedLabContext(grantCamera=false);val instrument=InstrumentationRegistry.getInstrumentation()
        val repository=VideoRepository(context);val outputs=List(2) {repository.prepare(false)}
        var published:android.net.Uri?=null
        try {
            outputs.forEach {output->instrument.context.assets.open("authored-gray-control.mp4").use {input->output.file.outputStream().use {input.copyTo(it)}}}
            val result=repository.finish(outputs[0].token,null).result as RecordingResult.Published
            published=android.net.Uri.parse(result.media.uri.value);repository.finish(outputs[1].token,RecordingError.LIFECYCLE_INTERRUPTED)
            val value=mutableStateOf(CameraUiState(recording=VideoUiState(lastPublished=published,retained=repository.retained())))
            val reviews=AtomicInteger();val recoveries=AtomicInteger()
            ActivityScenario.launch(ComponentActivity::class.java).use {scenario->
                scenario.onActivity {activity->activity.setContent {ObsidianTheme {Column(Modifier.fillMaxSize().safeDrawingPadding()) {VideoGallery(value.value,activity,{reviews.incrementAndGet()},{recoveries.incrementAndGet()})}}}}
                fun node(label:String, enabled:Boolean?=null):AccessibilityNodeInfo {
                    val end=android.os.SystemClock.elapsedRealtime()+10_000
                    while(android.os.SystemClock.elapsedRealtime()<end) {
                        instrument.uiAutomation.liveNodes().firstOrNull {item->item.isVisibleToUser && item.contentDescription?.toString()==label && (enabled==null || item.isEnabled==enabled)}?.let {return it}
                        Thread.sleep(50)
                    };error("Missing controlled gallery action")
                }
                val review=context.getString(R.string.video_review);val recovery=context.getString(R.string.video_recovery)
                for(label in listOf(review,recovery)) {
                    val action=node(label);val bounds=Rect().also(action::getBoundsInScreen)
                    val minimum=(48*context.resources.displayMetrics.density).toInt()-2
                    assertTrue(bounds.width()>=minimum && bounds.height()>=minimum)
                    // The node that was found may be replaced while the thumbnail arrives. The action itself has to take place once.
                    var done=action.performAction(AccessibilityNodeInfo.ACTION_CLICK);val end=android.os.SystemClock.elapsedRealtime()+10_000
                    while(!done && android.os.SystemClock.elapsedRealtime()<end) {Thread.sleep(50);done=node(label,true).performAction(AccessibilityNodeInfo.ACTION_CLICK)}
                    assertTrue(done);UiSettle.briefly()
                }
                assertEquals(1,reviews.get());assertEquals(1,recoveries.get())
                val calm=value.value
                // While it records a small wheel turns. A slow phone is then never idle, so nothing here may wait for that.
                UiSettle.between {value.value=calm.copy(camera=calm.camera.copy(video=VideoState("fixture",RecordingState.RECORDING)))}
                try {assertFalse(node(review,false).isEnabled);assertFalse(node(recovery,false).isEnabled)} finally {UiSettle.between {value.value=calm}}
            }
        } finally {
            published?.let {context.contentResolver.delete(it,null,null)}
            outputs.forEach {it.file.delete();java.io.File(context.filesDir,"video-journal/${it.token}.json").delete()}
        }
    }
}
