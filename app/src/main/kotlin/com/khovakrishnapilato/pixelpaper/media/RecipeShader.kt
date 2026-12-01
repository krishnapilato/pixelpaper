package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import com.khovakrishnapilato.pixelpaper.data.edit.Adjustment
import com.khovakrishnapilato.pixelpaper.data.edit.Homography
import com.khovakrishnapilato.pixelpaper.data.edit.Look
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import kotlin.math.max

/** Draws a photograph with its recipe on the GPU. The same program for the screen and for the file. */
class RecipeShader(private val photo: Bitmap, private val paper: Bitmap) {
    private val shader = RuntimeShader(PROGRAM)
    private val photoShader = input(photo)
    private val paperShader = input(paper)
    private val matrix = Matrix()
    private val paint = Paint().apply { shader = this@RecipeShader.shader }

    /** [toCanvas] places the photograph; only [frame] is drawn. [longSide] is that of the finished picture. */
    fun draw(canvas: Canvas, recipe: Recipe, toCanvas: Homography, frame: RectF, longSide: Float) {
        place(photoShader, toCanvas)
        place(
            paperShader,
            toCanvas * Homography.scale(photo.width.toDouble() / paper.width, photo.height.toDouble() / paper.height),
        )
        shader.setInputShader("photo", photoShader)
        shader.setInputShader("paper", paperShader)
        Adjustment.entries.forEach {
            shader.setFloatUniform(it.name.lowercase(), recipe[it] / Recipe.LIMIT.toFloat())
        }
        shader.setFloatUniform("look", recipe.look.ordinal.toFloat())
        shader.setFloatUniform("reach", max(MIN_REACH, longSide / REACH_SHARE))
        paint.shader = shader
        canvas.drawRect(frame, paint)
    }

    private fun place(target: BitmapShader, place: Homography) {
        matrix.setValues(place.toFloats())
        target.setLocalMatrix(matrix)
    }

    private fun input(bitmap: Bitmap) = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        filterMode = BitmapShader.FILTER_MODE_LINEAR
    }

    private companion object {
        const val MIN_REACH = 0.75f
        const val REACH_SHARE = 1_600f

        /** Looks by position: ${Look.entries}. */
        const val PROGRAM = """
            uniform shader photo;
            uniform shader paper;
            uniform float light;
            uniform float contrast;
            uniform float highlights;
            uniform float shadows;
            uniform float sharpness;
            uniform float saturation;
            uniform float temperature;
            uniform float tint;
            uniform float look;
            uniform float reach;

            float luma(float3 c) { return dot(c, float3(0.299, 0.587, 0.114)); }

            float3 at(float2 p) {
                float4 c = float4(photo.eval(p));
                return c.rgb + (1.0 - c.a);
            }

            half4 main(float2 p) {
                float3 c = at(p);
                if (sharpness != 0.0) {
                    float3 around = (at(p + float2(reach, 0.0)) + at(p - float2(reach, 0.0))
                        + at(p + float2(0.0, reach)) + at(p - float2(0.0, reach))) / 4.0;
                    c += (c - around) * (sharpness > 0.0 ? sharpness * 2.5 : sharpness);
                }
                bool ink = look > 2.5 && look < 3.5;
                if ((look > 0.5 && look < 1.5) || ink) {
                    float3 sheet = max(float3(paper.eval(p).rgb), float3(0.3));
                    c = min(c / sheet, float3(1.0));
                }
                c *= float3(
                    1.0 + temperature * 0.18 + tint * 0.06,
                    1.0 - tint * 0.12,
                    1.0 - temperature * 0.18 + tint * 0.06
                );
                c += light * 0.39;
                c = (c - 0.5) * (contrast > 0.0 ? 1.0 + contrast : 1.0 + contrast * 0.6) + 0.5;
                float l = luma(clamp(c, 0.0, 1.0));
                c += shadows * 0.4 * (1.0 - smoothstep(0.0, 0.6, l));
                c += highlights * 0.4 * smoothstep(0.4, 1.0, l);
                c = mix(float3(luma(c)), c, 1.0 + saturation);
                if (look > 1.5 && look < 2.5) c = float3(luma(c));
                if (ink) c = float3(smoothstep(0.48, 0.72, luma(c)));
                if (look > 3.5) c = 1.0 - c;
                return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
        """
    }
}
