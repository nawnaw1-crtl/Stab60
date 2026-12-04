package com.example.stab60

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import android.util.Range
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    // Modes are tried from strongest (flagship-style EIS) to weakest.
    private data class Cfg(val name: String, val previewStab: Boolean, val videoStab: Boolean, val fps: Int)

    private val configs = listOf(
        Cfg("EIS (preview stabilization) 60fps", true, false, 60),
        Cfg("Video stabilization 60fps", false, true, 60),
        Cfg("No stabilization 60fps", false, false, 60),
        Cfg("EIS (preview stabilization) 30fps", true, false, 30),
        Cfg("Video stabilization 30fps", false, true, 30),
    )

    private lateinit var previewView: PreviewView
    private lateinit var recordButton: Button
    private lateinit var modeButton: Button
    private lateinit var status: TextView
    private var provider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var current = -1

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (it[Manifest.permission.CAMERA] == true) startCamera()
            else Toast.makeText(this, "Camera permission is required", Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this)
        previewView = PreviewView(this)
        root.addView(previewView, ViewGroup.LayoutParams(-1, -1))

        status = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt()); setBackgroundColor(0x88000000.toInt()); setPadding(24, 16, 24, 16)
            text = "Starting camera..."
        }
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        recordButton = Button(this).apply { text = "Start"; isEnabled = false; setOnClickListener { toggleRecording() } }
        modeButton = Button(this).apply { text = "Next mode"; isEnabled = false; setOnClickListener { nextMode() } }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(modeButton); bar.addView(recordButton)
        root.addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 32 })
        setContentView(root)

        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            provider = future.get()
            bindFrom(0)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun nextMode() {
        if (recording != null) { Toast.makeText(this, "Stop recording first", Toast.LENGTH_SHORT).show(); return }
        bindFrom((current + 1) % configs.size)
    }

    /** Tries configs starting at [start]; keeps the first one the phone accepts. */
    private fun bindFrom(start: Int) {
        val p = provider ?: return
        val selector = CameraSelector.DEFAULT_BACK_CAMERA
        val info = p.getCameraInfo(selector)
        val fpsOk = info.supportedFrameRateRanges.any { it.contains(60) }

        for (offset in configs.indices) {
            val i = (start + offset) % configs.size
            val cfg = configs[i]
            if (cfg.fps == 60 && !fpsOk) continue
            try {
                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD))
                    ).build()
                val vc = VideoCapture.Builder(recorder)
                    .setTargetFrameRate(Range(cfg.fps, cfg.fps))
                    .setVideoStabilizationEnabled(cfg.videoStab)
                    .build()
                val preview = Preview.Builder()
                    .setPreviewStabilizationEnabled(cfg.previewStab)
                    .build().also { it.surfaceProvider = previewView.surfaceProvider }

                p.unbindAll()
                p.bindToLifecycle(this, selector, preview, vc)
                videoCapture = vc
                current = i
                status.text = "Mode: ${cfg.name}"
                recordButton.isEnabled = true
                modeButton.isEnabled = true
                return
            } catch (e: Exception) {
                // This combination isn't supported on this phone; try the next one.
            }
        }
        status.text = "No supported mode found"
    }

    private fun toggleRecording() {
        val vc = videoCapture ?: return
        recording?.let { it.stop(); recording = null; recordButton.text = "Start"; return }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "stab60_${System.currentTimeMillis()}")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Stab60")
        }
        val options = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()

        var pending = vc.output.prepareRecording(this, options)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            pending = pending.withAudioEnabled()

        recording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                val msg = if (event.hasError()) "Recording error: ${event.error}" else "Saved to Movies/Stab60"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }
        recordButton.text = "Stop"
    }
}
