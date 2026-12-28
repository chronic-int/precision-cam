package com.precisioncam.app.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Process
import com.precisioncam.core.processing.PersonFinder
import com.precisioncam.core.processing.PersonMap
import com.precisioncam.core.processing.Reduced
import com.precisioncam.core.video.*
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadFactory
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Finishes recordings after the camera is free: steadies them, removes noise that changes from frame to frame, keeps light and colour even, opens the light on a face that stands before something bright, and changes their speed.
 * It reads the picture alone, so it needs no gyroscope and no help from the phone's maker, and it works on any stored recording.
 * The recording itself is only read. Everything runs on the calling thread.
 */
class VideoFinisher(private val context: Context) {
    data class Finished(val file: File, val plan: SteadyPlan, val frames: Int, val seconds: Double, /** Times longer or shorter than the recording. */ val speed: Int)
    internal fun recorded(uri: Uri): Recorded {
        val extractor = MediaExtractor(); val facts = MediaMetadataRetriever()
        try {
            context.contentResolver.openFileDescriptor(uri, "r").use { descriptor -> extractor.setDataSource(checkNotNull(descriptor).fileDescriptor); facts.setDataSource(descriptor.fileDescriptor) }
            val format = (0 until extractor.trackCount).map(extractor::getTrackFormat).first { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            return Recorded(format.getInteger(MediaFormat.KEY_WIDTH), format.getInteger(MediaFormat.KEY_HEIGHT), facts.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
                facts.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0, format)
        } finally { extractor.release(); facts.release() }
    }
    /** The small grey pictures that movement is measured on. */
    internal class Greys(private val gl: VideoGl, private val width: Int, private val height: Int) {
        private val size = GreyFrame.size(width, height); private val small = gl.canvas(size.first / 4, size.second); private val back = gl.Readback(small.width, small.height)
        val waiting get() = back.waiting
        fun start(from: Canvas2D? = null) { gl.draw(if (from == null) VideoShaders.GREY else VideoShaders.GREY_PLAIN, small, small.width, small.height, from, width, height) { set("small", size.first.toFloat(), size.second.toFloat()) }; back.start(small) }
        fun finish() = GreyFrame(size.first, size.second, back.finish())
        fun take(from: Canvas2D? = null): GreyFrame { start(from); return finish() }
    }
    internal class Watched(val times: LongArray, /** What the hand did, read from the scenery. */ val motions: List<FrameMotion>, /** What a person before it did; empty when nobody was looked for. */ val person: List<FrameMotion?>,
        /** How much every frame has to be opened. */ val opening: DoubleArray, /** What evens out light and colour. */ val even: List<FloatArray>, val veil: List<FloatArray>, val warmth: FloatArray) {
        fun write(file: File) {
            val fresh = File(file.path + ".new"); DataOutputStream(fresh.outputStream().buffered(65_536)).use { out -> out.writeInt(WATCHED); out.writeInt(times.size); times.forEach(out::writeLong); opening.forEach(out::writeDouble); veil.forEach { it.forEach(out::writeFloat) }; warmth.forEach(out::writeFloat)
                fun movement(m: FrameMotion) { for (v in doubleArrayOf(m.x, m.y, m.angle, m.scale, m.shear, m.stretch, m.trust, m.noise)) out.writeDouble(v) }
                motions.forEach(::movement); out.writeInt(person.size); person.forEach { movement(it ?: FrameMotion.NONE) }; out.writeInt(even.size); for (e in even) e.forEach(out::writeFloat) }
            check(fresh.renameTo(file))
        }
        /** Whether a person before the camera was most of what it saw: a selfie. */
        val selfie: Boolean get() = person.count { it != null } > times.size / 2
        companion object { private const val WATCHED = 2
            fun read(file: File): Watched? = if (!file.exists()) null else runCatching { DataInputStream(file.inputStream().buffered(65_536)).use { data -> check(data.readInt() == WATCHED); val n = data.readInt()
                val times = LongArray(n) { data.readLong() }; val opening = DoubleArray(n) { data.readDouble() }; val veil = List(n) { FloatArray(3) { data.readFloat() } }; val warmth = FloatArray(n) { data.readFloat() }; val d = { data.readDouble() }; fun movement() = FrameMotion(d(), d(), d(), d(), d(), d(), d(), d())
                val motions = List(n) { movement() }; val person = List(data.readInt()) { movement().takeIf { it.trust > 0 } }
                Watched(times, motions, person, opening, List(data.readInt()) { FloatArray(3) { data.readFloat() } }, veil, warmth) } }.getOrNull()
        }
    }
    /**
     * What is known so far of a recording's movement and light. It holds no codec and no graphics, so it outlives an interruption.
     * The arithmetic runs beside the decoder on the other cores; results are joined in the order of the frames.
     */
    private class Watching(val uri: Uri, val recorded: Recorded, val sparse: Boolean, val people: Boolean, val colours: Boolean) {
        val times = mutableListOf<Long>(); private val motions = mutableListOf<FrameMotion>(); private val person = mutableListOf<FrameMotion?>(); private val changes = mutableListOf<FloatArray?>(); private val evenness = EvenMeter(); private val aspect = recorded.height.toDouble() / recorded.width
        private var prepared: Future<MotionMeter.Prepared>? = null; private val open = ArrayDeque<Triple<Long, Future<SceneFollower.Moved>, ByteArray?>>()
        /** Brightness of the face, if there is one, and of the whole. */ private val levels = mutableListOf<Pair<Int?, Int>>()
        private val waiting = ArrayDeque<GreyFrame>(); private var last: PersonMap? = null; private var due = 0L; private var look: Triple<Int, Long, Future<PersonMap?>>? = null; private var given = 0; private var asked: Pair<Int, Future<PersonMap?>>? = null
        /** Faces and the frames they were seen in. */ private val faces = java.util.concurrent.ConcurrentLinkedQueue<Pair<Int, FaceColour>>(); /** Brightness of the head in the frame that was looked at. */ private val heads = mutableMapOf<Int, Int?>()
        private val turn = recorded.rotation; private val ratio = if (turn % 180 == 0) recorded.height.toDouble() / recorded.width else recorded.width.toDouble() / recorded.height
        private val follower = SceneFollower(turn); private var finder: PersonFinder? = null; @Volatile private var blind = !people
        /** Between two looks at the person the nearer one says where the head is. */
        private fun settle(until: Int, person: PersonMap?) { while (levels.size < until && waiting.isNotEmpty()) { val grey = waiting.removeFirst(); levels += person?.let { LightPath.face(it, grey, turn) } to LightPath.level(grey, 0.5) } }
        /** Only one look at a time, and never more than two seconds apart, however slow the phone is. */
        fun wantsLook(time: Long) = !blind && look == null && time >= due
        /** [frame] counts from the start of the recording and may still be on its way here as a grey picture. */
        fun look(frame: Int, time: Long, pixels: IntArray, workers: Workers) { due = time + EVERY_MICROS
            val answer = workers.finder.submit(Callable { runCatching { (finder ?: PersonFinder().also { finder = it }).find(Reduced(LOOK, LOOK, pixels), turn, ratio = ratio)?.also { seen -> FaceColour.of(seen, pixels, LOOK, turn)?.let { faces += frame to it } } }.onFailure { blind = true }.getOrNull() })
            look = Triple(frame, time, answer); asked = frame to answer }
        private fun answered(time: Long, wait: Boolean) { val (frame, asked, answer) = look ?: return; val known = levels.size + waiting.size
            if (known <= frame || !wait && !answer.isDone && time - asked < MOST_MICROS) return
            val seen = answer.get(); settle((levels.size + frame + 1) / 2, last); settle(frame + 1, seen); heads[frame] = levels.getOrNull(frame)?.first; last = seen; look = null }
        fun add(time: Long, grey: GreyFrame, spots: ByteArray?, workers: Workers) {
            val before = prepared; val own = workers.pool.submit(Callable { MotionMeter.ready(grey) }); prepared = own; val answer = asked?.takeIf { it.first == given }?.second; if (answer != null) asked = null; given++
            val tracks = workers.pool.submit(Callable { val a = before?.get(); val b = own.get(); checkNotNull(workers.meters.get()).tracks(a, b) })
            // Frames are followed in their order, because each says where the person is in the next. A look at the person belongs to its own frame, however late it is answered.
            open += Triple(time, workers.follower.submit(Callable { follower.next(tracks.get(), before?.get(), own.get()).also { if (answer != null) follower.look(answer.get()) } }), spots)
            if (blind && look == null) { waiting += grey; settle(Int.MAX_VALUE, last) } else { waiting += grey; answered(time, false) }
            while (open.size > WAITING || open.isNotEmpty() && open.first().second.isDone) join()
        }
        private fun join() { val (time, found, spots) = open.removeFirst(); val moved = found.get(); val motion = moved.scenery; times += time; motions += motion; if (people) person += moved.person; if (spots != null) changes += evenness.next(spots, motion, aspect) }
        /** Everything that was given in is worked in; more may follow. */
        fun settleAll() { while (open.isNotEmpty()) join(); answered(0, true) }
        fun result(): Watched {
            settleAll(); settle(Int.MAX_VALUE, last); if (times.isEmpty()) throw IOException("No frames")
            val all = times.toLongArray(); val even = if (changes.size == all.size) EvenPath.plan(changes, all) else emptyList()
            val colour = PersonColour.plan(faces.sortedBy { it.first }.filter { it.first < all.size }.map { (frame, face) -> Triple(frame, face, heads[frame]) }, all, even)
            // What is still too dark is judged after the veil and the camera's own jumps are gone, or both would be answered twice.
            fun now(i: Int, v: Int, gain: Float = even.getOrNull(i)?.get(1) ?: 1f): Int { val veil = colour.veil[i][1]; return (EvenPath.apply(((v / 255f - veil) / (1 - veil)).coerceAtLeast(0f), gain) * 255).toInt() }
            fun face(i: Int, gain: Float = even.getOrNull(i)?.get(1) ?: 1f): Int? = levels[i].first?.let { now(i, (it * colour.skin[i]).toInt(), gain) }
            val wanted = LightPath.wanted(all.indices.mapNotNull { face(it) }); val held = LightPath.smooth(DoubleArray(all.size) { i -> face(i)?.let { LightPath.expose(it, wanted) } ?: 1.0 }, all)
            val evened = if (held.all { it in 0.99..1.01 }) even else List(all.size) { i -> val g = even.getOrNull(i); FloatArray(3) { (g?.get(it) ?: 1f) * held[i].toFloat() } }
            val needs = DoubleArray(all.size) { i -> val gain = evened.getOrNull(i)?.get(1) ?: 1f; LightPath.need(face(i, gain), now(i, levels[i].second, gain), wanted) }
            return Watched(all, motions, person, LightPath.smooth(needs, all), evened, colour.veil, colour.warmth)
        }
        companion object { const val LOOK = 256; /** Frames that may wait for a look at the person; they are small. */ private const val WAITING = 48; private const val EVERY_MICROS = 700_000L; private const val MOST_MICROS = 1_300_000L }
    }
    /** The cores beside the one that feeds the codecs. They give way to the viewfinder, but unlike background work they may use the fast ones. */
    private class Workers : AutoCloseable {
        private val count = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)
        private fun threads(name: String) = ThreadFactory { work -> Thread({ Process.setThreadPriority(GIVE_WAY); work.run() }, name) }
        val pool: ExecutorService = Executors.newFixedThreadPool(count, threads("video-motion")); val finder: ExecutorService = Executors.newSingleThreadExecutor(threads("video-person")); val follower: ExecutorService = Executors.newSingleThreadExecutor(threads("video-follow")); val light: ExecutorService = Executors.newSingleThreadExecutor(threads("video-light"))
        val meters: ThreadLocal<MotionMeter> = object : ThreadLocal<MotionMeter>() { override fun initialValue() = MotionMeter() }
        override fun close() { pool.shutdownNow(); finder.shutdownNow(); follower.shutdownNow(); light.shutdownNow() }
    }
    private var watching: Watching? = null
    /** First pass: how did the picture move? [stopped] also waits while something more urgent needs the phone. An interrupted pass goes on where it stopped, as long as the process lives. */
    internal fun watch(uri: Uri, recorded: Recorded, keyFramesOnly: Boolean, progress: (Float) -> Unit, stopped: () -> Boolean, people: Boolean = false, colours: Boolean = false): Watched {
        val state = watching?.takeIf { it.uri == uri && it.sparse == keyFramesOnly && it.people == people && it.colours == colours } ?: Watching(uri, recorded, keyFramesOnly, people, colours); watching = state
        val done = state.times.size; val from = state.times.lastOrNull()?.plus(1) ?: Long.MIN_VALUE; var complete = false
        try { Workers().use { workers -> VideoGl(null).use { gl -> val greys = Greys(gl, recorded.width, recorded.height); val side = EvenMeter.SIDE; val spots = if (colours) gl.canvas(side, side) else null; val back = gl.Readback(side, side); val small = if (people) gl.canvas(Watching.LOOK, Watching.LOOK) else null; val seen = gl.Readback(Watching.LOOK, Watching.LOOK)
            val coming = ArrayDeque<Long>(); var frame = done
            fun land() { val time = coming.removeFirst(); val grey = greys.finish()
                val picked = if (spots == null) null else back.finish().let { all -> ByteArray(side * side * 3).also { for (i in 0 until side * side) { it[i * 3] = all[i * 4]; it[i * 3 + 1] = all[i * 4 + 1]; it[i * 3 + 2] = all[i * 4 + 2] } } }
                state.add(time, grey, picked, workers) }
            FrameReader(context, uri, gl.input, keyFramesOnly, from).use { reader ->
                try { while (true) { if (stopped()) throw CancellationException("Finishing cancelled"); val time = reader.next() ?: break; gl.receive(); greys.start()
                    if (spots != null) { gl.draw(VideoShaders.COLOURS, spots, side, side, null, recorded.width, recorded.height) { set("side", side.toFloat()) }; back.start(spots) }
                    if (small != null && state.wantsLook(time)) { gl.draw(VideoShaders.SMALL, small, small.width, small.height, null, recorded.width, recorded.height) {}; seen.start(small); val all = seen.finish()
                        state.look(frame, time, IntArray(small.width * small.height) { (255 shl 24) or ((all[it * 4].toInt() and 255) shl 16) or ((all[it * 4 + 1].toInt() and 255) shl 8) or (all[it * 4 + 2].toInt() and 255) }, workers) }
                    coming += time; frame++; if (coming.size > AHEAD) land()
                    progress((time / 1_000f / recorded.durationMillis.coerceAtLeast(1)).coerceIn(0f, 1f)) }
                } finally { while (coming.isNotEmpty()) land(); state.settleAll() } }
            val result = state.result(); complete = true; watching = null; return result
        } } } catch (error: CancellationException) { complete = true; throw error } finally { if (!complete) watching = null }
    }

    /** How a finished film grows out of its recording. The same recording and wishes always give the same film, so it can be continued later. */
    private class Plan(val recorded: Recorded, val watched: Watched, val kind: VideoFinish, choice: SteadyChoice, smooth: Boolean) {
        val lapse = kind == VideoFinish.TIME_LAPSE; val times: LongArray = watched.times; val speed: Int = VideoFinishPolicy.lapseSpeed(recorded.durationMillis); val sparse = lapse && VideoFinishPolicy.keyFramesOnly(speed)
        val steady = SteadyPath.plan(watched.motions, recorded.height.toDouble() / recorded.width, VideoFinishPolicy.margin(choice, watched.selfie)); val slower: Int = VideoFinishPolicy.slower(VideoFinishPolicy.rate(times))
        val frames: List<FinishedFrame> = when (kind) { VideoFinish.TIME_LAPSE -> VideoFinishPolicy.lapse(times, speed); VideoFinish.SLOW_MOTION -> VideoFinishPolicy.slow(times, slower); else -> VideoFinishPolicy.steady(times, smooth, if (smooth) VideoFinishPolicy.calm(watched.motions, watched.person) else null) }
        val invented = frames.any { it.part < 1f }
        val rate = if (kind == VideoFinish.STEADY) VideoFinishPolicy.rate(LongArray(frames.size) { frames[it].timeMicros }).toInt().coerceIn(15, 120) else 30
        val noise = watched.motions.filter { it.trust > 0 }.map { it.noise }.sorted().let { if (it.isEmpty()) 1.0 else it[it.size / 2] }
    }
    /**
     * [file] receives the finished recording. [folder] keeps what is done so far; when the same work is asked for again with the same
     * folder, it goes on from there. Without one an interruption means starting over.
     */
    fun finish(uri: Uri, kind: VideoFinish, choice: SteadyChoice, file: File, progress: (Float) -> Unit, stopped: () -> Boolean, /** Sixty frames a second, with calculated ones where the recording has too few. */ smooth: Boolean = false, folder: File? = null): Finished {
        require(kind != VideoFinish.PANORAMA); val recorded = recorded(uri); val lapse = kind == VideoFinish.TIME_LAPSE; val sparse = lapse && VideoFinishPolicy.keyFramesOnly(VideoFinishPolicy.lapseSpeed(recorded.durationMillis))
        val place = folder ?: File(context.cacheDir, "film-${java.util.UUID.randomUUID()}"); check(place.isDirectory || place.mkdirs())
        try {
            val seen = File(place, "watched"); val watched = Watched.read(seen) ?: watch(uri, recorded, sparse, { progress(it * WATCHING) }, stopped, people = !lapse, colours = !lapse).also { it.write(seen) }
            val plan = Plan(recorded, watched, kind, choice, smooth)
            EncodedFilm(place, FilmFormat.mime(context)).use { film ->
                val share = 1 - WATCHING - STORING
                try { draw(uri, plan, film, { progress(WATCHING + share * it) }, stopped) } catch (_: FrameWriter.Unlike) { film.clear(); draw(uri, plan, film, { progress(WATCHING + share * it) }, stopped) }
                if (film.count == 0) throw IOException("Nothing was finished")
                film.store(context, uri, file, recorded.rotation, kind == VideoFinish.STEADY, watched.times[0]) { if (stopped()) throw CancellationException("Finishing cancelled") }
            }
            progress(1f)
            return Finished(file, plan.steady, plan.frames.size, plan.frames.last().timeMicros / 1e6, if (lapse) plan.speed else if (kind == VideoFinish.SLOW_MOTION) plan.slower else 1)
        } finally { if (folder == null) place.deleteRecursively() }
    }
    /** Second pass: every frame of the plan that [film] does not hold yet. */
    private fun draw(uri: Uri, plan: Plan, film: EncodedFilm, progress: (Float) -> Unit, stopped: () -> Boolean) {
        val frames = plan.frames; val times = plan.times; val recorded = plan.recorded; val held = film.last; var next = if (held == null) 0 else frames.indexOfFirst { it.timeMicros > held }.let { if (it < 0) frames.size else it }
        if (next == frames.size) return
        // A frame is averaged with those before it, so after an interruption a few of them are drawn again first.
        val first = max(0, if (plan.lapse) frames[next].sources.first else frames[next].sources.last - WARM); var index = first - 1
        Workers().use { workers -> FrameWriter(film, recorded, plan.rate).use { writer -> VideoGl(writer.surface).use { gl -> FrameReader(context, uri, gl.input, plan.sparse, if (first == 0) Long.MIN_VALUE else times[first]).use { reader ->
            val studio = Studio(gl, recorded.width, recorded.height, plan.noise, plan.steady.margin, plan.invented, plan.watched.opening.any { it > 1.01 }, workers) { writer.drain(false) }
            while (next < frames.size) {
                if (stopped()) throw CancellationException("Finishing cancelled")
                val time = reader.next() ?: break; gl.receive(); index = times.binarySearch(time).let { if (it >= 0) it else index + 1 }; if (index >= times.size) break
                val placement = plan.steady.placements[index]; val fresh = index == first
                if (plan.lapse) { val wanted = frames[next].sources
                    if (index in wanted) { studio.average(placement, index - wanted.first); if (index == wanted.last) studio.show(frames[next++].timeMicros) } }
                else {
                    val shown = mutableListOf<Shown>(); while (next < frames.size && frames[next].sources.last == index) { val frame = frames[next++]; val here = plan.watched.even.getOrNull(index); val before = plan.watched.even.getOrNull(index - 1)
                        shown += Shown(frame.part, frame.timeMicros, if (here == null) NEUTRAL else if (frame.part >= 1f || before == null) here else FloatArray(3) { here[it] * frame.part + before[it] * (1 - frame.part) }) }
                    studio.steady(placement, if (fresh) null else plan.steady.placements[index - 1], plan.watched.motions[index], plan.watched.person.getOrNull(index), Tone(plan.watched.opening[index].toFloat(), plan.watched.veil[index], plan.watched.warmth[index]), shown)
                }
                progress(index.toFloat() / times.size)
            }
            studio.end(); writer.drain(true)
        } } } }
    }
    /** What a frame's light and colour need, see [VideoShaders.SHOW]. */
    private class Tone(val open: Float, val veil: FloatArray, val warmth: Float)
    /** One finished picture that a frame of the recording leads to. */
    private class Shown(val part: Float, val timeMicros: Long, /** What takes the camera's own change of light and colour back. */ val even: FloatArray)

    /**
     * The pictures of the second pass. The last finished frames stay, because the next one is averaged with the one before, and because
     * light and movement between them are worked out on other cores while the graphics processor already draws the frames that follow.
     */
    private class Studio(private val gl: VideoGl, private val width: Int, private val height: Int, noise: Double, margin: Double, private val between: Boolean, private val lit: Boolean, private val workers: Workers, private val shown: () -> Unit) {
        private val later = between || lit; private val ring = Array(if (later) 4 else 2) { gl.canvas(width, height, fine = true) }; private val made = if (between) gl.canvas(width, height, fine = true) else null; private var at = 0
        private val low = ((1.5 + 1.2 * noise) / 255).toFloat(); private val crisp = (0.55 + 2 * margin).toFloat(); private val quiet = ((1.2 + noise) / 255).toFloat()
        private val size = GreyFrame.size(width, height); private val field = if (lit) LightField(size.first, size.second) else null; private val cells = BetweenFlow(size.first, size.second)
        /* Made here, because making a texture during a drawing would take the place of its source. */ private val fieldTable = gl.table(smooth = true); private val flowTable = gl.table()
        private val fieldBytes = ByteBuffer.allocateDirect(if (lit) size.first * size.second * 4 else 4).order(ByteOrder.nativeOrder()); private val flowBytes = ByteBuffer.allocateDirect(cells.columns * cells.lines * 8).order(ByteOrder.nativeOrder())
        private var fine = true; private var drawn = 0; private var spent = 0L
        private val greys = if (later) Greys(gl, width, height) else null
        private class Step(val slot: Int, val tone: Tone, val shown: List<Shown>, val globalX: Int, val globalY: Int) { var grey: GreyFrame? = null; var light: Future<ByteArray>? = null; var flow: Future<ByteArray>? = null }
        private val steps = ArrayDeque<Step>(); private var landed = 0; private var before: GreyFrame? = null

        /** [back] and [own] are where the scenery and the person were in [history], null where nothing is known. */
        private fun warp(p: FramePlacement, history: Canvas2D?, keep: Float, limit: Float, back: FloatArray?, own: FloatArray? = null) {
            val target = ring[(at + 1) % ring.size]; val c = (cos(p.angle) * p.size).toFloat(); val s = (sin(p.angle) * p.size).toFloat(); val began = System.nanoTime(); val a = back ?: SAME; val b = own ?: SAME
            gl.draw(if (fine) VideoShaders.STEADY else VideoShaders.STEADY_LIGHT, target, width, height, null, width, height) {
                picture("history", 1, (history ?: ring[at]).texture); set("turn", c, -s, s, c); set("shift", p.x.toFloat(), p.y.toFloat()); set("rows", p.rowX.toFloat(), p.rowY.toFloat())
                set("back", a[0], a[1], a[2], a[3]); set("backShift", a[4], a[5]); set("own", b[0], b[1], b[2], b[3]); set("ownShift", b[4], b[5])
                set("keep", if (history == null || back == null) 0f else keep, if (history == null || own == null) 0f else keep); set("limits", limit, limit * 3) }
            at = (at + 1) % ring.size
            // A weak graphics processor gets the lighter program instead of a wait of many minutes.
            if (fine && ++drawn in 5..14) { android.opengl.GLES20.glFinish(); spent += System.nanoTime() - began; if (drawn == 14 && spent / 10 > SLOW_NANOS) fine = false }
        }
        fun steady(p: FramePlacement, last: FramePlacement?, motion: FrameMotion, person: FrameMotion?, tone: Tone, wanted: List<Shown>) {
            val back = if (last == null || motion.trust < 0.3) null else p.earlier(last, motion); val own = if (last == null || person == null || person.trust < 0.3) null else p.earlier(last, person)
            warp(p, if (back == null && own == null) null else ring[at], 0.75f, low, back, own)
            val globalX = if (back == null) 0 else (-back[4] * size.first).toInt(); val globalY = if (back == null) 0 else (-back[5] * size.first).toInt()
            val step = Step(at, tone, wanted, globalX, globalY); if (greys == null) { present(step); return }
            greys.start(ring[at]); steps += step
            if (greys.waiting > 1) land(); if (steps.size > 2) present(steps.removeFirst())
        }
        /** The grey picture of the oldest frame without one is here, so the other cores can start on it. */
        private fun land() { val step = steps.first { it.grey == null }; val now = checkNotNull(greys).finish(); step.grey = now; val a = before; before = now
            if (field != null) step.light = workers.light.submit(Callable { field.measure(now); if (step.tone.open <= OPENED) return@Callable NOTHING; val out = ByteArray(size.first * size.second * 4); var to = 0
                for (i in field.slope.indices) { val s = (field.slope[i] * 65_535f).toInt().coerceIn(0, 65_535); val o = (field.offset[i] * 65_535f).toInt().coerceIn(0, 65_535); out[to++] = (s shr 8).toByte(); out[to++] = s.toByte(); out[to++] = (o shr 8).toByte(); out[to++] = o.toByte() }; out })
            if (a != null && step.shown.any { it.part < 1f }) step.flow = workers.pool.submit(Callable { val flow = BetweenFlow(size.first, size.second); flow.measure(a, now, step.globalX, step.globalY); val out = ByteArray(flow.columns * flow.lines * 8); var to = 0; val n = flow.columns
                for (y in 0 until flow.lines) { for (x in 0 until n) for (k in 0..1) { val v = ((flow.movement[(y * n + x) * 2 + k] + 0.5f) * 65_535f).toInt().coerceIn(0, 65_535); out[to++] = (v shr 8).toByte(); out[to++] = v.toByte() }
                    for (x in 0 until n) { val t = (flow.trust[y * n + x] * 255).toInt().toByte(); repeat(4) { out[to++] = t } } }; out })
        }
        fun end() { while (steps.any { it.grey == null }) land(); while (steps.isNotEmpty()) present(steps.removeFirst()) }
        private fun present(step: Step) {
            val opened = step.tone.open > OPENED; val light = step.light?.get()
            if (step.shown.isEmpty()) return
            if (opened && light != null) { fieldBytes.position(0); fieldBytes.put(light); gl.fill(fieldTable, size.first, size.second, fieldBytes) }
            val flow = step.flow?.get(); if (flow != null) { flowBytes.position(0); flowBytes.put(flow); gl.fill(flowTable, cells.columns * 2, cells.lines, flowBytes) }
            for (one in step.shown) {
                val from = if (one.part >= 1f || flow == null || made == null) ring[step.slot] else made.also {
                    gl.draw(VideoShaders.BETWEEN, it, width, height, ring[(step.slot + ring.size - 1) % ring.size], width, height) { picture("later", 1, ring[step.slot].texture); picture("flow", 2, flowTable); set("cells", cells.columns.toFloat(), cells.lines.toFloat())
                        set("span", size.first.toFloat() / BetweenFlow.CELL, size.second.toFloat() / BetweenFlow.CELL); set("part", one.part) } }
                show(one.timeMicros, from, if (opened && light != null) step.tone else Tone(1f, step.tone.veil, step.tone.warmth), one.even)
            }
        }
        /** Several frames become one, each from its own steadied place. */
        fun average(p: FramePlacement, position: Int) = warp(p, if (position == 0) null else ring[at], position / (position + 1f), 1_000f, SAME)
        fun show(time: Long, from: Canvas2D = ring[at], tone: Tone = PLAIN, even: FloatArray = NEUTRAL) {
            gl.draw(VideoShaders.SHOW, null, width, height, from, width, height) { picture("field", 1, fieldTable); set("open", tone.open); set("veil", tone.veil[0], tone.veil[1], tone.veil[2], 0f); set("warmth", tone.warmth); set("even", even[0], even[1], even[2], 1f); set("crisp", crisp); set("quiet", quiet); set("grain", (time / 1_000 % 977).toFloat()) }
            gl.present(time); shown()
        }
        private companion object { val SAME = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f); val PLAIN = Tone(1f, FloatArray(3), 1f); val NOTHING = ByteArray(0); const val OPENED = 1.01f; const val SLOW_NANOS = 45_000_000L }
    }

    /** The picture of a sweep, or null when the camera hardly turned. [viewAngle] is the lens's angle across the picture's long side in degrees. */
    fun panorama(uri: Uri, viewAngle: Double, mostPixels: Long, progress: (Float) -> Unit, stopped: () -> Boolean): com.precisioncam.core.processing.PixelRows? {
        val recorded = recorded(uri); val watched = watch(uri, recorded, false, { progress(it * WATCHING) }, stopped)
        // From here on in the picture as it is seen, whose width is the recording's height in an upright phone.
        val sideways = recorded.rotation % 180 != 0; val seenWidth = if (sideways) recorded.height else recorded.width; val seenHeight = if (sideways) recorded.width else recorded.height; val c = when (recorded.rotation) { 0 -> 1.0; 180 -> -1.0; else -> 0.0 }; val s = when (recorded.rotation) { 90 -> 1.0; 270 -> -1.0; else -> 0.0 }
        val unit = recorded.width.toDouble() / seenWidth
        val plan = PanoramaPlanner.plan(watched.motions.map { it.copy(x = (c * it.x - s * it.y) * unit, y = (s * it.x + c * it.y) * unit) }, seenHeight.toDouble() / seenWidth) ?: return null
        val along = if (plan.upright) seenHeight else seenWidth; val across = if (plan.upright) seenWidth else seenHeight
        val shrink = min(1.0, kotlin.math.sqrt(mostPixels / (plan.length * along * across))); val long = (along * shrink).toInt(); val broad = (across * shrink).toInt(); val ratio = across.toDouble() / along
        // One length unit is the frame's side along the sweep.
        val longSide = max(recorded.width, recorded.height).toDouble() / along; val focal = longSide / (2 * kotlin.math.tan(Math.toRadians(viewAngle.coerceIn(30.0, 110.0)) / 2))
        val canvas = PanoramaCanvas((plan.length * long).toInt() + 1, broad)
        VideoGl(null).use { gl -> FrameReader(context, uri, gl.input, false).use { reader ->
            val wanted = plan.views.withIndex().associateBy { it.value.frame }; val strips = arrayOfNulls<Pair<IntArray, IntArray>>(plan.views.size); var index = -1; var joined = 0; val forward = plan.views.first().frame < plan.views.last().frame; var target: Canvas2D? = null; var bytes = ByteBuffer.allocateDirect(4)
            while (joined < plan.views.size) {
                if (stopped()) throw CancellationException("Finishing cancelled"); reader.next() ?: break; index++; gl.receive(); progress(WATCHING + (1 - WATCHING) * index / watched.times.size)
                val (order, view) = wanted[index] ?: continue
                // Inner frames give what lies between their neighbours and a margin for the seam; the first and last also give their outer half.
                val left = if (order == 0) -0.5 else max(-0.5, (plan.views[order - 1].along - view.along) * 0.5 - SEAM); val right = if (order == plan.views.size - 1) 0.5 else min(0.5, (plan.views[order + 1].along - view.along) * 0.5 + SEAM)
                val start = ((view.along + 0.5 + left) * long).toInt(); val width = ((right - left) * long).toInt().coerceAtLeast(8)
                val drawn = target?.takeIf { it.width >= width } ?: gl.canvas((long * (0.5 + SEAM + PanoramaPlanner.STEP)).toInt().coerceAtLeast(width), broad).also { target = it; bytes = ByteBuffer.allocateDirect(it.width * broad * 4).order(ByteOrder.nativeOrder()) }
                val a = cos(view.angle); val b = sin(view.angle)
                // Along and across, to right and down as seen, to the stored picture, whose places are parts of its width.
                val scale = along.toDouble() / recorded.width; fun stored(u: Double, v: Double): Pair<Double, Double> { val x = if (plan.upright) v else u; val y = if (plan.upright) u else v; val tx = a * x + b * y; val ty = -b * x + a * y; return (c * tx + s * ty) * scale to (-s * tx + c * ty) * scale }
                val u = stored(1.0, 0.0); val v = stored(0.0, 1.0); val o = stored(0.0, -view.across)
                gl.draw(VideoShaders.STRIP, drawn, width, broad, null, recorded.width, recorded.height) { set("from", left.toFloat(), (-ratio / 2).toFloat()); set("span", (1.0 / long).toFloat(), (ratio / broad).toFloat()); set("focal", focal.toFloat())
                    set("turn", u.first.toFloat(), v.first.toFloat(), u.second.toFloat(), v.second.toFloat()); set("shift", o.first.toFloat(), o.second.toFloat()) }
                gl.read(drawn, width, broad, bytes); val pixels = IntArray(width * broad); for (i in pixels.indices) { val r = bytes.get().toInt() and 255; val g = bytes.get().toInt() and 255; val blue = bytes.get().toInt() and 255; val seen = bytes.get().toInt() and 255; pixels[i] = (if (seen > 127) 255 shl 24 else 0) or (r shl 16) or (g shl 8) or blue }
                // Seams need their left neighbour first; a sweep to the left delivers the strips the other way round.
                strips[order] = pixels to intArrayOf(width, start); joined++
                if (forward) { canvas.add(pixels, width, start); strips[order] = null }
            }
            if (!forward) for (strip in strips) strip?.let { (pixels, place) -> canvas.add(pixels, place[0], place[1]) }
        } }
        return canvas.picture(plan.upright)
    }
    internal companion object { private const val WATCHING = 0.35f; private const val STORING = 0.03f; private const val SEAM = 0.06; /** Frames on their way back from the graphics processor. */ private const val AHEAD = 2; /** Frames drawn again before the first new one. */ private const val WARM = 8
        private val NEUTRAL = floatArrayOf(1f, 1f, 1f)
        /** Behind everything that is seen, but still before the background work that Android keeps on the slowest cores. */ const val GIVE_WAY = Process.THREAD_PRIORITY_DEFAULT + 4 * Process.THREAD_PRIORITY_LESS_FAVORABLE }
}
