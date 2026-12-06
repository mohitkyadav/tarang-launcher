package com.tarang.launcher.ui

import android.app.ActivityOptions
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.Stable
import androidx.compose.foundation.lazy.rememberLazyListState
import com.tarang.launcher.data.MonoArt
import com.tarang.launcher.data.MetroTileStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxScope
import com.tarang.launcher.data.TvArtwork
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import com.tarang.launcher.data.AppInfo
import com.tarang.launcher.data.IconLoader
import com.tarang.launcher.data.LauncherSettings
import com.tarang.launcher.data.TileArt
import com.tarang.launcher.data.TileSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Windows 8.1 start screen geometry, sized for a 960×540dp TV. The grid unit is a small tile (46dp).
// A column is 4 units wide and 6 units high: three rows of medium tiles. See [TileSize].
private const val COLUMN_UNITS_W = 4
private const val COLUMN_UNITS_H = 6
private val SmallTile = 46.dp
private val Gap = 5.dp

/** The size in dp of [units] grid units, with the gaps between them. */
private fun span(units: Int): Dp = SmallTile * units + Gap * (units - 1)

/** One grid step: a small tile and one gap. */
private val Step = SmallTile + Gap
private val ColumnWidth = span(COLUMN_UNITS_W)
private val ColumnHeight = span(COLUMN_UNITS_H)
private val SideMargin = 80.dp

// The space between two tile groups (the apps, then the live tiles), as on the Windows 8 start screen.
private val GroupGap = 48.dp

// The focus frame sits inside the tile edge: a white band between two thin dark lines, so it shows on
// a white tile and on a dark one. The focused tile also grows by FocusGrow on its long side (half on
// each side). That stays inside the 5dp gap, so the tile never touches its neighbour.
private val FocusOutline = 3.dp
private val FocusShadow = 1.dp
private val FocusGrow = 4.dp

// If a started app has not covered the launcher after this long, bring the tiles back.
private const val LAUNCH_COVER_TIMEOUT_MS = 8_000L

// The demo's pause between the old page leaving and the new page arriving.
private const val PAGE_GAP_MS = 40f

// The longest wait for the system to finish showing the launcher before the tiles swing in anyway.
private const val RETURN_WAIT_MAX_MS = 1_000L

private val WallpaperDim = Color.Black.copy(alpha = 0.15f)

// A light shade on each see-through tile, so the white logos read on a bright part of the wallpaper.
private val SeeThroughTint = Color.Black.copy(alpha = 0.12f)

// The wallpaper is this much wider (and higher) than the screen, for the parallax.
private const val PARALLAX_EXTRA = 0.06f

/** How far the tiles are scrolled, from 0 (start) to 1 (end). The wallpaper parallax reads it. */
@Stable
class MetroParallax {
    var progress by mutableFloatStateOf(0f)
}

// The tile in Move mode is the only one at full brightness.
private val MoveDim = Color.Black.copy(alpha = 0.5f)

private val TitleStyle = TextStyle(color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
private val HintStyle = TextStyle(color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)

/** True while a tile is in Move mode: the other tiles are dimmed. */
private val LocalMoveMode = staticCompositionLocalOf { false }

/** The recorded wallpaper that the see-through tiles show. Null in the solid style. */
private val LocalBackdrop = staticCompositionLocalOf<GraphicsLayer?> { null }

// The title sits near the top. The tiles are centred in the space under it.
private val TitleTop = 40.dp
private val TilesTop = 36.dp

private val LabelStyle = TextStyle(color = Color.White, fontSize = 13.sp)

/** Where a Metro tile opens the settings page. */
enum class MetroSettingsTarget { MAIN, WEATHER, UPDATES }

/** One tile in the layout: an app, or a live tile. [key] is unique; it also names the turnstile slot. */
private sealed interface Cell {
    val key: String
    val size: TileSize

    data class App(val app: AppInfo, override val size: TileSize) : Cell {
        override val key: String get() = app.packageName
    }

    data class Live(val kind: LiveKind, override val size: TileSize) : Cell {
        override val key: String get() = liveKey(kind)
    }
}

/** A tile placed in a column, at grid unit [x], [y]. */
private class Placed(val cell: Cell, val x: Int, val y: Int)

/**
 * The places a tile can take in a column, in fill order: the medium-tile blocks left to right, then
 * top to bottom, and inside a block the small places in the same order. So four small tiles fill one
 * medium block, as on Windows 8.1. A tile bigger than small starts only at a block corner.
 */
private val FillOrder: List<Pair<Int, Int>> = buildList {
    for (by in 0 until COLUMN_UNITS_H / 2) for (bx in 0 until COLUMN_UNITS_W / 2) {
        for (sy in 0..1) for (sx in 0..1) add((bx * 2 + sx) to (by * 2 + sy))
    }
}

/**
 * Packs the cells into columns. Each tile goes into the first free place that fits it, in the first
 * column that has one. So a later small or medium tile fills a hole that a wide tile left in an
 * earlier column, and the start screen has no gaps. When no column has room, a new column starts.
 */
private fun packColumns(cells: List<Cell>): List<List<Placed>> {
    val columns = ArrayList<ArrayList<Placed>>()
    val grids = ArrayList<BooleanArray>()
    fun fits(used: BooleanArray, x: Int, y: Int, w: Int, h: Int): Boolean {
        if (x + w > COLUMN_UNITS_W || y + h > COLUMN_UNITS_H) return false
        for (j in y until y + h) for (i in x until x + w) if (used[j * COLUMN_UNITS_W + i]) return false
        return true
    }
    fun place(used: BooleanArray, w: Int, h: Int): Pair<Int, Int>? = FillOrder.firstOrNull { (x, y) ->
        (w == 1 && h == 1 || (x % 2 == 0 && y % 2 == 0)) && fits(used, x, y, w, h)
    }
    for (cell in cells) {
        val w = cell.size.w
        val h = cell.size.h
        var col = -1
        var spot: Pair<Int, Int>? = null
        for (c in grids.indices) {
            spot = place(grids[c], w, h)
            if (spot != null) {
                col = c
                break
            }
        }
        if (spot == null) {
            grids.add(BooleanArray(COLUMN_UNITS_W * COLUMN_UNITS_H))
            columns.add(ArrayList())
            col = grids.lastIndex
            spot = place(grids[col], w, h)!!
        }
        val used = grids[col]
        for (j in spot.second until spot.second + h) for (i in spot.first until spot.first + w) {
            used[j * COLUMN_UNITS_W + i] = true
        }
        columns[col].add(Placed(cell, spot.first, spot.second))
    }
    return columns
}

/**
 * The Metro home: the app tiles, then a last group of live tiles (clock, weather, music, Frame Art,
 * settings), over the wallpaper that is set in Settings. Selecting a tile swings the tiles out with
 * the turnstile, then opens what the tile stands for. When the launcher shows again, the tiles swing
 * back in.
 *
 * The wallpaper is one still image ([background]). A frame of the turnstile redraws the visible tiles
 * and recomposes nothing. The live tiles change only once a minute, or when they flip.
 *
 * [enterDirection] is the turnstile direction for the first appearance: forward at start-up, back
 * when the user returns from the settings page.
 */
@Composable
fun MetroHome(
    background: @Composable () -> Unit,
    apps: List<AppInfo>,
    favorites: Set<String>,
    iconLoader: IconLoader,
    launchApp: (packageName: String, options: Bundle?) -> Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideApp: (String) -> Unit,
    onAppInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onResize: (String, TileSize) -> Unit,
    onMetroOrder: (List<String>) -> Unit,
    settings: LauncherSettings,
    isDark: Boolean,
    weather: WeatherData?,
    nowPlaying: NowPlaying?,
    updateAvailable: Boolean,
    onOpenSettings: (MetroSettingsTarget) -> Unit,
    enterDirection: TurnDirection,
    enterAnimationsDone: StateFlow<Int>?,
    modifier: Modifier = Modifier,
) {
    // At home, Back does nothing (as on the glass home).
    BackHandler(enabled = true) { }
    val seeThrough = settings.metroTileStyle == MetroTileStyle.SEE_THROUGH
    // The wallpaper is recorded once into this layer. In the solid style it is drawn full screen. In
    // the see-through style the screen stays black, and each tile draws its own part of the layer.
    val backdrop = rememberGraphicsLayer()
    val parallax = remember { MetroParallax() }
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // The wallpaper stays still: only the tiles swing.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    if (!seeThrough) drawLayer(backdrop)
                },
        ) {
            // Parallax: the wallpaper is a little larger than the screen, and it slides by that extra
            // width over the whole scroll. So it moves more slowly than the tiles (Windows Phone 8.1).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1f + PARALLAX_EXTRA
                        scaleY = 1f + PARALLAX_EXTRA
                        translationX = size.width * PARALLAX_EXTRA / 2f * (1f - 2f * parallax.progress)
                    },
            ) {
                background()
            }
            // A light dark layer, so the tiles stand out from a busy or bright wallpaper.
            Box(modifier = Modifier.fillMaxSize().background(WallpaperDim))
        }
        if (apps.isNotEmpty()) CompositionLocalProvider(
            LocalSeeThrough provides seeThrough,
            LocalMetroAccent provides Color(settings.metroAccent),
            LocalBackdrop provides if (seeThrough) backdrop else null,
        ) {
            MetroStart(
                apps = apps,
                favorites = favorites,
                iconLoader = iconLoader,
                launchApp = launchApp,
                onToggleFavorite = onToggleFavorite,
                onHideApp = onHideApp,
                onAppInfo = onAppInfo,
                onUninstall = onUninstall,
                onResize = onResize,
                onMetroOrder = onMetroOrder,
                parallax = parallax,
                settings = settings,
                isDark = isDark,
                weather = weather,
                nowPlaying = nowPlaying,
                updateAvailable = updateAvailable,
                onOpenSettings = onOpenSettings,
                enterDirection = enterDirection,
                enterAnimationsDone = enterAnimationsDone,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MetroStart(
    apps: List<AppInfo>,
    favorites: Set<String>,
    iconLoader: IconLoader,
    launchApp: (packageName: String, options: Bundle?) -> Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideApp: (String) -> Unit,
    onAppInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onResize: (String, TileSize) -> Unit,
    onMetroOrder: (List<String>) -> Unit,
    parallax: MetroParallax,
    settings: LauncherSettings,
    isDark: Boolean,
    weather: WeatherData?,
    nowPlaying: NowPlaying?,
    updateAvailable: Boolean,
    onOpenSettings: (MetroSettingsTarget) -> Unit,
    enterDirection: TurnDirection,
    enterAnimationsDone: StateFlow<Int>?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Follow the system animator scale: 0 turns the animation off; other values stretch it.
    val timeScale = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    val animate = timeScale > 0f
    // Hide the tiles before the first frame, so the entry animation starts from nothing.
    val turnstile = remember { Turnstile(timeScale).apply { if (animate) holdHidden(enterDirection) } }

    // One job at a time drives the tiles, so a return can never overlap a launch.
    var motion by remember { mutableStateOf<Job?>(null) }
    fun play(block: suspend () -> Unit) {
        motion?.cancel()
        motion = scope.launch { block() }
    }

    var awaitingCover by remember { mutableStateOf(false) }
    var returnPending by remember { mutableStateOf(false) }
    // The enter-animation count when the launcher stopped. A higher count means the system has
    // finished showing the launcher again.
    var animationsAtStop by remember { mutableIntStateOf(0) }

    // Frame Art: the tiles swing out, the art fills the screen, and any key brings the tiles back.
    var frameOn by remember { mutableStateOf(false) }
    // Swallow the rest of the key press that closed Frame Art (no stray click on the tile under it).
    var wakingUp by remember { mutableStateOf(false) }
    val frameNav = remember { FrameNavState() }
    var interaction by remember { mutableIntStateOf(0) }

    // Entry: wait one frame so every visible tile has its place, then swing in.
    LaunchedEffect(Unit) {
        if (animate) play { withFrameMillis { }; turnstile.playIn(enterDirection) }
    }

    // The launcher stops when an app covers it (or the screen sleeps). Hide the tiles then, and swing
    // them back in when it starts again.
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    frameOn = false
                    wakingUp = false
                    if (animate) {
                        motion?.cancel()
                        awaitingCover = false
                        turnstile.holdHidden(TurnDirection.BACK)
                        animationsAtStop = enterAnimationsDone?.value ?: 0
                        returnPending = true
                    } else {
                        turnstile.reset()
                    }
                }
                Lifecycle.Event.ON_START -> if (returnPending) {
                    returnPending = false
                    play {
                        // As in the demo, the old page goes first: wait until the system has removed
                        // the app (the launcher's enter animation is complete), then the 40ms gap.
                        val done = enterAnimationsDone
                        if (done != null) {
                            withTimeoutOrNull(RETURN_WAIT_MAX_MS) { done.first { it > animationsAtStop } }
                        }
                        delay((PAGE_GAP_MS * timeScale).toLong())
                        withFrameMillis { }
                        turnstile.playIn(TurnDirection.BACK)
                    }
                }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    /** Swings the tiles out ([tappedKey] last), then runs [then]. Ignored while the tiles move. */
    fun leave(tappedKey: String?, then: suspend () -> Unit) {
        if (turnstile.busy || awaitingCover || frameOn) return
        if (!animate) {
            scope.launch { then() }
            return
        }
        play {
            turnstile.playOut(TurnDirection.FORWARD, tappedKey)
            then()
        }
    }

    fun open(packageName: String, tappedKey: String) {
        // No system open animation: the tiles have already left, so the app just appears.
        val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        leave(tappedKey) {
            if (!launchApp(packageName, options)) {
                if (animate) turnstile.playIn(TurnDirection.BACK)
                return@leave
            }
            if (!animate) return@leave
            awaitingCover = true
            delay(LAUNCH_COVER_TIMEOUT_MS)
            // Still here and nothing covered the launcher: bring the tiles back.
            if (awaitingCover && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                awaitingCover = false
                turnstile.playIn(TurnDirection.BACK)
            }
        }
    }

    fun enterFrame(tappedKey: String?) = leave(tappedKey) { frameOn = true }

    fun exitFrame() {
        frameOn = false
        wakingUp = true
        interaction++
        if (animate) {
            play {
                delay((PAGE_GAP_MS * timeScale).toLong())
                turnstile.playIn(TurnDirection.BACK)
            }
        } else {
            turnstile.reset()
        }
    }

    fun settingsFrom(target: MetroSettingsTarget, tappedKey: String) = leave(tappedKey) { onOpenSettings(target) }

    // Frame Art starts by itself after the idle time set in Settings, only while the home is resumed.
    val autoStartMs = settings.frameAutoStartSec * 1000L
    LaunchedEffect(interaction, autoStartMs, frameOn, lifecycle) {
        if (autoStartMs <= 0L || frameOn) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(autoStartMs)
            enterFrame(null)
        }
    }

    // The apps, then the live tiles. A live tile is there only when it has something to show.
    val hasWeather = settings.weatherOnHome && weather != null
    // The playing app's own tile becomes live. The separate now playing tile shows only when the
    // playing app has no tile here (for example, a hidden app).
    val playingPkg = nowPlaying?.packageName
    val hasMusic = nowPlaying != null && apps.none { it.packageName == playingPkg }
    // An app without a chosen size is wide when it is a favourite, otherwise medium.
    fun sizeOf(app: AppInfo): TileSize = settings.metroTileSizes[app.packageName]
        ?: if (app.packageName in favorites) TileSize.WIDE else TileSize.MEDIUM
    // Move mode: [moving] is the tile that moves, and [moveOrder] is the order while it moves. After a
    // move, [savedOrder] holds the new order until the settings store gives it back.
    var moving by remember { mutableStateOf<String?>(null) }
    var moveOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    var savedOrder by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(settings.metroOrder) { if (settings.metroOrder == savedOrder) savedOrder = null }
    val order = if (moving != null) moveOrder else savedOrder ?: settings.metroOrder
    val orderedApps = remember(apps, order) {
        // Apps in the saved order first, then the rest in the default order (favourites first).
        val index = HashMap<String, Int>(order.size).apply { order.forEachIndexed { i, k -> put(k, i) } }
        apps.sortedBy { index[it.packageName] ?: Int.MAX_VALUE }
    }
    val appColumns = remember(orderedApps, favorites, settings.metroTileSizes) {
        packColumns(orderedApps.map { Cell.App(it, sizeOf(it)) })
    }
    // A live tile without a chosen size: clock, weather and music are wide; the others are medium.
    fun sizeOf(kind: LiveKind): TileSize = settings.metroTileSizes[liveKey(kind)] ?: when (kind) {
        LiveKind.CLOCK, LiveKind.WEATHER, LiveKind.MUSIC -> TileSize.WIDE
        LiveKind.PHOTOS, LiveKind.SETTINGS -> TileSize.MEDIUM
    }
    val liveColumns = remember(hasWeather, hasMusic, settings.metroTileSizes) {
        packColumns(
            buildList {
                add(LiveKind.CLOCK)
                if (hasWeather) add(LiveKind.WEATHER)
                if (hasMusic) add(LiveKind.MUSIC)
                add(LiveKind.PHOTOS)
                add(LiveKind.SETTINGS)
            }.map { Cell.Live(it, sizeOf(it)) },
        )
    }
    val firstKey = orderedApps.first().packageName
    val firstTile = remember { FocusRequester() }
    val movingTile = remember { FocusRequester() }
    val listState = rememberLazyListState()

    fun startMove(app: AppInfo) {
        moveOrder = orderedApps.map { it.packageName }
        moving = app.packageName
    }

    fun stepMove(delta: Int) {
        val key = moving ?: return
        val i = moveOrder.indexOf(key)
        val j = (i + delta).coerceIn(0, moveOrder.lastIndex)
        if (i != j) moveOrder = moveOrder.toMutableList().apply { add(j, removeAt(i)) }
    }

    fun finishMove() {
        savedOrder = moveOrder
        onMetroOrder(moveOrder)
        moving = null
        wakingUp = true // swallow the rest of the key press that ended the move
    }

    // Keep focus on the moving tile. When it changes column it is a new tile, so focus it again,
    // and scroll first when its column is off screen.
    LaunchedEffect(moving, moveOrder) {
        val key = moving ?: return@LaunchedEffect
        val column = appColumns.indexOfFirst { col -> col.any { it.cell.key == key } }
        if (column >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == column }) {
            listState.scrollToItem(column)
        }
        withFrameMillis { }
        runCatching { movingTile.requestFocus() }
    }

    // The parallax progress, from the scroll position. The columns all have one width, except the
    // spacer between the groups.
    val columnPx = with(LocalDensity.current) { ColumnWidth.toPx() }
    val gapPx = with(LocalDensity.current) { Gap.toPx() }
    val spacerPx = with(LocalDensity.current) { (GroupGap - Gap * 2).toPx() }
    val sidePx = with(LocalDensity.current) { SideMargin.toPx() }
    LaunchedEffect(listState, appColumns.size, liveColumns.size) {
        val spacer = appColumns.size
        val count = appColumns.size + 1 + liveColumns.size
        fun width(i: Int) = if (i == spacer) spacerPx else columnPx
        val total = sidePx * 2 + gapPx * (count - 1) + (0 until count).sumOf { width(it).toDouble() }.toFloat()
        snapshotFlow {
            val first = listState.firstVisibleItemIndex
            var scrolled = listState.firstVisibleItemScrollOffset.toFloat()
            for (i in 0 until first) scrolled += width(i) + gapPx
            val max = total - listState.layoutInfo.viewportSize.width
            if (max <= 0f) 0f else (scrolled / max).coerceIn(0f, 1f)
        }.collect { parallax.progress = it }
    }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    var resizeApp by remember { mutableStateOf<AppInfo?>(null) }
    var resizeLive by remember { mutableStateOf<LiveKind?>(null) }
    val density = LocalDensity.current
    val bringIntoView = remember(density) { edgeBringIntoView(with(density) { SideMargin.toPx() }) }
    val flip = settings.metroTileFlip
    val paused: () -> Boolean = { turnstile.busy }

    @Composable
    fun CellTile(cell: Cell) {
        when (cell) {
            is Cell.App -> AppTile(
                app = cell.app,
                size = cell.size,
                iconLoader = iconLoader,
                turnstile = turnstile,
                focusRequester = when (cell.key) {
                    moving -> movingTile
                    firstKey -> firstTile
                    else -> null
                },
                artwork = settings.useAppArtwork && cell.key in settings.artworkApps,
                playing = nowPlaying?.takeIf { it.packageName == cell.key },
                flip = flip,
                paused = paused,
                onClick = { open(cell.app.packageName, cell.key) },
                onLongClick = { menuApp = cell.app },
            )
            is Cell.Live -> MetroTileFrame(
                key = cell.key,
                tileSize = cell.size,
                turnstile = turnstile,
                focusRequester = null,
                onClick = {
                    when (cell.kind) {
                        LiveKind.CLOCK, LiveKind.PHOTOS -> enterFrame(cell.key)
                        LiveKind.WEATHER -> settingsFrom(MetroSettingsTarget.WEATHER, cell.key)
                        LiveKind.MUSIC -> nowPlaying?.let { open(it.packageName, cell.key) }
                        LiveKind.SETTINGS -> settingsFrom(
                            if (updateAvailable) MetroSettingsTarget.UPDATES else MetroSettingsTarget.MAIN,
                            cell.key,
                        )
                    }
                },
                // A live tile has no app actions: holding OK opens the size menu at once.
                onLongClick = { resizeLive = cell.kind },
            ) {
                when (cell.kind) {
                    LiveKind.CLOCK -> ClockTile(cell.size, flip, paused)
                    LiveKind.WEATHER -> weather?.let { WeatherTile(it, settings.weatherCity, cell.size, flip, paused) }
                    LiveKind.MUSIC -> nowPlaying?.let { MusicTile(it, cell.size, flip, paused) }
                    LiveKind.PHOTOS -> FrameArtTile(cell.size)
                    LiveKind.SETTINGS -> SettingsTile(cell.size, updateAvailable)
                }
            }
        }
    }

    @Composable
    fun TileColumn(col: List<Placed>) {
        Box(modifier = Modifier.size(width = ColumnWidth, height = ColumnHeight)) {
            for (p in col) {
                // Keyed, so a tile that changes place in its column keeps its state.
                key(p.cell.key) {
                    Box(modifier = Modifier.offset(x = Step * p.x, y = Step * p.y)) { CellTile(p.cell) }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                turnstile.screenW = it.width.toFloat()
                turnstile.screenH = it.height.toFloat()
            }
            .onPreviewKeyEvent { e ->
                when {
                    // Frame Art is up. In a folder slideshow, Left and Right page through the photos;
                    // any other key closes it.
                    frameOn -> {
                        if (e.type == KeyEventType.KeyDown) {
                            when {
                                frameNav.canPage && e.key == Key.DirectionRight -> frameNav.next()
                                frameNav.canPage && e.key == Key.DirectionLeft -> frameNav.previous()
                                else -> exitFrame()
                            }
                        }
                        true
                    }
                    wakingUp -> {
                        if (e.type == KeyEventType.KeyUp) wakingUp = false
                        true
                    }
                    // Move mode: the arrows move the tile one place earlier or later; OK or Back ends it.
                    moving != null -> {
                        if (e.type == KeyEventType.KeyDown) {
                            interaction++ // restarts the Frame Art idle timer
                            when (e.key) {
                                Key.DirectionLeft, Key.DirectionUp -> stepMove(-1)
                                Key.DirectionRight, Key.DirectionDown -> stepMove(1)
                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Back, Key.Escape -> finishMove()
                                else -> {}
                            }
                        }
                        true
                    }
                    else -> {
                        if (e.type == KeyEventType.KeyDown) interaction++ // restarts the Frame Art idle timer
                        // Ignore keys while the tiles move or wait hidden (the demo's "busy").
                        turnstile.busy || awaitingCover
                    }
                }
            },
    ) {
        // The "Start" title, as on the Windows 8 start screen. It swings out and in with the tiles.
        val titleSlot = remember { TurnstileSlot("title") }
        DisposableEffect(titleSlot) {
            turnstile.attach(titleSlot)
            onDispose { turnstile.release(titleSlot) }
        }
        BasicText(
            text = "Start",
            style = TitleStyle,
            modifier = Modifier
                .padding(start = SideMargin, top = TitleTop)
                .turnstileTile(turnstile, titleSlot),
        )
        if (moving != null) {
            BasicText(
                text = "Move the tile with the arrows. Press OK when it is in place.",
                style = HintStyle,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = SideMargin, bottom = 40.dp),
            )
        }
        CompositionLocalProvider(
            LocalBringIntoViewSpec provides bringIntoView,
            LocalMoveMode provides (moving != null),
        ) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(top = TilesTop),
                contentPadding = PaddingValues(horizontal = SideMargin),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(appColumns, key = { col -> "c:" + col.first().cell.key }) { col -> TileColumn(col) }
                item(key = "group-gap") { Spacer(Modifier.width(GroupGap - Gap * 2)) }
                items(liveColumns, key = { col -> "c:" + col.first().cell.key }) { col -> TileColumn(col) }
            }
        }

        if (frameOn) {
            Box(modifier = Modifier.fillMaxSize()) {
                // The "current wallpaper" source draws nothing here: the still wallpaper shows instead.
                FrameArtContent(
                    settings = settings,
                    drift = settings.frameMotion,
                    driftAmount = { 1f },
                    cycle = true,
                    isDark = isDark,
                    nav = frameNav,
                    modifier = Modifier.fillMaxSize(),
                )
                if (settings.frameNightDim) NightDimScrim(modifier = Modifier.fillMaxSize())
                if (settings.frameClock) {
                    FrameClock(
                        position = settings.frameClockPosition,
                        size = settings.frameClockSize,
                        showDate = settings.frameShowDate,
                        weather = if (settings.frameWeather) weather else null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { firstTile.requestFocus() } }

    menuApp?.let { app ->
        AppContextMenu(
            appLabel = app.label,
            isFavorite = app.packageName in favorites,
            onToggleFavorite = { onToggleFavorite(app.packageName) },
            onMove = null,
            onDismiss = { menuApp = null },
            onAppInfo = { onAppInfo(app.packageName) },
            onUninstall = { onUninstall(app.packageName) },
            onHide = { onHideApp(app.packageName) },
            onResize = { menuApp = null; resizeApp = app },
            onMoveTile = { menuApp = null; startMove(app) },
        )
    }

    resizeApp?.let { app ->
        val sizes = TileSize.entries
        TileSizeMenu(
            appLabel = app.label,
            labels = sizes.map { it.label },
            selected = sizes.indexOf(sizeOf(app)),
            onPick = { i -> onResize(app.packageName, sizes[i]) },
            onDismiss = { resizeApp = null },
        )
    }

    resizeLive?.let { kind ->
        val sizes = TileSize.entries
        TileSizeMenu(
            appLabel = kind.label,
            labels = sizes.map { it.label },
            selected = sizes.indexOf(sizeOf(kind)),
            onPick = { i -> onResize(liveKey(kind), sizes[i]) },
            onDismiss = { resizeLive = null },
        )
    }
}

/** The key a live tile's size is saved under (the same key the turnstile uses). */
private fun liveKey(kind: LiveKind): String = "live:${kind.name}"

private val LiveKind.label: String
    get() = when (this) {
        LiveKind.CLOCK -> "clock"
        LiveKind.WEATHER -> "weather"
        LiveKind.MUSIC -> "now playing"
        LiveKind.PHOTOS -> "frame art"
        LiveKind.SETTINGS -> "settings"
    }

private val TileSize.label: String
    get() = when (this) {
        TileSize.SMALL -> "Small"
        TileSize.MEDIUM -> "Medium"
        TileSize.WIDE -> "Wide"
        TileSize.LARGE -> "Large"
    }

/**
 * Scrolls only when the focused tile is not fully on screen, and then keeps [edgePx] of space beside
 * it (the same as the side margin). The TV default keeps the focused item at a fixed pivot, which
 * scrolls on every move.
 */
@OptIn(ExperimentalFoundationApi::class)
private fun edgeBringIntoView(edgePx: Float): BringIntoViewSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val lead = offset - edgePx
        val trail = offset + size + edgePx - containerSize
        return when {
            lead < 0f -> lead
            trail > 0f -> trail
            else -> 0f
        }
    }
}

/**
 * One flat, square-cornered tile that takes part in the turnstile under [key]. Focus draws a white
 * frame on the inside edge of the tile.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MetroTileFrame(
    key: String,
    tileSize: TileSize,
    turnstile: Turnstile,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    // Each tile owns its slot. Two copies of a moving tile never share one, so the removal of the old
    // copy cannot take the slot from the new copy (that left the new copy out of the animation).
    val slot = remember(key) { TurnstileSlot(key) }
    DisposableEffect(slot) {
        turnstile.attach(slot)
        onDispose { turnstile.release(slot) }
    }
    var focused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .turnstileTile(turnstile, slot)
            .size(width = span(tileSize.w), height = span(tileSize.h))
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        // Pressed: the tile sinks in a little before it swings away (the Windows Phone press).
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusScale(tileSize), pressedScale = PRESSED_SCALE),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Black,
            focusedContainerColor = Color.Black,
            pressedContainerColor = Color.Black,
        ),
    ) {
        // The frame is drawn inside the Surface, so it grows with the focused tile.
        val backdrop = LocalBackdrop.current
        val moveMode = LocalMoveMode.current
        // The tile's place on screen. A scroll changes it, and the tile then draws its new part of the
        // wallpaper, so the wallpaper stays still while the tiles move over it.
        var origin by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdrop == null) {
                        Modifier
                    } else {
                        Modifier
                            .onGloballyPositioned { origin = it.positionInRoot() }
                            .drawBehind {
                                clipRect {
                                    translate(-origin.x, -origin.y) { drawLayer(backdrop) }
                                }
                                drawRect(SeeThroughTint)
                            }
                    },
                )
                .drawWithContent {
                    drawContent()
                    if (moveMode && !focused) drawRect(MoveDim)
                    if (focused) drawFocusFrame()
                },
        ) {
            content()
        }
    }
}

/**
 * The see-through face of an app (Windows Phone 8.1): a white logo over the wallpaper. A small tile
 * shows the icon shape, or the first letter. The other sizes show the banner's logo, else the icon
 * shape with the name, else the name in thin text.
 */
@Composable
private fun MonoFace(app: AppInfo, size: TileSize, iconLoader: IconLoader) {
    val mono: MonoArt? by produceState<MonoArt?>(initialValue = null, app.packageName) {
        value = iconLoader.loadMono(app)
    }
    val m = mono ?: return
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            size == TileSize.SMALL -> {
                val glyph = m.glyph
                if (glyph != null) {
                    Image(
                        bitmap = glyph,
                        contentDescription = app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.align(Alignment.Center).size(span(1) * 0.6f),
                    )
                } else {
                    BasicText(
                        app.label.take(1).uppercase(),
                        style = MonoNameStyle.copy(fontSize = 22.sp),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            m.wordmark != null -> Image(
                bitmap = m.wordmark,
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.74f)
                    .fillMaxHeight(if (size == TileSize.LARGE) 0.3f else 0.42f),
            )
            m.glyph != null -> {
                Image(
                    bitmap = m.glyph,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.align(Alignment.Center).size(span(minOf(size.w, size.h)) * 0.42f),
                )
                MonoLabel(app.label)
            }
            else -> BasicText(
                app.label,
                style = MonoNameStyle.copy(fontSize = if (size == TileSize.MEDIUM) 18.sp else 24.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun BoxScope.MonoLabel(text: String) {
    BasicText(
        text = text,
        style = LabelStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
    )
}

private val MonoNameStyle = TextStyle(color = Color.White, fontWeight = FontWeight.Light)

private const val PRESSED_SCALE = 0.94f

/** The focused scale that makes the long side of a tile [FocusGrow] longer. */
private fun focusScale(size: TileSize): Float = 1f + FocusGrow / span(maxOf(size.w, size.h))

/** Draws the focus frame on the inside edge: a dark line, a white band, then a dark line. */
private fun ContentDrawScope.drawFocusFrame() {
    val edge = FocusShadow.toPx()
    val band = FocusOutline.toPx()
    fun ring(inset: Float, width: Float, color: Color) {
        val i = inset + width / 2f
        drawRect(
            color = color,
            topLeft = Offset(i, i),
            size = Size(size.width - i * 2f, size.height - i * 2f),
            style = Stroke(width = width),
        )
    }
    ring(0f, edge, Color.Black.copy(alpha = 0.45f))
    ring(edge, band, Color.White)
    ring(edge + band, edge, Color.Black.copy(alpha = 0.35f))
}

/** An app tile: the app's own face, or a live tile of its posters when App artwork is on for it. */
@Composable
private fun AppTile(
    app: AppInfo,
    size: TileSize,
    iconLoader: IconLoader,
    turnstile: Turnstile,
    focusRequester: FocusRequester?,
    artwork: Boolean,
    playing: NowPlaying?,
    flip: Boolean,
    paused: () -> Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    MetroTileFrame(
        key = app.packageName,
        tileSize = size,
        turnstile = turnstile,
        focusRequester = focusRequester,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        if (playing != null) {
            // The playing app's tile flips between its own face and what plays.
            FlipFaces(enabled = flip, startDelayMs = 1_000L, paused = paused) { face ->
                if (face % 2 == 0) AppFace(app, size, iconLoader) else NowPlayingFace(playing, size)
            }
        } else if (artwork) {
            ArtworkFaces(app, size, iconLoader, flip, paused)
        } else {
            AppFace(app, size, iconLoader)
        }
    }
}

/**
 * The live tile of an app with App artwork on: it flips between the app's own face and the posters
 * that the app publishes to the TV home screen, one poster on each other flip (as the Windows 8
 * video and music tiles did). With no posters, it is a normal app tile.
 */
@Composable
private fun ArtworkFaces(
    app: AppInfo,
    size: TileSize,
    iconLoader: IconLoader,
    flip: Boolean,
    paused: () -> Boolean,
) {
    val context = LocalContext.current
    val uris by produceState<List<String>>(initialValue = emptyList(), app.packageName) {
        value = TvArtwork.posterUris(context, app.packageName).shuffled()
    }
    if (uris.isEmpty()) {
        AppFace(app, size, iconLoader)
        return
    }
    val density = LocalDensity.current
    val reqW = with(density) { span(size.w).roundToPx() }
    val reqH = with(density) { span(size.h).roundToPx() }
    // The decoded posters by poster number: the shown one and the next one only.
    val posters = remember(uris, reqW, reqH) { mutableStateMapOf<Int, ImageBitmap>() }
    // Odd faces are posters: face 1 is poster 0, face 3 is poster 1, and so on.
    fun posterOf(face: Int) = (face / 2) % uris.size
    // Each artwork tile starts at its own time, so they do not all flip together.
    val startDelay = remember(app.packageName) { (app.packageName.hashCode() and 0x7fffffff) % 6_000L + 1_500L }
    FlipFaces(
        enabled = flip,
        startDelayMs = startDelay,
        paused = paused,
        prepare = { next ->
            if (next % 2 == 1) {
                val i = posterOf(next)
                if (!posters.containsKey(i)) {
                    ArtworkLoader.load(context, uris[i], reqW, reqH)?.let { bmp ->
                        posters.keys.filter { it != i && it != posterOf(next - 2) }.forEach { posters.remove(it) }
                        posters[i] = bmp
                    }
                }
            }
        },
    ) { face ->
        val poster = if (face % 2 == 1) posters[posterOf(face)] else null
        if (poster == null) {
            AppFace(app, size, iconLoader)
        } else {
            Image(bitmap = poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (size != TileSize.SMALL) {
                // A short dark ramp keeps the name readable over a bright poster.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))),
                )
                BasicText(
                    text = app.label,
                    style = LabelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                )
            }
        }
    }
}

/**
 * The app's own face. An app with a banner shows the banner: it fills a wide tile, and it sits on its
 * own edge colour in the other sizes. An app without a banner shows its icon on the accent colour, and
 * its name too, except on a small tile (as on Windows 8.1).
 */
@Composable
private fun AppFace(app: AppInfo, size: TileSize, iconLoader: IconLoader) {
    if (LocalSeeThrough.current) {
        MonoFace(app, size, iconLoader)
        return
    }
    val accent = LocalMetroAccent.current
    val art: TileArt? by produceState<TileArt?>(initialValue = null, app.packageName) {
        value = iconLoader.loadTile(app)
    }
    val wide = size == TileSize.WIDE
    val iconSize = if (size == TileSize.SMALL) span(1) * 0.62f else span(minOf(size.w, size.h)) * 0.42f
    when (val a = art) {
        is TileArt.Banner -> {
            if (size == TileSize.SMALL) {
                // A 16:9 banner is too small to read in a small tile. Show the app icon on the
                // banner's edge colour, as the Windows 8.1 small tiles show an icon only.
                val edge = remember(a) {
                    runCatching { Color(a.image.asAndroidBitmap().getPixel(0, 0)) }.getOrDefault(accent)
                }
                val icon: ImageBitmap? by produceState<ImageBitmap?>(initialValue = null, app.packageName) {
                    value = iconLoader.loadIcon(app)
                }
                Box(modifier = Modifier.fillMaxSize().background(edge)) {
                    icon?.let {
                        Image(
                            bitmap = it,
                            contentDescription = app.label,
                            modifier = Modifier.align(Alignment.Center).size(span(1) * 0.7f),
                        )
                    }
                }
            } else if (wide) {
                Image(
                    bitmap = a.image,
                    contentDescription = app.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                // Banners are 16:9. In a square tile, centre the banner on its own edge colour, so it
                // reads as one branded tile.
                val edge = remember(a) {
                    runCatching { Color(a.image.asAndroidBitmap().getPixel(0, 0)) }.getOrDefault(accent)
                }
                Box(modifier = Modifier.fillMaxSize().background(edge), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = a.image,
                        contentDescription = app.label,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }

        is TileArt.Fallback -> Box(modifier = Modifier.fillMaxSize().background(accent)) {
            a.icon?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.Center).size(iconSize),
                )
            }
            if (size != TileSize.SMALL) BasicText(
                text = app.label,
                style = LabelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            )
        }

        null -> Box(modifier = Modifier.fillMaxSize().background(accent))
    }
}
