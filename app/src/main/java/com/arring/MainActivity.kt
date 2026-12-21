package com.arring

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val frames = FrameExchange()
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private lateinit var surface: GLSurfaceView
    private lateinit var hint: TextView
    private lateinit var button: Button
    private lateinit var analyzer: HandAnalyzer
    private var cameraProvider: ProcessCameraProvider? = null
    private var useFrontCamera = false

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        useFrontCamera = savedInstanceState?.getBoolean(FRONT_CAMERA_KEY) ?: false
        buildLayout()
        analyzer = HandAnalyzer(applicationContext, frames) { handVisible ->
            runOnUiThread { hint.visibility = if (handVisible) View.INVISIBLE else View.VISIBLE }
        }
        if (!hasCameraPermission()) {
            showPermissionNeeded()
            permissionRequest.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(FRONT_CAMERA_KEY, useFrontCamera)
    }

    override fun onResume() {
        super.onResume()
        surface.onResume()
        if (cameraProvider == null && hasCameraPermission()) startCamera()
    }

    override fun onPause() {
        surface.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        cameraProvider?.unbindAll()
        analysisExecutor.execute { analyzer.close() }
        analysisExecutor.shutdown()
        super.onDestroy()
    }

    private fun hasCameraPermission() =
        checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun buildLayout() {
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(MultisampleConfigChooser())
            setRenderer(RingRenderer(frames))
        }
        hint = TextView(this).apply {
            setText(R.string.show_hand)
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setShadowLayer(8f, 0f, 0f, Color.BLACK)
        }
        button = Button(this)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(hint)
            addView(button, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val root = FrameLayout(this).apply {
            addView(surface)
            addView(
                controls,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM,
                ),
            )
        }
        val margin = (24 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(controls) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left + margin, margin, bars.right + margin, bars.bottom + margin)
            insets
        }
        setContentView(root)
    }

    private fun showPermissionNeeded() {
        hint.setText(R.string.camera_needed)
        hint.visibility = View.VISIBLE
        button.setText(R.string.allow_camera)
        button.setOnClickListener {
            if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                permissionRequest.launch(Manifest.permission.CAMERA)
            } else {
                openAppSettings()
            }
        }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }

    private fun startCamera() {
        hint.setText(R.string.show_hand)
        button.setText(R.string.switch_camera)
        button.setOnClickListener {
            useFrontCamera = !useFrontCamera
            bindCamera()
        }
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed) return@addListener
            try {
                cameraProvider = future.get()
                bindCamera()
            } catch (e: Exception) {
                showCameraFailure(e)
            }
        }, mainExecutor)
    }

    private fun bindCamera() {
        val provider = cameraProvider ?: return
        val wanted = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (!provider.hasCamera(wanted)) useFrontCamera = !useFrontCamera
        val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build(),
            )
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analyzer.mirrored = useFrontCamera
        analysis.setAnalyzer(analysisExecutor, analyzer)
        try {
            provider.unbindAll()
            provider.bindToLifecycle(this, selector, analysis)
        } catch (e: Exception) {
            showCameraFailure(e)
        }
    }

    private fun showCameraFailure(error: Exception) {
        Log.e("ArRing", "Camera start failed", error)
        hint.setText(R.string.camera_failed)
        hint.visibility = View.VISIBLE
    }

    private companion object {
        const val FRONT_CAMERA_KEY = "frontCamera"
    }
}
