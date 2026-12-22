package com.thewayyer.moreframex.engine.xengine

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import com.thewayyer.moreframex.domain.FilterParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * X-GPU: Runtime OpenGL ES & Vulkan capability detector plus a genuine
 * offscreen EGL14 + GLES 2.0 fragment-shader frame enhancement processor.
 *
 * Releases every native EGL/GL resource deterministically in release().
 * Automatically signals failure so X-Core falls back cleanly to X-CPU.
 */
object XGpu {

    data class GpuCapabilities(
        val glEsMajor: Int,
        val glEsMinor: Int,
        val glEsVersionString: String,
        val vulkanSupported: Boolean,
        val vulkanLevel: Int,
        val vulkanVersion: Int,
        val offscreenComputeReady: Boolean
    )

    fun detectCapabilities(context: Context): GpuCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val glEsVersion = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
        val major = (glEsVersion shr 16) and 0xFFFF
        val minor = glEsVersion and 0xFFFF
        val pm = context.packageManager
        val vulkanSupported = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val vulkanLevel = if (vulkanSupported) {
            pm.systemAvailableFeatures
                .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }
                ?.version ?: 0
        } else 0
        val vulkanVer = if (pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)) {
            pm.systemAvailableFeatures
                .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                ?.version ?: 0
        } else 0

        return GpuCapabilities(
            glEsMajor = major,
            glEsMinor = minor,
            glEsVersionString = if (major > 0) "OpenGL ES $major.$minor" else "Unknown",
            vulkanSupported = vulkanSupported,
            vulkanLevel = vulkanLevel,
            vulkanVersion = vulkanVer,
            offscreenComputeReady = major >= 2
        )
    }

    /**
     * Reusable offscreen GLES 2.0 shader processor for color grading, warmth,
     * brightness/contrast/saturation, and 5-tap unsharp sharpening on the device GPU.
     */
    class OffscreenEnhancer(private val width: Int, private val height: Int) {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var program: Int = 0
        private var texId: Int = 0
        private var initialized: Boolean = false
        private var rgbaBuffer: ByteBuffer? = null
        private var vertexBuffer: FloatBuffer? = null

        private val vertexData = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )

        fun initialize(): Result<Unit> = runCatching {
            if (initialized) return@runCatching
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "EGL_NO_DISPLAY" }

            val vers = IntArray(2)
            check(EGL14.eglInitialize(display, vers, 0, vers, 1)) { "eglInitialize failed" }

            val attribList = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            check(EGL14.eglChooseConfig(display, attribList, 0, configs, 0, 1, numConfig, 0) && numConfig[0] > 0) {
                "eglChooseConfig failed"
            }
            val config = configs[0] ?: error("Null EGLConfig")

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface failed" }

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }

            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }

            val vertSrc = """
                attribute vec2 aPos;
                attribute vec2 aUv;
                varying vec2 vUv;
                void main() {
                    vUv = aUv;
                    gl_Position = vec4(aPos, 0.0, 1.0);
                }
            """.trimIndent()

            val fragSrc = """
                precision mediump float;
                uniform sampler2D uTex;
                uniform vec2 uTexel;
                uniform float uBrightness;
                uniform float uContrast;
                uniform float uSaturation;
                uniform float uWarmth;
                uniform float uSharpen;
                varying vec2 vUv;
                void main() {
                    vec3 c = texture2D(uTex, vUv).rgb;
                    if (uSharpen > 0.001) {
                        vec3 avg = 0.25 * (
                            texture2D(uTex, vUv + vec2(uTexel.x, 0.0)).rgb +
                            texture2D(uTex, vUv - vec2(uTexel.x, 0.0)).rgb +
                            texture2D(uTex, vUv + vec2(0.0, uTexel.y)).rgb +
                            texture2D(uTex, vUv - vec2(0.0, uTexel.y)).rgb
                        );
                        c = c + (c - avg) * uSharpen;
                    }
                    c = (c - 0.5) * uContrast + 0.5 + uBrightness;
                    c.r += uWarmth;
                    c.b -= uWarmth;
                    float lum = dot(c, vec3(0.299, 0.587, 0.114));
                    c = mix(vec3(lum), c, uSaturation);
                    gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
                }
            """.trimIndent()

            program = linkProgram(vertSrc, fragSrc)
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            texId = texIds[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            rgbaBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            vertexBuffer = ByteBuffer.allocateDirect(vertexData.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(vertexData); position(0) }
            GLES20.glViewport(0, 0, width, height)
            initialized = true
        }.onFailure {
            release()
        }

        fun process(srcArgb: IntArray, filters: FilterParams, outArgb: IntArray): Boolean {
            if (!initialized) return false
            val buf = rgbaBuffer ?: return false
            val count = width * height
            if (srcArgb.size < count || outArgb.size < count) return false

            return runCatching {
                buf.clear()
                for (i in 0 until count) {
                    val px = srcArgb[i]
                    buf.put(((px ushr 16) and 0xFF).toByte())
                    buf.put(((px ushr 8) and 0xFF).toByte())
                    buf.put((px and 0xFF).toByte())
                    buf.put(0xFF.toByte())
                }
                buf.position(0)

                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf
                )

                GLES20.glUseProgram(program)
                val vBuf = vertexBuffer ?: return false
                val aPos = GLES20.glGetAttribLocation(program, "aPos")
                val aUv = GLES20.glGetAttribLocation(program, "aUv")
                GLES20.glEnableVertexAttribArray(aPos)
                GLES20.glEnableVertexAttribArray(aUv)
                vBuf.position(0)
                GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vBuf)
                vBuf.position(2)
                GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, vBuf)

                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
                GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTexel"), 1f / width, 1f / height)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBrightness"), filters.brightness / 300f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uContrast"), 1f + filters.contrast / 100f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSaturation"), (1f + filters.saturation / 100f).coerceAtLeast(0f))
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uWarmth"), (filters.warmth / 100f) * 0.11f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSharpen"), (filters.sharpness / 100f) * 1.15f)

                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisableVertexAttribArray(aPos)
                GLES20.glDisableVertexAttribArray(aUv)

                buf.clear()
                GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
                buf.position(0)
                for (i in 0 until count) {
                    val r = buf.get().toInt() and 0xFF
                    val g = buf.get().toInt() and 0xFF
                    val b = buf.get().toInt() and 0xFF
                    buf.get() // alpha
                    outArgb[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                true
            }.getOrDefault(false)
        }

        fun release() {
            if (display != EGL14.EGL_NO_DISPLAY) {
                runCatching {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                }
                if (texId != 0) runCatching { GLES20.glDeleteTextures(1, intArrayOf(texId), 0) }
                if (program != 0) runCatching { GLES20.glDeleteProgram(program) }
                if (surface != EGL14.EGL_NO_SURFACE) runCatching { EGL14.eglDestroySurface(display, surface) }
                if (context != EGL14.EGL_NO_CONTEXT) runCatching { EGL14.eglDestroyContext(display, context) }
                runCatching { EGL14.eglTerminate(display) }
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            surface = EGL14.EGL_NO_SURFACE
            program = 0
            texId = 0
            rgbaBuffer = null
            vertexBuffer = null
            initialized = false
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            check(shader != 0) { "glCreateShader failed" }
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val info = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                error("Shader compile failed: $info")
            }
            return shader
        }

        private fun linkProgram(vertSrc: String, fragSrc: String): Int {
            val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
            val prog = GLES20.glCreateProgram()
            check(prog != 0) { "glCreateProgram failed" }
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            val status = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            if (status[0] == 0) {
                val info = GLES20.glGetProgramInfoLog(prog)
                GLES20.glDeleteProgram(prog)
                error("Program link failed: $info")
            }
            return prog
        }
    }
}
