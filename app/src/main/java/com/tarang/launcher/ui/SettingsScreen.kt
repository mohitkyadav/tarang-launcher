package com.tarang.launcher.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.yield
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tarang.launcher.data.AppArtwork
import com.tarang.launcher.data.AppInfo
import com.tarang.launcher.data.FRAME_AUTOSTART_TIMEOUTS
import com.tarang.launcher.data.FRAME_INTERVALS
import com.tarang.launcher.data.FrameClockPosition
import com.tarang.launcher.data.FrameClockSize
import com.tarang.launcher.data.FrameSource
import com.tarang.launcher.data.HomeStyle
import com.tarang.launcher.data.LauncherSettings
import com.tarang.launcher.data.MAX_COLUMNS
import com.tarang.launcher.data.MIN_COLUMNS
import com.tarang.launcher.data.TV_LISTINGS_PERMISSION
import com.tarang.launcher.data.ThemeMode
import com.tarang.launcher.data.TvArtwork
import com.tarang.launcher.data.WeatherUnit
import com.tarang.launcher.home.HomeSetup
import com.tarang.launcher.viewmodel.UpdateUiState
import java.io.File

private enum class SettingsSection(val title: String) {
    APPEARANCE("Appearance"),
    FRAME_ART("Frame Art"),
    WEATHER("Weather"),
    HOME_SETUP("Home setup"),
    HIDDEN_APPS("Hidden apps"),
    UPDATES("Updates"),
    DIAGNOSTICS("Diagnostics"),
}

/**
 * A full-screen, tvOS-style settings page: a section list on the left, the selected section's
 * controls on the right. Focusing a left item selects it (the detail follows focus); press RIGHT to
 * step into the controls, LEFT to come back, and Back to leave. Rendered in place of the launcher
 * (not as a modal), so D-pad focus can't leak to the grid behind it. Colors come from
 * [LocalLauncherColors] so the page follows the light/dark theme.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    onWallpaper: (Int) -> Unit,
    onGlassBlur: (Boolean) -> Unit,
    onColumns: (Int) -> Unit,
    onPickImage: () -> Unit,
    onUseImage: () -> Unit,
    onScanTvContent: () -> Unit,
    favoriteApps: List<AppInfo>,
    onUseAppArtwork: (Boolean) -> Unit,
    onToggleArtworkApp: (String, Boolean) -> Unit,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onHomeStyle: (HomeStyle) -> Unit,
    onMetroTileFlip: (Boolean) -> Unit,
    onMetroTileStyle: (com.tarang.launcher.data.MetroTileStyle) -> Unit,
    onMetroAccent: (Int) -> Unit,
    onMetroTurnstilePercent: (Int) -> Unit,
    hiddenApps: List<AppInfo>,
    onUnhideApp: (String) -> Unit,
    onFrameSource: (FrameSource) -> Unit,
    onPickFrameFolder: () -> Unit,
    onPickFramePhoto: () -> Unit,
    onFrameInterval: (Int) -> Unit,
    onFrameAutoStart: (Int) -> Unit,
    onFrameClock: (Boolean) -> Unit,
    onFrameClockPosition: (FrameClockPosition) -> Unit,
    onFrameClockSize: (FrameClockSize) -> Unit,
    onFrameShowDate: (Boolean) -> Unit,
    onFrameMotion: (Boolean) -> Unit,
    onFrameShuffle: (Boolean) -> Unit,
    onUseFrameArtWallpaper: (Boolean) -> Unit,
    onWeatherOnHome: (Boolean) -> Unit,
    onFrameWeather: (Boolean) -> Unit,
    onWeatherUnit: (WeatherUnit) -> Unit,
    onWeatherCity: (String, Double, Double) -> Unit,
    onWeatherAuto: () -> Unit,
    onFrameNightDim: (Boolean) -> Unit,
    onNowPlaying: (Boolean) -> Unit,
    onNavSounds: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onChooseHomeApp: (() -> Unit)?,
    updateState: UpdateUiState,
    onCheckForUpdate: (force: Boolean) -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onInstallUpdate: (File) -> Unit,
    onRequestInstallPermission: () -> Unit,
    onClose: () -> Unit,
    startAtUpdates: Boolean = false,
    // The Metro weather tile opens the page here.
    startAtWeather: Boolean = false,
) {
    val colors = LocalLauncherColors.current
    var section by remember {
        mutableStateOf(
            when {
                startAtUpdates -> SettingsSection.UPDATES
                startAtWeather -> SettingsSection.WEATHER
                else -> SettingsSection.APPEARANCE
            },
        )
    }
    // Hold Updates through Checking/Downloading and a short settle after, so a focus blip
    // onto Appearance cannot dispose the result pane before the next action chip focuses.
    var holdUpdatesSection by remember { mutableStateOf(false) }
    val firstSection = remember { FocusRequester() }
    val updatesSection = remember { FocusRequester() }
    val weatherSection = remember { FocusRequester() }

    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.page),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 56.dp, end = 56.dp, top = 44.dp, bottom = 0.dp),
        ) {
            // Left: section list.
            Column(modifier = Modifier.width(280.dp).fillMaxHeight()) {
                Text("Settings", color = colors.text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(28.dp))
                SettingsSection.entries.forEachIndexed { i, s ->
                    SectionNavRow(
                        title = s.title,
                        active = section == s,
                        onFocused = {
                            // Checking/Downloading (and the brief settle after) can drop focus
                            // onto Appearance. Ignore those blips so Updates stays mounted.
                            if (!holdUpdatesSection || s == SettingsSection.UPDATES) {
                                section = s
                            }
                        },
                        modifier = when {
                            s == SettingsSection.UPDATES -> Modifier.focusRequester(updatesSection)
                            s == SettingsSection.WEATHER -> Modifier.focusRequester(weatherSection)
                            i == 0 -> Modifier.focusRequester(firstSection)
                            else -> Modifier
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            Spacer(Modifier.width(40.dp))

            // Right: detail pane for the selected section. The pane is a focus group that swallows
            // vertical exits: from its last (or first) item a D-pad down/up search would otherwise
            // widen to the whole screen and land on the section rail, whose rows sit lower/higher on
            // screen. Left still exits to the rail. Updates is the exception: it has one action, so
            // Up/Down return to the Updates rail row so the user can reach Diagnostics.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties {
                        exit = { direction ->
                            when {
                                direction == FocusDirection.Left || direction == FocusDirection.Right ->
                                    FocusRequester.Default
                                section == SettingsSection.UPDATES &&
                                    (direction == FocusDirection.Down || direction == FocusDirection.Up) ->
                                    updatesSection
                                else -> FocusRequester.Cancel
                            }
                        }
                    }
                    .focusGroup(),
            ) {
                when (section) {
                    SettingsSection.APPEARANCE -> AppearancePane(
                        settings = settings,
                        onWallpaper = onWallpaper,
                        onGlassBlur = onGlassBlur,
                        onColumns = onColumns,
                        onPickImage = onPickImage,
                        onUseImage = onUseImage,
                        favoriteApps = favoriteApps,
                        onUseAppArtwork = onUseAppArtwork,
                        onToggleArtworkApp = onToggleArtworkApp,
                        theme = theme,
                        onTheme = onTheme,
                        onHomeStyle = onHomeStyle,
                        onMetroTileFlip = onMetroTileFlip,
                        onMetroTileStyle = onMetroTileStyle,
                        onMetroAccent = onMetroAccent,
                        onMetroTurnstilePercent = onMetroTurnstilePercent,
                        onUseFrameArtWallpaper = onUseFrameArtWallpaper,
                        nowPlaying = settings.nowPlaying,
                        onNowPlaying = onNowPlaying,
                        onNavSounds = onNavSounds,
                        onOpenNotificationAccess = onOpenNotificationAccess,
                    )

                    SettingsSection.FRAME_ART -> FrameArtPane(
                        frameSource = settings.frameSource,
                        onFrameSource = onFrameSource,
                        folderName = settings.frameFolderName,
                        onPickFolder = onPickFrameFolder,
                        imagePath = settings.frameImagePath,
                        onPickPhoto = onPickFramePhoto,
                        intervalSec = settings.frameIntervalSec,
                        onInterval = onFrameInterval,
                        autoStartSec = settings.frameAutoStartSec,
                        onAutoStart = onFrameAutoStart,
                        clock = settings.frameClock,
                        onClock = onFrameClock,
                        clockPosition = settings.frameClockPosition,
                        onClockPosition = onFrameClockPosition,
                        clockSize = settings.frameClockSize,
                        onClockSize = onFrameClockSize,
                        showDate = settings.frameShowDate,
                        onShowDate = onFrameShowDate,
                        motion = settings.frameMotion,
                        onMotion = onFrameMotion,
                        shuffle = settings.frameShuffle,
                        onShuffle = onFrameShuffle,
                        nightDim = settings.frameNightDim,
                        onNightDim = onFrameNightDim,
                    )

                    SettingsSection.WEATHER -> WeatherPane(
                        onHome = settings.weatherOnHome,
                        onSetHome = onWeatherOnHome,
                        inFrame = settings.frameWeather,
                        onSetInFrame = onFrameWeather,
                        unit = settings.weatherUnit,
                        onUnit = onWeatherUnit,
                        city = settings.weatherCity,
                        onCity = onWeatherCity,
                        onAuto = onWeatherAuto,
                    )

                    SettingsSection.HOME_SETUP -> HomeSetupPane(
                        onOpenAccessibility = onOpenAccessibilitySettings,
                        onChooseHome = onChooseHomeApp,
                    )

                    SettingsSection.HIDDEN_APPS -> HiddenAppsPane(
                        hiddenApps = hiddenApps,
                        onUnhide = onUnhideApp,
                    )

                    SettingsSection.UPDATES -> UpdatesPane(
                        updateState = updateState,
                        onCheckForUpdate = onCheckForUpdate,
                        onDownloadUpdate = onDownloadUpdate,
                        onInstallUpdate = onInstallUpdate,
                        onRequestInstallPermission = onRequestInstallPermission,
                        railFocus = updatesSection,
                    )

                    SettingsSection.DIAGNOSTICS -> DiagnosticsPane(
                        onScanTvContent = onScanTvContent,
                        onOpenAndroidSettings = onOpenAndroidSettings,
                    )
                }
            }
        }
    }

    // Open on Updates when the home banner sent the user here; otherwise Appearance.
    LaunchedEffect(Unit) {
        val target = when {
            startAtUpdates -> updatesSection
            startAtWeather -> weatherSection
            else -> firstSection
        }
        runCatching { target.requestFocus() }
    }

    // Hold Updates while Checking/Downloading, then briefly after the result arrives so the
    // next action chip can reclaim focus before the nav rail can steal the section.
    LaunchedEffect(updateState) {
        if (updateState.isTransientUpdateFlow()) {
            holdUpdatesSection = true
            section = SettingsSection.UPDATES
        } else if (holdUpdatesSection) {
            section = SettingsSection.UPDATES
            delay(300)
            holdUpdatesSection = false
        }
    }
}

/** True while an update step replaces the focused chip and can steal focus to the nav rail. */
private fun UpdateUiState.isTransientUpdateFlow(): Boolean =
    this is UpdateUiState.Checking || this is UpdateUiState.Downloading


@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SectionNavRow(
    title: String,
    active: Boolean,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = {},
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (active) colors.text.copy(alpha = 0.10f) else Color.Transparent,
            focusedContainerColor = colors.highlight,
        ),
    ) {
        Text(
            text = title,
            color = when {
                focused -> colors.onHighlight
                active -> colors.text
                else -> colors.textDim
            },
            fontSize = 19.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun AppearancePane(
    settings: LauncherSettings,
    onWallpaper: (Int) -> Unit,
    onGlassBlur: (Boolean) -> Unit,
    onColumns: (Int) -> Unit,
    onPickImage: () -> Unit,
    onUseImage: () -> Unit,
    favoriteApps: List<AppInfo>,
    onUseAppArtwork: (Boolean) -> Unit,
    onToggleArtworkApp: (String, Boolean) -> Unit,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onHomeStyle: (HomeStyle) -> Unit,
    onMetroTileFlip: (Boolean) -> Unit,
    onMetroTileStyle: (com.tarang.launcher.data.MetroTileStyle) -> Unit,
    onMetroAccent: (Int) -> Unit,
    onMetroTurnstilePercent: (Int) -> Unit,
    onUseFrameArtWallpaper: (Boolean) -> Unit,
    nowPlaying: Boolean,
    onNowPlaying: (Boolean) -> Unit,
    onNavSounds: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val thumb = rememberWallpaperThumb(settings.wallpaperImagePath)
    val imageActive = settings.useImageWallpaper

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        PaneTitle("Appearance")

        SectionLabel("Home style")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("Glass", settings.homeStyle == HomeStyle.GLASS) { onHomeStyle(HomeStyle.GLASS) }
            ToggleChip("Metro", settings.homeStyle == HomeStyle.METRO) { onHomeStyle(HomeStyle.METRO) }
        }
        if (settings.homeStyle == HomeStyle.METRO) {
            Text(
                "Metro shows your app tiles over your wallpaper. The live tiles in the last group open " +
                    "these settings, Frame Art, weather and the playing app.",
                color = LocalLauncherColors.current.textDim,
                fontSize = 13.sp,
            )
            SectionLabel("Tile background")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val style = settings.metroTileStyle
                ToggleChip("Solid", style == com.tarang.launcher.data.MetroTileStyle.SOLID) {
                    onMetroTileStyle(com.tarang.launcher.data.MetroTileStyle.SOLID)
                }
                ToggleChip("Through the tiles", style == com.tarang.launcher.data.MetroTileStyle.SEE_THROUGH) {
                    onMetroTileStyle(com.tarang.launcher.data.MetroTileStyle.SEE_THROUGH)
                }
            }
            Text(
                "Solid shows coloured tiles over the wallpaper. Through the tiles shows a black screen, " +
                    "and the wallpaper shows only through the tiles, with white logos.",
                color = LocalLauncherColors.current.textDim,
                fontSize = 13.sp,
            )
            if (settings.metroTileStyle == com.tarang.launcher.data.MetroTileStyle.SOLID) {
                SectionLabel("Tile colour")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for ((name, argb) in MetroAccentColors) {
                        ColorChip(name, Color(argb), settings.metroAccent == argb) { onMetroAccent(argb) }
                    }
                }
            }
            SectionLabel("Turnstile speed")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (pct in listOf(50, 65, 80, 100, 125, 150, 200)) {
                    ToggleChip("${pct / 100f}×".replace(".0×", "×"), settings.metroTurnstilePercent == pct) {
                        onMetroTurnstilePercent(pct)
                    }
                }
            }
            Text(
                "The length of the tile swing when you open an app or come back. 1× is the reference " +
                    "animation. A smaller number is faster.",
                color = LocalLauncherColors.current.textDim,
                fontSize = 13.sp,
            )
            SectionLabel("Live tile flips")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ToggleChip("On", settings.metroTileFlip) { onMetroTileFlip(true) }
                ToggleChip("Off", !settings.metroTileFlip) { onMetroTileFlip(false) }
            }
        }

        // Order: the fundamentals people reach for first (theme, grid density, wallpaper), then the
        // wallpaper family grouped together, then chrome/extras, with the experimental motion switch
        // last — it's an aesthetic nicety, not something you tune often.
        SectionLabel("Theme")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("Dark", theme == ThemeMode.DARK) { onTheme(ThemeMode.DARK) }
            ToggleChip("Light", theme == ThemeMode.LIGHT) { onTheme(ThemeMode.LIGHT) }
            ToggleChip("Automatic", theme == ThemeMode.AUTO) { onTheme(ThemeMode.AUTO) }
        }
        if (theme == ThemeMode.AUTO) {
            Text("Light from 7am to 7pm, dark otherwise.", color = LocalLauncherColors.current.textDim, fontSize = 13.sp)
        }

        SectionLabel("Tiles per row")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (n in MIN_COLUMNS..MAX_COLUMNS) {
                ToggleChip("$n", n == settings.columns) { onColumns(n) }
            }
        }

        SectionLabel("Wallpaper")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WallpaperPresets.forEachIndexed { i, preset ->
                PresetSwatch(
                    preset = preset,
                    selected = !imageActive && i == settings.wallpaperId,
                    onClick = { onWallpaper(i) },
                )
            }
            PhotoSwatch(
                thumb = thumb,
                selected = imageActive,
                onClick = {
                    when {
                        settings.wallpaperImagePath == null -> onPickImage()
                        !imageActive -> onUseImage()
                        else -> onPickImage()
                    }
                },
            )
        }

        // Grouped right after Wallpaper: the two "living wallpaper" modes that replace the flat
        // gradient/photo behind the home screen.
        SectionLabel("Frame Art as wallpaper")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", settings.useFrameArtWallpaper) { onUseFrameArtWallpaper(true) }
            ToggleChip("Off", !settings.useFrameArtWallpaper) { onUseFrameArtWallpaper(false) }
        }
        Text(
            "Plays your Frame Art as the home wallpaper (a calm still frame), so opening Frame Art simply " +
                "dissolves the launcher away and the painting comes alive. Set the source up under Frame Art.",
            color = LocalLauncherColors.current.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        AppArtworkSection(
            settings = settings,
            favoriteApps = favoriteApps,
            onUseAppArtwork = onUseAppArtwork,
            onToggleArtworkApp = onToggleArtworkApp,
        )

        SectionLabel("Glass blur")
        // Blur needs Android 12 (RenderEffect). Below that the launcher ignores the setting, so offer
        // no toggle that does nothing.
        val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (blurSupported) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ToggleChip("On", settings.glassBlur) { onGlassBlur(true) }
                ToggleChip("Off", !settings.glassBlur) { onGlassBlur(false) }
            }
        }
        Text(
            if (blurSupported) {
                "Frosts the wallpaper behind the top bar and dock. Turning it off (a flat tint instead) is " +
                    "the single biggest GPU saving on a slower TV."
            } else {
                "Glass blur needs Android 12 or later. This TV shows a flat tint behind the top bar and dock."
            },
            color = LocalLauncherColors.current.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        NowPlayingSection(
            enabled = nowPlaying,
            onEnabled = onNowPlaying,
            onOpenNotificationAccess = onOpenNotificationAccess,
        )

        SectionLabel("Navigation sounds")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", settings.navSounds) { onNavSounds(true) }
            ToggleChip("Off", !settings.navSounds) { onNavSounds(false) }
        }
        Text(
            "A soft tick on D-pad moves, a click when you open something, and a whoosh on the way back.",
            color = LocalLauncherColors.current.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        // Breathing room so the last section can scroll clear of the screen edge.
        Spacer(Modifier.height(44.dp))
    }
}

/**
 * "Now playing" chip toggle. When on, needs notification access (the permission that lets us read the
 * device's active media sessions); surfaces the live grant state + a shortcut, re-checked on resume.
 */
@Composable
private fun NowPlayingSection(
    enabled: Boolean,
    onEnabled: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val colors = LocalLauncherColors.current
    SectionLabel("Now playing")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ToggleChip("On", enabled) { onEnabled(true) }
        ToggleChip("Off", !enabled) { onEnabled(false) }
    }
    Text(
        "Shows a compact chip in the top bar with whatever's currently playing.",
        color = colors.textDim,
        fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth(0.85f),
    )
    if (enabled) {
        val granted = rememberNotificationAccessGranted()
        if (granted) {
            StatusRow("Notification access", ok = true, okText = "Granted", offText = "")
        } else {
            Text("Needs notification access to read what's playing.", color = warningColor(colors.isDark), fontSize = 13.sp)
            ToggleChip("Grant notification access", active = false) { onOpenNotificationAccess() }
        }
    }
}

/** Re-reads whether Tarang's notification listener is enabled, refreshing on each resume. */
@Composable
private fun rememberNotificationAccessGranted(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var nonce by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) nonce++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return remember(nonce) { isNotificationAccessGranted(context) }
}

/**
 * Frame Art: turn the TV into a framed picture (chrome-free full screen). Choose what it shows — the
 * current wallpaper, a slideshow of a device folder, or a single photo — the slideshow interval, and
 * an optional idle auto-start. It's triggered from the frame button in the top bar; any key exits.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrameArtPane(
    frameSource: FrameSource,
    onFrameSource: (FrameSource) -> Unit,
    folderName: String?,
    onPickFolder: () -> Unit,
    imagePath: String?,
    onPickPhoto: () -> Unit,
    intervalSec: Int,
    onInterval: (Int) -> Unit,
    autoStartSec: Int,
    onAutoStart: (Int) -> Unit,
    clock: Boolean,
    onClock: (Boolean) -> Unit,
    clockPosition: FrameClockPosition,
    onClockPosition: (FrameClockPosition) -> Unit,
    clockSize: FrameClockSize,
    onClockSize: (FrameClockSize) -> Unit,
    showDate: Boolean,
    onShowDate: (Boolean) -> Unit,
    motion: Boolean,
    onMotion: (Boolean) -> Unit,
    shuffle: Boolean,
    onShuffle: (Boolean) -> Unit,
    nightDim: Boolean,
    onNightDim: (Boolean) -> Unit,
) {
    val colors = LocalLauncherColors.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        PaneTitle("Frame Art")
        Text(
            "Turn the TV into a framed picture. Press the frame button in the top bar (or wait for the " +
                "auto-start delay), then press any key to come back.",
            color = colors.textDim,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        SectionLabel("Show")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToggleChip("Current wallpaper", frameSource == FrameSource.WALLPAPER) { onFrameSource(FrameSource.WALLPAPER) }
            ToggleChip("Folder", frameSource == FrameSource.FOLDER) { onFrameSource(FrameSource.FOLDER) }
            ToggleChip("Single photo", frameSource == FrameSource.SINGLE) { onFrameSource(FrameSource.SINGLE) }
        }

        when (frameSource) {
            FrameSource.WALLPAPER -> Text(
                "Shows whatever wallpaper you've set, with no clock or app grid.",
                color = colors.textDim,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(0.85f),
            )

            FrameSource.FOLDER -> {
                SectionLabel("Folder")
                ToggleChip(folderName ?: "Choose folder", active = false) { onPickFolder() }

                SectionLabel("Switch every")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FRAME_INTERVALS.forEach { sec ->
                        ToggleChip(intervalLabel(sec), sec == intervalSec) { onInterval(sec) }
                    }
                }
                Text(
                    "Cross-fades through the photos in this folder.",
                    color = colors.textDim,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(0.85f),
                )

                SectionLabel("Shuffle")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ToggleChip("On", shuffle) { onShuffle(true) }
                    ToggleChip("Off", !shuffle) { onShuffle(false) }
                }
                Text(
                    "On: a fresh random order each time Frame Art starts. Off: newest photos first.",
                    color = colors.textDim,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(0.85f),
                )
            }

            FrameSource.SINGLE -> {
                SectionLabel("Photo")
                PhotoSwatch(
                    thumb = rememberWallpaperThumb(imagePath),
                    selected = imagePath != null,
                    onClick = onPickPhoto,
                )
                Text(
                    "Choose a single photo to display.",
                    color = colors.textDim,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(0.85f),
                )
            }
        }

        SectionLabel("Motion")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", motion) { onMotion(true) }
            ToggleChip("Off", !motion) { onMotion(false) }
        }
        Text(
            "A very slow, smooth drift across the picture — a living painting. Off keeps it perfectly still.",
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        SectionLabel("Clock")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", clock) { onClock(true) }
            ToggleChip("Off", !clock) { onClock(false) }
        }
        Text(
            "Shows an elegant time in the corner, floating above the art. Off is a pure picture.",
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        if (clock) {
            SectionLabel("Clock position")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ToggleChip("Bottom left", clockPosition == FrameClockPosition.BOTTOM_LEFT) {
                    onClockPosition(FrameClockPosition.BOTTOM_LEFT)
                }
                ToggleChip("Bottom centre", clockPosition == FrameClockPosition.BOTTOM_CENTER) {
                    onClockPosition(FrameClockPosition.BOTTOM_CENTER)
                }
                ToggleChip("Bottom right", clockPosition == FrameClockPosition.BOTTOM_RIGHT) {
                    onClockPosition(FrameClockPosition.BOTTOM_RIGHT)
                }
                ToggleChip("Centre", clockPosition == FrameClockPosition.CENTER) {
                    onClockPosition(FrameClockPosition.CENTER)
                }
            }

            SectionLabel("Clock size")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToggleChip("Small", clockSize == FrameClockSize.SMALL) { onClockSize(FrameClockSize.SMALL) }
                ToggleChip("Medium", clockSize == FrameClockSize.MEDIUM) { onClockSize(FrameClockSize.MEDIUM) }
                ToggleChip("Large", clockSize == FrameClockSize.LARGE) { onClockSize(FrameClockSize.LARGE) }
            }

            SectionLabel("Date")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ToggleChip("Show", showDate) { onShowDate(true) }
                ToggleChip("Hide", !showDate) { onShowDate(false) }
            }

        }

        SectionLabel("Dim at night")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", nightDim) { onNightDim(true) }
            ToggleChip("Off", !nightDim) { onNightDim(false) }
        }
        Text(
            "Gradually darkens the picture through the small hours so it isn't bright at 2am.",
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        SectionLabel("Auto-start")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FRAME_AUTOSTART_TIMEOUTS.forEach { sec ->
                ToggleChip(timeoutLabel(sec), sec == autoStartSec) { onAutoStart(sec) }
            }
        }
        Text(
            if (autoStartSec <= 0) {
                "Frame Art starts only when you press the frame button."
            } else {
                "Frame Art also starts on its own after this long with no input."
            },
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        Spacer(Modifier.height(44.dp))
    }
}

/**
 * Weather settings: where to show the readout (home / Frame Art), the temperature unit, and the
 * location — automatic (by IP) or a city the user picks by name.
 */
@Composable
private fun WeatherPane(
    onHome: Boolean,
    onSetHome: (Boolean) -> Unit,
    inFrame: Boolean,
    onSetInFrame: (Boolean) -> Unit,
    unit: WeatherUnit,
    onUnit: (WeatherUnit) -> Unit,
    city: String?,
    onCity: (String, Double, Double) -> Unit,
    onAuto: () -> Unit,
) {
    val colors = LocalLauncherColors.current
    var showCityPicker by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        PaneTitle("Weather")
        Text(
            "A quiet temperature and condition readout. Show it on the home screen, on Frame Art, or both.",
            color = colors.textDim,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        SectionLabel("Show on home screen")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", onHome) { onSetHome(true) }
            ToggleChip("Off", !onHome) { onSetHome(false) }
        }

        SectionLabel("Show on Frame Art")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("On", inFrame) { onSetInFrame(true) }
            ToggleChip("Off", !inFrame) { onSetInFrame(false) }
        }
        Text(
            "On Frame Art it sits beside the clock, so turn the Frame Art clock on too.",
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        SectionLabel("Units")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip("Celsius", unit == WeatherUnit.CELSIUS) { onUnit(WeatherUnit.CELSIUS) }
            ToggleChip("Fahrenheit", unit == WeatherUnit.FAHRENHEIT) { onUnit(WeatherUnit.FAHRENHEIT) }
        }

        SectionLabel("Location")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ToggleChip(city ?: "Choose city", active = city != null) { showCityPicker = true }
            ToggleChip("Automatic", active = city == null) { onAuto() }
        }
        Text(
            if (city == null) "Detecting your location automatically (by IP)." else "Weather for $city.",
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.85f),
        )

        Spacer(Modifier.height(44.dp))
    }

    if (showCityPicker) {
        CityPickerDialog(
            onPick = { r ->
                showCityPicker = false
                onCity(r.label, r.lat, r.lon)
            },
            onDismiss = { showCityPicker = false },
        )
    }
}

/** A modal city search: type a name, pick from geocoded matches. Text entry uses the leanback IME. */
@Composable
private fun CityPickerDialog(onPick: (GeoResult) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf<List<GeoResult>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }
        val fieldFocus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current

        LaunchedEffect(query) {
            if (query.isBlank()) {
                results = emptyList()
                return@LaunchedEffect
            }
            searching = true
            delay(400) // debounce keystrokes
            results = geocodeCity(query)
            searching = false
        }
        LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }

        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .heightIn(max = 540.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF141417))
                    .padding(36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Choose your city", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2A2A2E))
                        .border(2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        // The IME's Done lands the user straight on the first result.
                        keyboardActions = KeyboardActions(onDone = {
                            keyboard?.hide()
                            focusManager.moveFocus(FocusDirection.Down)
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fieldFocus)
                            // BasicTextField consumes D-pad DOWN as a cursor command even in a
                            // single-line field, so on TV focus could never leave the field toward
                            // the results. Steal the key first and move focus ourselves; if there's
                            // nothing below yet, let the field keep the event.
                            .onPreviewKeyEvent { e ->
                                e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown &&
                                    focusManager.moveFocus(FocusDirection.Down)
                            },
                    )
                    if (query.isEmpty()) {
                        Text("Type a city name…", color = Color.White.copy(alpha = 0.4f), fontSize = 18.sp)
                    }
                }

                when {
                    query.isBlank() ->
                        Text("e.g. Berlin, Tokyo, New York", color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp)
                    searching && results.isEmpty() ->
                        Text("Searching…", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                    results.isEmpty() ->
                        Text("No matches.", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                    else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        results.forEach { r -> CityRow(label = r.label) { onPick(r) } }
                    }
                }

                Text("Press Back to cancel", color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CityRow(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xFF2A2A2E),
            focusedContainerColor = Color(0xFF3A3A40),
        ),
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        )
    }
}

/**
 * "App artwork" wallpaper controls: a master on/off, plus (when on) a per-favorite list of apps that
 * publish poster artwork, each individually toggleable. Needs [TV_LISTINGS_PERMISSION] to read what
 * apps publish; offers to grant it inline.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AppArtworkSection(
    settings: LauncherSettings,
    favoriteApps: List<AppInfo>,
    onUseAppArtwork: (Boolean) -> Unit,
    onToggleArtworkApp: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalLauncherColors.current

    SectionLabel("App artwork")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ToggleChip("On", settings.useAppArtwork) { onUseAppArtwork(true) }
        ToggleChip("Off", !settings.useAppArtwork) { onUseAppArtwork(false) }
    }
    Text(
        "While you hover a favourite, its show/movie artwork plays as the wallpaper. " +
            "Add an app to favourites to use its artwork.",
        color = colors.textDim,
        fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth(0.85f),
    )

    if (!settings.useAppArtwork) return

    var reload by remember { mutableIntStateOf(0) }
    val granted = remember(reload) {
        ContextCompat.checkSelfPermission(context, TV_LISTINGS_PERMISSION) == PackageManager.PERMISSION_GRANTED
    }
    if (!granted) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reload++ }
        Text("Needs permission to read app artwork.", color = warningColor(colors.isDark), fontSize = 13.sp)
        ToggleChip("Grant permission", active = false) { launcher.launch(TV_LISTINGS_PERMISSION) }
        return
    }

    val availability by produceState<Map<String, AppArtwork>?>(initialValue = null, favoriteApps, reload) {
        value = TvArtwork.availability(context)
    }
    val avail = availability
    when {
        avail == null -> Text("Scanning…", color = colors.textDim, fontSize = 13.sp)
        else -> {
            val eligible = favoriteApps.filter { (avail[it.packageName]?.posters ?: 0) > 0 }
            if (eligible.isEmpty()) {
                Text("None of your favourites publish artwork yet.", color = colors.textDim, fontSize = 13.sp)
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(0.85f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    eligible.forEach { app ->
                        val on = app.packageName in settings.artworkApps
                        ArtworkAppRow(
                            label = app.label,
                            detail = artworkDetail(avail[app.packageName]),
                            on = on,
                            onClick = { onToggleArtworkApp(app.packageName, !on) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ArtworkAppRow(label: String, detail: String, on: Boolean, onClick: () -> Unit) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) colors.onHighlight else colors.text
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.chip,
            focusedContainerColor = colors.highlight,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                if (detail.isNotEmpty()) Text(detail, color = fg.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            Text(
                text = if (on) "On" else "Off",
                color = when {
                    focused -> colors.onHighlight
                    on -> okColor(colors.isDark)
                    else -> colors.textDim
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun artworkDetail(art: AppArtwork?): String {
    if (art == null) return ""
    return buildList {
        if (art.posters > 0) add("${art.posters} posters")
        if (art.videos > 0) add("${art.videos} videos")
    }.joinToString("  ·  ")
}

/**
 * Make Tarang the device's home screen: live status for the redirect accessibility service and the
 * default-Home app, with deep-links into the relevant system settings. Status refreshes whenever the
 * screen resumes (e.g. when returning from system settings after toggling the service).
 */
@Composable
private fun HomeSetupPane(
    onOpenAccessibility: () -> Unit,
    onChooseHome: (() -> Unit)?,
) {
    val colors = LocalLauncherColors.current
    val status = rememberHomeSetupStatus()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        PaneTitle("Home setup")
        Text(
            "Make Tarang your TV's home screen. Google TV won't let an app set itself as the default " +
                "Home, so Tarang uses an accessibility service to return here whenever the stock " +
                "launcher appears.",
            color = colors.textDim,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth(0.8f),
        )

        StatusRow("Home redirect service", ok = status.isRedirectEnabled, okText = "On", offText = "Off")
        Text(
            "Bounces back to Tarang whenever the stock launcher comes forward — the reliable way to run " +
                "Tarang as Home here. Open Accessibility, find Tarang, and turn it on.",
            color = colors.textDim,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(0.8f),
        )
        ToggleChip(
            if (status.isRedirectEnabled) "Open accessibility settings" else "Enable redirect service",
            active = false,
        ) { onOpenAccessibility() }

        StatusRow("Default Home app", ok = status.isDefaultHome, okText = "Tarang", offText = "Not set")
        if (onChooseHome != null) {
            ToggleChip("Choose Home app", active = false) { onChooseHome() }
        } else {
            Text(
                "This device doesn't offer a Home-app chooser, so the redirect service above is what " +
                    "keeps Tarang in front.",
                color = colors.textDim,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(0.8f),
            )
        }

        Spacer(Modifier.height(44.dp))
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, okText: String, offText: String) {
    val colors = LocalLauncherColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Text(
            text = if (ok) okText else offText,
            color = if (ok) okColor(colors.isDark) else warningColor(colors.isDark),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private data class HomeSetupStatus(val isDefaultHome: Boolean, val isRedirectEnabled: Boolean)

/** Reads the home-setup status, re-reading each time the screen resumes (e.g. back from settings). */
@Composable
private fun rememberHomeSetupStatus(): HomeSetupStatus {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var nonce by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) nonce++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return remember(nonce) {
        HomeSetupStatus(
            isDefaultHome = HomeSetup.isDefaultHome(context),
            isRedirectEnabled = HomeSetup.isRedirectServiceEnabled(context),
        )
    }
}

/**
 * Manage apps the user has hidden from the grid: list them with an "Unhide" action. Hiding itself
 * happens from the home-screen long-press menu; this is where they come back.
 */
@Composable
private fun HiddenAppsPane(hiddenApps: List<AppInfo>, onUnhide: (String) -> Unit) {
    val colors = LocalLauncherColors.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        PaneTitle("Hidden apps")
        Text(
            "Apps hidden from the home grid. They stay installed and keep working — unhide to show one again.",
            color = colors.textDim,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth(0.7f),
        )
        if (hiddenApps.isEmpty()) {
            Text(
                "Nothing hidden. Long-press an app on the home screen and choose “Hide app”.",
                color = colors.textDim,
                fontSize = 13.sp,
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(0.85f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                hiddenApps.sortedBy { it.label.lowercase() }.forEach { app ->
                    HiddenAppRow(label = app.label) { onUnhide(app.packageName) }
                }
            }
        }
        Spacer(Modifier.height(44.dp))
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HiddenAppRow(label: String, onUnhide: () -> Unit) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) colors.onHighlight else colors.text
    Surface(
        onClick = onUnhide,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.chip,
            focusedContainerColor = colors.highlight,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                text = "Unhide",
                color = if (focused) colors.onHighlight else okColor(colors.isDark),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun DiagnosticsPane(
    onScanTvContent: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
) {
    val colors = LocalLauncherColors.current
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        PaneTitle("Diagnostics")

        SectionLabel("System")
        ToggleChip("Open system settings", active = false) { onOpenAndroidSettings() }

        SectionLabel("TV content")
        Text(
            "Check whether installed apps publish home-screen rows (channels & preview programs) " +
                "this launcher can read — the basis for a content carousel.",
            color = colors.textDim,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth(0.7f),
        )
        ToggleChip("Scan TV content", active = false) { onScanTvContent() }
    }
}

/**
 * "Check for updates": queries GitHub Releases, then walks the user through download and install.
 * Every step is manual — no auto-download, no auto-install.
 *
 * [railFocus] is the Updates row on the left. Up, Down, and Left from the action return there so
 * the user can leave the action and reach Diagnostics.
 */
@Composable
private fun UpdatesPane(
    updateState: UpdateUiState,
    onCheckForUpdate: (force: Boolean) -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onInstallUpdate: (File) -> Unit,
    onRequestInstallPermission: () -> Unit,
    railFocus: FocusRequester,
) {
    val context = LocalContext.current
    val colors = LocalLauncherColors.current
    val currentVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "unknown"
    }

    // Reclaim focus only when the action chip is replaced (Idle→Checking, …). Do not steal focus
    // on first mount: browsing the left rail to Updates must leave focus on the Updates row.
    val actionFocus = remember { FocusRequester() }
    val actionModifier = Modifier.updatesActionFocus(actionFocus, railFocus)
    val stateKey = updateState::class
    var didMount by remember { mutableStateOf(false) }
    LaunchedEffect(stateKey) {
        if (!didMount) {
            didMount = true
            return@LaunchedEffect
        }
        yield()
        runCatching { actionFocus.requestFocus() }
    }

    // Resuming from the "install unknown apps" settings screen retries the install automatically,
    // so granting the permission there is the second of the flow's two taps, not a third. Resuming
    // while still ReadyToInstall (the system install screen itself) means the user backed out —
    // a successful install replaces this whole process, so it never gets a chance to resume here.
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestState by rememberUpdatedState(updateState)
    val latestInstall by rememberUpdatedState(onInstallUpdate)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val state = latestState
            if (event == Lifecycle.Event.ON_RESUME && state is UpdateUiState.NeedsInstallPermission) {
                latestInstall(state.apkFile)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        PaneTitle("Updates")
        Text(
            "Current version: $currentVersion",
            color = colors.textDim,
            fontSize = 14.sp,
        )

        when (updateState) {
            is UpdateUiState.Idle ->
                ToggleChip("Check for updates", active = false, modifier = actionModifier) {
                    onCheckForUpdate(false)
                }

            is UpdateUiState.Checking ->
                Text(
                    "Checking…",
                    color = colors.textDim,
                    fontSize = 14.sp,
                    modifier = actionModifier.focusable(),
                )

            is UpdateUiState.UpToDate -> {
                Text("You're on the latest version.", color = okColor(colors.isDark), fontSize = 14.sp)
                ToggleChip("Check again", active = false, modifier = actionModifier) {
                    onCheckForUpdate(false)
                }
            }

            is UpdateUiState.Available -> {
                Text(
                    "Version ${updateState.versionTag} is available.",
                    color = colors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (updateState.changelog.isNotBlank()) {
                    Text(
                        updateState.changelog,
                        color = colors.textDim,
                        fontSize = 13.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(0.7f),
                    )
                }
                ToggleChip("Download", active = false, modifier = actionModifier) {
                    onDownloadUpdate(updateState.apkUrl)
                }
            }

            is UpdateUiState.Downloading ->
                Text(
                    "Downloading… ${updateState.progressPercent}%",
                    color = colors.textDim,
                    fontSize = 14.sp,
                    modifier = actionModifier.focusable(),
                )

            is UpdateUiState.ReadyToInstall -> {
                Text("Download complete.", color = okColor(colors.isDark), fontSize = 14.sp)
                ToggleChip("Install", active = false, modifier = actionModifier) {
                    onInstallUpdate(updateState.apkFile)
                }
            }

            is UpdateUiState.NeedsInstallPermission -> {
                Text(
                    "Tarang needs permission to install updates.",
                    color = warningColor(colors.isDark),
                    fontSize = 14.sp,
                )
                ToggleChip("Grant permission", active = false, modifier = actionModifier) {
                    onRequestInstallPermission()
                }
            }

            is UpdateUiState.SignatureMismatch -> {
                Text(
                    "This update couldn't be verified and won't be installed.",
                    color = warningColor(colors.isDark),
                    fontSize = 14.sp,
                )
                ToggleChip("Check for updates again", active = false, modifier = actionModifier) {
                    onCheckForUpdate(true)
                }
            }

            is UpdateUiState.Error -> {
                Text(updateState.message, color = warningColor(colors.isDark), fontSize = 14.sp)
                ToggleChip("Retry", active = false, modifier = actionModifier) {
                    onCheckForUpdate(true)
                }
            }
        }
    }
}

/** Focus target for the Updates action, with Up/Down/Left returning to the section rail. */
private fun Modifier.updatesActionFocus(
    actionFocus: FocusRequester,
    railFocus: FocusRequester,
): Modifier = focusRequester(actionFocus).focusProperties {
    up = railFocus
    down = railFocus
    left = railFocus
}

@Composable
private fun PaneTitle(text: String) {
    Text(text, color = LocalLauncherColors.current.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = LocalLauncherColors.current.textDim, fontSize = 15.sp, fontWeight = FontWeight.Medium)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PresetSwatch(
    preset: WallpaperPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 72.dp, height = 44.dp).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
        colors = ClickableSurfaceDefaults.colors(containerColor = preset.base, focusedContainerColor = preset.base),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(preset.blobA, preset.blobB, preset.blobC))),
        ) {
            if (focused) FocusRing()
            if (selected) SelectedBadge()
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PhotoSwatch(
    thumb: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 72.dp, height = 44.dp).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.chip,
            focusedContainerColor = colors.chip,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = "Photo wallpaper",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text("＋ Photo", color = colors.text, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            if (focused) FocusRing()
            if (selected) SelectedBadge()
        }
    }
}

/** Focus (hover) indicator for swatches — a ring that appears only while focused. */
@Composable
private fun FocusRing() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .border(3.dp, LocalLauncherColors.current.text, RoundedCornerShape(14.dp)),
    )
}

/** Selected indicator for swatches — a check badge in the corner (distinct from the focus ring). */
@Composable
private fun BoxScope.SelectedBadge() {
    val colors = LocalLauncherColors.current
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(5.dp)
            .size(20.dp)
            .background(colors.highlight, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("✓", color = colors.onHighlight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/** The Windows Phone 8.1 accent colours for the Metro tiles. */
private val MetroAccentColors: List<Pair<String, Int>> = listOf(
    "Cobalt" to 0xFF0050EF.toInt(),
    "Cyan" to 0xFF1BA1E2.toInt(),
    "Teal" to 0xFF00ABA9.toInt(),
    "Emerald" to 0xFF008A00.toInt(),
    "Lime" to 0xFF60A917.toInt(),
    "Amber" to 0xFFF0A30A.toInt(),
    "Mango" to 0xFFFA6800.toInt(),
    "Red" to 0xFFE51400.toInt(),
    "Crimson" to 0xFFA20025.toInt(),
    "Magenta" to 0xFFD80073.toInt(),
    "Violet" to 0xFFAA00FF.toInt(),
    "Steel" to 0xFF647687.toInt(),
)

/** A [ToggleChip] with a colour swatch before its name. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ColorChip(label: String, color: Color, active: Boolean, onClick: () -> Unit) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)
    val selectedOutline = if (active && !focused) Modifier.border(2.dp, colors.highlight, shape) else Modifier
    Surface(
        onClick = onClick,
        modifier = Modifier.onFocusChanged { focused = it.isFocused }.then(selectedOutline),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.chip,
            focusedContainerColor = colors.highlight,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 14.dp, end = 22.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Box(modifier = Modifier.size(18.dp).background(color, RoundedCornerShape(percent = 50)))
            Text(
                text = label,
                color = if (focused) colors.onHighlight else colors.text,
                fontSize = 15.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ToggleChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)
    // Focus and selection must read differently (the old code filled both with the accent, so you
    // couldn't tell where focus was): focus = solid accent fill + scale; the selected-but-unfocused
    // value is shown by an accent outline instead, so only the focused chip is ever filled.
    val selectedOutline = if (active && !focused) Modifier.border(2.dp, colors.highlight, shape) else Modifier
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.then(selectedOutline),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.chip,
            focusedContainerColor = colors.highlight,
        ),
    ) {
        Text(
            text = label,
            color = if (focused) colors.onHighlight else colors.text,
            fontSize = 15.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

private fun timeoutLabel(sec: Int) = when {
    sec <= 0 -> "Off"
    sec < 60 -> "${sec}s"
    else -> "${sec / 60} min"
}

private fun intervalLabel(sec: Int) = if (sec < 60) "${sec}s" else "${sec / 60} min"

private fun warningColor(isDark: Boolean) = if (isDark) Color(0xFFFFE082) else Color(0xFF8A6D00)
private fun okColor(isDark: Boolean) = if (isDark) Color(0xFF80E27E) else Color(0xFF1B8A3A)
