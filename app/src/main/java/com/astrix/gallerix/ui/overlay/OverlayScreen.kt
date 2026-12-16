package com.astrix.gallerix.ui.overlay

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StrikethroughSpan
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignJustify
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.graphics.createBitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.astrix.gallerix.R
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ColorSelector
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuTextField
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SaveModeSheet
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.gif.GifEdits
import com.astrix.gallerix.ui.gif.GifEncodeOptions
import com.astrix.gallerix.ui.gif.GifFiles
import com.astrix.gallerix.ui.gif.GifOps
import com.astrix.gallerix.ui.gif.LoadedGif
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.video.NormRect
import com.astrix.gallerix.ui.video.VideoEdits
import com.astrix.gallerix.ui.video.exportVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import com.astrix.gallerix.ui.gif.GifFiles as GifLoader

private data class TextLook(
    val text: String = "Your text",
    val font: Int = 0,
    val color: Int = android.graphics.Color.WHITE,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val align: Int = 1,               // 0 left, 1 centre, 2 right, 3 justify
    val list: Int = 0,                // 0 none, 1 bullets, 2 checkboxes
    val ticked: Set<Int> = emptySet()
)

// file name in assets/fonts to group
private val Fonts = listOf(
    "SpaceGrotesk" to "Sans",
    "Poppins" to "Sans",
    "Lato" to "Sans",
    "Barlow" to "Sans",
    "PlayfairDisplay" to "Serif",
    "DMSerifDisplay" to "Serif",
    "CrimsonText" to "Serif",
    "Arvo" to "Serif",
    "BebasNeue" to "Display",
    "Anton" to "Display",
    "Syne" to "Display",
    "AbrilFatface" to "Display",
    "Lobster" to "Display",
    "Righteous" to "Display",
    "Bangers" to "Display",
    "Monoton" to "Display",
    "AlfaSlabOne" to "Display",
    "ArchivoBlack" to "Display",
    "JetBrainsMono" to "Mono",
    "SpaceMono" to "Mono",
    "CourierPrime" to "Mono",
    "VT323" to "Mono",
    "PressStart2P" to "Mono",
    "ShareTechMono" to "Mono",
    "Caveat" to "Script",
    "Pacifico" to "Script",
    "GreatVibes" to "Script",
    "Sacramento" to "Script",
    "Courgette" to "Script",
    "Kalam" to "Script",
    "PatrickHand" to "Script",
    "ShadowsIntoLight" to "Script",
    "IndieFlower" to "Script",
    "DancingScript" to "Script"
)
private val Groups = listOf("All", "Sans", "Serif", "Display", "Mono", "Script")
private val faces = HashMap<Int, Typeface>()

private fun face(context: Context, i: Int): Typeface = synchronized(faces) {
    faces.getOrPut(i) { Typeface.createFromAsset(context.assets, "fonts/${Fonts[i].first}.ttf") }
}

/** x and y are the overlay's centre and w its width, all as fractions of the photo. */
private class Layer(
    val id: Long, val picture: Bitmap?, look: TextLook, x0: Float, y0: Float, w0: Float,
    /** Set for a moving (GIF) overlay; [picture] is then its first frame. */
    val gif: LoadedGif? = null
) {
    private val starts = gif?.let { GifOps.starts(it.delays) }
    val total: Long = starts?.last() ?: 0L
    fun frameIndex(ms: Long): Int = if (starts == null || total <= 0L) 0 else GifOps.frameAt(starts, ms % total)
    fun frameAt(ms: Long): Bitmap? = gif?.frames?.get(frameIndex(ms)) ?: picture

    var look by mutableStateOf(look)
    var x by mutableFloatStateOf(x0)
    var y by mutableFloatStateOf(y0)
    var w by mutableFloatStateOf(w0)
    var rawX = x0
    var rawY = y0
}

/** The same picture of the text is used on screen and in the saved file. */
@SuppressLint("WrongConstant")
private fun drawText(context: Context, look: TextLook): Bitmap {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 96f
        color = look.color
        val style = (if (look.bold) Typeface.BOLD else 0) or (if (look.italic) Typeface.ITALIC else 0)
        typeface = Typeface.create(face(context, look.font), style)
        isUnderlineText = look.underline
        setShadowLayer(6f, 0f, 2f, 0x66000000)
    }
    val out = SpannableStringBuilder()
    look.text.ifEmpty { " " }.split("\n").forEachIndexed { i, line ->
        if (i > 0) out.append("\n")
        val start = out.length
        val ticked = look.list == 2 && i in look.ticked
        out.append(when { look.list == 1 -> "\u2022  "; ticked -> "\u2611  "; look.list == 2 -> "\u2610  "; else -> "" })
        out.append(line)
        if (look.strike || ticked) out.setSpan(StrikethroughSpan(), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val wanted = ceil(Layout.getDesiredWidth(out, paint)).toInt() + 4
    val width = if (look.align == 3) 900 else wanted.coerceIn(1, 900)
    val alignment = when (look.align) {
        1 -> Layout.Alignment.ALIGN_CENTER
        2 -> Layout.Alignment.ALIGN_OPPOSITE
        else -> Layout.Alignment.ALIGN_NORMAL
    }
    val layout = StaticLayout.Builder.obtain(out, 0, out.length, paint, width)
        .setAlignment(alignment)
        .setJustificationMode(if (look.align == 3) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE)
        .build()
    val bitmap = createBitmap(width + 24, layout.height + 24)
    Canvas(bitmap).apply { translate(12f, 12f); layout.draw(this) }
    return bitmap
}

internal fun loadPicture(context: Context, uri: Uri, maxSide: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = true
        val side = max(info.size.width, info.size.height)
        if (side > maxSide) {
            decoder.setTargetSize(info.size.width * maxSide / side, info.size.height * maxSide / side)
        }
    }
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

private fun drawLayers(context: Context, canvas: Canvas, w: Int, h: Int, layers: List<Layer>, timeMs: Long = 0L) {
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    layers.forEach {
        val picture = it.frameAt(timeMs) ?: drawText(context, it.look)
        val pw = it.w * w
        val ph = pw * picture.height / picture.width
        val left = it.x * w - pw / 2
        val top = it.y * h - ph / 2
        canvas.drawBitmap(picture, null, RectF(left, top, left + pw, top + ph), paint)
    }
}

fun loadFrame(context: Context, uri: Uri): Bitmap? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (_: Exception) {
        null
    } finally {
        r.release()
    }
}

/** A video clip becomes a moving overlay: up to 80 small pictures, 8 a second (the first 10 seconds), no sound. */
private fun loadClip(context: Context, uri: Uri): LoadedGif? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        val first = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
        val scale = minOf(1f, 320f / maxOf(first.width, first.height))
        val tw = maxOf(1, (first.width * scale).roundToInt())
        val th = maxOf(1, (first.height * scale).roundToInt())
        first.recycle()
        val length = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
        val frames = ArrayList<Bitmap>()
        for (n in 0 until (length / 125).toInt().coerceIn(1, 80)) {
            val frame = r.getScaledFrameAtTime(n * 125_000L, MediaMetadataRetriever.OPTION_CLOSEST, tw, th) ?: frames.lastOrNull() ?: continue
            frames.add(frame)
        }
        if (frames.isEmpty()) null else LoadedGif(frames, IntArray(frames.size) { 125 }, tw, th, tw, th, 1, 0, 0L)
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    } finally {
        r.release()
    }
}

fun lengthMs(context: Context, uri: Uri): Long {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
        0L
    } finally {
        r.release()
    }
}

@OptIn(androidx.media3.common.util.UnstableApi::class)
private suspend fun save(context: Context, item: GalleryItem, layers: List<Layer>): Uri? {
    if (item.isVideo) {
        val frame = loadFrame(context, item.uri) ?: return null
        val overlay = createBitmap(frame.width, frame.height)
        frame.recycle()
        drawLayers(context, Canvas(overlay), overlay.width, overlay.height, layers)
        val length = lengthMs(context, item.uri)
        if (length <= 0) return null
        val still = if (layers.any { it.gif != null }) null else BitmapOverlay.createStaticBitmapOverlay(overlay)
        // a moving overlay gets a new picture only when one of its frames changes
        val live = object : BitmapOverlay() {
            var key = ""
            var shown: Bitmap? = null
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                val ms = presentationTimeUs / 1000
                val now = layers.joinToString(",") { it.frameIndex(ms).toString() }
                shown?.let { if (now == key) return it }
                val next = createBitmap(overlay.width, overlay.height)
                drawLayers(context, Canvas(next), next.width, next.height, layers, ms)
                key = now
                shown = next
                return next
            }
        }
        val effect = OverlayEffect(listOf<TextureOverlay>(still ?: live))
        return exportVideo(
            context,
            item.uri,
            VideoEdits(0, length, length, 0, NormRect.Full, false, 1f), effect)
    }
    if (item.isGif) {
        val gif = GifFiles.load(context, item.uri) ?: return null
        val overlay = createBitmap(gif.width, gif.height)
        drawLayers(context, Canvas(overlay), overlay.width, overlay.height, layers)
        val starts = GifOps.starts(gif.delays)
        gif.frames.forEachIndexed { n, frame ->
            if (layers.any { it.gif != null }) {
                overlay.eraseColor(0)
                drawLayers(
                    context,
                    Canvas(overlay), overlay.width, overlay.height, layers, starts[n])
            }
            Canvas(frame).drawBitmap(overlay, 0f, 0f, null)
        }
        val edits = GifEdits(
            start = 0, end = gif.frames.size - 1, speed = 1.0, direction = GifOps.Direction.FORWARD,
            playOnce = gif.loopCount == -1, rotation = 0, flipHorizontal = false, flipVertical = false,
            crop = NormRect.Full, scale = 1.0
        )
        val saved = GifFiles.export(context, gif, edits, GifEncodeOptions()) { }
        gif.recycle()
        return saved
    }
    if (layers.any { it.gif != null }) {
        // a photo with a moving overlay becomes a GIF: small, and at most 6 seconds
        val small = loadPicture(context, item.uri, 480) ?: return null
        val count = maxOf(1, (minOf(layers.maxOf { it.total }, 6000L) / 100).toInt())
        val frames = ArrayList<Bitmap>()
        for (n in 0 until count) {
            val frame = small.copy(Bitmap.Config.ARGB_8888, true)
            drawLayers(context, Canvas(frame), frame.width, frame.height, layers, n * 100L)
            frames.add(frame)
        }
        val made = LoadedGif(frames, IntArray(count) { 100 }, small.width, small.height, small.width, small.height, 1, 0, 0L)
        val edits = GifEdits(
            start = 0, end = count - 1, speed = 1.0, direction = GifOps.Direction.FORWARD,
            playOnce = false, rotation = 0, flipHorizontal = false, flipVertical = false,
            crop = NormRect.Full, scale = 1.0
        )
        return GifFiles.export(context, made, edits, GifEncodeOptions()) { }
    }
    val base = loadPicture(context, item.uri, 4096) ?: return null
    drawLayers(context, Canvas(base), base.width, base.height, layers)
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_${System.currentTimeMillis()}.jpg")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix")
    }
    val resolver = context.contentResolver
    val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
        val ok = resolver.openOutputStream(target)?.use { base.compress(Bitmap.CompressFormat.JPEG, 95, it) } == true
        if (!ok) resolver.delete(target, null, null)
        if (ok) target else null
    } catch (_: Exception) {
        resolver.delete(target, null, null)
        null
    }
}

@Composable
private fun PlayBar(playing: Boolean, onToggle: () -> Unit, posMs: Long, durMs: Long, onSeek: (Float) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RoundIconButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", onToggle)
        Text(formatDuration(posMs), fontSize = 11.sp)
        SoftSlider((posMs.toFloat() / durMs).coerceIn(0f, 1f), onSeek, Modifier.weight(1f))
        Text(formatDuration(durMs), fontSize = 11.sp)
    }
}

@SuppressLint("InflateParams")
@Composable
private fun VideoBase(player: ExoPlayer) {
    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.gx_player_view, null, false) as PlayerView).apply { useController = false }
        },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize()
    )
}

internal object NoRipple : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

@Composable
fun OverlayScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = vm.editorItem ?: return
    val base by produceState<Bitmap?>(null, item) {
        value = withContext(Dispatchers.IO) {
            if (item.isVideo) loadFrame(context, item.uri) else loadPicture(context, item.uri, 1600)
        }
    }
    val layers = remember { mutableStateListOf<Layer>() }
    var selected by remember { mutableStateOf<Layer?>(null) }
    var snap by remember { mutableStateOf(true) }
    var guideX by remember { mutableStateOf<Float?>(null) }
    var guideY by remember { mutableStateOf<Float?>(null) }
    var saving by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    val gif by produceState<LoadedGif?>(null, item) {
        value = if (item.isGif) withContext(Dispatchers.IO) { GifLoader.load(context, item.uri) } else null
    }
    DisposableEffect(gif) { onDispose { gif?.recycle() } }
    val starts = remember(gif) { gif?.let { GifOps.starts(it.delays) } }
    val videoLength by produceState(0L, item) { value = if (item.isVideo) withContext(Dispatchers.IO) { lengthMs(context, item.uri) } else 0L }
    val movingLength = layers.maxOfOrNull { it.total } ?: 0L
    val durMs = if (item.isVideo) videoLength else if (item.isGif) (starts?.last() ?: 0L) else minOf(movingLength, 6000L)
    val player = remember(item) {
        if (!item.isVideo) null else ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(item.uri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    LaunchedEffect(playing) { player?.playWhenReady = playing }
    LaunchedEffect(playing, player) {
        while (playing && player != null) {
            posMs = player.currentPosition
            delay(100.milliseconds)
        }
    }
    LaunchedEffect(playing, gif, durMs) {
        if (playing && player == null && durMs > 0) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                posMs = (posMs + (now - last) / 1_000_000) % durMs
                last = now
            }
        }
    }
    var tab by remember { mutableIntStateOf(0) }
    var showSave by remember { mutableStateOf(false) }
    val replacer = rememberOriginalReplacer()
    val originalType = remember(item) { context.contentResolver.getType(item.uri) }
    // what Export will make; Replace is only possible when that is the same kind of file as the original
    val resultType = when {
        item.isVideo -> "video/mp4"
        item.isGif || layers.any { it.gif != null } -> "image/gif"
        else -> "image/jpeg"
    }
    fun doSave(mode: SaveMode) {
        saving = true
        scope.launch {
            val copy = withContext(Dispatchers.IO) { save(context, item, layers.toList()) }
            saving = false
            when {
                copy == null -> Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                mode == SaveMode.COPY -> { Toast.makeText(context, "Saved a copy", Toast.LENGTH_SHORT).show(); onClose() }
                else -> replacer(item.uri, copy) { if (it) onClose() }
            }
        }
    }
    var group by remember { mutableIntStateOf(0) }
    var nextId by remember { mutableLongStateOf(0L) }

    fun add(picture: Bitmap?, look: TextLook, x: Float, y: Float, w: Float, gif: LoadedGif? = null) {
        val layer = Layer(nextId++, picture, look, x, y, w, gif)
        layers.add(layer)
        selected = layer
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val type = context.contentResolver.getType(uri).orEmpty()
            if (type.startsWith("video/")) {
                Toast.makeText(context, "Preparing the clip\u2026", Toast.LENGTH_SHORT).show()
                val clip = withContext(Dispatchers.IO) { loadClip(context, uri) }
                if (clip != null) add(clip.frames[0], TextLook(), 0.5f, 0.5f, 0.4f, clip)
                else Toast.makeText(context, "Could not open that video", Toast.LENGTH_SHORT).show()
            } else if (type == "image/gif") {
                val moving = GifLoader.load(context, uri)
                if (moving != null) add(moving.frames[0], TextLook(), 0.5f, 0.5f, 0.4f, moving)
            } else {
                val picture = withContext(Dispatchers.IO) { loadPicture(context, uri, 1600) }
                if (picture != null) add(picture, TextLook(), 0.5f, 0.5f, 0.4f)
            }
        }
    }

    CompositionLocalProvider(LocalIndication provides NoRipple) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                EditorTopBar(
                    "Add Overlay", "Export",
                    onSave = { showSave = true },
                    onClose = onClose,
                    saveEnabled = !saving && base != null && layers.isNotEmpty()
                )

                EditorFrame(Modifier.weight(1f)) {
                    Pill(if (snap) "\u25CF Snap ON" else "\u25CB Snap OFF", Modifier.align(Alignment.TopEnd).zIndex(1f)) { snap = !snap }
                    if (guideX != null || guideY != null) Pill("Snapped", Modifier.align(Alignment.BottomCenter).zIndex(1f)) {}
                    base?.let { photo ->
                        BoxWithConstraints(
                            Modifier
                                .aspectRatio(photo.width.toFloat() / photo.height)
                                .pointerInput(Unit) { detectTapGestures { selected = null } }
                                .drawWithContent {
                                    drawContent()
                                    guideX?.let { drawLine(Color.White, Offset(it * size.width, 0f), Offset(it * size.width, size.height), 2f) }
                                    guideY?.let { drawLine(Color.White, Offset(0f, it * size.height), Offset(size.width, it * size.height), 2f) }
                                }
                        ) {
                            val boxW = constraints.maxWidth.toFloat()
                            val boxH = constraints.maxHeight.toFloat()
                            val density = LocalDensity.current
                            val frames = gif
                            if (player != null) {
                                VideoBase(player)
                            } else if (frames != null && starts != null) {
                                Image(
                                    frames.frames[GifOps.frameAt(starts, posMs)].asImageBitmap(), null,
                                    Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds
                                )
                            } else {
                                Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            }
                            layers.forEach { layer ->
                                key(layer.id) {
                                    val picture = layer.frameAt(posMs) ?: remember(layer.look) { drawText(context, layer.look) }
                                    val w = layer.w * boxW
                                    val h = w * picture.height / picture.width
                                    val chosen = selected == layer
                                    Box(
                                        Modifier
                                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                                            .offset { IntOffset((layer.x * boxW - w / 2).roundToInt(), (layer.y * boxH - h / 2).roundToInt()) }
                                            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                                            .then(if (chosen) Modifier.border(1.5.dp, Color.White) else Modifier)
                                            .pointerInput(layer.id) { detectTapGestures { selected = layer } }
                                            .pointerInput(layer.id, boxW, boxH, snap) {
                                                detectDragGestures(
                                                    onDragStart = { selected = layer; layer.rawX = layer.x; layer.rawY = layer.y },
                                                    onDragEnd = { guideX = null; guideY = null },
                                                    onDragCancel = { guideX = null; guideY = null }
                                                ) { change, drag ->
                                                    change.consume()
                                                    layer.rawX = (layer.rawX + drag.x / boxW).coerceIn(0f, 1f)
                                                    layer.rawY = (layer.rawY + drag.y / boxH).coerceIn(0f, 1f)
                                                    val pw = layer.picture ?: drawText(context, layer.look)
                                                    val halfW = layer.w / 2
                                                    val halfH = layer.w * boxW * pw.height / pw.width / boxH / 2
                                                    // (where the centre would sit, which line to show): centre, flush with the edge, or a small margin in
                                                    fun near(raw: Float, half: Float) = listOf(
                                                        0.5f to 0.5f, half to 0f, 1f - half to 1f,
                                                        0.04f + half to 0.04f, 0.96f - half to 0.96f
                                                    ).filter { snap && abs(raw - it.first) < 0.025f }.minByOrNull { abs(raw - it.first) }
                                                    val sx = near(layer.rawX, halfW)
                                                    val sy = near(layer.rawY, halfH)
                                                    layer.x = sx?.first ?: layer.rawX
                                                    layer.y = sy?.first ?: layer.rawY
                                                    guideX = sx?.second
                                                    guideY = sy?.second
                                                }
                                            }
                                    ) {
                                        Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                                        if (chosen) Box(
                                            Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(24.dp)
                                                .background(Color.White, CircleShape)
                                                .border(2.dp, Color.Black, CircleShape)
                                                .pointerInput(layer.id, boxW) {
                                                    detectDragGestures { change, drag ->
                                                        change.consume()
                                                        // the centre stays put, so the width grows by twice the finger's movement
                                                        layer.w = (layer.w + 2 * drag.x / boxW).coerceIn(0.08f, 1.5f)
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (durMs > 0) PlayBar(playing, { playing = !playing }, posMs, durMs) { fraction ->
                    posMs = (fraction * durMs).toLong()
                    player?.seekTo(posMs)
                }
                val layer = selected
                Column(
                    Modifier.fillMaxWidth().height(250.dp).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val words = layer?.takeIf { it.picture == null }
                    if ((tab == 1 || tab == 2) && words == null) {
                        Card { Text("Add or tap a text to style it.") }
                        SoftButton("+ Text", { add(null, TextLook(), 0.5f, 0.5f, 0.5f) })
                    }
                    when (tab) {
                        0 -> {
                            if (layer != null) Card {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(if (layer.picture == null) "Text" else "Image", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    SoftButton("Duplicate", {
                                        add(layer.picture, layer.look, min(layer.x + 0.05f, 1f), min(layer.y + 0.05f, 1f), layer.w, layer.gif)
                                    })
                                    IconKey(Icons.Outlined.Delete, false) { layers.remove(layer); selected = null }
                                    IconKey(Icons.Outlined.FlipToFront, false) { layers.remove(layer); layers.add(layer) }
                                }
                            }
                            if (item.isVideo || item.isGif) Text("Use the player under the picture to preview. Your overlays appear on every frame.", fontSize = 11.sp)
                            Card {
                                Text("Add Overlay", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    BigKey("+ Text", "Rich formatting", Modifier.weight(1f)) { add(null, TextLook(), 0.5f, 0.5f, 0.5f) }
                                    BigKey("+ Media", "Image, GIF, video", Modifier.weight(1f)) {
                                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    }
                                }
                            }
                        }
                        1 -> if (words != null) {
                            val look = words.look
                            Card {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SoftButton(Fonts[look.font].first, { tab = 2 }, Modifier.weight(1f))
                                    IconKey(Icons.Outlined.Remove, false) { words.w = (words.w / 1.1f).coerceAtLeast(0.08f) }
                                    Text("${(words.w * 100).roundToInt()}%")
                                    IconKey(Icons.Outlined.Add, false) { words.w = (words.w * 1.1f).coerceAtMost(1.5f) }
                                    IconKey(Icons.Outlined.ContentCopy, false) {
                                        add(null, look, min(words.x + 0.05f, 1f), min(words.y + 0.05f, 1f), words.w)
                                    }
                                }
                            }
                            NeuTextField(look.text, { words.look = look.copy(text = it, ticked = emptySet()) }, singleLine = false)
                            Card {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    IconKey(Icons.Outlined.FormatBold, look.bold) { words.look = look.copy(bold = !look.bold) }
                                    IconKey(Icons.Outlined.FormatItalic, look.italic) { words.look = look.copy(italic = !look.italic) }
                                    IconKey(Icons.Outlined.FormatUnderlined, look.underline) { words.look = look.copy(underline = !look.underline) }
                                    IconKey(Icons.Outlined.FormatStrikethrough, look.strike) { words.look = look.copy(strike = !look.strike) }
                                    IconKey(Icons.AutoMirrored.Outlined.FormatListBulleted, look.list == 1) { words.look = look.copy(list = if (look.list == 1) 0 else 1) }
                                    IconKey(Icons.Outlined.CheckBox, look.list == 2) { words.look = look.copy(list = if (look.list == 2) 0 else 2) }
                                }
                                AlignSwitch(look.align) { n -> words.look = look.copy(align = n) }
                                if (look.list == 2) Chips {
                                    look.text.split("\n").indices.forEach { n ->
                                        IconKey(if (n in look.ticked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, n in look.ticked) {
                                            words.look = look.copy(ticked = if (n in look.ticked) look.ticked - n else look.ticked + n)
                                        }
                                    }
                                }
                            }
                            Card {
                                Text("Color Picker", fontWeight = FontWeight.SemiBold)
                                ColorSelector(look.color, { words.look = words.look.copy(color = it) })
                            }
                        }
                        2 -> if (words != null) {
                            Chips { Groups.forEachIndexed { n, name -> Key(name, group == n) { group = n } } }
                            Card {
                                Row(Modifier.fillMaxWidth()) {
                                    Text("Select Font", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Text("${Fonts.size} fonts", fontSize = 11.sp)
                                }
                                Fonts.indices.filter { group == 0 || Fonts[it].second == Groups[group] }.chunked(2).forEach { pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        pair.forEach { n ->
                                            val family = remember(n) { FontFamily(face(context, n)) }
                                            Box(
                                                Modifier.weight(1f).height(54.dp)
                                                    .then(if (words.look.font == n) Modifier.neuRaised(14.dp, NeuDepth.Button) else Modifier.neuInset(14.dp))
                                                    .clickable { words.look = words.look.copy(font = n) }
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) { Text("Ag  ${Fonts[n].first}", fontFamily = family, maxLines = 1, fontSize = 14.sp) }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        else -> Card {
                            Key(if (snap) "Snapping is on" else "Snapping is off", snap) { snap = !snap }
                            Text(if (layer == null) "Tap an overlay, then pick a place." else "Place the selected overlay")
                            val picture = layer?.let { it.picture ?: remember(it.look) { drawText(context, it.look) } }
                            val photo = base
                            if (layer != null && picture != null && photo != null) {
                                val halfW = layer.w / 2
                                val halfH = layer.w * photo.width * picture.height / picture.width / photo.height / 2
                                val arrows = listOf("\u2196", "\u2191", "\u2197", "\u2190", "\u25CF", "\u2192", "\u2199", "\u2193", "\u2198")
                                for (r in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    for (c in 0..2) {
                                        val tx = listOf(0.04f + halfW, 0.5f, 0.96f - halfW)[c]
                                        val ty = listOf(0.04f + halfH, 0.5f, 0.96f - halfH)[r]
                                        val here = abs(layer.x - tx) < 0.006f && abs(layer.y - ty) < 0.006f
                                        Box(
                                            Modifier.weight(1f).height(52.dp)
                                                .then(if (here) Modifier.neuInset(16.dp) else Modifier.neuRaised(16.dp, NeuDepth.Button))
                                                .clickable { layer.x = tx; layer.y = ty },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                arrows[r * 3 + c], fontSize = 22.sp,
                                                color = if (here) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                EditorToolBar(
                    listOf(
                        TabSpec("Media", Icons.Outlined.AddPhotoAlternate), TabSpec("Format", Icons.Outlined.TextFormat),
                        TabSpec("Fonts", Icons.Outlined.FontDownload), TabSpec("Snap", Icons.Outlined.GridOn)
                    ),
                    tab
                ) { tab = it }
            }
            SaveModeSheet(
                showSave, { showSave = false },
                if (originalType == resultType) null else "the result is a different kind of file from the original."
            ) { mode -> showSave = false; doSave(mode) }
        }
    }
}

/** The four alignment keys: a raised capsule slides to the chosen one. */
@SuppressLint("UseOfNonLambdaOffsetOverload")
@Composable
private fun AlignSwitch(selected: Int, onSelect: (Int) -> Unit) {
    val icons = listOf(
        Icons.AutoMirrored.Outlined.FormatAlignLeft, Icons.Outlined.FormatAlignCenter,
        Icons.AutoMirrored.Outlined.FormatAlignRight, Icons.Outlined.FormatAlignJustify
    )
    BoxWithConstraints(Modifier.fillMaxWidth().neuInset(18.dp).padding(4.dp)) {
        val slot = maxWidth / 4
        val x by animateDpAsState(slot * selected, spring(dampingRatio = 0.85f, stiffness = 340f), label = "alignSlide")
        Box(Modifier.offset(x = x).width(slot).height(40.dp).neuRaised(14.dp, NeuDepth.Button))
        Row {
            icons.forEachIndexed { n, icon ->
                Box(Modifier.weight(1f).height(40.dp).clickable { onSelect(n) }, contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(20.dp), tint = if (n == selected) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
internal fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().neuRaised(24.dp, NeuDepth.Card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content
    )
}

@Composable
private fun IconKey(icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp)
            .then(if (on) Modifier.neuRaised(12.dp, NeuDepth.Button).border(1.dp, MaterialTheme.gallerix.accent, RoundedCornerShape(12.dp)) else Modifier.neuInset(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(20.dp)) }
}

@Composable
internal fun Key(name: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.then(if (on) Modifier.neuRaised(999.dp, NeuDepth.Button) else Modifier.neuInset(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)
    ) { Text(name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun BigKey(title: String, hint: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.neuInset(18.dp).clickable(onClick = onClick).padding(14.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(hint, fontSize = 10.sp)
    }
}

@Composable
internal fun Pill(text: String, modifier: Modifier, onClick: () -> Unit) {
    Text(
        text,
        modifier.padding(6.dp).background(Color(0xCC111317), CircleShape).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun Chips(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}