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
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ChangeHistory
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignJustify
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.astrix.gallerix.R
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.ColorSelector
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.DragHandle
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorTabStrip
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuTextField
import com.astrix.gallerix.ui.components.ReorderableColumn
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
import com.astrix.gallerix.ui.video.ClipSound
import com.astrix.gallerix.ui.video.NormRect
import com.astrix.gallerix.ui.video.VideoEdits
import com.astrix.gallerix.ui.video.exportVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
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
    val ticked: Set<Int> = emptySet(),
    val outline: Float = 0f,          // 0 off, up to 1 for a thick outline
    val outlineColor: Int = android.graphics.Color.BLACK,
    val box: Boolean = false,         // a rounded box behind the text
    val boxColor: Int = 0xCC000000.toInt(),
    val shadow: Float = 0.25f,        // 0 off, up to 1 for a big shadow
    val bubble: Int = 0,              // 0 none, 1 speech, 2 round, 3 thought, 4 shout: the words sit in a speech bubble
    val tail: Int = 0,                // where the bubble points: 0 bottom left, 1 bottom right, 2 top left, 3 top right
    val bubbleColor: Int = android.graphics.Color.WHITE,
    val bubbleLine: Float = 0.42f,    // thickness of the bubble's outline (0 thin, 1 thick)
    val tailSize: Float = 0.5f        // length of the pointer (or of the spikes of a shout): 0 short, 1 long
)

private val OutlineSwatches = listOf(0xFF000000, 0xFFFFFFFF, 0xFFE53935, 0xFFFFD60A, 0xFF1E88E5).map { it.toInt() }
private val BoxSwatches = listOf(0xCC000000, 0xFF000000, 0xCCFFFFFF, 0xFFFFD60A, 0xFFE53935, 0xFF1E88E5).map { it.toInt() }
private val BarSwatches = listOf(0xFF000000, 0xFFFFFFFF, 0xFF6B7280, 0xFFE53935, 0xFFFFD60A, 0xFF1E88E5).map { it.toInt() }
private val BubbleSwatches = listOf(0xFFFFFFFF, 0xFFFFF59D, 0xFFF8BBD0, 0xFFB3E5FC, 0xFFC8E6C9, 0xFF000000).map { it.toInt() }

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
private data class ShapeLook(
    val type: Int,
    val color: Int,
    val width: Float,
    val filled: Boolean,
    val corner: Float = 0.4f,   // Rounded: how round the corners are (0 square, 1 as round as they can be)
    val dash: Int = 0,          // lines and outlines: 0 solid, 1 dashed, 2 dotted
    val points: Int = 5,        // Star: number of points (3 to 12)
    val inner: Float = 0.42f,   // Star: how deep the points are cut in (smaller is pointier)
    val head: Float = 1f        // Arrow: size of the head (0.5 to 2)
)

private val ShapeNames = listOf("Rectangle", "Rounded", "Ellipse", "Line", "Arrow", "Triangle", "Star")

private val ShapeIcons = listOf(
    Icons.Outlined.CropSquare, Icons.Outlined.RoundedCorner, Icons.Outlined.Circle, Icons.Outlined.Remove,
    Icons.Outlined.NorthEast, Icons.Outlined.ChangeHistory, Icons.Outlined.StarBorder
)

/** A shape as a picture 600 across; [ratio] is its height divided by its width. */
private fun drawShape(look: ShapeLook, ratio: Float): Bitmap {
    val w = 600
    val h = maxOf(2, (600 * ratio).toInt())
    val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = look.color; strokeWidth = look.width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        style = if (look.filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
    }
    val i = look.width / 2f + 1f
    val box = RectF(i, i, w - i, h - i)
    val mid = h / 2f
    // Dashes and dots (round dots come from very short dashes with round ends). The arrow head stays solid.
    val solid = Paint(paint)
    if (look.dash != 0 && (!look.filled || look.type == 3 || look.type == 4)) {
        val unit = max(2f, look.width)
        paint.pathEffect = android.graphics.DashPathEffect(
            if (look.dash == 1) floatArrayOf(unit * 3f, unit * 2f) else floatArrayOf(0.01f, unit * 2.2f), 0f
        )
    }
    when (look.type) {
        0 -> c.drawRect(box, paint)
        1 -> {
            val radius = look.corner * min(box.width(), box.height()) / 2f
            c.drawRoundRect(box, radius, radius, paint)
        }
        2 -> c.drawOval(box, paint)
        3 -> c.drawLine(box.left, mid, box.right, mid, paint)
        4 -> {
            val head = (minOf(h * 0.45f, w * 0.2f) * look.head).coerceAtMost(max(2f, (mid - i) / 0.7f))
            c.drawLine(box.left, mid, box.right, mid, paint)
            c.drawLine(box.right, mid, box.right - head, mid - head * 0.7f, solid)
            c.drawLine(box.right, mid, box.right - head, mid + head * 0.7f, solid)
        }
        5 -> c.drawPath(android.graphics.Path().apply {
            moveTo(w / 2f, box.top); lineTo(box.right, box.bottom); lineTo(box.left, box.bottom); close()
        }, paint)
        else -> c.drawPath(android.graphics.Path().apply {
            for (k in 0 until look.points * 2) {
                val angle = -Math.PI / 2 + k * Math.PI / look.points
                val radius = if (k % 2 == 0) 1f else look.inner
                val px = (w / 2f + cos(angle) * box.width() / 2 * radius).toFloat()
                val py = (mid + sin(angle) * box.height() / 2 * radius).toFloat()
                if (k == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }, paint)
    }
    return bmp
}

/** A censor bar as a picture 600 across (like [drawShape]), so rounded corners stay round when the bar is stretched. */
private fun drawBar(color: Int, corner: Float, ratio: Float): Bitmap {
    val w = 600
    val h = maxOf(2, (600 * ratio).toInt())
    val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val radius = corner * min(w, h) / 2f
    Canvas(bmp).drawRoundRect(
        RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    )
    return bmp
}

/**
 * Pixelates or blurs the part of [src] that a censor box covers. The box is centred at (cx, cy) as fractions of the
 * picture, [wFrac] wide, and [ratio] tall (height divided by width). kind 2 is pixelate and 3 is blur.
 * [strength] (0 to 1): the size of the blocks, or how heavy the blur is. [corner] (0 to 1): how round the corners of the
 * box are. The middle of both is what the box always did before these settings existed.
 */
private fun regionEffect(src: Bitmap, cx: Float, cy: Float, wFrac: Float, ratio: Float, kind: Int, strength: Float, corner: Float): Bitmap {
    val pw = (wFrac * src.width).roundToInt().coerceAtLeast(2)
    val ph = (pw * ratio).roundToInt().coerceAtLeast(2)
    val left = (cx * src.width - pw / 2f).roundToInt()
    val top = (cy * src.height - ph / 2f).roundToInt()
    val out = createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
    val l = max(0, left); val t = max(0, top); val r = min(src.width, left + pw); val b = min(src.height, top + ph)
    if (r - l < 2 || b - t < 2) return out
    val crop = Bitmap.createBitmap(src, l, t, r - l, b - t)
    val changed = if (kind == 2) {
        // strength 0: fine blocks (about 40 across the box). 1: big blocks (about 6 across). Never smaller than a few pixels,
        // so a face stays hidden.
        val across = (40f - 34f * strength).coerceAtLeast(4f)
        val cell = max((3 + 6 * strength).roundToInt(), (pw / across).roundToInt())
        val small = crop.scale(max(1, crop.width / cell), max(1, crop.height / cell), true)
        small.scale(crop.width, crop.height, false)
    } else {
        // strength 0: the box is shrunk 2 times and enlarged again (a soft blur). 1: shrunk 32 times (very heavy).
        var factor = 2.0.pow((1f + 4f * strength).toDouble()).toFloat()
        var soft = crop
        while (factor >= 2f) {
            soft = soft.scale(max(1, soft.width / 2), max(1, soft.height / 2), true)
            factor /= 2f
        }
        if (factor > 1.05f) {
            soft = soft.scale(max(1, (soft.width / factor).roundToInt()), max(1, (soft.height / factor).roundToInt()), true)
        }
        soft.scale(crop.width, crop.height, true)
    }
    Canvas(out).drawBitmap(changed, (l - left).toFloat(), (t - top).toFloat(), null)
    if (corner > 0.01f) {
        // round the corners: keep only what is inside a rounded box
        val radius = corner * min(pw, ph) / 2f
        val mask = createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        Canvas(mask).drawRoundRect(
            RectF(0f, 0f, pw.toFloat(), ph.toFloat()), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        )
        Canvas(out).drawBitmap(
            mask, 0f, 0f,
            Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        )
        mask.recycle()
    }
    return out
}

private class Layer(
    val id: Long, picture0: Bitmap?, look: TextLook, x0: Float, y0: Float, w0: Float,
    /** Set for a moving (GIF) overlay; [picture] is then its first frame. */
    val gif: LoadedGif? = null
) {
    /** The picture of an image, shape, drawing or censor box; null for text */
    var picture by mutableStateOf(picture0)
    var alpha by mutableFloatStateOf(1f)
    var rot by mutableFloatStateOf(0f)
    var shape by mutableStateOf<ShapeLook?>(null)
    /** 0 none, 1 black bar, 2 pixelate, 3 blur */
    var fx by mutableIntStateOf(0)
    var ratio by mutableFloatStateOf(0.5f)
    /** Censor box settings: strength of pixelate or blur (0 to 1), roundness of the corners (0 to 1), colour of a bar */
    var fxStrength by mutableFloatStateOf(0.5f)
    var fxCorner by mutableFloatStateOf(0f)
    var fxColor by mutableIntStateOf(android.graphics.Color.BLACK)
    /** The overlay shows from startMs to endMs of the clip (endMs = Long.MAX_VALUE means to the end) */
    var startMs by mutableLongStateOf(0L)
    var endMs by mutableLongStateOf(Long.MAX_VALUE)
    /** For a video clip: where it came from, so its sound can be heard in the preview and saved into the video. */
    var clipUri by mutableStateOf<Uri?>(null)
    var clipHasAudio by mutableStateOf(false)
    var clipSound by mutableStateOf(false)
    var clipVolume by mutableFloatStateOf(1f)
    fun refresh() {
        val s = shape
        picture = when {
            s != null -> drawShape(s, ratio)
            fx == 1 -> drawBar(fxColor, fxCorner, ratio)
            fx >= 2 -> createBitmap(16, maxOf(1, (16 * ratio).toInt()), Bitmap.Config.ARGB_8888)
            else -> picture
        }
    }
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
private fun drawText(context: Context, look: TextLook): Bitmap {
    val shadowRadius = 2f + 22f * look.shadow
    val shadowColor = android.graphics.Color.argb((60 + 150 * look.shadow).toInt(), 0, 0, 0)
    val strokeWidth = 4f + 22f * look.outline
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 96f
        color = look.color
        val style = when {
            look.bold && look.italic -> Typeface.BOLD_ITALIC
            look.bold -> Typeface.BOLD
            look.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        typeface = Typeface.create(face(context, look.font), style)
        isUnderlineText = look.underline
        // the shadow sits under the outline when there is one, otherwise under the letters
        if (look.shadow > 0f && look.outline == 0f) setShadowLayer(shadowRadius, 0f, shadowRadius / 3f, shadowColor)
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
    fun build(p: TextPaint) = StaticLayout.Builder.obtain(out, 0, out.length, p, width)
        .setAlignment(alignment)
        .setJustificationMode(if (look.align == 3) android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD else android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE)
        .build()
    val layout = build(paint)
    val outlineLayout = if (look.outline <= 0f) null else build(TextPaint(paint).apply {
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        strokeJoin = Paint.Join.ROUND
        color = look.outlineColor
        clearShadowLayer()
        if (look.shadow > 0f) setShadowLayer(shadowRadius, 0f, shadowRadius / 3f, shadowColor)
    })
    if (look.bubble != 0) return drawBubble(look, layout, outlineLayout, width)
    val room = (12f + (if (look.outline > 0f) strokeWidth else 0f) + (if (look.shadow > 0f) shadowRadius else 0f)).toInt()
    val boxPad = if (look.box) 22 else 0
    val margin = room + boxPad
    val bitmap = createBitmap(width + 2 * margin, layout.height + 2 * margin, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        if (look.box) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.boxColor }
            drawRoundRect(RectF(room.toFloat(), room.toFloat(), (margin + width + boxPad).toFloat(), (margin + layout.height + boxPad).toFloat()), 26f, 26f, fill)
        }
        translate(margin.toFloat(), margin.toFloat())
        outlineLayout?.draw(this)
        layout.draw(this)
    }
    return bitmap
}

/** The look a new speech bubble starts with: black words on white, in a comic-style font. */
private fun bubbleLook(kind: Int): TextLook = TextLook(
    text = when (kind) { 4 -> "WOW!"; 3 -> "Hmm..."; else -> "Hello!" },
    font = Fonts.indexOfFirst { it.first == if (kind == 4) "Bangers" else "PatrickHand" }.coerceAtLeast(0),
    color = android.graphics.Color.BLACK,
    bold = kind != 4,
    shadow = 0f,
    bubble = kind
)

/**
 * The words inside a speech bubble: kind 1 is a rounded box with a pointer, 2 an oval with a pointer,
 * 3 a thought cloud with small circles, 4 a spiky shout. [look].tail says which corner it points to.
 * The same picture is used on screen and in the saved file, like all text.
 */
private fun drawBubble(look: TextLook, layout: StaticLayout, outlineLayout: StaticLayout?, width: Int): Bitmap {
    val kind = look.bubble
    val k = when (kind) { 2, 3 -> 1.3f; 4 -> 1.4f; else -> 1f }
    val padX = if (kind == 4) 60f else 52f
    val padY = if (kind == 4) 44f else 38f
    val bodyW = (width + 2 * padX) * k
    val bodyH = (layout.height + 2 * padY) * k
    val reach = 0.5f + look.tailSize
    val spike = if (kind == 4) 46f * reach else 0f
    val tailLen = (if (kind == 3) 130f else 78f) * reach
    val pointsDown = look.tail < 2
    val stroke = 4f + 24f * look.bubbleLine
    val margin = stroke + 10f + spike
    val extraTop = if (kind in 1..3 && !pointsDown) tailLen else 0f
    val extraBottom = if (kind in 1..3 && pointsDown) tailLen else 0f
    val bmp = createBitmap((bodyW + 2 * margin).toInt(), (bodyH + 2 * margin + extraTop + extraBottom).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val top = margin + extraTop
    val right = margin + bodyW
    val bottom = top + bodyH
    val cx = (margin + right) / 2f
    val cy = (top + bottom) / 2f
    val onRight = look.tail % 2 == 1
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.bubbleColor; style = Paint.Style.FILL }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK; style = Paint.Style.STROKE; strokeWidth = stroke
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    val body = android.graphics.Path()
    val tail = android.graphics.Path()
    val dots = ArrayList<Triple<Float, Float, Float>>()
    when (kind) {
        1 -> {
            body.addRoundRect(RectF(margin, top, right, bottom), 52f, 52f, android.graphics.Path.Direction.CW)
            val edge = if (pointsDown) bottom else top
            val out = if (pointsDown) 1f else -1f
            val b1 = if (onRight) right - 56f - 64f else margin + 56f
            tail.moveTo(b1, edge - out * 8f)
            tail.lineTo(if (onRight) right - 20f else margin + 20f, edge + out * tailLen)
            tail.lineTo(b1 + 64f, edge - out * 8f)
            tail.close()
        }
        2, 3 -> {
            body.addOval(RectF(margin, top, right, bottom), android.graphics.Path.Direction.CW)
            val a = bodyW / 2f
            val b = bodyH / 2f
            // angles measured clockwise from the right, with down as positive
            val (t1, t2) = when (look.tail) { 0 -> 105f to 135f; 1 -> 45f to 75f; 2 -> 225f to 255f; else -> 285f to 315f }
            val tm = Math.toRadians(((t1 + t2) / 2f).toDouble()).toFloat()
            if (kind == 2) {
                val r1 = Math.toRadians(t1.toDouble()).toFloat()
                val r2 = Math.toRadians(t2.toDouble()).toFloat()
                tail.moveTo(cx + a * 0.97f * cos(r1), cy + b * 0.97f * sin(r1))
                tail.lineTo(cx + (a + tailLen) * cos(tm), cy + (b + tailLen) * sin(tm))
                tail.lineTo(cx + a * 0.97f * cos(r2), cy + b * 0.97f * sin(r2))
                tail.close()
            } else {
                // three little circles, smaller and smaller, leading away from the cloud
                listOf(34f to 24f, 84f to 16f, 124f to 10f).forEach { (away0, radius) ->
                    val away = away0 * reach
                    dots.add(Triple(cx + (a + away * 0.6f) * cos(tm), cy + (b + away) * sin(tm), radius))
                }
            }
        }
        else -> {
            val outerA = bodyW / 2f + spike
            val outerB = bodyH / 2f + spike
            val points = 18
            for (n in 0 until points * 2) {
                val angle = Math.PI * n / points
                val ra = if (n % 2 == 0) outerA else bodyW / 2f - 4f
                val rb = if (n % 2 == 0) outerB else bodyH / 2f - 4f
                val px = cx + ra * cos(angle).toFloat()
                val py = cy + rb * sin(angle).toFloat()
                if (n == 0) body.moveTo(px, py) else body.lineTo(px, py)
            }
            body.close()
        }
    }
    // outline first, then the fill on top: the fill hides the line where the pointer joins the box
    c.drawPath(body, line)
    if (!tail.isEmpty) c.drawPath(tail, line)
    dots.forEach { (x, y, r) -> c.drawCircle(x, y, r, line) }
    c.drawPath(body, fill)
    if (!tail.isEmpty) c.drawPath(tail, fill)
    dots.forEach { (x, y, r) -> c.drawCircle(x, y, r, fill) }
    c.withTranslation(cx - width / 2f, cy - layout.height / 2f) {
        outlineLayout?.draw(this)
        layout.draw(this)
    }
    return bmp
}

// ---------------------------------------------------------------- emoji and stickers

private val EmojiGroups = listOf(
    "Faces" to listOf("\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0D", "\uD83D\uDE0E", "\uD83E\uDD73", "\uD83D\uDE2D", "\uD83D\uDE21", "\uD83E\uDD14", "\uD83D\uDE34", "\uD83E\uDD29", "\uD83D\uDE07", "\uD83D\uDE09", "\uD83D\uDE31", "\uD83E\uDD7A", "\uD83E\uDD17", "\uD83D\uDE0F", "\uD83E\uDD2A", "\uD83D\uDE18"),
    "Hands" to listOf("\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4F", "\uD83D\uDE4C", "\uD83D\uDE4F", "\uD83D\uDCAA", "\u270C\uFE0F", "\uD83D\uDC4C", "\uD83E\uDD1E", "\uD83D\uDC4B", "\uD83E\uDD1D", "\uD83D\uDC40"),
    "Hearts" to listOf("\u2764\uFE0F", "\uD83E\uDDE1", "\uD83D\uDC9B", "\uD83D\uDC9A", "\uD83D\uDC99", "\uD83D\uDC9C", "\uD83D\uDDA4", "\uD83D\uDC94", "\uD83D\uDC95", "\uD83D\uDC96", "\u2728", "\u2B50", "\uD83C\uDF1F", "\uD83D\uDCAB", "\uD83D\uDD25", "\uD83D\uDCAF"),
    "Nature" to listOf("\uD83C\uDF38", "\uD83C\uDF39", "\uD83C\uDF3B", "\uD83C\uDF08", "\u2600\uFE0F", "\uD83C\uDF19", "\u2601\uFE0F", "\u26A1", "\uD83D\uDC36", "\uD83D\uDC31", "\uD83D\uDC3C", "\uD83E\uDD84", "\uD83D\uDC22", "\uD83E\uDD8B", "\uD83D\uDC1D", "\uD83D\uDC25"),
    "Food" to listOf("\uD83C\uDF55", "\uD83C\uDF54", "\uD83C\uDF5F", "\uD83C\uDF69", "\uD83C\uDF66", "\uD83C\uDF82", "\uD83C\uDF53", "\uD83C\uDF49", "\uD83C\uDF7A", "\u2615", "\uD83C\uDF77", "\uD83E\uDD51"),
    "Fun" to listOf("\uD83C\uDF89", "\uD83C\uDF88", "\uD83C\uDF81", "\uD83C\uDFB5", "\uD83C\uDFB6", "\uD83C\uDFC6", "\uD83D\uDC51", "\uD83D\uDC8E", "\uD83D\uDCF7", "\u2708\uFE0F", "\uD83D\uDE97", "\u26BD", "\uD83C\uDFAE", "\uD83C\uDF34"),
    "Signs" to listOf("\u2705", "\u274C", "\u2753", "\u2757", "\u26A0\uFE0F", "\u27A1\uFE0F", "\u2B06\uFE0F", "\uD83D\uDCA1", "\uD83D\uDCCD", "\uD83D\uDCAC", "\uD83D\uDD14", "\uD83D\uDEAB")
)

/** An emoji as a picture, drawn with the phone's own emoji font. */
private fun drawEmoji(emoji: String): Bitmap {
    val size = 360
    val bmp = createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 250f; textAlign = Paint.Align.CENTER }
    val fm = paint.fontMetrics
    Canvas(bmp).drawText(emoji, size / 2f, size / 2f - (fm.ascent + fm.descent) / 2f, paint)
    return bmp
}

private const val StickerCount = 15

/** One of the ready-made stickers, drawn in code: a white edge round a coloured shape, like a real sticker. [px] is the size. */
private fun drawSticker(kind: Int, px: Int): Bitmap {
    val bmp = createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.scale(px / 400f, px / 400f)
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 30f
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    fun solid(col: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.FILL }
    fun pen(col: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = col; style = Paint.Style.STROKE; strokeWidth = w; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    fun sticker(path: android.graphics.Path, col: Int) { c.drawPath(path, edge); c.drawPath(path, solid(col)) }
    fun burst(points: Int, outer: Float, inner: Float): android.graphics.Path = android.graphics.Path().apply {
        for (n in 0 until points * 2) {
            val angle = -Math.PI / 2 + Math.PI * n / points
            val r = if (n % 2 == 0) outer else inner
            val x = 200f + r * cos(angle).toFloat()
            val y = 200f + r * sin(angle).toFloat()
            if (n == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    fun label(text: String, size: Float, y: Float, col: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = col; textSize = size; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        c.drawText(text, 200f, y, p)
    }
    val path = android.graphics.Path()
    when (kind) {
        0 -> { // heart
            path.moveTo(200f, 352f)
            path.cubicTo(60f, 262f, 36f, 150f, 108f, 104f)
            path.cubicTo(160f, 72f, 200f, 108f, 200f, 152f)
            path.cubicTo(200f, 108f, 240f, 72f, 292f, 104f)
            path.cubicTo(364f, 150f, 340f, 262f, 200f, 352f)
            path.close()
            sticker(path, 0xFFE53935.toInt())
            c.drawArc(RectF(90f, 112f, 150f, 172f), 200f, 70f, false, pen(0x99FFFFFF.toInt(), 14f))
        }
        1 -> { // star
            for (n in 0 until 10) {
                val angle = -Math.PI / 2 + Math.PI * n / 5
                val r = if (n % 2 == 0) 160f else 68f
                val x = 200f + r * cos(angle).toFloat()
                val y = 212f + r * sin(angle).toFloat()
                if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            sticker(path, 0xFFFFC107.toInt())
        }
        2 -> { // sparkle
            path.moveTo(200f, 36f)
            path.quadTo(214f, 186f, 364f, 200f)
            path.quadTo(214f, 214f, 200f, 364f)
            path.quadTo(186f, 214f, 36f, 200f)
            path.quadTo(186f, 186f, 200f, 36f)
            path.close()
            sticker(path, 0xFFFFEE58.toInt())
        }
        3 -> { // tick
            path.addCircle(200f, 200f, 150f, android.graphics.Path.Direction.CW)
            sticker(path, 0xFF43A047.toInt())
            val tick = android.graphics.Path().apply { moveTo(128f, 204f); lineTo(180f, 256f); lineTo(280f, 148f) }
            c.drawPath(tick, pen(android.graphics.Color.WHITE, 40f))
        }
        4 -> { // cross
            path.addCircle(200f, 200f, 150f, android.graphics.Path.Direction.CW)
            sticker(path, 0xFFE53935.toInt())
            val x = android.graphics.Path().apply { moveTo(140f, 140f); lineTo(260f, 260f); moveTo(260f, 140f); lineTo(140f, 260f) }
            c.drawPath(x, pen(android.graphics.Color.WHITE, 40f))
        }
        5 -> { // lightning
            path.moveTo(244f, 30f); path.lineTo(100f, 218f); path.lineTo(186f, 218f); path.lineTo(150f, 372f)
            path.lineTo(306f, 148f); path.lineTo(216f, 148f); path.lineTo(272f, 30f); path.close()
            sticker(path, 0xFFFFD600.toInt())
        }
        6 -> { // sun
            val rays = android.graphics.Path()
            for (n in 0 until 12) {
                val angle = Math.PI * 2 * n / 12
                rays.moveTo(200f + 112f * cos(angle).toFloat(), 200f + 112f * sin(angle).toFloat())
                rays.lineTo(200f + 168f * cos(angle).toFloat(), 200f + 168f * sin(angle).toFloat())
            }
            c.drawPath(rays, pen(android.graphics.Color.WHITE, 52f))
            c.drawPath(rays, pen(0xFFFFB300.toInt(), 22f))
            path.addCircle(200f, 200f, 88f, android.graphics.Path.Direction.CW)
            sticker(path, 0xFFFFB300.toInt())
        }
        7 -> { // cloud
            path.addCircle(140f, 236f, 66f, android.graphics.Path.Direction.CW)
            path.addCircle(215f, 190f, 86f, android.graphics.Path.Direction.CW)
            path.addCircle(293f, 236f, 62f, android.graphics.Path.Direction.CW)
            path.addRoundRect(RectF(100f, 236f, 330f, 298f), 31f, 31f, android.graphics.Path.Direction.CW)
            sticker(path, 0xFFB3E5FC.toInt())
        }
        8 -> { // crown
            path.moveTo(66f, 304f); path.lineTo(48f, 118f); path.lineTo(142f, 204f); path.lineTo(200f, 84f)
            path.lineTo(258f, 204f); path.lineTo(352f, 118f); path.lineTo(334f, 304f); path.close()
            path.addRoundRect(RectF(66f, 296f, 334f, 344f), 14f, 14f, android.graphics.Path.Direction.CW)
            sticker(path, 0xFFFFC107.toInt())
            c.drawCircle(200f, 250f, 20f, solid(0xFFE53935.toInt()))
            c.drawCircle(130f, 262f, 14f, solid(0xFF1E88E5.toInt()))
            c.drawCircle(270f, 262f, 14f, solid(0xFF43A047.toInt()))
        }
        9 -> { // flame
            path.moveTo(200f, 372f)
            path.cubicTo(60f, 372f, 56f, 250f, 122f, 168f)
            path.cubicTo(130f, 208f, 160f, 222f, 172f, 200f)
            path.cubicTo(150f, 120f, 200f, 70f, 232f, 28f)
            path.cubicTo(244f, 112f, 342f, 170f, 322f, 272f)
            path.cubicTo(312f, 340f, 262f, 372f, 200f, 372f)
            path.close()
            sticker(path, 0xFFFF6D00.toInt())
            val inner = android.graphics.Path().apply {
                moveTo(200f, 360f)
                cubicTo(140f, 360f, 128f, 300f, 172f, 258f)
                cubicTo(188f, 288f, 226f, 282f, 232f, 232f)
                cubicTo(284f, 272f, 282f, 360f, 200f, 360f)
                close()
            }
            c.drawPath(inner, solid(0xFFFFD54F.toInt()))
        }
        10 -> { // WOW
            sticker(burst(16, 180f, 128f), 0xFFE53935.toInt())
            label("WOW!", 92f, 232f, android.graphics.Color.WHITE)
        }
        11 -> { // NEW
            sticker(burst(14, 180f, 132f), 0xFF1E88E5.toInt())
            label("NEW", 96f, 234f, android.graphics.Color.WHITE)
        }
        12 -> { // SALE
            path.addRoundRect(RectF(36f, 132f, 364f, 268f), 36f, 36f, android.graphics.Path.Direction.CW)
            sticker(path, 0xFFD32F2F.toInt())
            label("SALE", 100f, 234f, android.graphics.Color.WHITE)
        }
        13 -> { // map pin
            path.addCircle(200f, 150f, 112f, android.graphics.Path.Direction.CW)
            path.moveTo(104f, 206f); path.lineTo(296f, 206f); path.lineTo(200f, 376f); path.close()
            sticker(path, 0xFFE53935.toInt())
            c.drawCircle(200f, 150f, 44f, solid(android.graphics.Color.WHITE))
        }
        else -> { // tape
            path.moveTo(36f, 164f)
            var y = 164f
            var inward = true
            while (y < 244f) { y += 16f; path.lineTo(if (inward) 56f else 36f, y); inward = !inward }
            path.lineTo(364f, 244f)
            while (y > 164f) { y -= 16f; path.lineTo(if (inward) 344f else 364f, y); inward = !inward }
            path.close()
            c.drawPath(path, solid(0xB3FFE082.toInt()))
            c.drawPath(path, pen(0x66FFB300, 4f))
        }
    }
    return bmp
}

/** What "Copy style" holds: the look of a text, the look of a shape, and the opacity. */
private data class StyleClip(
    val isText: Boolean, val look: TextLook, val shape: ShapeLook?, val alpha: Float,
    val fx: Int = 0, val fxStrength: Float = 0.5f, val fxCorner: Float = 0f, val fxColor: Int = android.graphics.Color.BLACK
)

/**
 * Gives [target] the copied style. Text takes text style (font, colour, outline, shadow, box, bubble), a shape takes
 * colour, line weight and fill, text and shapes also swap their colour, and everything takes the opacity.
 * Returns false when only the opacity could be used.
 */
private fun pasteStyle(target: Layer, clip: StyleClip): Boolean {
    var changed = false
    val own = target.shape
    val copied = clip.shape
    when {
        target.fx != 0 && clip.fx != 0 -> {
            // censor boxes: the roundness always, the strength between boxes of the same kind, the colour between bars
            target.fxCorner = clip.fxCorner
            if (target.fx == clip.fx && target.fx != 1) target.fxStrength = clip.fxStrength
            if (target.fx == 1 && clip.fx == 1) target.fxColor = clip.fxColor
            target.refresh()
            changed = true
        }
        target.picture == null && clip.isText -> {
            val c = clip.look
            target.look = target.look.copy(
                font = c.font, color = c.color, bold = c.bold, italic = c.italic, underline = c.underline, strike = c.strike,
                align = c.align, outline = c.outline, outlineColor = c.outlineColor, box = c.box, boxColor = c.boxColor,
                shadow = c.shadow, bubble = c.bubble, tail = c.tail, bubbleColor = c.bubbleColor,
                bubbleLine = c.bubbleLine, tailSize = c.tailSize
            )
            changed = true
        }
        target.picture == null && copied != null -> {
            target.look = target.look.copy(color = copied.color)
            changed = true
        }
        own != null && copied != null -> {
            val base = own.copy(color = copied.color, width = copied.width, filled = copied.filled && own.type != 3 && own.type != 4, dash = copied.dash)
            // the settings of one kind of shape only go to the same kind
            target.shape = if (own.type == copied.type) base.copy(corner = copied.corner, points = copied.points, inner = copied.inner, head = copied.head) else base
            target.refresh()
            changed = true
        }
        own != null && clip.isText -> {
            target.shape = own.copy(color = clip.look.color)
            target.refresh()
            changed = true
        }
    }
    target.alpha = clip.alpha
    return changed
}

@Composable
private fun Swatches(colors: List<Int>, current: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { c ->
            Box(
                Modifier.size(30.dp).background(Color(c), CircleShape)
                    .border(
                        if (c == current) 3.dp else 1.dp,
                        if (c == current) MaterialTheme.gallerix.accent else Color(0x55FFFFFF), CircleShape
                    )
                    .clickable { onPick(c) }
            )
        }
    }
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

/** Everything about one overlay at one moment, so a step can be undone and redone. */
private data class LayerState(
    val id: Long, val picture: Bitmap?, val look: TextLook, val x: Float, val y: Float, val w: Float, val gif: LoadedGif?,
    val alpha: Float, val rot: Float, val shape: ShapeLook?, val fx: Int, val ratio: Float,
    val startMs: Long, val endMs: Long,
    val clipUri: Uri?, val clipHasAudio: Boolean, val clipSound: Boolean, val clipVolume: Float,
    val fxStrength: Float, val fxCorner: Float, val fxColor: Int
)

private fun Layer.snapshot() = LayerState(
    id, picture, look, x, y, w, gif, alpha, rot, shape, fx, ratio, startMs, endMs, clipUri, clipHasAudio, clipSound, clipVolume,
    fxStrength, fxCorner, fxColor
)

private fun LayerState.toLayer() = Layer(id, picture, look, x, y, w, gif).also {
    it.alpha = alpha; it.rot = rot; it.shape = shape; it.fx = fx; it.ratio = ratio; it.startMs = startMs; it.endMs = endMs
    it.clipUri = clipUri; it.clipHasAudio = clipHasAudio; it.clipSound = clipSound; it.clipVolume = clipVolume
    it.fxStrength = fxStrength; it.fxCorner = fxCorner; it.fxColor = fxColor
}

/** [target] is the picture being drawn on; pixelate and blur boxes read it, so they only work when it is given. */
private fun drawLayers(context: Context, canvas: Canvas, w: Int, h: Int, layers: List<Layer>, timeMs: Long = 0L, target: Bitmap? = null, ignoreTiming: Boolean = false) {
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    layers.forEach {
        if (!ignoreTiming && (timeMs < it.startMs || timeMs > it.endMs)) return@forEach
        val picture = (if (it.fx >= 2) target?.let { t -> regionEffect(t, it.x, it.y, it.w, it.ratio, it.fx, it.fxStrength, it.fxCorner) }
        else it.frameAt(timeMs) ?: drawText(context, it.look)) ?: return@forEach
        val pw = it.w * w
        val ph = pw * picture.height / picture.width
        val left = it.x * w - pw / 2
        val top = it.y * h - ph / 2
        paint.alpha = (it.alpha * 255).roundToInt()
        canvas.withRotation(it.rot, it.x * w, it.y * h) {
            drawBitmap(picture, null, RectF(left, top, left + pw, top + ph), paint)
        }
    }
}

internal fun loadFrame(context: Context, uri: Uri): Bitmap? {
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

/** A video clip becomes a moving overlay: up to 80 small pictures, 8 a second (the first 10 seconds). Its sound is kept separately (see [clipHasAudio]). */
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

/** True when the video has a sound track. */
private fun clipHasAudio(context: Context, uri: Uri): Boolean {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
    } catch (_: Exception) {
        false
    } finally {
        r.release()
    }
}

internal fun lengthMs(context: Context, uri: Uri): Long {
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

@OptIn(UnstableApi::class)
private suspend fun save(context: Context, item: GalleryItem, layers: List<Layer>, note: (String) -> Unit = {}): Uri? {
    if (item.isVideo) {
        val frame = loadFrame(context, item.uri) ?: return null
        val overlay = createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
        frame.recycle()
        drawLayers(context, Canvas(overlay), overlay.width, overlay.height, layers)
        val length = lengthMs(context, item.uri)
        if (length <= 0) return null
        val timed = layers.any { it.gif != null || it.startMs > 0L || it.endMs != Long.MAX_VALUE }
        val still = if (timed) null else BitmapOverlay.createStaticBitmapOverlay(overlay)
        // a moving overlay gets a new picture only when one of its frames changes
        val live = object : BitmapOverlay() {
            var key = ""
            var shown: Bitmap? = null
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                val ms = presentationTimeUs / 1000
                val now = layers.joinToString(",") { "${it.frameIndex(ms)}${if (ms in it.startMs..it.endMs) "v" else "h"}" }
                shown?.let { if (now == key) return it }
                val next = createBitmap(overlay.width, overlay.height, Bitmap.Config.ARGB_8888)
                drawLayers(context, Canvas(next), next.width, next.height, layers, ms)
                key = now
                shown = next
                return next
            }
        }
        val effect = OverlayEffect(listOf<TextureOverlay>(still ?: live))
        val edits = VideoEdits(0, length, length, 0, NormRect.Full, false, 1f)
        // The sound of video clips: each one starts when its overlay appears and repeats while the overlay loops
        val sounds = layers.mapNotNull { l ->
            val clip = l.clipUri
            val window = min(l.endMs, length) - l.startMs
            if (clip == null || !l.clipSound || !l.clipHasAudio || l.clipVolume < 0.01f || l.total <= 0L || window < 100L) null
            else ClipSound(clip, l.startMs, window, l.total, l.clipVolume.coerceIn(0f, 1f))
        }
        val made = exportVideo(context, item.uri, edits, listOf(effect), sounds)
        if (made == null && sounds.isNotEmpty()) {
            // adding the clip sound did not work on this phone: save the video without it rather than lose the work
            val plain = exportVideo(context, item.uri, edits, listOf(effect))
            if (plain != null) note("Saved, but the sound of the clips could not be added.")
            return plain
        }
        return made
    }
    if (item.isGif) {
        val gif = GifFiles.load(context, item.uri) ?: return null
        val starts = GifOps.starts(gif.delays)
        gif.frames.forEachIndexed { n, frame -> drawLayers(context, Canvas(frame), frame.width, frame.height, layers, starts[n], frame) }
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
            drawLayers(context, Canvas(frame), frame.width, frame.height, layers, n * 100L, frame)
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
    drawLayers(context, Canvas(base), base.width, base.height, layers, 0L, base, true)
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
    // The sound of video clips plays along while a video is previewed: one small player for each clip that has sound
    val clipPlayers = remember { HashMap<Long, ExoPlayer>() }
    DisposableEffect(Unit) { onDispose { clipPlayers.values.forEach { it.release() }; clipPlayers.clear() } }
    LaunchedEffect(playing, posMs, layers.size) {
        val wanted = HashSet<Long>()
        layers.forEach { l ->
            val clip = l.clipUri ?: return@forEach
            if (!item.isVideo || !l.clipSound || !l.clipHasAudio || l.total <= 0L) return@forEach
            wanted.add(l.id)
            val inWindow = playing && posMs >= l.startMs && posMs <= minOf(l.endMs, durMs)
            val existing = clipPlayers[l.id]
            if (!inWindow) {
                existing?.pause()
                return@forEach
            }
            val exo = existing ?: ExoPlayer.Builder(context).build().apply {
                setMediaItem(
                    MediaItem.Builder().setUri(clip)
                        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(l.total).build())
                        .build()
                )
                repeatMode = Player.REPEAT_MODE_ALL
                prepare()
            }.also { clipPlayers[l.id] = it }
            exo.volume = l.clipVolume.coerceIn(0f, 1f)
            val want = (posMs - l.startMs) % l.total
            if (!exo.playWhenReady) {
                exo.seekTo(want)
                exo.playWhenReady = true
            } else if (exo.playbackState == Player.STATE_READY) {
                val gap = abs(exo.currentPosition - want)
                if (gap > 500L && gap < l.total - 500L) exo.seekTo(want)
            }
        }
        // clips that were deleted or switched off
        clipPlayers.keys.filter { it !in wanted }.forEach { clipPlayers.remove(it)?.release() }
    }
    // History: every change that settles for a moment is one step. A drag or a burst of typing counts as one.
    val undoStack = remember { mutableStateListOf<List<LayerState>>() }
    val redoStack = remember { mutableStateListOf<List<LayerState>>() }
    var applying by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        var last = layers.map { it.snapshot() }
        snapshotFlow { layers.map { it.snapshot() } }.collectLatest { now ->
            delay(350.milliseconds)
            if (now != last) {
                if (!applying) { undoStack.add(last); redoStack.clear() }
                applying = false
                last = now
            }
        }
    }
    fun restore(state: List<LayerState>) {
        applying = true
        layers.clear()
        layers.addAll(state.map { it.toLayer() })
        selected = null
    }
    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(layers.map { it.snapshot() })
        restore(undoStack.removeAt(undoStack.lastIndex))
    }
    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(layers.map { it.snapshot() })
        restore(redoStack.removeAt(redoStack.lastIndex))
    }
    BackHandler(enabled = layers.isNotEmpty()) { confirmClose = true }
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
            var note: String? = null
            val copy = withContext(Dispatchers.IO) { save(context, item, layers.toList()) { note = it } }
            saving = false
            note?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            when {
                copy == null -> Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                mode == SaveMode.COPY -> { Toast.makeText(context, "Saved a copy", Toast.LENGTH_SHORT).show(); onClose() }
                else -> replacer(item.uri, copy) { if (it) onClose() }
            }
        }
    }
    var group by remember { mutableIntStateOf(0) }
    var nextId by remember { mutableLongStateOf(0L) }
    var emojiGroup by remember { mutableIntStateOf(0) }
    var styleClip by remember { mutableStateOf<StyleClip?>(null) }
    // the options panel: its scroll state and where it is on the screen (the Layers list scrolls it while a row is dragged)
    val panelScroll = rememberScrollState()
    val panelBounds = remember { floatArrayOf(0f, Float.MAX_VALUE) }

    var ink by remember { mutableIntStateOf(0xFFFFD60A.toInt()) }
    var penWidth by remember { mutableFloatStateOf(0.3f) }
    var filled by remember { mutableStateOf(false) }
    // what the next censor box starts with: the last settings used
    var censorStrength by remember { mutableFloatStateOf(0.5f) }
    var censorCorner by remember { mutableFloatStateOf(0f) }
    var censorColor by remember { mutableIntStateOf(android.graphics.Color.BLACK) }
    var drawing by remember { mutableIntStateOf(0) }
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }

    fun add(picture: Bitmap?, look: TextLook, x: Float, y: Float, w: Float, gif: LoadedGif? = null): Layer {
        val layer = Layer(nextId++, picture, look, x, y, w, gif)
        layers.add(layer)
        selected = layer
        return layer
    }

    fun addShape(type: Int) {
        val line = type == 3 || type == 4
        val look = ShapeLook(type, ink, 6f + 40f * penWidth, filled && !line)
        val ratio = if (line) 0.25f else 0.6f
        val layer = add(drawShape(look, ratio), TextLook(), 0.5f, 0.5f, 0.4f)
        layer.shape = look
        layer.ratio = ratio
    }

    /** Changes the selected shape to the colour, weight and fill now chosen. */
    fun restyle() {
        val layer = selected ?: return
        val s = layer.shape ?: return
        layer.shape = s.copy(color = ink, width = 6f + 40f * penWidth, filled = filled && s.type != 3 && s.type != 4)
        layer.refresh()
    }

    fun addCensor(kind: Int) {
        val layer = add(createBitmap(16, 5, Bitmap.Config.ARGB_8888), TextLook(), 0.5f, 0.5f, 0.4f)
        layer.fx = kind
        layer.ratio = 0.3f
        layer.fxStrength = censorStrength
        layer.fxCorner = censorCorner
        layer.fxColor = censorColor
        layer.refresh()
    }

    /** A finished brush or highlighter stroke becomes a layer, so it can be moved, resized, copied and made see-through. */
    fun finishStroke(points: List<Offset>, boxW: Float, boxH: Float) {
        if (points.size < 2) return
        val strokePx = if (drawing == 2) 14f + 50f * penWidth else 4f + 30f * penWidth
        val l = max(0f, points.minOf { it.x } - strokePx / boxW)
        val r = min(1f, points.maxOf { it.x } + strokePx / boxW)
        val t = max(0f, points.minOf { it.y } - strokePx / boxH)
        val b = min(1f, points.maxOf { it.y } + strokePx / boxH)
        val widthPx = (r - l) * boxW
        val heightPx = (b - t) * boxH
        val scale = 800f / max(widthPx, heightPx)
        val bmp = createBitmap(max(1, (widthPx * scale).toInt()), max(1, (heightPx * scale).toInt()), Bitmap.Config.ARGB_8888)
        val path = android.graphics.Path()
        points.forEachIndexed { n, p ->
            val px = (p.x - l) * boxW * scale
            val py = (p.y - t) * boxH * scale
            if (n == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx * scale
            strokeJoin = Paint.Join.ROUND
            strokeCap = if (drawing == 2) Paint.Cap.SQUARE else Paint.Cap.ROUND
            color = ink
            // the highlighter is see-through, so what is underneath still shows
            if (drawing == 2) alpha = 110
        }
        Canvas(bmp).drawPath(path, pen)
        add(bmp, TextLook(), (l + r) / 2f, (t + b) / 2f, r - l)
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val type = context.contentResolver.getType(uri).orEmpty()
            if (type.startsWith("video/")) {
                Toast.makeText(context, "Preparing the clip\u2026", Toast.LENGTH_SHORT).show()
                val clip = withContext(Dispatchers.IO) { loadClip(context, uri) }
                if (clip != null) {
                    val hasSound = withContext(Dispatchers.IO) { clipHasAudio(context, uri) }
                    add(clip.frames[0], TextLook(), 0.5f, 0.5f, 0.4f, clip).also {
                        it.clipUri = uri
                        it.clipHasAudio = hasSound
                        it.clipSound = hasSound && item.isVideo   // sound only goes into videos
                    }
                } else Toast.makeText(context, "Could not open that video", Toast.LENGTH_SHORT).show()
            } else if (type == "image/gif") {
                val moving = GifLoader.load(context, uri)
                if (moving != null) add(moving.frames[0], TextLook(), 0.5f, 0.5f, 0.4f, moving)
            } else {
                val picture = withContext(Dispatchers.IO) { loadPicture(context, uri, 1600) }
                if (picture != null) add(picture, TextLook(), 0.5f, 0.5f, 0.4f)
            }
        }
    }

    if (confirmClose) NeuAlertDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text("Discard changes?") },
        text = { Text("Your overlays have not been saved. If you close now, they will be lost.") },
        confirmButton = {
            DialogTextButton(onClick = { confirmClose = false; onClose() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            DialogTextButton(onClick = { confirmClose = false }) { Text("Keep editing", color = MaterialTheme.colorScheme.onSurface) }
        }
    )

    CompositionLocalProvider(LocalIndication provides NoRipple) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                EditorTopBar(
                    "Add Overlay", "Export",
                    onSave = { showSave = true },
                    onClose = { if (layers.isNotEmpty()) confirmClose = true else onClose() },
                    onUndo = { undo() },
                    undoEnabled = undoStack.isNotEmpty(),
                    onRedo = { redo() },
                    redoEnabled = redoStack.isNotEmpty(),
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
                                    val picture = if (layer.fx >= 2) {
                                        remember(layer.x, layer.y, layer.w, layer.ratio, layer.fx, layer.fxStrength, layer.fxCorner, photo) {
                                            regionEffect(photo, layer.x, layer.y, layer.w, layer.ratio, layer.fx, layer.fxStrength, layer.fxCorner)
                                        }
                                    } else layer.frameAt(posMs) ?: remember(layer.look) { drawText(context, layer.look) }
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
                                        Image(
                                            picture.asImageBitmap(), null,
                                            Modifier.fillMaxSize().graphicsLayer {
                                                rotationZ = layer.rot
                                                alpha = layer.alpha * (if (durMs > 0 && posMs !in layer.startMs..layer.endMs) 0.25f else 1f)
                                            },
                                            contentScale = ContentScale.FillBounds
                                        )
                                        // The x in the top right corner deletes the overlay (Undo brings it back)
                                        if (chosen) Box(
                                            Modifier
                                                .align(Alignment.TopEnd)
                                                .size(24.dp)
                                                .background(Color.White, CircleShape)
                                                .border(2.dp, Color.Black, CircleShape)
                                                .clip(CircleShape)
                                                .clickable {
                                                    layers.remove(layer)
                                                    selected = null
                                                    guideX = null
                                                    guideY = null
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Close, "Delete overlay", tint = Color.Black, modifier = Modifier.size(14.dp))
                                        }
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
                                                        if (layer.shape != null || layer.fx != 0) {
                                                            // shapes and censor boxes stretch freely
                                                            val wPx = layer.w * boxW
                                                            val hPx = wPx * layer.ratio
                                                            val newW = (wPx + 2 * drag.x).coerceIn(boxW * 0.04f, boxW * 1.5f)
                                                            val newH = (hPx + 2 * drag.y).coerceAtLeast(boxW * 0.01f)
                                                            layer.w = newW / boxW
                                                            layer.ratio = newH / newW
                                                            layer.refresh()
                                                        } else layer.w = (layer.w + 2 * drag.x / boxW).coerceIn(0.08f, 1.5f)
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                            if (drawing != 0 && tab == 4) {
                                Box(
                                    Modifier.fillMaxSize().pointerInput(drawing, boxW, boxH) {
                                        detectDragGestures(
                                            onDragStart = { live = listOf(Offset(it.x / boxW, it.y / boxH)) },
                                            onDragEnd = { finishStroke(live, boxW, boxH); live = emptyList() },
                                            onDragCancel = { live = emptyList() }
                                        ) { change, _ ->
                                            change.consume()
                                            live = live + Offset(change.position.x / boxW, change.position.y / boxH)
                                        }
                                    }
                                )
                                if (live.size > 1) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                                    val path = androidx.compose.ui.graphics.Path()
                                    live.forEachIndexed { n, p -> if (n == 0) path.moveTo(p.x * boxW, p.y * boxH) else path.lineTo(p.x * boxW, p.y * boxH) }
                                    drawPath(
                                        path, Color(ink).copy(alpha = if (drawing == 2) 0.43f else 1f),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = if (drawing == 2) 14f + 50f * penWidth else 4f + 30f * penWidth,
                                            cap = if (drawing == 2) androidx.compose.ui.graphics.StrokeCap.Square else androidx.compose.ui.graphics.StrokeCap.Round,
                                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                if (durMs > 0) PlayBar(playing, { playing = !playing }, posMs, durMs) { fraction ->
                    posMs = (fraction * durMs).toLong()
                    player?.seekTo(posMs)
                }
                EditorTabStrip(
                    listOf(
                        TabSpec("Media", Icons.Outlined.AddPhotoAlternate), TabSpec("Format", Icons.Outlined.TextFormat),
                        TabSpec("Fonts", Icons.Outlined.FontDownload), TabSpec("Snap", Icons.Outlined.GridOn), TabSpec("Draw", Icons.Outlined.Brush),
                        TabSpec("Stickers", Icons.Outlined.FavoriteBorder), TabSpec("Layers", Icons.Outlined.FlipToFront)
                    ),
                    tab
                ) { tab = it }
                val layer = selected
                Column(
                    Modifier.fillMaxWidth().height(290.dp)
                        .onGloballyPositioned { c -> val b = c.boundsInWindow(); panelBounds[0] = b.top; panelBounds[1] = b.bottom }
                        .verticalScroll(panelScroll)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val words = layer?.takeIf { it.picture == null }
                    if ((tab == 1 || tab == 2) && words == null) {
                        Card { Text("Add or tap a text to style it.") }
                        SoftButton("Text", { add(null, TextLook(), 0.5f, 0.5f, 0.5f) }, icon = Icons.Outlined.Add)
                    }
                    when (tab) {
                        0 -> {
                            if (layer != null) Card {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        when {
                                            layer.shape != null -> "Shape"
                                            layer.fx != 0 -> "Censor"
                                            layer.picture == null && layer.look.bubble != 0 -> "Bubble"
                                            layer.picture == null -> "Text"
                                            layer.clipUri != null -> "Video clip"
                                            layer.gif != null -> "GIF"
                                            else -> "Image"
                                        },
                                        Modifier.weight(1f), fontWeight = FontWeight.SemiBold
                                    )
                                    IconKey(Icons.Outlined.ContentCopy, false) {
                                        add(
                                            layer.picture,
                                            layer.look,
                                            min(layer.x + 0.05f, 1f),
                                            min(layer.y + 0.05f, 1f),
                                            layer.w,
                                            layer.gif
                                        ).also {
                                            it.shape = layer.shape; it.fx = layer.fx; it.ratio =
                                            layer.ratio; it.alpha = layer.alpha; it.rot = layer.rot
                                            it.fxStrength = layer.fxStrength; it.fxCorner = layer.fxCorner; it.fxColor = layer.fxColor
                                            it.startMs = layer.startMs; it.endMs = layer.endMs
                                            // a copy of a clip is silent, so the sound is not played twice
                                            it.clipUri = layer.clipUri; it.clipHasAudio = layer.clipHasAudio
                                            it.clipSound = false; it.clipVolume = layer.clipVolume
                                        }
                                    }
                                    IconKey(Icons.Outlined.Delete, false) { layers.remove(layer); selected = null }
                                    IconKey(Icons.Outlined.FlipToFront, false) { layers.remove(layer); layers.add(layer) }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Outlined.Opacity, "Opacity", Modifier.size(22.dp))
                                    SoftSlider(layer.alpha, { layer.alpha = it.coerceAtLeast(0.05f) }, Modifier.weight(1f))
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.AutoMirrored.Outlined.RotateRight, "Rotate", Modifier.size(22.dp))
                                    SoftSlider((layer.rot + 180f) / 360f, { layer.rot = it * 360f - 180f }, Modifier.weight(1f))
                                    IconKey(Icons.Outlined.RestartAlt, false) { layer.rot = 0f }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SoftButton("Copy style", {
                                        styleClip = StyleClip(layer.picture == null, layer.look, layer.shape, layer.alpha, layer.fx, layer.fxStrength, layer.fxCorner, layer.fxColor)
                                        Toast.makeText(context, "Style copied. Select another overlay and tap Paste style.", Toast.LENGTH_SHORT).show()
                                    }, Modifier.weight(1f), icon = Icons.Outlined.ContentCopy)
                                    SoftButton("Paste style", {
                                        val copied = styleClip
                                        if (copied == null) Toast.makeText(context, "Copy a style first", Toast.LENGTH_SHORT).show()
                                        else if (!pasteStyle(layer, copied)) Toast.makeText(context, "Only the opacity fits this overlay", Toast.LENGTH_SHORT).show()
                                    }, Modifier.weight(1f), icon = Icons.Outlined.ContentPaste)
                                }
                                if (layer.clipUri != null) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        IconKey(if (layer.clipSound) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff, layer.clipSound) {
                                            if (layer.clipHasAudio) layer.clipSound = !layer.clipSound
                                            else Toast.makeText(context, "This clip has no sound", Toast.LENGTH_SHORT).show()
                                        }
                                        if (layer.clipHasAudio && item.isVideo) {
                                            SoftSlider(layer.clipVolume, { layer.clipVolume = it }, Modifier.weight(1f))
                                        } else {
                                            Text(
                                                if (!layer.clipHasAudio) "This clip has no sound." else "Sound is only added to videos. GIFs and photos stay silent.",
                                                Modifier.weight(1f), fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                if (durMs > 0) {
                                    val stop = minOf(layer.endMs, durMs)
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Outlined.Timer, "Timing", Modifier.size(22.dp))
                                        // tapping a time sets it to where the player is now
                                        SoftButton("From ${formatDuration(layer.startMs)}", { layer.startMs = minOf(posMs, stop - 100).coerceAtLeast(0L) })
                                        SoftButton("To ${if (layer.endMs >= durMs) "end" else formatDuration(layer.endMs)}", { layer.endMs = maxOf(posMs, layer.startMs + 100) })
                                        IconKey(Icons.Outlined.RestartAlt, false) { layer.startMs = 0L; layer.endMs = Long.MAX_VALUE }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("From", Modifier.width(40.dp), fontSize = 12.sp)
                                        SoftSlider(
                                            layer.startMs.toFloat() / durMs,
                                            { layer.startMs = (it * durMs).toLong().coerceAtMost(stop - 100).coerceAtLeast(0L) },
                                            Modifier.weight(1f)
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("To", Modifier.width(40.dp), fontSize = 12.sp)
                                        SoftSlider(
                                            stop.toFloat() / durMs,
                                            { layer.endMs = (it * durMs).toLong().coerceAtLeast(layer.startMs + 100) },
                                            Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            if (item.isVideo || item.isGif) Text("Use the player under the picture to preview. Your overlays appear on every frame.", fontSize = 11.sp)
                            Card {
                                Text("Add Overlay", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    BigKey(Icons.Outlined.TextFields, "Add text", "Rich formatting", Modifier.weight(1f)) { add(null, TextLook(), 0.5f, 0.5f, 0.5f) }
                                    BigKey(Icons.Outlined.AddPhotoAlternate, "Add media", "Image, GIF, video", Modifier.weight(1f)) {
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
                                Text("Outline", fontSize = 12.sp)
                                SoftSlider(look.outline, { words.look = look.copy(outline = it) })
                                if (look.outline > 0f) Swatches(OutlineSwatches, look.outlineColor) { words.look = look.copy(outlineColor = it) }
                                Text("Shadow", fontSize = 12.sp)
                                SoftSlider(look.shadow, { words.look = look.copy(shadow = it) })
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    ToolKey(Icons.Outlined.FormatColorFill, "Box", look.box) { words.look = look.copy(box = !look.box) }
                                    if (look.box) Swatches(BoxSwatches, look.boxColor) { words.look = look.copy(boxColor = it) }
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
                                                    .then(if (words.look.font == n) Modifier.neuInset(14.dp) else Modifier.neuRaised(14.dp, NeuDepth.Button))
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
                        4 -> {
                            Card {
                                Text("Shapes", fontWeight = FontWeight.SemiBold)
                                Chips { ShapeNames.forEachIndexed { n, name -> ToolKey(ShapeIcons[n], name, selected?.shape?.type == n) { addShape(n) } } }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { ToolKey(Icons.Outlined.FormatColorFill, "Filled", filled) { filled = !filled; restyle() } }
                                Text("Line weight", fontSize = 12.sp)
                                SoftSlider(penWidth, { penWidth = it; restyle() })
                                ColorSelector(ink, { ink = it; restyle() })
                                // settings that only some shapes have, for the selected shape
                                val shapeLayer = selected?.takeIf { it.shape != null }
                                val shapeNow = shapeLayer?.shape
                                if (shapeLayer != null && shapeNow != null) {
                                    fun change(next: ShapeLook) { shapeLayer.shape = next; shapeLayer.refresh() }
                                    if (shapeNow.type == 1) {
                                        Text("Corner roundness", fontSize = 12.sp)
                                        SoftSlider(shapeNow.corner, { change(shapeNow.copy(corner = it)) })
                                    }
                                    if (shapeNow.type == 4) {
                                        Text("Arrow head size", fontSize = 12.sp)
                                        SoftSlider((shapeNow.head - 0.5f) / 1.5f, { change(shapeNow.copy(head = 0.5f + 1.5f * it)) })
                                    }
                                    if (shapeNow.type == 6) {
                                        Text("Points: ${shapeNow.points}", fontSize = 12.sp)
                                        SoftSlider((shapeNow.points - 3) / 9f, { change(shapeNow.copy(points = 3 + (it * 9f).roundToInt())) })
                                        Text("Pointiness", fontSize = 12.sp)
                                        SoftSlider((0.8f - shapeNow.inner) / 0.6f, { change(shapeNow.copy(inner = 0.8f - 0.6f * it)) })
                                    }
                                    if (!shapeNow.filled || shapeNow.type == 3 || shapeNow.type == 4) {
                                        Text("Line style", fontSize = 12.sp)
                                        ChoiceRow(
                                            options = listOf("0" to "Solid", "1" to "Dashed", "2" to "Dotted"),
                                            selected = shapeNow.dash.toString(),
                                            onSelect = { change(shapeNow.copy(dash = it.toInt())) }
                                        )
                                    }
                                }
                            }
                            Card {
                                Text("Brush", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ToolKey(Icons.Outlined.Brush, "Brush", drawing == 1) { drawing = if (drawing == 1) 0 else 1 }
                                    ToolKey(Icons.Outlined.Highlight, "Highlight", drawing == 2) { drawing = if (drawing == 2) 0 else 2 }
                                }
                                if (drawing != 0) Text("Draw on the picture. Tap the tool again when you are done. Colour and weight come from the Shapes card.", fontSize = 11.sp)
                            }
                            Card {
                                Text("Censor", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ToolKey(Icons.Outlined.VisibilityOff, "Bar", false) { addCensor(1) }
                                    if (!item.isVideo) {
                                        ToolKey(Icons.Outlined.GridView, "Pixelate", false) { addCensor(2) }
                                        ToolKey(Icons.Outlined.BlurOn, "Blur", false) { addCensor(3) }
                                    }
                                }
                                if (item.isVideo) Text("Pixelate and blur work on photos and GIFs. On a video, use the black bar.", fontSize = 11.sp)
                                val censor = selected?.takeIf { it.fx != 0 }
                                if (censor == null) {
                                    Text("Tap a censor box on the picture to adjust it. The next one you add starts with the last settings.", fontSize = 11.sp)
                                } else {
                                    if (censor.fx == 1) {
                                        Text("Bar colour", fontSize = 12.sp)
                                        Swatches(BarSwatches, censor.fxColor) { censor.fxColor = it; censorColor = it; censor.refresh() }
                                    } else {
                                        Text(if (censor.fx == 2) "Block size" else "Blur strength", fontSize = 12.sp)
                                        SoftSlider(censor.fxStrength, { censor.fxStrength = it; censorStrength = it })
                                    }
                                    Text("Corner roundness", fontSize = 12.sp)
                                    SoftSlider(censor.fxCorner, { censor.fxCorner = it; censorCorner = it; censor.refresh() })
                                    Text("Opacity is on the Media tab.", fontSize = 11.sp)
                                }
                            }
                        }
                        5 -> {
                            val bubble = words?.takeIf { it.look.bubble != 0 }
                            Card {
                                Text("Emoji", fontWeight = FontWeight.SemiBold)
                                Chips { EmojiGroups.forEachIndexed { n, g -> Key(g.first, emojiGroup == n) { emojiGroup = n } } }
                                EmojiGroups[emojiGroup].second.chunked(6).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        row.forEach { e ->
                                            Box(
                                                Modifier.size(46.dp).clickable { add(drawEmoji(e), TextLook(), 0.5f, 0.5f, 0.2f) },
                                                contentAlignment = Alignment.Center
                                            ) { Text(e, fontSize = 28.sp) }
                                        }
                                        repeat(6 - row.size) { Spacer(Modifier.size(46.dp)) }
                                    }
                                }
                            }
                            Card {
                                Text("Stickers", fontWeight = FontWeight.SemiBold)
                                val previews = remember { List(StickerCount) { drawSticker(it, 140) } }
                                (0 until StickerCount).chunked(5).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        row.forEach { n ->
                                            Box(
                                                Modifier.size(56.dp).neuRaised(14.dp, NeuDepth.Button)
                                                    .clickable { add(drawSticker(n, 400), TextLook(), 0.5f, 0.5f, 0.3f) }
                                                    .padding(6.dp)
                                            ) { Image(previews[n].asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                        }
                                    }
                                }
                            }
                            Card {
                                Text("Speech bubbles", fontWeight = FontWeight.SemiBold)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    (1..4).forEach { kind ->
                                        val preview = remember(kind) { drawText(context, bubbleLook(kind).copy(text = "Hi")) }
                                        Box(
                                            Modifier.weight(1f).height(66.dp)
                                                .then(if (bubble?.look?.bubble == kind) Modifier.neuInset(16.dp) else Modifier.neuRaised(16.dp, NeuDepth.Button))
                                                .clickable {
                                                    // with a bubble selected the tile changes its shape, otherwise it adds a new bubble
                                                    if (bubble != null) bubble.look = bubble.look.copy(bubble = kind)
                                                    else { add(null, bubbleLook(kind), 0.5f, 0.5f, 0.55f); tab = 1 }
                                                }
                                                .padding(8.dp),
                                            contentAlignment = Alignment.Center
                                        ) { Image(preview.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                    }
                                }
                                SoftButton("New bubble", { add(null, bubbleLook(1), 0.5f, 0.5f, 0.55f); tab = 1 }, icon = Icons.Outlined.Add)
                                if (bubble != null) {
                                    Text("Pointer", fontSize = 12.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        listOf("\u2199" to 0, "\u2198" to 1, "\u2196" to 2, "\u2197" to 3).forEach { (arrow, n) ->
                                            Key(arrow, bubble.look.tail == n) { bubble.look = bubble.look.copy(tail = n) }
                                        }
                                    }
                                    Text("Bubble colour", fontSize = 12.sp)
                                    Swatches(BubbleSwatches, bubble.look.bubbleColor) { bubble.look = bubble.look.copy(bubbleColor = it) }
                                    Text("Outline thickness", fontSize = 12.sp)
                                    SoftSlider(bubble.look.bubbleLine, { bubble.look = bubble.look.copy(bubbleLine = it) })
                                    Text(if (bubble.look.bubble == 4) "Spike length" else "Pointer size", fontSize = 12.sp)
                                    SoftSlider(bubble.look.tailSize, { bubble.look = bubble.look.copy(tailSize = it) })
                                    Text("Type the words on the Format tab.", fontSize = 11.sp)
                                } else {
                                    Text("Tap a shape to add a bubble, then type the words on the Format tab.", fontSize = 11.sp)
                                }
                            }
                        }
                        6 -> Card {
                            Text("Layers", fontWeight = FontWeight.SemiBold)
                            if (layers.isEmpty()) {
                                Text("No overlays yet. Add some on the Media or Stickers tab.", fontSize = 12.sp)
                            } else {
                                Text("The top of the list is in front. Hold the grip and drag a row, or use the arrows.", fontSize = 11.sp)
                                // front first. The list only changes when the order or the overlays change, so a drag is not interrupted.
                                val ids = layers.map { it.id }
                                val frontFirst = remember(ids) { layers.reversed() }
                                ReorderableColumn(
                                    items = frontFirst,
                                    key = { it.id },
                                    onReorder = { newOrder ->
                                        layers.clear()
                                        layers.addAll(newOrder.reversed())
                                    },
                                    spacing = 8.dp,
                                    scrollBy = { delta -> panelScroll.scrollBy(delta) },
                                    viewport = { panelBounds[0] to panelBounds[1] }
                                ) { row, handle, _ ->
                                    val place = layers.indexOf(row)
                                    val position = layers.size - 1 - place          // 0 = in front
                                    LayerRow(
                                        layer = row, handle = handle, chosen = selected === row,
                                        position = position, count = layers.size,
                                        onSelect = { selected = row },
                                        onForward = { if (place < layers.size - 1) layers.add(place + 1, layers.removeAt(place)) },
                                        onBackward = { if (place > 0) layers.add(place - 1, layers.removeAt(place)) }
                                    )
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
            }
            SaveModeSheet(
                showSave, { showSave = false },
                if (originalType == resultType) null else "the result is a different kind of file from the original."
            ) { mode -> showSave = false; doSave(mode) }
        }
    }
}

/** The four alignment keys: a raised capsule slides to the chosen one. */
@Composable
private fun AlignSwitch(selected: Int, onSelect: (Int) -> Unit) {
    val icons = listOf(
        Icons.AutoMirrored.Outlined.FormatAlignLeft, Icons.Outlined.FormatAlignCenter,
        Icons.AutoMirrored.Outlined.FormatAlignRight, Icons.Outlined.FormatAlignJustify
    )
    BoxWithConstraints(Modifier.fillMaxWidth().neuInset(18.dp).padding(4.dp)) {
        val slot = maxWidth / 4
        val x by animateDpAsState(slot * selected, spring(dampingRatio = 0.85f, stiffness = 340f), label = "alignSlide")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(slot).height(40.dp).neuRaised(14.dp, NeuDepth.Button))
        Row {
            icons.forEachIndexed { n, icon ->
                Box(Modifier.weight(1f).height(40.dp).clickable { onSelect(n) }, contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(20.dp), tint = if (n == selected) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** What a layer is called in the Layers list. */
private fun layerLabel(layer: Layer): String {
    val shape = layer.shape
    val words = layer.look.text.trim().replace('\n', ' ')
    val excerpt = if (words.length > 16) words.take(16) + "\u2026" else words
    return when {
        shape != null -> ShapeNames.getOrElse(shape.type) { "Shape" }
        layer.fx == 1 -> "Black bar"
        layer.fx == 2 -> "Pixelate"
        layer.fx == 3 -> "Blur"
        layer.picture == null && layer.look.bubble != 0 -> if (excerpt.isEmpty()) "Bubble" else "Bubble: $excerpt"
        layer.picture == null -> if (excerpt.isEmpty()) "Text" else "Text: $excerpt"
        layer.clipUri != null -> "Video clip"
        layer.gif != null -> "GIF"
        else -> "Image"
    }
}

/**
 * One row of the Layers list: a grip to drag by, a small picture of the overlay, its name, and two arrows.
 * [position] 0 is the front. The row of the selected overlay is sunken, like a chosen key.
 */
@Composable
private fun LayerRow(
    layer: Layer,
    @SuppressLint("ModifierParameter") handle: Modifier,
    chosen: Boolean,
    position: Int,
    count: Int,
    onSelect: () -> Unit,
    onForward: () -> Unit,
    onBackward: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.gallerix.accent
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .then(
                if (chosen) Modifier.neuInset(16.dp).border(1.dp, accent, RoundedCornerShape(16.dp))
                else Modifier.neuRaised(16.dp, NeuDepth.Button)
            )
            .clickable(onClick = onSelect)
            .padding(start = 2.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DragHandle(handle)
        // a grey tile, so white text and white stickers can be seen
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF6B7280)).padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (layer.fx != 0) {
                Icon(
                    when (layer.fx) { 1 -> Icons.Outlined.VisibilityOff; 2 -> Icons.Outlined.GridView; else -> Icons.Outlined.BlurOn },
                    null, tint = Color.White, modifier = Modifier.size(20.dp)
                )
            } else {
                val bitmap = layer.picture ?: remember(layer.look) { drawText(context, layer.look) }
                Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(layerLabel(layer), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val where = when {
                count < 2 -> ""
                position == 0 -> "In front"
                position == count - 1 -> "At the back"
                else -> ""
            }
            if (where.isNotEmpty()) Text(where, fontSize = 10.sp, lineHeight = 13.sp, color = MaterialTheme.gallerix.textTertiary)
        }
        // up = towards the front. An arrow that cannot move any further is faded.
        Box(Modifier.alpha(if (position > 0) 1f else 0.35f)) {
            IconKey(Icons.Filled.KeyboardArrowUp, false) { if (position > 0) onForward() }
        }
        Box(Modifier.alpha(if (position < count - 1) 1f else 0.35f)) {
            IconKey(Icons.Filled.KeyboardArrowDown, false) { if (position < count - 1) onBackward() }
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
internal fun IconKey(icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp)
            .then(if (on) Modifier.neuInset(12.dp).border(1.dp, MaterialTheme.gallerix.accent, RoundedCornerShape(12.dp)) else Modifier.neuRaised(12.dp, NeuDepth.Button))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(20.dp), tint = if (on) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface) }
}

/** An icon over a short label. Sunken when it is the chosen one, raised otherwise. */
@Composable
internal fun ToolKey(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val tint = if (on) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.width(64.dp).height(58.dp)
            .then(if (on) Modifier.neuInset(16.dp) else Modifier.neuRaised(16.dp, NeuDepth.Button))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, fontSize = 9.sp, color = tint, maxLines = 1, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Key(name: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.then(if (on) Modifier.neuInset(999.dp) else Modifier.neuRaised(999.dp, NeuDepth.Button))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            color = if (on) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BigKey(icon: ImageVector, title: String, hint: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.neuRaised(18.dp, NeuDepth.Button).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = MaterialTheme.gallerix.accent)
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(hint, fontSize = 10.sp)
        }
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

/**
 * A row of keys that scrolls sideways. The first key lines up exactly with everything else in the card (like the Filled key
 * under it), and the last one lines up with the right edge when scrolled to the end. The scrolling area is wider than the card's
 * text area by the card's own padding, so the shadows of the keys are not cut off at the sides.
 */
@Composable
private fun Chips(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .layout { measurable, constraints ->
                val bleed = 14.dp.roundToPx()   // the padding of a Card
                val wide = constraints.maxWidth + 2 * bleed
                val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}