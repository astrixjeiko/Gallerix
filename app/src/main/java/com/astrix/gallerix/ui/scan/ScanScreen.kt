package com.astrix.gallerix.ui.scan

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.EditorPanel
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuTextField
import com.astrix.gallerix.ui.components.PanelTitle
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingToggleRow
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.tools.MediaPickerScreen
import com.astrix.gallerix.ui.tools.ToolKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

internal class ScanPage(val id: Int, val uri: Uri, val fromCamera: Boolean, val hint: List<Pt>? = null) {
    var setup by mutableStateOf(PageSetup())
    var found: List<Pt>? = null
    var looking by mutableStateOf(true)
}

/** Keeps the pages while the camera is open or the phone is turned. Gone once you leave the tool. */
class ScanViewModel : ViewModel() {
    internal val all = mutableStateListOf<ScanPage>()
    private var nextId = 0
    private var current by mutableIntStateOf(0)

    /** False until the saved draft has been read; nothing is written before that. */
    internal var restored by mutableStateOf(false)

    internal fun draft() = Draft(
        all.map { DraftPage(it.uri, it.fromCamera, it.hint, it.found, it.looking, it.setup) }, index()
    )

    internal fun restore(draft: Draft) {
        draft.pages.forEach { saved ->
            add(saved.uri, saved.fromCamera, saved.hint)
            all.last().let {
                it.setup = saved.setup
                it.found = saved.found
                it.looking = saved.looking
            }
        }
        current = draft.current
    }

    internal fun index(): Int = current.coerceIn(0, max(0, all.size - 1))
    internal fun show(i: Int) { current = i }
    internal fun add(uri: Uri, camera: Boolean, hint: List<Pt>? = null) {
        all.add(ScanPage(nextId++, uri, camera, hint))
    }
    internal fun remove(i: Int) {
        all.removeAt(i)
        current = i.coerceAtMost(max(0, all.size - 1))
    }
    internal fun move(from: Int, to: Int) {
        if (to !in all.indices) return
        all.add(to, all.removeAt(from))
        current = to
    }
    internal fun clear() = all.clear()
}

private const val MaxPages = 30

@Composable
fun ScanScreen(vm: MediaViewModel, columns: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scan: ScanViewModel = viewModel()
    val pages = scan.all
    val page = pages.getOrNull(scan.index())

    var picking by remember { mutableStateOf(false) }
    var shooting by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmLeave by remember { mutableStateOf(false) }
    var saveDialog by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf<String?>(null) }
    var savedPdf by remember { mutableStateOf<Uri?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun takePhoto() {
        if (pages.size >= MaxPages) toast("Up to $MaxPages pages") else shooting = true
    }

    // bring back a scan that was never finished
    LaunchedEffect(Unit) {
        if (scan.restored) return@LaunchedEffect
        val draft = withContext(Dispatchers.IO) { readDraft(context) }
        if (draft != null && pages.isEmpty()) {
            scan.restore(draft)
            toast("Your unfinished scan is back")
        }
        scan.restored = true
    }
    // then keep it up to date: shortly after each change, and at once when you leave the app
    LaunchedEffect(scan.restored) {
        if (!scan.restored) return@LaunchedEffect
        snapshotFlow { scan.draft() }.collectLatest {
            delay(250.milliseconds)
            withContext(Dispatchers.IO) { writeDraft(context, it) }
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && scan.restored) writeDraft(context, scan.draft())
        }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }
    /** Empties the scan, and forgets the draft at once because the screen may be closing. */
    fun discard() {
        scan.clear()
        writeDraft(context, scan.draft())
    }

    // find the page in each new photo, one at a time
    val waiting = pages.firstOrNull { it.looking }
    LaunchedEffect(waiting?.id) {
        val target = waiting ?: return@LaunchedEffect
        val corners = withContext(Dispatchers.Default) {
            runCatching { loadPhoto(context, target.uri, 1000)?.let(::findCorners) }.getOrNull()
        }
        // if the photo itself shows no clear page, use the box the camera had drawn
        val best = corners ?: target.hint
        target.found = best
        if (best != null) target.setup = target.setup.copy(quad = best)
        target.looking = false
    }

    if (!scan.restored) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (shooting) {
        ScanCamera(
            count = pages.size,
            limit = MaxPages,
            last = pages.lastOrNull()?.uri,
            onShot = { uri, seen ->
                scan.add(uri, camera = true, hint = seen)
                scan.show(scan.all.size - 1)
            },
            onDone = {
                shooting = false
                vm.refresh()
            }
        )
        return
    }

    if (picking) {
        BackHandler { picking = false }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            MediaPickerScreen(
                vm = vm,
                tool = ToolKind.SCAN,
                columns = columns,
                onBack = { picking = false },
                onConfirm = { chosen: List<GalleryItem> ->
                    val first = pages.size
                    chosen.forEach { scan.add(it.uri, camera = false) }
                    scan.show(first)
                    picking = false
                },
                maxPicks = MaxPages - pages.size,
                confirmLabel = "Add pages"
            )
        }
        return
    }

    fun leave() {
        if (pages.isEmpty()) onClose() else confirmLeave = true
    }
    BackHandler { if (saving == null) leave() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()
    ) {
        EditorTopBar(
            "Scan", "Save",
            onSave = { saveDialog = true },
            onClose = { leave() },
            saveEnabled = pages.isNotEmpty() && pages.none { it.looking } && saving == null
        )

        if (page == null) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Scan a document", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Lay the page on a surface of a different colour and get all four corners in the picture.",
                    fontSize = 13.sp, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GradientButton("Take a photo", onClick = { takePhoto() }, icon = Icons.Outlined.PhotoCamera)
                SoftButton("Choose from gallery", onClick = { picking = true }, icon = Icons.Outlined.PhotoLibrary)
            }
            Spacer(Modifier.navigationBarsPadding())
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                if (page.looking) CircularProgressIndicator()
                else if (tab == 1) CornerEditor(page)
                else PagePreview(page)
            }
            // the pages, and buttons to add more
            LazyRow(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                    Box(
                        Modifier.size(48.dp, 60.dp).clip(RoundedCornerShape(10.dp))
                            .border(
                                2.dp,
                                if (i == scan.index()) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { scan.show(i) }
                    ) {
                        AsyncImage(p.uri, "Page ${i + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Text(
                            "${i + 1}", color = Color.White, fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp)
                        )
                    }
                }
                item { SoftButton("Camera", onClick = { takePhoto() }, icon = Icons.Outlined.PhotoCamera) }
                item {
                    SoftButton("Gallery", onClick = {
                        if (pages.size >= MaxPages) toast("Up to $MaxPages pages") else picking = true
                    }, icon = Icons.Outlined.PhotoLibrary)
                }
            }
            EditorPanel(Modifier.heightIn(max = 270.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tab) {
                        0 -> LookPanel(page, onAll = {
                            val s = page.setup
                            pages.forEach {
                                it.setup = it.setup.copy(
                                    look = s.look, strength = s.strength, brightness = s.brightness,
                                    contrast = s.contrast, sharpen = s.sharpen
                                )
                            }
                            toast("Applied to all pages")
                        })
                        1 -> CropPanel(page, toast = { toast(it) })
                        else -> PagePanel(scan, page)
                    }
                }
            }
            EditorToolBar(
                listOf(
                    TabSpec("Look", Icons.Outlined.AutoFixHigh),
                    TabSpec("Corners", Icons.Outlined.Crop),
                    TabSpec("Page", Icons.Outlined.Description)
                ),
                tab
            ) { tab = it }
        }
    }

    if (confirmLeave) NeuAlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Discard this scan?") },
        text = { Text("Edits you have not saved will be lost. Saved scans and photos in your gallery stay there.") },
        confirmButton = {
            DialogButton(onClick = { confirmLeave = false; discard(); onClose() }, danger = true) { Text("Discard") }
        },
        dismissButton = { DialogTextButton(onClick = { confirmLeave = false }) { Text("Keep editing") } }
    )

    if (saveDialog) SaveScanDialog(
        count = pages.size,
        hasCameraPhotos = pages.any { it.fromCamera },
        onDismiss = { saveDialog = false },
        onSave = { output, deletePhotos ->
            saveDialog = false
            val work = pages.map { it.uri to it.setup }
            val cameraPhotos = pages.filter { it.fromCamera }.map { it.uri }
            saving = "Saving..."
            scope.launch {
                val saved = withContext(Dispatchers.Default) {
                    runCatching {
                        saveScan(context, work, output) { saving = "Saving page $it of ${work.size}" }
                    }.getOrNull()
                }
                saving = null
                if (saved == null) toast("Couldn't save the scan")
                else {
                    // only after the scan is safely saved
                    if (deletePhotos) cameraPhotos.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
                    vm.refresh()
                    if (output.asPdf) savedPdf = saved.first()
                    else toast("Saved to Pictures/Gallerix")
                    if (deletePhotos || !output.asPdf) {
                        discard()
                        if (!output.asPdf) onClose()
                    }
                }
            }
        }
    )

    savedPdf?.let { uri ->
        NeuAlertDialog(
            onDismissRequest = { savedPdf = null },
            title = { Text("PDF saved") },
            text = { Text("It is in Documents/Gallerix. PDF files do not show in the gallery.") },
            confirmButton = { DialogButton(onClick = { sendPdf(context, uri, share = true) }) { Text("Share") } },
            dismissButton = {
                Row {
                    DialogTextButton(onClick = { sendPdf(context, uri, share = false) }) { Text("Open") }
                    DialogTextButton(onClick = { savedPdf = null }) { Text("Done") }
                }
            }
        )
    }

    saving?.let { text ->
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text(text) },
            text = { Text("Keep Gallerix open.") },
            confirmButton = { CircularProgressIndicator(Modifier.size(28.dp)) }
        )
    }
}

/** The finished page. Press and hold to see the photo it came from. */
@Composable
private fun PagePreview(page: ScanPage) {
    val context = LocalContext.current
    var original by remember(page.id) { mutableStateOf(false) }
    var failed by remember(page.id) { mutableStateOf(false) }
    val source by produceState<Pair<Int, Bitmap>?>(null, page.id) {
        val loaded = withContext(Dispatchers.IO) { loadPhoto(context, page.uri, 1500) }
        failed = loaded == null
        value = loaded?.let { page.id to it }
    }
    val setup = page.setup
    val result by produceState<Pair<Int, Bitmap>?>(null, source, setup) {
        val (id, photo) = source ?: return@produceState
        delay(80.milliseconds)   // while a slider moves, only the last position is worked out
        val made = withContext(Dispatchers.Default) { runCatching { renderPage(photo, setup, 1100) }.getOrNull() }
        if (made != null) value = id to made
    }
    val shown = if (original) source else result
    if (shown == null || shown.first != page.id) {
        if (failed) Text("This photo can't be read. Remove the page in the Page tab.", textAlign = TextAlign.Center)
        else CircularProgressIndicator()
    } else Image(
        shown.second.asImageBitmap(), "Scanned page",
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().pointerInput(page.id) {
            awaitEachGesture {
                awaitFirstDown()
                original = true
                do {
                    val event = awaitPointerEvent()
                } while (event.changes.any { it.pressed })
                original = false
            }
        }
    )
}

/** The photo with the four corners on it. Drag a corner, or the middle of a side. */
@Composable
private fun CornerEditor(page: ScanPage) {
    val context = LocalContext.current
    val loaded by produceState<Pair<Int, ImageBitmap>?>(null, page.id) {
        value = withContext(Dispatchers.IO) { loadPhoto(context, page.uri, 1500) }
            ?.let { page.id to it.asImageBitmap() }
    }
    val photo = loaded?.takeIf { it.first == page.id }?.second ?: return CircularProgressIndicator()
    var active by remember(page.id) { mutableIntStateOf(-1) }
    val accent = MaterialTheme.colorScheme.primary

    // handles 0 to 3 are the corners, 4 to 7 the middles of the sides that follow them
    fun handles(q: List<Pt>) = q + (0 until 4).map {
        Pt((q[it].x + q[(it + 1) % 4].x) / 2, (q[it].y + q[(it + 1) % 4].y) / 2)
    }

    Canvas(
        Modifier.aspectRatio(photo.width.toFloat() / photo.height).pointerInput(page.id) {
            detectDragGestures(
                onDragStart = { at ->
                    val all = handles(page.setup.quad)
                    val nearest = all.indices.minBy {
                        (Offset(all[it].x * size.width, all[it].y * size.height) - at).getDistanceSquared()
                    }
                    val p = all[nearest]
                    val distance = (Offset(p.x * size.width, p.y * size.height) - at).getDistance()
                    active = if (distance <= 56.dp.toPx()) nearest else -1
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 }
            ) { change, drag ->
                if (active < 0) return@detectDragGestures
                change.consume()
                val moving = if (active < 4) listOf(active) else listOf(active - 4, (active - 3) % 4)
                val q = page.setup.quad.toMutableList()
                for (i in moving) q[i] = Pt(
                    (q[i].x + drag.x / size.width).coerceIn(0f, 1f),
                    (q[i].y + drag.y / size.height).coerceIn(0f, 1f)
                )
                if (isGoodQuad(q)) page.setup = page.setup.copy(quad = q)
            }
        }
    ) {
        drawImage(photo, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        val q = page.setup.quad.map { Offset(it.x * size.width, it.y * size.height) }
        val outline = Path().apply {
            moveTo(q[0].x, q[0].y); for (i in 1 until 4) lineTo(q[i].x, q[i].y); close()
        }
        drawPath(outline, accent.copy(alpha = .15f))
        drawPath(outline, accent, style = Stroke(2.dp.toPx()))
        handles(page.setup.quad).forEachIndexed { i, p ->
            val at = Offset(p.x * size.width, p.y * size.height)
            drawCircle(Color.White, if (i < 4) 11.dp.toPx() else 7.dp.toPx(), at)
            drawCircle(accent, if (i < 4) 8.dp.toPx() else 5.dp.toPx(), at)
        }
        // a magnifier, on the other side from the finger
        if (active >= 0) {
            val p = handles(page.setup.quad)[active]
            val radius = 52.dp.toPx()
            val centre = Offset(if (p.x < .5f) size.width - radius else radius, radius)
            val zoom = 3f
            val scale = size.width / photo.width
            val span = (radius * 2 / (scale * zoom)).roundToInt().coerceAtLeast(2)
            val round = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(centre, radius))
            }
            clipPath(round) {
                drawRect(Color.Black, Offset(centre.x - radius, centre.y - radius),
                    androidx.compose.ui.geometry.Size(radius * 2, radius * 2))
                drawImage(
                    photo,
                    srcOffset = IntOffset(
                        (p.x * photo.width).roundToInt() - span / 2, (p.y * photo.height).roundToInt() - span / 2
                    ),
                    srcSize = IntSize(span, span),
                    dstOffset = IntOffset((centre.x - radius).roundToInt(), (centre.y - radius).roundToInt()),
                    dstSize = IntSize((radius * 2).roundToInt(), (radius * 2).roundToInt())
                )
            }
            drawCircle(Color.White, radius, centre, style = Stroke(3.dp.toPx()))
            drawLine(accent, centre - Offset(14.dp.toPx(), 0f), centre + Offset(14.dp.toPx(), 0f), 1.5f.dp.toPx())
            drawLine(accent, centre - Offset(0f, 14.dp.toPx()), centre + Offset(0f, 14.dp.toPx()), 1.5f.dp.toPx())
        }
    }
}

@Composable
private fun LookPanel(page: ScanPage, onAll: () -> Unit) {
    val s = page.setup
    SegmentedControl(
        ScanLook.entries.map { it.name to it.label }, s.look.name,
        { page.setup = page.setup.copy(look = ScanLook.valueOf(it)) }
    )
    if (s.look == ScanLook.AUTO || s.look == ScanLook.GREY || s.look == ScanLook.BW) {
        PanelTitle("Clean-up strength")
        SoftSlider(s.strength, { page.setup = page.setup.copy(strength = it) })
    }
    // sliders run 0 to 1, with the middle meaning "no change"
    PanelTitle("Brightness")
    SoftSlider((s.brightness + 1) / 2, { page.setup = page.setup.copy(brightness = it * 2 - 1) })
    PanelTitle("Contrast")
    SoftSlider((s.contrast + 1) / 2, { page.setup = page.setup.copy(contrast = it * 2 - 1) })
    SettingToggleRow("Sharpen text", null, s.sharpen) { page.setup = page.setup.copy(sharpen = it) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton("Reset", onClick = {
            page.setup = page.setup.copy(
                look = ScanLook.AUTO, strength = .5f, brightness = 0f, contrast = 0f, sharpen = false
            )
        }, icon = Icons.Outlined.RestartAlt)
        SoftButton("Apply to all pages", onClick = onAll, icon = Icons.Outlined.DoneAll)
    }
}

@Composable
private fun CropPanel(page: ScanPage, toast: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton("Auto find", onClick = {
            val found = page.found
            if (found != null) page.setup = page.setup.copy(quad = found) else toast("No page edges found. Drag the corners.")
        }, icon = Icons.Outlined.AutoFixHigh)
        SoftButton("Whole photo", onClick = { page.setup = page.setup.copy(quad = FullPage) }, icon = Icons.Outlined.Fullscreen)
        SoftButton("Rotate", onClick = { page.setup = page.setup.copy(rotation = (page.setup.rotation + 1) % 4) }, icon = Icons.Outlined.Rotate90DegreesCw)
    }
    PanelTitle("Page shape")
    SegmentedControl(
        ScanShape.entries.map { it.name to it.label }, page.setup.shape.name,
        { page.setup = page.setup.copy(shape = ScanShape.valueOf(it)) }
    )
    Text(
        "Drag the dots onto the page's corners. Rotation shows in the Look tab.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PagePanel(scan: ScanViewModel, page: ScanPage) {
    val i = scan.index()
    PanelTitle("Page ${i + 1} of ${scan.all.size}")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton("Move earlier", onClick = { scan.move(i, i - 1) }, icon = Icons.Outlined.ChevronLeft)
        SoftButton("Move later", onClick = { scan.move(i, i + 1) }, icon = Icons.Outlined.ChevronRight)
        SoftButton("Remove", onClick = { scan.remove(i) }, icon = Icons.Outlined.Delete)
    }
    Text(
        if (page.fromCamera) "Removing a page keeps its photo in Pictures/Gallerix Scans."
        else "Removing a page does not delete your photo.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SaveScanDialog(
    count: Int, hasCameraPhotos: Boolean, onDismiss: () -> Unit, onSave: (ScanOutput, Boolean) -> Unit
) {
    var name by remember {
        mutableStateOf("Scan_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()))
    }
    var type by remember { mutableStateOf("pdf") }
    var paper by remember { mutableStateOf(PaperSize.A4.name) }
    var quality by remember { mutableStateOf("standard") }
    var delete by remember { mutableStateOf(false) }
    NeuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Save 1 page" else "Save $count pages") },
        text = {
            Column(
                Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeuTextField(name, { name = it }, label = "File name")
                SegmentedControl(listOf("pdf" to "PDF", "jpg" to "JPG pictures"), type, { type = it })
                if (type == "pdf") SegmentedControl(PaperSize.entries.map { it.name to it.label }, paper, { paper = it })
                SegmentedControl(listOf("standard" to "Smaller file", "high" to "High quality"), quality, { quality = it })
                if (hasCameraPhotos) SettingToggleRow(
                    "Delete camera photos", "Removes the unedited shots after saving", delete
                ) { delete = it }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            DialogButton(onClick = {
                val clean = name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifEmpty { "Scan" }
                onSave(ScanOutput(clean, type == "pdf", PaperSize.valueOf(paper), quality == "high"), delete)
            }) { Text("Save") }
        },
        dismissButton = { DialogTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun sendPdf(context: Context, uri: Uri, share: Boolean) {
    val intent = if (share) {
        Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
    } else Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(if (share) Intent.createChooser(intent, "Share PDF") else intent) }
        .onFailure { Toast.makeText(context, "No app can open this PDF", Toast.LENGTH_SHORT).show() }
}
