package com.precisioncam.core.camera

import com.precisioncam.core.device.SessionGeneration
import kotlin.math.abs

/** FOV-linear is reciprocal-ratio interpolation, not a linear ratio slider. */
data class ZoomRange(val min: Double, val max: Double) {
    init { require(min.isFinite() && max.isFinite() && min > 0 && max >= min) }
    fun ratio(linear: Double): Double {
        require(linear.isFinite())
        if (min == max) return min
        return 1.0 / (1.0 / min + linear.coerceIn(0.0, 1.0) * (1.0 / max - 1.0 / min))
    }
    fun linear(ratio: Double): Double {
        require(ratio.isFinite())
        if (min == max) return 0.0
        return ((1.0 / ratio.coerceIn(min, max) - 1.0 / min) / (1.0 / max - 1.0 / min)).coerceIn(0.0, 1.0)
    }
}

enum class ZoomInput { PINCH, RATIO_ACTION, LINEAR_SLIDER, ACCESSIBILITY }
enum class ZoomCompletion { ACKNOWLEDGED, CANCELLED, FAILED }
enum class ZoomFailure { INTERRUPTED, REJECTED, TIMEOUT }
data class ZoomCommand(val generation: SessionGeneration, val sequence: Long, val ratio: Double,
    val linear: Double?, val inputNanos: Long, val sentNanos: Long)
data class ZoomControlState(val requestedRatio: Double, val observedRatio: Double,
    val confirmedRatio: Double, val pending: Boolean, val failure: ZoomFailure?)
data class ZoomLatency(val samples: Int, val medianMillis: Double?, val p95Millis: Double?, val worstMillis: Double?)
data class ZoomDiagnostics(val inputEvents: Long, val coalescedTargets: Long, val submissions: Long,
    val supersededCompletions: Long, val expectedCancellations: Long, val failures: Long, val observations: Long,
    val inputToCommand: ZoomLatency, val commandToObservation: ZoomLatency, val commandToAcknowledgement: ZoomLatency)

/** Single-owner/main-thread state machine. One pending intent and one current command, never a FIFO.
 * ZoomState observations are explicitly NOT sensor acknowledgements. Only the latest successful
 * CameraControl future advances confirmedRatio. Timestamps are monotonic, never exported raw.
 * With a [motion] an intent is reached in steps, one command for about every picture; without one it is sent as it is. */
class ConflatedZoom(val generation: SessionGeneration, val range: ZoomRange, initial: Double, private val motion: ZoomMotion? = null) {
    private data class Target(val ratio: Double, val linear: Double?, val inputNanos: Long)
    private class Samples {
        private val values = ArrayDeque<Long>()
        fun add(nanos: Long) { if (values.size == 64) values.removeFirst(); values.addLast(nanos.coerceAtLeast(0)) }
        fun snapshot(): ZoomLatency {
            val sorted = values.sorted()
            fun at(index: Int) = sorted.getOrNull(index)?.div(1_000_000.0)
            return ZoomLatency(sorted.size, at((sorted.size - 1) / 2), at(((sorted.size * 95 + 99) / 100 - 1).coerceAtLeast(0)), at(sorted.size - 1))
        }
    }
    private var requested = initial.coerceIn(range.min, range.max)
    private var observed = requested
    private var confirmed = requested
    private var pending: Target? = null
    private var current: ZoomCommand? = null
    private var valid = true
    private var sequence = 0L
    private var lastSent: Long? = null
    private var interval = 32_000_000L
    private var observationCounted = false
    private var answered = -1L
    private var failure: ZoomFailure? = null
    private var inputs = 0L; private var coalesced = 0L; private var sent = 0L
    private var superseded = 0L; private var cancellations = 0L; private var failures = 0L; private var observations = 0L
    private val inputLatency = Samples(); private val observationLatency = Samples(); private val acknowledgementLatency = Samples()
    init { require(initial.isFinite()) }
    /** [pace] above 1 makes the way to a chosen ratio slower. */
    fun request(value: Double, source: ZoomInput, now: Long, pace: Double = 1.0): Boolean {
        if (!valid || !value.isFinite() || now < 0) return false
        inputs++
        val linear = if (source == ZoomInput.LINEAR_SLIDER || source == ZoomInput.ACCESSIBILITY) value.coerceIn(0.0, 1.0) else null
        val ratio = linear?.let(range::ratio) ?: value.coerceIn(range.min, range.max)
        if (pending != null) coalesced++
        requested = ratio; pending = Target(ratio, linear, now); failure = null
        if (source == ZoomInput.RATIO_ACTION || source == ZoomInput.ACCESSIBILITY) motion?.glide(ratio, pace) else motion?.follow(ratio)
        return true
    }
    fun take(now: Long, allowed: Boolean): ZoomCommand? {
        if (!valid || !allowed || now < 0) return null
        val target = pending ?: return null
        if (lastSent?.let { now - it < if (motion?.moving == true) STEP else interval } == true) return null
        val step = motion?.next(now); val arrived = motion?.moving != true; val ratio = if (step == null || arrived) target.ratio else step
        if (abs((current?.ratio ?: confirmed) - ratio) < 0.00001) { if (arrived) pending = null; return null }
        check(sequence < Long.MAX_VALUE)
        val command = ZoomCommand(generation, ++sequence, ratio, target.linear.takeIf { arrived }, target.inputNanos, now)
        if (arrived) pending = null
        current = command; lastSent = now; sent++; observationCounted = false; failure = null
        if (answered != target.inputNanos) { answered = target.inputNanos; inputLatency.add(now - target.inputNanos) }
        return command
    }
    fun observe(token: SessionGeneration, ratio: Double, now: Long) {
        if (!valid || token != generation || !ratio.isFinite() || ratio !in range.min..range.max || now < 0) return
        observed = ratio; observations++
        current?.let { if (!observationCounted && abs(it.ratio - ratio) < 0.001) {
            observationLatency.add(now - it.sentNanos); observationCounted = true
        } }
    }
    fun complete(command: ZoomCommand, result: ZoomCompletion, now: Long): Boolean {
        if (!valid || command.generation != generation || now < command.sentNanos) return false
        if (command.sequence != current?.sequence) {
            superseded++; if (result == ZoomCompletion.CANCELLED) cancellations++
            return false
        }
        if (now - command.sentNanos >= 4_000_000_000L) { expire(now); return true }
        current = null
        when (result) {
            ZoomCompletion.ACKNOWLEDGED -> {
                confirmed = command.ratio
                val latency = now - command.sentNanos; acknowledgementLatency.add(latency)
                interval = ((interval * 3 + (latency / 2).coerceIn(16_000_000L, 100_000_000L)) / 4).coerceIn(16_000_000L, 100_000_000L)
            }
            ZoomCompletion.CANCELLED -> failed(ZoomFailure.INTERRUPTED)
            ZoomCompletion.FAILED -> failed(ZoomFailure.REJECTED)
        }
        return true
    }
    /** A phone that refuses a step on the way still gets the target itself, once and directly. */
    private fun failed(kind: ZoomFailure) { failures++; if (pending != null && motion?.moving == true) motion.finish() else { failure = kind; if (pending == null) motion?.place(confirmed) } }
    /** Somebody pressed the shutter: the rest of the way is skipped. */
    fun hurry() { if (pending != null) motion?.finish() }
    fun expire(now: Long): Boolean {
        val command = current ?: return false
        if (now - command.sentNanos < 4_000_000_000L) return false
        current = null; pending = null; failure = ZoomFailure.TIMEOUT; failures++; motion?.place(confirmed)
        return true
    }
    fun invalidate() { valid = false; current = null; pending = null }
    val hasWork: Boolean get() = valid && (pending != null || current != null)
    /** Where the way to the target stands now. */
    val position: Double get() = motion?.ratio ?: requested
    fun snapshot() = ZoomControlState(requested, observed, confirmed, hasWork, failure)
    fun diagnostics() = ZoomDiagnostics(inputs, coalesced, sent, superseded, cancellations, failures, observations,
        inputLatency.snapshot(), observationLatency.snapshot(), acknowledgementLatency.snapshot())
    private companion object { /** A little under one of thirty pictures a second, because timers come late rather than early. */ const val STEP = 30_000_000L }
}
