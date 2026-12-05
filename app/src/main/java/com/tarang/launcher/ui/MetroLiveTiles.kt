package com.tarang.launcher.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tarang.launcher.R
import com.tarang.launcher.data.FrameSource
import com.tarang.launcher.data.LauncherSettings
import com.tarang.launcher.data.TileSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The live tiles in the last Metro group. They replace the glass top bar. */
internal enum class LiveKind { CLOCK, WEATHER, MUSIC, PHOTOS, SETTINGS }

/** The tile colour from the reference demo (cobalt). */
internal val MetroAccent = Color(0xFF0050EF)

// A live tile flips about every 8 seconds. Each tile starts at a different time, so they do not flip
// together. Half a flip is 220ms out (ease-in), then 280ms in (ease-out).
private const val FLIP_EVERY_MS = 8_000L
private const val FLIP_OUT_MS = 220
private const val FLIP_IN_MS = 280

private val White = Color.White
private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = White, fontSize = size.sp, fontWeight = weight, lineHeight = (size * 1.15f).sp)

/**
 * Shows [content] for an ever-increasing face number, and flips to the next face now and then: the
 * old face turns away about the horizontal axis, and the new face turns in (the Windows 8 live tile
 * flip). It flips only while the home is resumed, [enabled], and not [paused] (the turnstile runs).
 */
@Composable
internal fun FlipFaces(
    enabled: Boolean,
    startDelayMs: Long,
    paused: () -> Boolean,
    // Runs before each flip with the next face number, so the next face can load its content first.
    prepare: suspend (nextFace: Int) -> Unit = {},
    content: @Composable BoxScope.(face: Int) -> Unit,
) {
    var face by remember { mutableIntStateOf(0) }
    val turn = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(enabled, lifecycle) {
        if (!enabled) {
            turn.snapTo(0f)
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(startDelayMs)
            while (true) {
                delay(FLIP_EVERY_MS)
                if (paused()) continue
                prepare(face + 1)
                if (paused()) continue
                turn.animateTo(90f, tween(FLIP_OUT_MS, easing = FastOutLinearInEasing))
                face++
                turn.snapTo(-90f)
                turn.animateTo(0f, tween(FLIP_IN_MS, easing = LinearOutSlowInEasing))
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationX = turn.value
                cameraDistance = 12f * density
            },
    ) {
        content(face)
    }
}

/** The tile name in the bottom-left corner, as on every Windows 8 tile. */
@Composable
internal fun BoxScope.TileLabel(text: String) {
    BasicText(
        text = text,
        style = style(15),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
    )
}

/** The current time, refreshed on each minute boundary while the home is started. */
@Composable
private fun rememberMinute(): Date {
    var now by remember { mutableStateOf(Date()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = Date()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    return now
}

/** Clock: the time and weekday; the back face is the date, as on the Calendar tile. */
@Composable
internal fun ClockTile(size: TileSize, flip: Boolean, paused: () -> Boolean) {
    val now = rememberMinute()
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val weekday = remember { SimpleDateFormat("EEEE", Locale.getDefault()) }
    val day = remember { SimpleDateFormat("d", Locale.getDefault()) }
    val month = remember { SimpleDateFormat("MMMM", Locale.getDefault()) }
    val t = time.format(now)
    val wd = weekday.format(now).lowercase()
    val d = day.format(now)
    val mo = month.format(now).lowercase()
    Box(modifier = Modifier.fillMaxSize().background(MetroAccent)) {
        FlipFaces(enabled = flip, startDelayMs = 0L, paused = paused) { face ->
            val front = face % 2 == 0
            when (size) {
                TileSize.SMALL -> BasicText(
                    if (front) t else d,
                    style = style(if (front) 18 else 26, FontWeight.Light),
                    modifier = Modifier.align(Alignment.Center),
                )
                TileSize.MEDIUM -> Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp, bottom = 16.dp)) {
                    BasicText(if (front) t else d, style = style(if (front) 40 else 52, FontWeight.Light))
                    BasicText(if (front) wd else mo, style = style(15))
                }
                TileSize.WIDE -> if (front) {
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp, bottom = 12.dp)) {
                        BasicText(t, style = style(58, FontWeight.Light))
                        BasicText(wd, style = style(17))
                    }
                } else {
                    Row(
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        BasicText(d, style = style(64, FontWeight.Light))
                        Column {
                            BasicText(wd, style = style(17))
                            BasicText(mo, style = style(17))
                        }
                    }
                }
                TileSize.LARGE -> Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp, bottom = 24.dp)) {
                    BasicText(if (front) t else d, style = style(if (front) 84 else 120, FontWeight.Light))
                    BasicText(wd, style = style(20))
                    BasicText(if (front) "$d $mo" else mo, style = style(20))
                }
            }
            if (size != TileSize.SMALL) TileLabel("clock")
        }
    }
}

/** Weather: the temperature and condition; the back face is today's range and the place. */
@Composable
internal fun WeatherTile(weather: WeatherData, city: String?, size: TileSize, flip: Boolean, paused: () -> Boolean) {
    val range = if (weather.high != null && weather.low != null) "${weather.high}° / ${weather.low}°" else null
    val place = (city ?: "your area").lowercase()
    Box(modifier = Modifier.fillMaxSize().background(MetroAccent)) {
        FlipFaces(enabled = flip, startDelayMs = 2_700L, paused = paused) { face ->
            val front = face % 2 == 0
            when (size) {
                TileSize.SMALL -> BasicText(
                    if (front) weather.tempText else weather.glyph,
                    style = style(if (front) 22 else 26, FontWeight.Light),
                    modifier = Modifier.align(Alignment.Center),
                )
                TileSize.MEDIUM -> if (front) {
                    BasicText(weather.glyph, style = style(22), modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp, bottom = 16.dp)) {
                        BasicText(weather.tempText, style = style(44, FontWeight.Light))
                        weather.condition?.let { BasicText(it, style = style(14), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                } else {
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp, end = 10.dp, bottom = 16.dp)) {
                        range?.let { BasicText(it, style = style(20, FontWeight.Light)) }
                        BasicText(place, style = style(14), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TileSize.WIDE -> if (front) {
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(start = 18.dp, end = 16.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        BasicText(weather.tempText, style = style(60, FontWeight.Light))
                        Column(modifier = Modifier.weight(1f)) {
                            weather.condition?.let { BasicText(it, style = style(16), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            range?.let { BasicText(it, style = style(15)) }
                        }
                        BasicText(weather.glyph, style = style(34))
                    }
                } else {
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 16.dp, bottom = 14.dp)) {
                        BasicText(place, style = style(30, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        weather.condition?.let { BasicText("today: $it", style = style(16)) }
                    }
                }
                TileSize.LARGE -> if (front) {
                    BasicText(weather.glyph, style = style(44), modifier = Modifier.align(Alignment.TopEnd).padding(18.dp))
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp, end = 18.dp, bottom = 24.dp)) {
                        BasicText(weather.tempText, style = style(92, FontWeight.Light))
                        weather.condition?.let { BasicText(it, style = style(20)) }
                        range?.let { BasicText(it, style = style(18)) }
                    }
                } else {
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp, end = 18.dp, bottom = 24.dp)) {
                        BasicText(place, style = style(36, FontWeight.Light), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        weather.condition?.let { BasicText("today: $it", style = style(18)) }
                        range?.let { BasicText(it, style = style(18)) }
                    }
                }
            }
            if (size != TileSize.SMALL) TileLabel("weather")
        }
    }
}

/** Music: the album art; the back face is the title and artist. */
@Composable
internal fun MusicTile(playing: NowPlaying, size: TileSize, flip: Boolean, paused: () -> Boolean) {
    val art = playing.art
    val small = size == TileSize.SMALL
    Box(modifier = Modifier.fillMaxSize().background(MetroAccent)) {
        // A small tile has no room for text, so it shows the art only and does not flip.
        FlipFaces(enabled = flip && art != null && !small, startDelayMs = 5_300L, paused = paused) { face ->
            if (art != null && (face % 2 == 0 || small)) {
                Image(bitmap = art, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (!small) {
                    // A short dark ramp keeps the label readable over bright album art.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))),
                    )
                    TileLabel(playing.title)
                }
            } else if (small) {
                BasicText("♪", style = style(28), modifier = Modifier.align(Alignment.Center))
            } else {
                val wideRow = size == TileSize.WIDE
                if (wideRow) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (art != null) {
                            Image(bitmap = art, contentDescription = null, modifier = Modifier.size(84.dp), contentScale = ContentScale.Crop)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(playing.title, style = style(22, FontWeight.Light), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            playing.artist?.let { BasicText(it, style = style(15), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                } else {
                    val large = size == TileSize.LARGE
                    Column(modifier = Modifier.fillMaxSize().padding(if (large) 22.dp else 14.dp)) {
                        BasicText(
                            playing.title,
                            style = style(if (large) 34 else 18, FontWeight.Light),
                            maxLines = if (large) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        playing.artist?.let {
                            BasicText(it, style = style(if (large) 18 else 13), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                TileLabel("now playing")
            }
        }
    }
}

/** Photos: the Frame Art photos (or the wallpaper photo). Each flip shows the next photo. */
@Composable
internal fun PhotosTile(settings: LauncherSettings, size: TileSize, flip: Boolean, paused: () -> Boolean) {
    val context = LocalContext.current
    val sources: List<Any> by produceState<List<Any>>(
        initialValue = emptyList(),
        settings.frameSource, settings.frameFolderId, settings.frameImagePath,
        settings.useImageWallpaper, settings.wallpaperImagePath,
    ) {
        value = withContext(Dispatchers.IO) { photoSources(context, settings) }
    }
    // Decode to about the tile's long side (a grid unit is 64dp plus an 8dp gap).
    val pxSize = with(LocalDensity.current) { (maxOf(size.w, size.h) * 72).dp.roundToPx() }
    // The decoded photos by face number. It holds the shown face and the next one only.
    val loaded = remember(sources, pxSize) { mutableStateMapOf<Int, ImageBitmap>() }
    suspend fun load(face: Int) {
        if (sources.isEmpty() || loaded.containsKey(face)) return
        val bmp = withContext(Dispatchers.IO) { decodeThumb(context, sources[face % sources.size], pxSize) } ?: return
        loaded.keys.filter { it < face - 1 }.forEach { loaded.remove(it) }
        loaded[face] = bmp
    }
    LaunchedEffect(sources, pxSize) { load(0) }
    val small = size == TileSize.SMALL
    Box(modifier = Modifier.fillMaxSize().background(MetroAccent)) {
        FlipFaces(
            enabled = flip && sources.size > 1,
            startDelayMs = 4_100L,
            paused = paused,
            prepare = { next -> load(next) },
        ) { face ->
            val p = loaded[face]
            if (p != null) {
                Image(bitmap = p, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Image(
                    painter = painterResource(R.drawable.ic_frame),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(White),
                    modifier = Modifier.align(Alignment.Center).size(if (small) 30.dp else 52.dp),
                )
            }
            if (!small) TileLabel("frame art")
        }
    }
}

/** Settings: a gear. A pending update shows as a badge, as Windows 8 showed counts on tiles. */
@Composable
internal fun SettingsTile(size: TileSize, updateAvailable: Boolean) {
    val small = size == TileSize.SMALL
    val gear = when (size) {
        TileSize.SMALL -> 30.dp
        TileSize.MEDIUM -> 52.dp
        TileSize.WIDE -> 60.dp
        TileSize.LARGE -> 96.dp
    }
    Box(modifier = Modifier.fillMaxSize().background(MetroAccent)) {
        Image(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = null,
            colorFilter = ColorFilter.tint(White),
            modifier = Modifier.align(Alignment.Center).size(gear),
        )
        if (!small) TileLabel("settings")
        if (updateAvailable) {
            BasicText(
                if (size == TileSize.WIDE || size == TileSize.LARGE) "update ready  1" else "1",
                style = style(if (small) 13 else 17, FontWeight.SemiBold),
                modifier = Modifier
                    .align(if (small) Alignment.TopEnd else Alignment.BottomEnd)
                    .padding(end = if (small) 6.dp else 12.dp, top = if (small) 4.dp else 0.dp, bottom = if (small) 0.dp else 9.dp),
            )
        }
    }
}

/** The photos the Photos tile cycles through: the Frame Art source, else the wallpaper photo. */
private fun photoSources(context: Context, s: LauncherSettings): List<Any> = when {
    s.frameSource == FrameSource.FOLDER && s.frameFolderId != null -> framePhotoUris(context, s.frameFolderId!!, limit = 60)
    s.frameSource == FrameSource.SINGLE && s.frameImagePath != null -> listOf(File(s.frameImagePath!!))
    s.useImageWallpaper && s.wallpaperImagePath != null -> listOf(File(s.wallpaperImagePath!!))
    else -> emptyList()
}

/** Decodes a photo (a content Uri or a File) down-sampled to about [target] px on its short side. */
private fun decodeThumb(context: Context, source: Any, target: Int): ImageBitmap? = runCatching {
    fun open() = when (source) {
        is Uri -> context.contentResolver.openInputStream(source)
        is File -> source.inputStream()
        else -> null
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val short = minOf(bounds.outWidth, bounds.outHeight)
    if (short <= 0) return null
    var sample = 1
    while (short / (sample * 2) >= target) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    open()?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()
