package com.luma.camera

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.view.Gravity
import android.view.Surface
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.opengl.GLSurfaceView

class MainActivity : Activity() {
    private lateinit var gl: GLSurfaceView
    private lateinit var renderer: LumaRenderer
    private lateinit var message: TextView
    private lateinit var shot: Button
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var profile = LumaProfile.NATURAL
    private var pendingTexture: SurfaceTexture? = null
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    @Volatile private var cameraReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xff000000.toInt()
        window.navigationBarColor = 0xff000000.toInt()
        cameraThread = HandlerThread("LUMA-Camera").also { it.start(); cameraHandler = Handler(it.looper) }
        makeUi()
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) gl.onResume()
        else requestPermissions(arrayOf(Manifest.permission.CAMERA), 7)
    }

    private fun makeUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(0xff000000.toInt()) }
        renderer = LumaRenderer { texture ->
            pendingTexture = texture
            runOnUiThread {
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera(texture)
            }
        }
        gl = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            preserveEGLContextOnPause = true
        }
        root.addView(gl, FrameLayout.LayoutParams(-1, -1))
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(12, 30, 12, 10); setBackgroundColor(0x55000000)
        }
        top.addView(TextView(this).apply {
            text = "L U M A"; textSize = 23f; gravity = Gravity.CENTER; setTextColor(-1)
        })
        message = TextView(this).apply {
            text = "NATURAL · LIVE COLOUR"; textSize = 11f; gravity = Gravity.CENTER; setTextColor(-1)
        }
        top.addView(message)
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(12, 10, 12, 26); setBackgroundColor(0x99000000.toInt())
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        LumaProfile.values().forEach { p ->
            row.addView(Button(this).apply {
                text = p.label; isAllCaps = false; textSize = 11f
                setOnClickListener {
                    profile = p; renderer.setProfile(p)
                    message.text = "${p.label.uppercase()} · LIVE COLOUR"
                }
            }, LinearLayout.LayoutParams(0, 48, 1f))
        }
        bottom.addView(row)
        shot = Button(this).apply {
            text = "●"; textSize = 28f; isAllCaps = false
            setOnClickListener { capture() }
        }
        bottom.addView(shot, LinearLayout.LayoutParams(84, 78))
        root.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
    }

    private fun openCamera(texture: SurfaceTexture) {
        if (camera != null || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.first { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
            val chars = manager.getCameraCharacteristics(id)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
            val preview = map.getOutputSizes(SurfaceTexture::class.java).filter { it.width <= 1920 }.maxBy { it.width.toLong()*it.height }
            val jpeg = map.getOutputSizes(android.graphics.ImageFormat.JPEG).filter { it.width <= 4000 }.maxBy { it.width.toLong()*it.height }
            texture.setDefaultBufferSize(preview.width, preview.height)
            renderer.setSourceSize(preview.width, preview.height, chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90)
            previewSurface = Surface(texture)
            reader = ImageReader.newInstance(jpeg.width, jpeg.height, android.graphics.ImageFormat.JPEG, 2).also { r ->
                r.setOnImageAvailableListener({ source ->
                    source.acquireLatestImage()?.use { image ->
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining()); buffer.get(bytes)
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) {
                            val rendered = LumaProcessor.process(bitmap, profile)
                            save(rendered); bitmap.recycle(); rendered.recycle()
                        }
                    }
                }, cameraHandler)
            }
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    camera = d
                    val targets = listOf(previewSurface!!, reader!!.surface)
                    d.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) {
                            session = s
                            cameraReady = true
                            runOnUiThread { shot.isEnabled = true; message.text = "NATURAL · LIVE COLOUR" }
                            val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(previewSurface!!)
                                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                            }
                            s.setRepeatingRequest(req.build(), null, cameraHandler)
                        }
                        override fun onConfigureFailed(s: CameraCaptureSession) { toast("Preview setup failed") }
                    }, null)
                }
                override fun onDisconnected(d: CameraDevice) { d.close(); camera = null }
                override fun onError(d: CameraDevice, error: Int) { d.close(); camera = null; toast("Camera error $error") }
            }, cameraHandler)
        } catch (e: Exception) { toast("Camera setup: ${e.message}") }
    }

    private fun capture() {
        val d = camera
        val s = session
        val r = reader
        if (!cameraReady || d == null || s == null || r == null) { toast("Camera is not ready yet"); return }
        shot.isEnabled = false
        try {
            val req = d.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(r.surface)
                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                set(CaptureRequest.JPEG_QUALITY, 96.toByte())
                set(CaptureRequest.JPEG_ORIENTATION, 90)
            }
            s.capture(req.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(s: CameraCaptureSession, r: CaptureRequest, result: TotalCaptureResult) {
                    runOnUiThread { shot.isEnabled = true }
                }
                override fun onCaptureFailed(s: CameraCaptureSession, r: CaptureRequest, failure: CaptureFailure) {
                    runOnUiThread { shot.isEnabled = true; toast("Capture failed") }
                }
            }, cameraHandler)
        } catch (e: Exception) { shot.isEnabled = true; toast("Capture: ${e.message}") }
    }

    private fun save(bitmap: android.graphics.Bitmap) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "LUMA_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LUMA")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) contentResolver.openOutputStream(uri)?.use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 96, it) }
            toast(if (uri != null) "Saved to Pictures/LUMA" else "Save failed")
        } catch (e: Exception) { toast("Save error: ${e.message}") }
    }

    private fun toast(s: String) = runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 7 && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            pendingTexture?.let { openCamera(it) }
        } else toast("Camera permission required")
    }

    override fun onResume() {
        super.onResume()
        if (::gl.isInitialized && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            gl.onResume()
            pendingTexture?.let { openCamera(it) }
        }
    }
    override fun onPause() {
        if (::gl.isInitialized) gl.onPause()
        cameraReady = false
        try { session?.close(); camera?.close(); reader?.close(); previewSurface?.release() } catch (_: Exception) {}
        session = null; camera = null; reader = null; previewSurface = null
        super.onPause()
    }

    override fun onDestroy() {
        cameraThread?.quitSafely()
        cameraThread = null; cameraHandler = null
        super.onDestroy()
    }
}
