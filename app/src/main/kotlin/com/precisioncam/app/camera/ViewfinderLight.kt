package com.precisioncam.app.camera

import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.view.View
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import com.precisioncam.core.camera.ViewfinderBalance

/** Shows the viewfinder with its light evened out, as the finished photo will be. Only what is on the screen changes; the camera's own frames do not. */
@RequiresApi(33)
internal class ViewfinderLight {
    private val shader = RuntimeShader(PROGRAM)
    /** [gains] holds one factor for each field, in rows from the top of [view]. */
    fun show(view: View, gains: FloatArray) {
        val side = ViewfinderBalance.SIDE
        // The picture keeps a copy of it until the next frame, so every change gets a new one of these few pixels.
        val table = createBitmap(side, side); val pixels = IntArray(gains.size) { val v = ((gains[it] - LOW) / SPAN * 255).toInt().coerceIn(0, 255); Color.rgb(v, v, v) }
        table.setPixels(pixels, 0, side, 0, 0, side, side)
        shader.setInputBuffer("gains", BitmapShader(table, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        shader.setFloatUniform("fields", side / view.width.toFloat(), side / view.height.toFloat())
        view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
    }
    private companion object {
        const val LOW = 0.5f; const val SPAN = 1.5f
        /** What is bright inside a dark field, such as a lamp, is left as it is. */
        const val PROGRAM = """
uniform shader content; uniform shader gains; uniform float2 fields;
half4 main(float2 at) {
  half4 c = content.eval(at); float gain = gains.eval(at * fields).r * 1.5 + 0.5; float y = dot(float3(c.rgb), float3(0.299, 0.587, 0.114));
  float k = gain > 1.0 ? 1.0 + (gain - 1.0) * (1.0 - smoothstep(0.35, 0.9, y)) : gain;
  return half4(half3(clamp(float3(c.rgb) * k, 0.0, 1.0)), c.a);
}"""
    }
}
