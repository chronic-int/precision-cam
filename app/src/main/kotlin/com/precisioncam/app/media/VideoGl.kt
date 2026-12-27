package com.precisioncam.app.media

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLES30
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** A picture that the graphics processor can both draw into and read from. */
internal class Canvas2D(val texture: Int, val buffer: Int, val width: Int, val height: Int)

/** One graphics context on the calling thread. [output] receives finished frames; without it only small readings are taken. */
internal class VideoGl(output: Surface?) : AutoCloseable {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: EGLContext
    private val window: EGLSurface
    private val modern: Boolean
    private val programs = HashMap<String, Int>()
    private val places = HashMap<Pair<Int, String>, Int>()
    private val corners: ByteBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).apply { asFloatBuffer().put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)) }
    private val external: Int
    private val listener = HandlerThread("video-frames").apply { start() }
    private val arrived = Semaphore(0)
    val texture: SurfaceTexture
    /** Where the decoder draws. */ val input: Surface
    private val frame = FloatArray(16)
    private var program = 0

    init {
        check(display != EGL14.EGL_NO_DISPLAY && EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)) { "No graphics display" }
        var found: Triple<EGLContext, EGLConfig, Boolean>? = null
        for (version in intArrayOf(3, 2)) {
            val kind = if (version == 3) EGLExt.EGL_OPENGL_ES3_BIT_KHR else EGL14.EGL_OPENGL_ES2_BIT
            val wanted = intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, kind, EGL14.EGL_SURFACE_TYPE, if (output == null) EGL14.EGL_PBUFFER_BIT else EGL14.EGL_WINDOW_BIT, RECORDABLE, if (output == null) 0 else 1, EGL14.EGL_NONE)
            val configs = arrayOfNulls<EGLConfig>(1); val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) || count[0] == 0) continue
            val made = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, version, EGL14.EGL_NONE), 0)
            if (made != EGL14.EGL_NO_CONTEXT) { found = Triple(made, checkNotNull(configs[0]), version == 3); break }
            EGL14.eglGetError()
        }
        val (made, config, newer) = checkNotNull(found) { "No graphics context" }; context = made; modern = newer
        window = if (output == null) EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0) else EGL14.eglCreateWindowSurface(display, config, output, intArrayOf(EGL14.EGL_NONE), 0)
        check(window != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, window, window, context)) { "No graphics surface" }
        external = generate(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        texture = SurfaceTexture(external); texture.setOnFrameAvailableListener({ arrived.release() }, Handler(listener.looper)); input = Surface(texture)
        GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDisable(GLES20.GL_DITHER)
    }
    private fun generate(target: Int): Int { val id = IntArray(1); GLES20.glGenTextures(1, id, 0); GLES20.glBindTexture(target, id[0])
        for ((name, value) in listOf(GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE)) GLES20.glTexParameteri(target, name, value)
        return id[0] }
    /** [fine] asks for ten bits per colour, which keeps averaged skies free of steps where the phone can do it. */
    fun canvas(width: Int, height: Int, fine: Boolean = false): Canvas2D {
        val id = generate(GLES20.GL_TEXTURE_2D); val buffer = IntArray(1); GLES20.glGenFramebuffers(1, buffer, 0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, buffer[0])
        for (deep in if (fine && modern) listOf(true, false) else listOf(false)) {
            if (deep) GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_RGB10_A2, width, height, 0, GLES20.GL_RGBA, GLES30.GL_UNSIGNED_INT_2_10_10_10_REV, null)
            else GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, id, 0)
            if (GLES20.glGetError() == GLES20.GL_NO_ERROR && GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) return Canvas2D(id, buffer[0], width, height)
        }
        error("No drawable picture of $width x $height")
    }
    /** Small tables, read without mixing neighbours unless they are [smooth]. */
    fun table(smooth: Boolean = false): Int = generate(GLES20.GL_TEXTURE_2D).also { if (!smooth) { GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST) } }
    fun fill(table: Int, width: Int, height: Int, values: ByteBuffer) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, table); values.position(0)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, values) }
    /** Waits for the frame that the decoder was told to draw. */
    fun receive() { check(arrived.tryAcquire(4, TimeUnit.SECONDS)) { "No decoded picture" }; GLES20.glActiveTexture(GLES20.GL_TEXTURE0); texture.updateTexImage(); texture.getTransformMatrix(frame) }

    private fun compile(kind: Int, text: String): Int { val id = GLES20.glCreateShader(kind); GLES20.glShaderSource(id, text); GLES20.glCompileShader(id); val state = IntArray(1); GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, state, 0)
        check(state[0] != 0) { "Program refused: ${GLES20.glGetShaderInfoLog(id)}" }; return id }
    private fun use(fragment: String) { program = programs.getOrPut(fragment) { val id = GLES20.glCreateProgram(); val a = compile(GLES20.GL_VERTEX_SHADER, VideoShaders.VERTEX); val b = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
        GLES20.glAttachShader(id, a); GLES20.glAttachShader(id, b); GLES20.glBindAttribLocation(id, 0, "corner"); GLES20.glLinkProgram(id); val state = IntArray(1); GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, state, 0); check(state[0] != 0) { "Program refused: ${GLES20.glGetProgramInfoLog(id)}" }
        GLES20.glDeleteShader(a); GLES20.glDeleteShader(b); id }; GLES20.glUseProgram(program) }
    private fun place(name: String) = places.getOrPut(program to name) { GLES20.glGetUniformLocation(program, name) }
    fun set(name: String, vararg v: Float) { when (v.size) { 1 -> GLES20.glUniform1f(place(name), v[0]); 2 -> GLES20.glUniform2f(place(name), v[0], v[1]); else -> GLES20.glUniform4f(place(name), v[0], v[1], v[2], v[3]) } }
    fun picture(name: String, unit: Int, texture: Int) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture); GLES20.glUniform1i(place(name), unit) }
    /** Draws over all of [target], or over the encoder's frame. [from] is null for the decoder's picture. */
    fun draw(fragment: String, target: Canvas2D?, width: Int, height: Int, from: Canvas2D?, sourceWidth: Int, sourceHeight: Int, values: VideoGl.() -> Unit) {
        use(fragment); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target?.buffer ?: 0); GLES20.glViewport(0, 0, width, height)
        set("size", sourceWidth.toFloat(), sourceHeight.toFloat()); set("aspect", sourceHeight.toFloat() / sourceWidth)
        if (from != null) picture("source", 0, from.texture) else { GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, external); GLES20.glUniform1i(place("source"), 0); GLES20.glUniformMatrix4fv(place("frame"), 1, false, frame, 0) }
        values(); corners.position(0); GLES20.glEnableVertexAttribArray(0); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, corners); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
    fun read(target: Canvas2D, width: Int, height: Int, into: ByteBuffer) { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target.buffer); into.position(0); GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1); GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, into); into.position(0) }
    /**
     * Small pictures on their way back from the graphics processor. Asking for one and waiting for it would leave that processor
     * idle each time, so it is asked for now and taken a frame or two later. Older phones wait as before.
     */
    inner class Readback(private val width: Int, private val height: Int) {
        private val bytes = width * height * 4; private val spare = ArrayDeque<Int>(); private val coming = ArrayDeque<Pair<Int, Long>>(); private val there = ArrayDeque<ByteArray>()
        private val direct = !modern || Build.VERSION.SDK_INT < 24 || refused; private val buffer = if (direct) ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()) else null
        val waiting get() = coming.size + there.size
        fun start(target: Canvas2D) {
            if (direct) { val into = checkNotNull(buffer); read(target, width, height, into); there += ByteArray(bytes).also { into.get(it) }; return }
            val id = spare.removeFirstOrNull() ?: IntArray(1).let { GLES20.glGenBuffers(1, it, 0); GLES20.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, it[0]); GLES20.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, bytes, null, GLES30.GL_STREAM_READ); it[0] }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target.buffer); GLES20.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, id); GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            GLES30.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, 0); GLES20.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0); coming += id to GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
        }
        /** The oldest picture that was asked for, four values for each point. */
        fun finish(): ByteArray {
            if (there.isNotEmpty()) return there.removeFirst()
            val (id, fence) = coming.removeFirst(); GLES30.glClientWaitSync(fence, GLES30.GL_SYNC_FLUSH_COMMANDS_BIT, 4_000_000_000L); GLES30.glDeleteSync(fence)
            GLES20.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, id)
            try { val mapped = GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, bytes, GLES30.GL_MAP_READ_BIT) as? ByteBuffer
                // The next attempt then reads the old way.
                if (mapped == null) { refused = true; error("Picture not returned") }
                return ByteArray(bytes).also { mapped.get(it); GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER) }
            } finally { GLES20.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0); spare += id }
        }
    }
    fun present(timeMicros: Long) { check(GLES20.glGetError() == GLES20.GL_NO_ERROR) { "Drawing failed" }; EGLExt.eglPresentationTimeANDROID(display, window, timeMicros * 1_000); check(EGL14.eglSwapBuffers(display, window)) { "Encoder surface lost" } }
    override fun close() {
        texture.setOnFrameAvailableListener(null); input.release(); texture.release(); listener.quitSafely()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(display, window); EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread(); EGL14.eglTerminate(display)
    }
    private companion object { const val RECORDABLE = 0x3142; /** This phone's graphics driver does not hand pictures over later. */ @Volatile var refused = false }
}
