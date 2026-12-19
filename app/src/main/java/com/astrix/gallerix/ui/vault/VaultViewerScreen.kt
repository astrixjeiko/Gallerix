package com.astrix.gallerix.ui.vault

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Size
import com.astrix.gallerix.data.VaultItem
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.SecureScreen
import com.astrix.gallerix.ui.viewer.ZoomableBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun VaultViewerScreen(vault: VaultViewModel, onBack: () -> Unit, muteVideo: Boolean = false) {
    SecureScreen()
    val items by vault.items.collectAsStateWithLifecycle()
    if (items.isEmpty()) {
        // Locked again, or nothing left: go back
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val pager = rememberPagerState(
        initialPage = vault.viewerStart.coerceIn(0, items.lastIndex)
    ) { items.size }
    // True while the picture on screen is zoomed in: then a drag moves the picture instead of changing page
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pager.settledPage) { zoomed = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            key = { items[it].id },
            userScrollEnabled = !zoomed,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            if (item.isVideo) VaultVideo(vault, item, active = page == pager.settledPage, muteVideo = muteVideo)
            else VaultImage(vault, item, onZoomedChange = { zoomed = it })
        }
        Row(
            Modifier.statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Text("${pager.currentPage + 1} / ${items.size}", color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
private fun VaultImage(vault: VaultViewModel, item: VaultItem, onZoomedChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val bytes by produceState<ByteArray?>(null, item.id) {
        value = withContext(Dispatchers.IO) {
            try { vault.store.open(item.id).use { it.readBytes() } } catch (_: Exception) { null }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val data = bytes
        if (data == null) {
            CircularProgressIndicator()
        } else {
            val request = remember(data) {
                ImageRequest.Builder(context)
                    .data(data)
                    .size(Size(2048, 2048))
                    .memoryCachePolicy(CachePolicy.DISABLED)   // do not keep decrypted pictures cached
                    .build()
            }
            // Pinch to zoom, drag when zoomed, double-tap to zoom in and out (same as the normal viewer)
            ZoomableBox(onZoomedChange = onZoomedChange) {
                AsyncImage(
                    model = request, contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun VaultVideo(vault: VaultViewModel, item: VaultItem, active: Boolean, muteVideo: Boolean) {
    val context = LocalContext.current
    var muted by remember(muteVideo) { mutableStateOf(muteVideo) }
    val exo = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }
    LaunchedEffect(muted) { exo.volume = if (muted) 0f else 1f }

    // Decrypt to a private temporary file, only for the page that is on screen
    val file by produceState<File?>(null, item.id, active) {
        value = if (!active) null else withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "vault_play").apply { mkdirs() }
                val ext = item.name.substringAfterLast('.', "mp4")
                val f = File(dir, "${item.id}.$ext")
                if (!f.exists()) {
                    vault.store.open(item.id).use { input -> f.outputStream().use { input.copyTo(it) } }
                }
                f
            } catch (_: Exception) {
                null
            }
        }
    }

    LaunchedEffect(file) {
        val f = file
        if (f != null) {
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
            exo.prepare()
            exo.playWhenReady = true
        } else {
            exo.stop()
            exo.clearMediaItems()
        }
    }
    DisposableEffect(item.id) {
        onDispose {
            exo.release()
            File(context.cacheDir, "vault_play").listFiles()
                ?.filter { it.name.startsWith(item.id) }?.forEach { it.delete() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { useController = true; player = exo } },
            modifier = Modifier.fillMaxSize()
        )
        // mute / unmute, top right (the back button is top left)
        IconButton(
            onClick = { muted = !muted },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp)
                .background(Color(0x99000000), CircleShape)
        ) {
            Icon(
                if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                if (muted) "Unmute" else "Mute",
                tint = Color.White
            )
        }
    }
}