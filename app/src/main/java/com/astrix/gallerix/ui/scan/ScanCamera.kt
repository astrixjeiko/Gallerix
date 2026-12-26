package com.astrix.gallerix.ui.scan

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.SoftButton
import java.util.concurrent.Executors
import kotlin.math.hypot

/** How far the corner that moved most has gone, as a fraction of the picture. */
private fun moved(a: List<Pt>, b: List<Pt>): Float = a.indices.maxOf { hypot(a[it].x - b[it].x, a[it].y - b[it].y) }

/** Follows the page from frame to frame, and decides when it has been still long enough to shoot. */
private class PageTracker {
    var box: List<Pt>? = null
        private set
    private var anchor: List<Pt>? = null
    private var stillSince = 0L
    private var misses = 0
    private var lastShot: List<Pt>? = null

    fun see(found: List<Pt>?) {
        if (found == null) {
            // a frame or two without the page is normal; keep the box for a moment
            if (++misses >= 4) { box = null; anchor = null; lastShot = null }
            return
        }
        misses = 0
        val old = box
        box = if (old != null && moved(old, found) < .06f) {
            old.indices.map { Pt((old[it].x + found[it].x) / 2, (old[it].y + found[it].y) / 2) }
        } else found
        val now = box!!
        if (anchor == null || moved(anchor!!, now) > .025f) { anchor = now; stillSince = SystemClock.elapsedRealtime() }
        // ready for the next page once the one we shot has gone or moved well away
        if (lastShot != null && moved(lastShot!!, now) > .12f) lastShot = null
    }

    fun readyToShoot() = box != null && lastShot == null && misses == 0 &&
            SystemClock.elapsedRealtime() - stillSince > 1200

    fun shot() { lastShot = box }
}

/**
 * The scanner's own camera. It draws a box around the page it can see, and can take the picture by itself.
 * Stays open so that page after page can be taken.
 */
@Composable
fun ScanCamera(count: Int, limit: Int, onShot: (Uri, List<Pt>?) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    BackHandler { onDone() }

    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    var allowed by remember { mutableStateOf(granted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    DisposableEffect(Unit) {
        if (!allowed) ask.launch(Manifest.permission.CAMERA)
        onDispose { }
    }
    // coming back from the phone's settings
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = granted()
        }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (allowed) LiveCamera(count, limit, onShot, onDone, Modifier.weight(1f))
        else Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text("Gallerix needs the camera to scan pages.", textAlign = TextAlign.Center)
            GradientButton("Open settings", onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                )
            })
            SoftButton("Back", onClick = onDone)
        }
    }
}

@Composable
private fun LiveCamera(
    count: Int, limit: Int, onShot: (Uri, List<Pt>?) -> Unit, onDone: () -> Unit, modifier: Modifier
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tracker = remember { PageTracker() }
    var box by remember { mutableStateOf<List<Pt>?>(null) }
    var auto by rememberSaveable { mutableStateOf(true) }
    var torch by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val previewView = remember {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    val selector = remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    }
    val capture = remember {
        ImageCapture.Builder()
            .setResolutionSelector(selector)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    val main = remember { ContextCompat.getMainExecutor(context) }

    // the camera below keeps running across redraws, so these are read through "latest" values
    val latestCount by rememberUpdatedState(count)
    val latestOnShot by rememberUpdatedState(onShot)

    fun shoot() {
        if (busy) return
        if (latestCount >= limit) {
            Toast.makeText(context, "Up to $limit pages", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        val seen = tracker.box
        tracker.shot()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "page_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix Scans")
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(options, main, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                busy = false
                outputFileResults.savedUri?.let { latestOnShot(it, seen) }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                Toast.makeText(context, "Couldn't take the picture", Toast.LENGTH_SHORT).show()
            }
        })
    }

    val latestShoot by rememberUpdatedState(::shoot)
    val latestAuto by rememberUpdatedState(auto && count < limit)

    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var closed = false
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(selector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(worker) { image ->
            val found = image.use { runCatching { findCorners(upright(it)) }.getOrNull() }
            main.execute {
                if (!closed) {
                    tracker.see(found)
                    box = tracker.box
                    if (latestAuto && tracker.readyToShoot()) latestShoot()
                }
            }
        }

        // the view port is only known once the preview has been laid out
        val start = object : Runnable {
            override fun run() {
                if (closed) return
                val viewPort = previewView.viewPort
                if (viewPort == null) {
                    previewView.postDelayed(this, 30)
                    return
                }
                runCatching {
                    val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                    val preview = Preview.Builder().setResolutionSelector(selector).build()
                    preview.surfaceProvider = previewView.surfaceProvider
                    capture.targetRotation = rotation
                    analysis.targetRotation = rotation
                    val group = UseCaseGroup.Builder()
                        .addUseCase(preview).addUseCase(capture).addUseCase(analysis)
                        .setViewPort(viewPort)
                        .build()
                    provider?.unbindAll()
                    camera = provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
                }.onFailure {
                    Toast.makeText(context, "Couldn't start the camera", Toast.LENGTH_SHORT).show()
                }
            }
        }
        future.addListener({
            provider = runCatching { future.get() }.getOrNull()
            previewView.post(start)
        }, main)

        onDispose {
            closed = true
            analysis.clearAnalyzer()
            provider?.unbindAll()
            worker.shutdown()
        }
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val accent = MaterialTheme.colorScheme.primary

    Text(
        when {
            busy -> "Taking the picture..."
            box == null -> "Looking for a page..."
            auto -> "Page found. Hold still."
            else -> "Page found."
        },
        fontSize = 14.sp
    )
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(if (landscape) 4f / 3f else 3f / 4f)) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { at ->
                        val point = previewView.meteringPointFactory.createPoint(at.x, at.y)
                        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                    }
                }
            ) {
                val q = box?.map { Offset(it.x * size.width, it.y * size.height) } ?: return@Canvas
                val outline = Path().apply {
                    moveTo(q[0].x, q[0].y); for (i in 1 until 4) lineTo(q[i].x, q[i].y); close()
                }
                drawPath(outline, accent.copy(alpha = .2f))
                drawPath(outline, accent, style = Stroke(3.dp.toPx()))
                q.forEach { drawCircle(accent, 6.dp.toPx(), it) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton(if (auto) "Auto: on" else "Auto: off", onClick = { auto = !auto })
        if (camera?.cameraInfo?.hasFlashUnit() == true) SoftButton(if (torch) "Torch: on" else "Torch: off", onClick = {
            torch = !torch
            camera!!.cameraControl.enableTorch(torch)
        })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        GradientButton("Capture", onClick = { shoot() })
        SoftButton(if (count == 0) "Cancel" else "Done ($count)", onClick = onDone)
    }
}

/** The part of a camera frame that is on screen, turned the right way up. */
private fun upright(image: ImageProxy): Bitmap {
    val frame = image.toBitmap()
    val crop = image.cropRect
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(frame, crop.left, crop.top, crop.width(), crop.height(), turn, true)
}