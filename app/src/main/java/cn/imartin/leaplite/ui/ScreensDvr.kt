package cn.imartin.leaplite.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.MediaStore
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import javax.microedition.khronos.egl.EGLConfig as JavaxEGLConfig
import javax.microedition.khronos.opengles.GL10

// ============================================================================
// 鱼眼去畸变 GL 程序：等距鱼眼模型 r = f * θ 解析逆映射，像素级计算，方向与比例精确
// strength (0..1) -> 源鱼眼等效焦距像素（越小视角越广、拉直越强）
// ============================================================================

private const val DVR_VERT = """
attribute vec4 aPos;
attribute vec2 aTex;
varying vec2 vTex;
void main() {
    gl_Position = aPos;
    vTex = aTex;
}
"""

private const val DVR_FRAG = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 vTex;
uniform samplerExternalOES sTex;
uniform mat4 uSTMatrix;
uniform float uW;
uniform float uH;
uniform float uSrcFocal;
uniform float uZoom;
uniform int uQuad;
void main() {
    vec2 uv = vec2(vTex.x, 1.0 - vTex.y);
    float dx = (uv.x - 0.5) * uW / uZoom;
    float dy = (0.5 - uv.y) * uH / uZoom;
    float rOut = sqrt(dx * dx + dy * dy);
    // 输出针孔垂直视场半角固定 32°（tan32° = 0.62486935），按画面高度求针孔焦距
    float fOut = (uH * 0.5) / 0.62486935;
    float theta = atan(rOut / fOut);
    float rSrcPx = theta * uSrcFocal;
    vec2 dir = (rOut > 0.0001) ? vec2(dx, dy) / rOut : vec2(0.0);
    float sxPx = dir.x * rSrcPx;
    float syPx = dir.y * rSrcPx;
    vec2 sUv = vec2(0.5 + sxPx / uW, 0.5 - syPx / uH);
    if (sUv.x < 0.0 || sUv.x > 1.0 || sUv.y < 0.0 || sUv.y > 1.0) {
        gl_FragColor = vec4(0.06, 0.07, 0.08, 1.0);
        return;
    }
    if (uQuad > 0) {
        float q = float(uQuad - 1);
        float minX = mod(q, 2.0) * 0.5;
        float minY = floor(q / 2.0) * 0.5;
        float maxX = minX + 0.5;
        float maxY = minY + 0.5;
        if (sUv.x < minX || sUv.x > maxX || sUv.y < minY || sUv.y > maxY) {
            gl_FragColor = vec4(0.06, 0.07, 0.08, 1.0);
            return;
        }
        sUv = vec2(minX + sUv.x * 0.5, minY + sUv.y * 0.5);
    }
    vec4 tc = uSTMatrix * vec4(sUv.x, 1.0 - sUv.y, 0.0, 1.0);
    gl_FragColor = texture2D(sTex, tc.xy);
}
"""

private fun compileShader(type: Int, code: String): Int {
    val id = GLES20.glCreateShader(type)
    GLES20.glShaderSource(id, code)
    GLES20.glCompileShader(id)
    val ok = IntArray(1)
    GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
    if (ok[0] == 0) {
        val log = GLES20.glGetShaderInfoLog(id)
        GLES20.glDeleteShader(id)
        throw RuntimeException("Shader 编译失败: $log")
    }
    return id
}

private class FisheyeProgram {
    val program: Int = run {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, DVR_VERT)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, DVR_FRAG)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (ok[0] == 0) throw RuntimeException("GL 链接失败: " + GLES20.glGetProgramInfoLog(p))
        p
    }

    private val quadPos: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        position(0)
    }
    private val quadTex: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
        position(0)
    }

    private val aPos = GLES20.glGetAttribLocation(program, "aPos")
    private val aTex = GLES20.glGetAttribLocation(program, "aTex")
    private val uST = GLES20.glGetUniformLocation(program, "uSTMatrix")
    private val uW = GLES20.glGetUniformLocation(program, "uW")
    private val uH = GLES20.glGetUniformLocation(program, "uH")
    private val uSrcFocal = GLES20.glGetUniformLocation(program, "uSrcFocal")
    private val uZoom = GLES20.glGetUniformLocation(program, "uZoom")
    private val uQuad = GLES20.glGetUniformLocation(program, "uQuad")

    /**
     * viewW/viewH 为渲染目标视口像素尺寸；geomW/geomH 为鱼眼几何比例参考（取视频原始宽高）。
     */
    fun draw(viewW: Int, viewH: Int, geomW: Int, geomH: Int, stMatrix: FloatArray, strength: Float, zoom: Float, quad: Int, oesTexId: Int) {
        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glClearColor(0.06f, 0.07f, 0.08f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)

        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quadPos)
        GLES20.glEnableVertexAttribArray(aTex)
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, quadTex)

        GLES20.glUniformMatrix4fv(uST, 1, false, stMatrix, 0)
        GLES20.glUniform1f(uW, geomW.toFloat())
        GLES20.glUniform1f(uH, geomH.toFloat())
        val s = strength.coerceIn(0f, 1f)
        val focalFactor = if (s <= 0.001f) 8.0f else 1.15f - s * 0.88f
        GLES20.glUniform1f(uSrcFocal, focalFactor * geomH)
        GLES20.glUniform1f(uZoom, zoom.coerceIn(1f, 3f))
        GLES20.glUniform1i(uQuad, quad)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aTex)
    }

    fun release() {
        GLES20.glDeleteProgram(program)
    }
}

private fun makeOesTexture(): Int {
    val ids = IntArray(1)
    GLES20.glGenTextures(1, ids, 0)
    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    return ids[0]
}

private class FrameParam {
    @Volatile var strength: Float = 0.55f
    @Volatile var zoom: Float = 1.35f
    @Volatile var quad: Int = 0
    @Volatile var showOriginal: Boolean = false
}

// ============================================================================
// 预览 GLSurfaceView：由 MediaPlayer 向 SurfaceTexture 喂帧
// ============================================================================

private class DvrPreviewGLView(ctx: Context) : GLSurfaceView(ctx) {
    private val frameLock = Object()
    private var frameAvailable = false
    val param = FrameParam()
    private var rendererImpl: RendererImpl? = null
    private var onStReady: ((SurfaceTexture) -> Unit)? = null

    @Volatile var geomW: Int = 1280
    @Volatile var geomH: Int = 720

    private inner class RendererImpl : Renderer {
        var program: FisheyeProgram? = null
        var st: SurfaceTexture? = null
        var texId = 0
        var surfW = 1280
        var surfH = 720
        val matrix = FloatArray(16)
        private val mainHandler = Handler(Looper.getMainLooper())

        override fun onSurfaceCreated(gl: GL10?, config: JavaxEGLConfig?) {
            program = FisheyeProgram()
            texId = makeOesTexture()
            val s = SurfaceTexture(texId)
            st = s
            s.setOnFrameAvailableListener({
                synchronized(frameLock) { frameAvailable = true }
                requestRender()
            }, mainHandler)
            val cb = onStReady
            mainHandler.post { cb?.invoke(s) }
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            surfW = width
            surfH = height
        }

        override fun onDrawFrame(gl: GL10?) {
            val p = program ?: return
            val s = st ?: return
            val needUpdate: Boolean
            synchronized(frameLock) {
                needUpdate = frameAvailable
                frameAvailable = false
            }
            if (needUpdate) {
                try {
                    s.updateTexImage()
                    s.getTransformMatrix(matrix)
                } catch (_: Throwable) {
                }
            }
            val curParam = param
            val stg = if (curParam.showOriginal) 0f else curParam.strength
            val zm = if (curParam.showOriginal) 1.0f else curParam.zoom
            val q = if (curParam.showOriginal) 0 else curParam.quad
            p.draw(surfW, surfH, geomW, geomH, matrix, stg, zm, q, texId)
        }

        fun release() {
            try { st?.release() } catch (_: Throwable) {}
            st = null
            program?.release()
            program = null
        }
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        preserveEGLContextOnPause = true
        val r = RendererImpl()
        rendererImpl = r
        setRenderer(r)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun onStReady(cb: (SurfaceTexture) -> Unit) {
        onStReady = cb
        val st = rendererImpl?.st
        if (st != null) cb(st)
    }

    override fun onDetachedFromWindow() {
        queueEvent { rendererImpl?.release() }
        super.onDetachedFromWindow()
    }
}

// ============================================================================
// 导出引擎：MediaCodec 硬解 -> SurfaceTexture -> GL 鱼眼矫正 -> 编码器 Surface -> MediaMuxer
// AAC 音轨直拷不重编码，视频 PTS 按原始帧时间戳写入，保证导出视频时长与原片一致
// ============================================================================

private class DvrExportJob(
    private val srcFile: File,
    private val outFile: File,
    private val strength: Float,
    private val zoom: Float,
    private val quad: Int
) {
    @Volatile var cancelled = false
        private set

    fun cancel() {
        cancelled = true
    }

    data class Result(val ok: Boolean, val msg: String, val file: File?)

    fun run(onProgress: (Int) -> Unit): Result {
        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var eglSurface: android.opengl.EGLSurface? = null
        var encoder: MediaCodec? = null
        var decoder: MediaCodec? = null
        var decST: SurfaceTexture? = null
        var decSurface: Surface? = null
        var encSurface: Surface? = null
        var extractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var videoTrackIndex = -1
        var audioMuxerTrack = -1
        val frameLock = Object()
        var frameReady = false
        var decInputEOS = false
        var decOutputEOS = false
        var encEOS = false
        val cbThread = HandlerThread("dvr-st-cb").apply { start() }
        val cbHandler = Handler(cbThread.looper)
        var program: FisheyeProgram? = null
        var audioFormatLocal: MediaFormat? = null

        try {
            extractor = MediaExtractor()
            extractor.setDataSource(srcFile.absolutePath)
            var videoTrack = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i
                    vFormat = f
                } else if (mime == "audio/mp4a-latm" && audioExtractor == null) {
                    val ae = MediaExtractor()
                    ae.setDataSource(srcFile.absolutePath)
                    ae.selectTrack(i)
                    audioExtractor = ae
                    audioFormatLocal = f
                }
            }
            if (videoTrack < 0 || vFormat == null) return failCleanup("没有找到可解码的视频轨道")
            extractor.selectTrack(videoTrack)
            val srcW = vFormat.getInteger(MediaFormat.KEY_WIDTH)
            val srcH = vFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val durationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 60_000_000L
            val fps = try { vFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(24, 60) } catch (_: Throwable) { 30 }

            val scale = if (maxOf(srcW, srcH) > 1920) 1920.0 / maxOf(srcW, srcH) else 1.0
            val outW = (srcW * scale).toInt() and 1.inv()
            val outH = (srcH * scale).toInt() and 1.inv()
            val mime = vFormat.getString(MediaFormat.KEY_MIME) ?: "video/avc"

            val audioFormat: MediaFormat? = audioFormatLocal
            if (audioFormat == null && audioExtractor != null) {
                audioExtractor.release()
                audioExtractor = null
            }

            // ---- EGL14 环境（编码器输入 Surface 要求 EGL_RECORDABLE_ANDROID） ----
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val ver = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, ver, 0, ver, 1)) throw IOException("EGL 初始化失败")
            val cfgAttr = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGLExt.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val cfgs = arrayOfNulls<EGLConfig>(1)
            val numCfg = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, cfgAttr, 0, cfgs, 0, 1, numCfg, 0) || numCfg[0] <= 0) {
                throw IOException("EGL 配置不可用")
            }
            val config = cfgs[0]!!
            eglContext = EGL14.eglCreateContext(
                eglDisplay, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )

            // ---- 编码器 ----
            val encFormat = MediaFormat.createVideoFormat("video/avc", outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, minOf(16_000_000, maxOf(6_000_000, outW * outH * 5)))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val enc = MediaCodec.createEncoderByType("video/avc")
            encoder = enc
            enc.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val es = enc.createInputSurface()
            encSurface = es
            val esurf = EGL14.eglCreateWindowSurface(eglDisplay, config, es, intArrayOf(EGL14.EGL_NONE), 0)
            eglSurface = esurf
            enc.start()
            if (!EGL14.eglMakeCurrent(eglDisplay, esurf, esurf, eglContext)) throw IOException("EGL 绑定失败")

            val prog = FisheyeProgram()
            program = prog
            val oesTex = makeOesTexture()
            val st = SurfaceTexture(oesTex)
            decST = st
            st.setDefaultBufferSize(outW, outH)
            st.setOnFrameAvailableListener({
                synchronized(frameLock) {
                    frameReady = true
                    frameLock.notifyAll()
                }
            }, cbHandler)
            val ds = Surface(st)
            decSurface = ds

            val dec = MediaCodec.createDecoderByType(mime)
            decoder = dec
            dec.configure(MediaFormat.createVideoFormat(mime, outW, outH), ds, null, 0)
            dec.start()

            val mx = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mx

            val stMatrix = FloatArray(16)
            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var lastVideoPts = 0L
            var lastReported = -1
            var audioDone = audioExtractor == null
            val deadlineOverall = System.currentTimeMillis() + 15 * 60_000L

            fun renderFrame(ptsUs: Long) {
                val deadline = System.currentTimeMillis() + 500
                synchronized(frameLock) {
                    while (!frameReady && System.currentTimeMillis() < deadline) {
                        try { frameLock.wait(20) } catch (_: InterruptedException) {}
                    }
                    frameReady = false
                }
                try {
                    st.updateTexImage()
                    st.getTransformMatrix(stMatrix)
                } catch (_: Throwable) {
                    return
                }
                prog.draw(outW, outH, outW, outH, stMatrix, strength, zoom, quad, oesTex)
                if (ptsUs > 0L) EGLExt.eglPresentationTimeANDROID(eglDisplay, esurf, ptsUs * 1000L)
                EGL14.eglSwapBuffers(eglDisplay, esurf)
            }

            fun drainEncoder(force: Boolean) {
                val forceDeadline = System.currentTimeMillis() + 10_000L
                while (true) {
                    if (cancelled) throw IOException("cancelled")
                    if (force && System.currentTimeMillis() > forceDeadline) throw IOException("编码器排空超时")
                    val idx = enc.dequeueOutputBuffer(encInfo, if (force) 10_000 else 0)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!force) return
                            continue
                        }
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IOException("编码器格式重复变化")
                            videoTrackIndex = mx.addTrack(enc.outputFormat)
                            if (audioFormat != null) audioMuxerTrack = mx.addTrack(audioFormat)
                            mx.start()
                            muxerStarted = true
                        }
                        idx >= 0 -> {
                            val buf = enc.getOutputBuffer(idx)
                            if (buf != null && encInfo.size > 0 && muxerStarted) {
                                buf.position(encInfo.offset)
                                buf.limit(encInfo.offset + encInfo.size)
                                mx.writeSampleData(videoTrackIndex, buf, encInfo)
                                if (encInfo.presentationTimeUs > lastVideoPts) lastVideoPts = encInfo.presentationTimeUs
                            }
                            val isEnd = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            enc.releaseOutputBuffer(idx, false)
                            if (isEnd) {
                                encEOS = true
                                return
                            }
                        }
                        else -> return
                    }
                }
            }

            fun feedDecoder() {
                if (decInputEOS) return
                val inIdx = dec.dequeueInputBuffer(0)
                if (inIdx < 0) return
                val input = dec.getInputBuffer(inIdx) ?: return
                val size = extractor!!.readSampleData(input, 0)
                if (size < 0) {
                    dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    decInputEOS = true
                } else {
                    val pts = extractor.sampleTime.coerceAtLeast(0L)
                    dec.queueInputBuffer(inIdx, 0, size, pts, 0)
                    extractor.advance()
                }
            }

            fun copyAudio() {
                if (audioDone || !muxerStarted || audioMuxerTrack < 0) return
                if (audioExtractor == null) { audioDone = true; return@copyAudio }
                val ae = audioExtractor ?: return@copyAudio
                val buf = ByteBuffer.allocateDirect(64 * 1024)
                var count = 0
                while (count < 16 && audioMuxerTrack >= 0) {
                    val info = MediaCodec.BufferInfo()
                    val size = ae.readSampleData(buf, 0)
                    if (size < 0) {
                        audioDone = true
                        runCatching { ae.release() }
                        audioExtractor = null
                        break
                    }
                    val pts = ae.sampleTime
                    if (pts > lastVideoPts + 600_000L) break
                    info.set(0, size, pts, if (ae.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mx.writeSampleData(audioMuxerTrack, buf, info)
                    ae.advance()
                    count++
                }
            }

            // 预热阶段：先推进若干帧让编码器吐出 outputFormat，然后启动 muxer
            val warmDeadline = System.currentTimeMillis() + 12_000L
            while (!muxerStarted && System.currentTimeMillis() < warmDeadline && !encEOS) {
                if (cancelled) return cancelCleanup()
                feedDecoder()
                val outIdx = dec.dequeueOutputBuffer(decInfo, 5_000)
                if (outIdx >= 0) {
                    val pts = decInfo.presentationTimeUs
                    val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    dec.releaseOutputBuffer(outIdx, !isEos)
                    if (isEos) {
                        decOutputEOS = true
                        enc.signalEndOfInputStream()
                    } else {
                        renderFrame(pts)
                    }
                }
                drainEncoder(false)
            }
            if (!muxerStarted) return failCleanup("视频编码器未能启动输出")

            // 主循环：持续解码、渲染、封装直到编码器 EOS
            var lastFrameAt = System.currentTimeMillis()
            while (!encEOS) {
                if (cancelled) return cancelCleanup()
                if (System.currentTimeMillis() > deadlineOverall) return failCleanup("导出超时中断")

                feedDecoder()
                val outIdx = dec.dequeueOutputBuffer(decInfo, 8_000)
                if (outIdx >= 0) {
                    val pts = decInfo.presentationTimeUs
                    val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    dec.releaseOutputBuffer(outIdx, !isEos)
                    if (isEos) {
                        if (!decOutputEOS) {
                            decOutputEOS = true
                            enc.signalEndOfInputStream()
                        }
                    } else {
                        renderFrame(pts)
                        lastFrameAt = System.currentTimeMillis()
                        if (durationUs > 0) {
                            val pct = ((pts.toFloat() / durationUs.toFloat()) * 99).toInt().coerceIn(0, 99)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        }
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (System.currentTimeMillis() - lastFrameAt > 30_000L) return failCleanup("解码器长时间无输出")
                }
                drainEncoder(false)
                copyAudio()
            }

            drainEncoder(true)
            val audioEndDeadline = System.currentTimeMillis() + 4_000L
            while (!audioDone && System.currentTimeMillis() < audioEndDeadline) {
                copyAudio()
                drainEncoder(false)
                Thread.sleep(5)
            }

            runCatching { dec.stop() }
            runCatching { enc.stop() }
            if (muxerStarted) {
                try { mx.stop() } catch (t: Throwable) {
                    return failCleanup("视频封装失败：${t.message ?: "未知错误"}")
                }
            }
            onProgress(100)
            return if (outFile.exists() && outFile.length() > 10_000) {
                val note = when {
                    audioFormat == null -> "原片无音轨或音轨格式未保留"
                    else -> "已保留原音"
                }
                Result(true, "导出完成（$note）", outFile)
            } else failCleanup("导出文件为空")
        } catch (t: Throwable) {
            if (cancelled) return cancelCleanup()
            return failCleanup("导出失败：${t.message ?: t.javaClass.simpleName}")
        } finally {
            runCatching { extractor?.release() }
            runCatching { audioExtractor?.release() }
            runCatching { decoder?.release() }
            runCatching { encoder?.release() }
            runCatching { decSurface?.release() }
            runCatching { decST?.release() }
            runCatching { muxer?.release() }
            runCatching { program?.release() }
            runCatching {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != null) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            }
            runCatching { encSurface?.release() }
            cbThread.quitSafely()
        }
    }


    private fun cancelCleanup(): Result {
        runCatching { outFile.delete() }
        return Result(false, "已取消导出", null)
    }

    private fun failCleanup(msg: String): Result {
        runCatching { outFile.delete() }
        return Result(false, msg, null)
    }
}

// ============================================================================
// 保存到系统相册 & 分享
// ============================================================================

private fun saveVideoToAlbum(ctx: Context, file: File): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return "当前系统版本较老，请用「分享视频」保存到手机文件夹"
    }
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + File.separator + "轻驭")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val itemUri = ctx.contentResolver.insert(collection, values)
        ?: return "相册写入失败：无法创建媒体记录"
    return try {
        ctx.contentResolver.openOutputStream(itemUri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: throw IOException("无法打开相册输出流")
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        ctx.contentResolver.update(itemUri, values, null, null)
        null
    } catch (t: Throwable) {
        runCatching { ctx.contentResolver.delete(itemUri, null, null) }
        t.message ?: "保存到相册失败"
    }
}

private fun shareVideoFile(ctx: Context, file: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        ctx.startActivity(Intent.createChooser(send, "分享矫正后的录像").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ============================================================================
// Compose 页面：录像矫正
// ============================================================================

@Composable
fun DvrCorrectScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var srcFile by remember { mutableStateOf<File?>(null) }
    var fileTitle by remember { mutableStateOf("") }
    var videoW by remember { mutableStateOf(1920) }
    var videoH by remember { mutableStateOf(1080) }
    var durationSec by remember { mutableStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    var importErr by remember { mutableStateOf<String?>(null) }

    var strength by remember { mutableStateOf(0.55f) }
    var zoom by remember { mutableStateOf(1.35f) }
    var quadSel by remember { mutableStateOf(0) }
    var showOriginal by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }

    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var exportJob by remember { mutableStateOf<DvrExportJob?>(null) }
    var exportJobTask by remember { mutableStateOf<Job?>(null) }
    var lastOutFile by remember { mutableStateOf<File?>(null) }
    var lastOutInfo by remember { mutableStateOf("") }

    val glViewRef = remember { mutableStateOf<DvrPreviewGLView?>(null) }
    val playerRef = remember { mutableStateOf<MediaPlayer?>(null) }
    val playerSurfaceRef = remember { mutableStateOf<Surface?>(null) }

    fun releasePlayer() {
        runCatching { playerRef.value?.stop() }
        runCatching { playerRef.value?.release() }
        playerRef.value = null
        runCatching { playerSurfaceRef.value?.release() }
        playerSurfaceRef.value = null
        playing = false
    }

    fun startPreview(file: File) {
        val view = glViewRef.value ?: return
        releasePlayer()
        view.onStReady { st ->
            st.setDefaultBufferSize(videoW, videoH)
            val player = MediaPlayer()
            playerRef.value = player
            runCatching {
                player.setDataSource(file.absolutePath)
                val s = Surface(st)
                playerSurfaceRef.value = s
                player.setSurface(s)
                player.isLooping = true
                player.setOnPreparedListener { mp ->
                    runCatching { mp.start() }
                    playing = true
                }
                player.setOnErrorListener { _, _, _ ->
                    vm.note("视频播放预览失败，仍可尝试导出")
                    true
                }
                player.prepareAsync()
            }.onFailure {
                runCatching { player.release() }
                playerRef.value = null
            }
        }
    }

    // 参数同步到 GL 渲染器
    glViewRef.value?.let { v ->
        val changed = v.param.strength != strength || v.param.zoom != zoom || v.param.quad != quadSel || v.param.showOriginal != showOriginal
        v.param.strength = strength
        v.param.zoom = zoom
        v.param.quad = quadSel
        v.param.showOriginal = showOriginal
        v.geomW = videoW
        v.geomH = videoH
        if (changed) v.requestRender()
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        importErr = null
        lastOutFile = null
        lastOutInfo = ""
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    val dir = File(ctx.cacheDir, "dvr_src").apply { mkdirs() }
                    val target = File(dir, "current.mp4")
                    val tmp = File(dir, "copying.mp4.tmp")
                    tmp.delete()
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmp).use { output -> input.copyTo(output) }
                    } ?: throw IOException("无法读取所选文件")
                    tmp.renameTo(target)
                    target.deleteOnExit()
                    val mmr = MediaMetadataRetriever()
                    mmr.setDataSource(target.absolutePath)
                    val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1920
                    val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1080
                    val dur = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L
                    mmr.release()
                    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "记录仪录像"
                    arrayOf<Any?>(target, w.toString(), h.toString(), dur.toString(), name)
                } catch (t: Throwable) {
                    null
                }
            }
            importing = false
            if (res == null) {
                importErr = "读取视频失败：请确认选择的是车机或行车记录仪导出的 MP4 视频文件"
            } else {
                val f = res[0] as File
                videoW = (res[1] as String).toInt()
                videoH = (res[2] as String).toInt()
                durationSec = (res[3] as String).toLong().toInt()
                fileTitle = res[4] as String
                srcFile = f
                lastOutFile = null
                lastOutInfo = ""
            }
        }
    }

    // 视频源变化时重新拉预览
    androidx.compose.runtime.LaunchedEffect(srcFile, glViewRef.value != null) {
        val f = srcFile
        val v = glViewRef.value
        if (f != null && v != null) startPreview(f)
    }

    DisposableEffect(Unit) {
        onDispose {
            exportJob?.cancel()
            exportJobTask?.cancel()
            releasePlayer()
        }
    }

    @Composable
    fun DvrBtn(text: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (!enabled) D.bg else if (primary) D.accentSoft else D.bg)
                .border(1.dp, if (primary && enabled) Color.Transparent else D.line, shape)
                .pressable(enabled) { onClick() }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text, style = T.capM.copy(fontSize = 13.sp), color = if (!enabled) D.ink3 else if (primary) D.accent else D.ink)
        }
    }

    @Composable
    fun SliderRow(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = T.capM.copy(fontSize = 13.sp), color = D.ink, modifier = Modifier.weight(1f))
                Text(valueText, style = T.cap, color = D.ink3)
            }
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    activeTrackColor = D.accent,
                    thumbColor = D.accent,
                    inactiveTrackColor = D.line
                )
            )
        }
    }

    Screen {

        if (srcFile == null) {
            VCard(pad = 16) {
                CardHead("导入记录仪视频", icon = R.drawable.ic_v_wave, big = true)
                Text(
                    if (importing) "正在把视频复制到本机，请稍候…" else "用 OTG 读卡器读取车上的 TF 卡 / U 盘，或直接选择已传到手机的 MP4。",
                    style = T.cap.copy(fontSize = 12.sp, lineHeight = 19.sp),
                    color = D.ink2
                )
                importErr?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = T.cap, color = D.warn)
                }
                Spacer(Modifier.height(12.dp))
                DvrBtn(if (importing) "正在导入…" else "选择录像视频（MP4）", primary = true, enabled = !importing) {
                    runCatching { pickLauncher.launch(arrayOf("video/*")) }
                }
            }
        } else {
            // 预览与参数卡
            VCard(pad = 16) {
                CardHead(
                    "实时预览",
                    trailing = "${videoW}×${videoH}",
                    icon = R.drawable.ic_v_wave,
                    note = "$fileTitle${if (durationSec > 0) " · ${durationSec}秒" else ""}"
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(videoW.toFloat() / videoH.coerceAtLeast(1).toFloat())
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F1214)),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { c -> DvrPreviewGLView(c).also { glViewRef.value = it } },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        Chip(if (playing) "暂停预览" else "播放预览", active = playing, modifier = Modifier.fillMaxWidth()) {
                            val mp = playerRef.value
                            if (mp != null) {
                                if (playing) runCatching { mp.pause() } else runCatching { mp.start() }
                                playing = !playing
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Chip("原画对比", active = showOriginal, modifier = Modifier.fillMaxWidth()) { showOriginal = !showOriginal }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (showOriginal) "正在显示原片（未矫正）" else "拖动滑条实时看矫正效果",
                    style = T.micro.copy(fontSize = 10.5.sp),
                    color = D.ink3
                )
                Spacer(Modifier.height(8.dp))

                SliderRow("矫正强度", "${(strength * 100).toInt()}%", strength, 0f..1f) {
                    strength = it
                    showOriginal = false
                }
                Spacer(Modifier.height(6.dp))
                SliderRow("放大裁切", "${(zoom * 100).toInt()}%", zoom, 1f..2.4f) {
                    zoom = it
                    showOriginal = false
                }
                Spacer(Modifier.height(6.dp))
                Text("画面区域（四宫格可选单路）", style = T.capM.copy(fontSize = 12.5.sp), color = D.ink)
                Spacer(Modifier.height(6.dp))
                Seg(listOf("全幅", "左上", "右上", "左下", "右下"), quadSel) { quadSel = it }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        DvrBtn("环视鱼眼预设", primary = false) { strength = 0.68f; zoom = 1.4f; showOriginal = false }
                    }
                    Box(Modifier.weight(1f)) {
                        DvrBtn("轻微广角预设", primary = false) { strength = 0.32f; zoom = 1.15f; showOriginal = false }
                    }
                }
                Spacer(Modifier.height(8.dp))
                DvrBtn("换一段视频", primary = false, enabled = !exporting) {
                    srcFile = null
                    releasePlayer()
                    lastOutFile = null
                    lastOutInfo = ""
                }
            }

            Gap(9)

            // 导出卡
            VCard(pad = 16) {
                CardHead("导出与分享", icon = R.drawable.ic_v_refresh, big = true)
                if (exporting) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("正在后台渲染导出", style = T.capM.copy(fontSize = 13.sp), color = D.ink, modifier = Modifier.weight(1f))
                        Text("$progress%", style = T.capM, color = D.accent)
                    }
                    Spacer(Modifier.height(8.dp))
                    Bar(progress / 100f)
                    Spacer(Modifier.height(12.dp))
                    DvrBtn("取消导出", primary = false) { exportJob?.cancel() }
                    Spacer(Modifier.height(6.dp))
                    Text("导出时请留在本页（约 1.5 倍速处理），不会修改原视频。", style = T.micro.copy(fontSize = 10.5.sp), color = D.ink3)
                } else {
                    DvrBtn("导出矫正后的视频", primary = true) {
                        val f = srcFile ?: return@DvrBtn
                        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
                        val out = File(dir, "LeapLite_fixed_${System.currentTimeMillis()}.mp4")
                        val job = DvrExportJob(f, out, strength, zoom, quadSel)
                        exportJob = job
                        exporting = true
                        progress = 0
                        // 导出期间暂停预览，避免双路解码抢占资源
                        runCatching { if (playing) { playerRef.value?.pause(); playing = false } }
                        exportJobTask = scope.launch {
                            val res = withContext(Dispatchers.IO) { job.run { p -> progress = p } }
                            exporting = false
                            if (res.ok && res.file != null) {
                                lastOutFile = res.file
                                lastOutInfo = String.format(Locale.CHINA, "%.1f MB", res.file.length() / 1024.0 / 1024.0)
                                vm.note(res.msg)
                            } else if (res.msg != "已取消导出") {
                                vm.note(res.msg)
                            } else {
                                vm.note("已取消导出")
                            }
                        }
                    }
                    Text("按当前参数生成新 MP4，调满意后再导出。", style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 15.sp), color = D.ink3, modifier = Modifier.padding(top = 8.dp))
                }
            }

            lastOutFile?.let { out ->
                if (out.exists()) {
                    Gap(9)
                    VCard(pad = 16) {
                        CardHead("矫正视频已就绪", lastOutInfo, icon = R.drawable.ic_v_chart, accent = true, big = true)
                        Text(
                            "可保存到相册（视频/轻驭）或直接分享。",
                            style = T.cap.copy(fontSize = 12.sp, lineHeight = 18.sp),
                            color = D.ink2
                        )
                        Spacer(Modifier.height(12.dp))
                        DvrBtn("保存到手机相册", primary = true) {
                            scope.launch {
                                val err = withContext(Dispatchers.IO) { saveVideoToAlbum(ctx, out) }
                                if (err == null) vm.note("已保存到相册：视频/轻驭")
                                else vm.note(err)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        DvrBtn("分享视频") { shareVideoFile(ctx, out) }
                    }
                }
            }
        }
    }
}
