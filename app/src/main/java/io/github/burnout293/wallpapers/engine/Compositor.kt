package io.github.burnout293.wallpapers.engine

import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.Matrix
import io.github.burnout293.wallpapers.data.Adjustments

enum class Transfer { SDR, HLG, PQ }

/** A picture ready to be shown. [matrix] goes from picture coordinates to texture coordinates. */
internal class Frame(
    val texture: Int,
    val external: Boolean,
    var width: Int,
    var height: Int,
    val matrix: FloatArray = IDENTITY,
    var transfer: Transfer = Transfer.SDR,
) {
    companion object {
        val IDENTITY = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

        /** Bitmaps are stored from top to bottom. */
        val FROM_BITMAP = FloatArray(16).also {
            Matrix.setIdentityM(it, 0)
            it[5] = -1f
            it[13] = 1f
        }
    }
}

/** Places a frame on the screen and applies the colour adjustments. */
internal class Compositor {
    private val plain = Program(VERTEX, fragment(external = false))
    private val external = Program(VERTEX, fragment(external = true))

    fun draw(quad: Quad, frame: Frame, adjustments: Adjustments, screenWidth: Int, screenHeight: Int) {
        val program = if (frame.external) external else plain
        val target = if (frame.external) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES30.GL_TEXTURE_2D
        val place = FrameMath.screenToPicture(screenWidth, screenHeight, frame.width, frame.height, adjustments)
        program.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(target, frame.texture)
        GLES30.glUniform1i(program.at("uTexture"), 0)
        GLES30.glUniformMatrix3fv(program.at("uPlace"), 1, false, place.toMat3(), 0)
        GLES30.glUniformMatrix4fv(program.at("uTextureMatrix"), 1, false, frame.matrix, 0)
        program.set("uTransfer", frame.transfer.ordinal.toFloat())
        program.set("uBrightness", adjustments.brightness * 0.5f)
        // -1..1 becomes a gain of 0.4 to 2.5, the same strength on both sides.
        program.set("uContrast", Math.pow(2.5, adjustments.contrast.toDouble()).toFloat())
        program.set("uSaturation", if (adjustments.saturation < 0) 1f + adjustments.saturation else 1f + adjustments.saturation * 1.5f)
        quad.draw()
    }

    fun release() {
        plain.release()
        external.release()
    }

    private companion object {
        const val VERTEX = """
            attribute vec2 aPos;
            uniform mat3 uPlace;
            uniform mat4 uTextureMatrix;
            varying vec2 vPicture;
            varying vec2 vTexture;
            void main() {
                vPicture = (uPlace * vec3(aPos * 0.5 + 0.5, 1.0)).xy;
                vTexture = (uTextureMatrix * vec4(vPicture, 0.0, 1.0)).xy;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        fun fragment(external: Boolean) = """
            ${if (external) "#extension GL_OES_EGL_image_external : require" else ""}
            precision highp float;
            varying vec2 vPicture;
            varying vec2 vTexture;
            uniform ${if (external) "samplerExternalOES" else "sampler2D"} uTexture;
            uniform float uTransfer;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;

            // HDR video holds light levels that an ordinary screen surface cannot show: shown
            // as is, it looks grey. Decode it, soften the highlights, convert the primaries.
            vec3 toSdr(vec3 e) {
                vec3 light;
                if (uTransfer < 1.5) {
                    vec3 low = e * e / 3.0;
                    vec3 high = (exp((e - 0.55991073) / 0.17883277) + 0.28466892) / 12.0;
                    light = mix(low, high, step(0.5, e));
                    light *= pow(max(dot(light, vec3(0.2627, 0.6780, 0.0593)), 1e-6), 0.2) * 1000.0;
                } else {
                    vec3 p = pow(max(e, 0.0), vec3(1.0 / 78.84375));
                    light = pow(max(p - 0.8359375, 0.0) / (18.8515625 - 18.6875 * p), vec3(1.0 / 0.1593017578)) * 10000.0;
                }
                light /= 203.0;
                float peak = max(max(light.r, light.g), max(light.b, 1e-6));
                float soft = peak < 0.7 ? peak : 0.7 + 0.3 * (1.0 - exp((0.7 - peak) / 0.3));
                light *= soft / peak;
                light = mat3(1.6605, -0.1246, -0.0182, -0.5876, 1.1329, -0.1006, -0.0728, -0.0083, 1.1187) * light;
                return pow(clamp(light, 0.0, 1.0), vec3(1.0 / 2.2));
            }

            void main() {
                vec2 inside = step(vec2(-0.0005), vPicture) * step(vPicture, vec2(1.0005));
                vec3 color = texture2D(uTexture, vTexture).rgb;
                if (uTransfer > 0.5) color = toSdr(color);
                color = mix(vec3(dot(color, vec3(0.2126, 0.7152, 0.0722))), color, uSaturation);
                color = (color - 0.5) * uContrast + 0.5 + uBrightness;
                gl_FragColor = vec4(clamp(color, 0.0, 1.0) * inside.x * inside.y, 1.0);
            }
        """.trimIndent()
    }
}
