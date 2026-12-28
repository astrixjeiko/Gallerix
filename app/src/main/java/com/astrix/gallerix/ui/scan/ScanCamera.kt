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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.time.Duration.Companion.milliseconds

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

    /** True after a shot, until that page has gone or moved. */
    fun waitingForNext() = box != null && lastShot != null

    /** 0 to 1: how far the wait for a steady page has got. */
    fun held(): Float = if (box == null || lastShot != null || misses > 0) 0f
    else ((SystemClock.elapsedRealtime() - stillSince) / 1200f).coerceIn(0f, 1f)
}

/**
 * The scanner's own camera. It draws a box around the page it can see, and can take the picture by itself.
 * Stays open so that page after page can be taken.
 */
@Composable
fun ScanCamera(count: Int, limit: Int, last: Uri?, onShot: (Uri, List<Pt>?) -> Unit, onDone: () -> Unit) {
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
        if (allowed) LiveCamera(count, limit, last, onShot, onDone, Modifier.weight(1f))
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
            }, icon = Icons.Outlined.Tune)
            SoftButton("Back", onClick = onDone, icon = Icons.Outlined.ChevronLeft)
        }
    }
}

@Composable
private fun LiveCamera(
    count: Int, limit: Int, last: Uri?, onShot: (Uri, List<Pt>?) -> Unit, onDone: () -> Unit, modifier: Modifier
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tracker = remember { PageTracker() }
    var box by remember { mutableStateOf<List<Pt>?>(null) }
    var auto by rememberSaveable { mutableStateOf(true) }
    var torch by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var hold by remember { mutableStateOf(0f) }
    var waiting by remember { mutableStateOf(false) }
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
                    hold = tracker.held()
                    waiting = tracker.waitingForNext()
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
    val accent = MaterialTheme.gallerix.accent
    val ring by animateFloatAsState(if (auto && !busy) hold else 0f, label = "hold")
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) { flash = true; delay(120.milliseconds); flash = false }
    }
    val hasTorch = camera?.cameraInfo?.hasFlashUnit() == true
    val message = when {
        busy -> "Capturing"
        count >= limit -> "Page limit reached"
        box == null -> "Point at a page"
        auto && waiting -> "Captured. Show the next page"
        auto -> "Hold still"
        else -> "Page found"
    }

    val topBar: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Filled.Close, "Close camera", onDone)
            Text(
                "Scanner", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            if (hasTorch) RoundIconButton(
                if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                if (torch) "Turn torch off" else "Turn torch on",
                onClick = {
                    torch = !torch
                    camera?.cameraControl?.enableTorch(torch)
                },
                tint = if (torch) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
            else Spacer(Modifier.size(38.dp))   // keeps the title in the middle
        }
    }

    // the viewfinder, set into a raised bezel like the app's other cards
    val finder: @Composable (Modifier) -> Unit = { place ->
        Box(place, contentAlignment = Alignment.Center) {
            Box(Modifier.neuRaised(30.dp, NeuDepth.Card).padding(8.dp)) {
                Box(
                    Modifier.aspectRatio(if (landscape) 4f / 3f else 3f / 4f)
                        .clip(RoundedCornerShape(22.dp)).background(Color.Black)
                ) {
                    AndroidView({ previewView }, Modifier.fillMaxSize())
                    Canvas(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            detectTapGestures { at ->
                                val point = previewView.meteringPointFactory.createPoint(at.x, at.y)
                                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                            }
                        }
                    ) {
                        val shade = Color(0x66000000)
                        val found = box
                        if (found == null) {
                            // framing marks in the four corners
                            val inset = 22.dp.toPx()
                            val arm = 28.dp.toPx()
                            for ((x, dx) in listOf(inset to 1f, size.width - inset to -1f)) {
                                for ((y, dy) in listOf(inset to 1f, size.height - inset to -1f)) {
                                    val corner = Offset(x, y)
                                    drawLine(Color.White, corner, Offset(x + arm * dx, y), 3.dp.toPx(), StrokeCap.Round)
                                    drawLine(Color.White, corner, Offset(x, y + arm * dy), 3.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        } else {
                            val q = found.map { Offset(it.x * size.width, it.y * size.height) }
                            val outline = Path().apply {
                                moveTo(q[0].x, q[0].y); for (i in 1 until 4) lineTo(q[i].x, q[i].y); close()
                            }
                            // everything outside the page is dimmed
                            val outside = Path().apply {
                                fillType = PathFillType.EvenOdd
                                addRect(Rect(Offset.Zero, size))
                                addPath(outline)
                            }
                            drawPath(outside, shade)
                            drawPath(outline, shade, style = Stroke(5.dp.toPx()))
                            drawPath(outline, Color.White, style = Stroke(2.dp.toPx()))
                            q.forEach {
                                drawCircle(shade, 10.dp.toPx(), it)
                                drawCircle(Color.White, 7.dp.toPx(), it)
                            }
                        }
                        if (flash) drawRect(Color.White.copy(alpha = .7f))
                    }
                    Text(
                        message, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                            .background(Color(0x99000000), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    // last picture, shutter, done
    val lastShot: @Composable () -> Unit = {
        Box(
            Modifier.size(56.dp).neuRaised(16.dp, NeuDepth.Button).padding(4.dp)
                .clip(RoundedCornerShape(12.dp)).clickable(enabled = count > 0, onClick = onDone),
            contentAlignment = Alignment.Center
        ) {
            if (last != null) AsyncImage(last, "Review pages", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (count > 0) Text(
                "$count", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(Color(0x99000000), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
    val shutter: @Composable () -> Unit = {
        val touch = remember { MutableInteractionSource() }
        val pressed by touch.collectIsPressedAsState()
        Box(
            Modifier.size(84.dp).neuRaised(999.dp, NeuDepth.Card).clip(CircleShape)
                .clickable(interactionSource = touch, indication = null, enabled = !busy, onClick = { shoot() }),
            contentAlignment = Alignment.Center
        ) {
            // fills up while auto capture waits for a steady page
            Canvas(Modifier.size(74.dp)) {
                drawCircle(accent.copy(alpha = .25f), style = Stroke(3.dp.toPx()))
                drawArc(accent, -90f, 360f * ring, useCenter = false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
            Box(Modifier.size(if (pressed || busy) 54.dp else 62.dp).background(accent, CircleShape))
        }
    }
    val done: @Composable () -> Unit = {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            if (count > 0) Box(
                Modifier.size(56.dp).neuRaised(999.dp, NeuDepth.Button).clip(CircleShape).clickable(onClick = onDone),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Check, "Done", tint = accent) }
        }
    }
    val mode: @Composable (Modifier) -> Unit = { place ->
        Box(place) {
            SegmentedControl(listOf("auto" to "Auto", "manual" to "Manual"), if (auto) "auto" else "manual", {
                auto = it == "auto"
            })
        }
    }

    if (landscape) Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        finder(Modifier.weight(1f).fillMaxHeight())
        Column(
            Modifier.width(180.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            topBar()
            mode(Modifier.fillMaxWidth())
            shutter()
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { lastShot(); done() }
        }
    } else Column(
        modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        topBar()
        finder(Modifier.weight(1f).fillMaxWidth())
        mode(Modifier.width(220.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) { lastShot(); shutter(); done() }
    }
}

/** The part of a camera frame that is on screen, turned the right way up. */
private fun upright(image: ImageProxy): Bitmap {
    val frame = image.toBitmap()
    val crop = image.cropRect
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(frame, crop.left, crop.top, crop.width(), crop.height(), turn, true)
}
