package com.tarang.launcher.ui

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tarang.launcher.R
import com.tarang.launcher.data.TileSize
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The live tiles in the last Metro group. They replace the glass top bar. */
internal enum class LiveKind { CLOCK, WEATHER, MUSIC, PHOTOS, SETTINGS }

/** The tile colour from the reference demo (cobalt). */
internal val MetroAccent = Color(0xFF0050EF)

/** True when the Metro tiles show the wallpaper through them (the Windows Phone 8.1 look). */
internal val LocalSeeThrough = staticCompositionLocalOf { false }

/** The fill of a tile with no picture: the accent colour, or nothing when the wallpaper shows through. */
@Composable
internal fun tileFill(): Color = if (LocalSeeThrough.current) Color.Transparent else LocalMetroAccent.current

/** The tile colour the user chose (Settings > Tile colour). */
internal val LocalMetroAccent = staticCompositionLocalOf { MetroAccent }

// A live tile flips about every 8 seconds. Each tile starts at a different time, so they do not flip
// together. Half a flip is 220ms out (ease-in), then 280ms in (ease-out).
private const val FLIP_EVERY_MS = 8_000L
private const val FLIP_OUT_MS = 220
private const val FLIP_IN_MS = 280

private val White = Color.White
// The text sizes below are for the first tile grid (64dp units). This factor sets the text size the
// user chose. It does not follow the grid size.
private const val TEXT_SCALE = 0.84f
private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = White, fontSize = (size * TEXT_SCALE).sp, fontWeight = weight, lineHeight = (size * TEXT_SCALE * 1.15f).sp)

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
    Box(modifier = Modifier.fillMaxSize().background(tileFill())) {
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
                    Row(
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp, bottom = 18.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicText(t, style = style(58, FontWeight.Light))
                        BasicText(wd, style = style(17), modifier = Modifier.padding(bottom = 8.dp))
                    }
                } else {
                    Row(
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp, bottom = 18.dp),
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
        }
    }
}

/** Weather: the temperature and condition; the back face is today's range and the place. */
@Composable
internal fun WeatherTile(weather: WeatherData, city: String?, size: TileSize, flip: Boolean, paused: () -> Boolean) {
    val range = if (weather.high != null && weather.low != null) "${weather.high}° / ${weather.low}°" else null
    val place = (city ?: "your area").lowercase()
    Box(modifier = Modifier.fillMaxSize().background(tileFill())) {
        FlipFaces(enabled = flip, startDelayMs = 2_700L, paused = paused) { face ->
            val front = face % 2 == 0
            when (size) {
                TileSize.SMALL -> BasicText(
                    if (front) weather.tempText else weather.glyph,
                    style = style(if (front) 22 else 26, FontWeight.Light),
                    modifier = Modifier.align(Alignment.Center),
                )
                TileSize.MEDIUM -> if (front) {
                    BasicText(weather.glyph, style = style(22), modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp))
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
        }
    }
}

/** Music: the album art; the back face is the title and artist. */
@Composable
internal fun MusicTile(playing: NowPlaying, size: TileSize, flip: Boolean, paused: () -> Boolean) {
    val art = playing.art
    val small = size == TileSize.SMALL
    Box(modifier = Modifier.fillMaxSize().background(tileFill())) {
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
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (art != null) {
                            Image(bitmap = art, contentDescription = null, modifier = Modifier.size(58.dp), contentScale = ContentScale.Crop)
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

/** Frame Art: the frame icon only. It does not flip. */
@Composable
internal fun FrameArtTile(size: TileSize) {
    val icon = when (size) {
        TileSize.SMALL -> 22.dp
        TileSize.MEDIUM -> 37.dp
        TileSize.WIDE -> 42.dp
        TileSize.LARGE -> 68.dp
    }
    Box(modifier = Modifier.fillMaxSize().background(tileFill())) {
        Image(
            painter = painterResource(R.drawable.ic_frame),
            contentDescription = null,
            colorFilter = ColorFilter.tint(White),
            modifier = Modifier.align(Alignment.Center).size(icon),
        )
        if (size != TileSize.SMALL) TileLabel("frame art")
    }
}

/** Settings: a gear. A pending update shows as a badge, as Windows 8 showed counts on tiles. */
@Composable
internal fun SettingsTile(size: TileSize, updateAvailable: Boolean) {
    val small = size == TileSize.SMALL
    val gear = when (size) {
        TileSize.SMALL -> 22.dp
        TileSize.MEDIUM -> 37.dp
        TileSize.WIDE -> 42.dp
        TileSize.LARGE -> 68.dp
    }
    Box(modifier = Modifier.fillMaxSize().background(tileFill())) {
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

/**
 * The now playing face of the playing app's own tile: the album art with the title, or the title and
 * artist when there is no art. A small tile shows the art only.
 */
@Composable
internal fun NowPlayingFace(playing: NowPlaying, size: TileSize) {
    val art = playing.art
    val small = size == TileSize.SMALL
    Box(modifier = Modifier.fillMaxSize().background(tileFill())) {
        if (art != null) {
            Image(bitmap = art, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (!small) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))),
                )
                TileLabel(playing.artist?.let { "${playing.title} · $it" } ?: playing.title)
            }
        } else if (small) {
            BasicText("♪", style = style(28), modifier = Modifier.align(Alignment.Center))
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                BasicText(playing.title, style = style(20, FontWeight.Light), maxLines = 2, overflow = TextOverflow.Ellipsis)
                playing.artist?.let { BasicText(it, style = style(14), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            TileLabel("now playing")
        }
    }
}
