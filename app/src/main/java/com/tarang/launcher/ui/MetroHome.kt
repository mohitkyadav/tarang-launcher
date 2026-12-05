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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import com.tarang.launcher.data.AppInfo
import com.tarang.launcher.data.IconLoader
import com.tarang.launcher.data.TileArt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Windows 8 start screen geometry, sized for a 960×540dp TV: three rows of square "medium" tiles. A
// "wide" tile is two mediums and the gap between them.
private const val ROWS = 3
private val TileUnit = 136.dp
private val Gap = 8.dp
private val WideWidth = TileUnit * 2 + Gap
private val ColumnHeight = TileUnit * ROWS + Gap * (ROWS - 1)
private val SideMargin = 80.dp

/** The tile colour from the reference demo (cobalt). */
private val Accent = Color(0xFF0050EF)
private val FocusOutline = 3.dp
private val FocusGap = 3.dp

// If a started app has not covered the launcher after this long, bring the tiles back.
private const val LAUNCH_COVER_TIMEOUT_MS = 8_000L

// The demo's pause between the old page leaving and the new page arriving.
private const val PAGE_GAP_MS = 40f

// The longest wait for the system to finish showing the launcher before the tiles swing in anyway.
private const val RETURN_WAIT_MAX_MS = 1_000L

private val LabelStyle = TextStyle(color = Color.White, fontSize = 15.sp)

/** One row of a tile column: a wide tile, or one or two medium tiles side by side. */
private sealed interface MetroRow {
    data class Wide(val app: AppInfo) : MetroRow
    data class Pair(val left: AppInfo, val right: AppInfo?) : MetroRow
}

/**
 * Packs the tiles into columns of [ROWS] rows, top to bottom, then left to right (the Windows 8
 * flow). Favourites are wide tiles; other apps are medium tiles, two to a row.
 */
private fun packColumns(apps: List<AppInfo>, favorites: Set<String>): List<List<MetroRow>> {
    val columns = ArrayList<List<MetroRow>>()
    var current = ArrayList<MetroRow>(ROWS)
    var openPair = -1 // index in [current] of a Pair with an empty right half
    fun flush() {
        if (current.isNotEmpty()) columns.add(current)
        current = ArrayList(ROWS)
        openPair = -1
    }
    for (app in apps) {
        if (app.packageName in favorites) {
            if (current.size == ROWS) flush()
            current.add(MetroRow.Wide(app))
        } else if (openPair >= 0) {
            current[openPair] = MetroRow.Pair((current[openPair] as MetroRow.Pair).left, app)
            openPair = -1
        } else {
            if (current.size == ROWS) flush()
            current.add(MetroRow.Pair(app, null))
            openPair = current.lastIndex
        }
    }
    flush()
    return columns
}

/**
 * The Metro home: only the app tiles, over the wallpaper that is set in Settings. Selecting a tile swings the tiles out with the
 * turnstile and then starts the app. When the launcher shows again, the tiles swing back in.
 *
 * The wallpaper is one still image ([background]). It composes no top bar, weather, sounds, or Frame
 * Art. A frame of animation redraws the visible tiles and recomposes nothing.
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
    onOpenSettings: () -> Unit,
    enterDirection: TurnDirection,
    enterAnimationsDone: StateFlow<Int>?,
    modifier: Modifier = Modifier,
) {
    // At home, Back does nothing (as on the glass home).
    BackHandler(enabled = true) { }
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // The wallpaper stays still: only the tiles swing.
        background()
        if (apps.isNotEmpty()) {
            MetroStart(
                apps = apps,
                favorites = favorites,
                iconLoader = iconLoader,
                launchApp = launchApp,
                onToggleFavorite = onToggleFavorite,
                onHideApp = onHideApp,
                onAppInfo = onAppInfo,
                onUninstall = onUninstall,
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
    onOpenSettings: () -> Unit,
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

    // Entry: wait one frame so every visible tile has its place, then swing in.
    LaunchedEffect(Unit) {
        if (animate) play { withFrameMillis { }; turnstile.playIn(enterDirection) }
    }

    // The launcher stops when an app covers it (or the screen sleeps). Hide the tiles then, and swing
    // them back in when it starts again.
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> if (animate) {
                    motion?.cancel()
                    awaitingCover = false
                    turnstile.holdHidden(TurnDirection.BACK)
                    animationsAtStop = enterAnimationsDone?.value ?: 0
                    returnPending = true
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

    fun open(app: AppInfo) {
        if (turnstile.busy || awaitingCover) return
        // No system open animation: the tiles have already left, so the app just appears.
        val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        if (!animate) {
            launchApp(app.packageName, options)
            return
        }
        play {
            turnstile.playOut(TurnDirection.FORWARD, app.packageName)
            if (!launchApp(app.packageName, options)) {
                turnstile.playIn(TurnDirection.BACK)
                return@play
            }
            awaitingCover = true
            delay(LAUNCH_COVER_TIMEOUT_MS)
            // Still here and nothing covered the launcher: bring the tiles back.
            if (awaitingCover && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                awaitingCover = false
                turnstile.playIn(TurnDirection.BACK)
            }
        }
    }

    val columns = remember(apps, favorites) { packColumns(apps, favorites) }
    val firstTile = remember { FocusRequester() }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    val density = LocalDensity.current
    val bringIntoView = remember(density) { edgeBringIntoView(with(density) { SideMargin.toPx() }) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                turnstile.screenW = it.width.toFloat()
                turnstile.screenH = it.height.toFloat()
            }
            // Ignore keys while the tiles move or wait hidden (the demo's "busy").
            .onPreviewKeyEvent { turnstile.busy || awaitingCover },
    ) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoView) {
            LazyRow(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = SideMargin),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(columns, key = { col -> rowKey(col.first()) }) { col ->
                    Column(
                        modifier = Modifier.height(ColumnHeight),
                        verticalArrangement = Arrangement.spacedBy(Gap),
                    ) {
                        for (row in col) {
                            when (row) {
                                is MetroRow.Wide -> MetroTile(
                                    app = row.app,
                                    width = WideWidth,
                                    iconLoader = iconLoader,
                                    turnstile = turnstile,
                                    focusRequester = if (row.app === apps.first()) firstTile else null,
                                    onClick = { open(row.app) },
                                    onLongClick = { menuApp = row.app },
                                )
                                is MetroRow.Pair -> Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                                    MetroTile(
                                        app = row.left,
                                        width = TileUnit,
                                        iconLoader = iconLoader,
                                        turnstile = turnstile,
                                        focusRequester = if (row.left === apps.first()) firstTile else null,
                                        onClick = { open(row.left) },
                                        onLongClick = { menuApp = row.left },
                                    )
                                    row.right?.let { right ->
                                        MetroTile(
                                            app = right,
                                            width = TileUnit,
                                            iconLoader = iconLoader,
                                            turnstile = turnstile,
                                            focusRequester = null,
                                            onClick = { open(right) },
                                            onLongClick = { menuApp = right },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { firstTile.requestFocus() } }

    menuApp?.let { app ->
        val isFavorite = app.packageName in favorites
        AppContextMenu(
            appLabel = app.label,
            isFavorite = isFavorite,
            onToggleFavorite = { onToggleFavorite(app.packageName) },
            onMove = null,
            onDismiss = { menuApp = null },
            onAppInfo = { onAppInfo(app.packageName) },
            onUninstall = { onUninstall(app.packageName) },
            onHide = { onHideApp(app.packageName) },
            onOpenSettings = onOpenSettings,
        )
    }
}

private fun rowKey(row: MetroRow): String = when (row) {
    is MetroRow.Wide -> row.app.packageName
    is MetroRow.Pair -> row.left.packageName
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
 * One flat, square-cornered tile. An app with a banner shows the banner: it fills a wide tile, and it
 * sits on its own edge colour in a medium tile. An app without a banner shows its icon and name on
 * the accent colour. Focus draws a white outline outside the tile, as the reference demo does.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MetroTile(
    app: AppInfo,
    width: Dp,
    iconLoader: IconLoader,
    turnstile: Turnstile,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val art: TileArt? by produceState<TileArt?>(initialValue = null, app.packageName) {
        value = iconLoader.loadTile(app)
    }
    val slot = remember(app.packageName) { turnstile.slot(app.packageName) }
    DisposableEffect(slot) { onDispose { turnstile.release(slot) } }
    var focused by remember { mutableStateOf(false) }
    val wide = width > TileUnit

    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .turnstileTile(turnstile, slot)
            .drawWithContent {
                drawContent()
                if (focused) {
                    val stroke = FocusOutline.toPx()
                    val inset = FocusGap.toPx() + stroke / 2f
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(-inset, -inset),
                        size = Size(size.width + inset * 2f, size.height + inset * 2f),
                        style = Stroke(width = stroke),
                    )
                }
            }
            .size(width = width, height = TileUnit)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Black,
            focusedContainerColor = Color.Black,
            pressedContainerColor = Color.Black,
        ),
    ) {
        when (val a = art) {
            is TileArt.Banner -> {
                if (wide) {
                    Image(
                        bitmap = a.image,
                        contentDescription = app.label,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    // Banners are 16:9. In a square tile, centre the banner on its own edge colour,
                    // so it reads as one branded tile.
                    val edge = remember(a) {
                        runCatching { Color(a.image.asAndroidBitmap().getPixel(0, 0)) }.getOrDefault(Accent)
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

            is TileArt.Fallback -> Box(modifier = Modifier.fillMaxSize().background(Accent)) {
                a.icon?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.Center).size(TileUnit * 0.42f),
                    )
                }
                BasicText(
                    text = app.label,
                    style = LabelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                )
            }

            null -> Box(modifier = Modifier.fillMaxSize().background(Accent))
        }
    }
}
