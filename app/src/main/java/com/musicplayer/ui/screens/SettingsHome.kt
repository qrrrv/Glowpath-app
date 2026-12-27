package com.musicplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.data.PlayerSettings
import com.musicplayer.data.TransitionSettings
import com.musicplayer.ui.theme.DefaultAppFont
import com.musicplayer.ui.theme.DefaultAppFontId
import com.musicplayer.ui.theme.LocalAppFontFamily
import com.musicplayer.viewmodel.SleepTimerState
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource

@Composable
internal fun SettingsHome(
    settings: PlayerSettings,
    timer: SleepTimerState,
    transitions: TransitionSettings,
    version: String,
    onBack: () -> Unit,
    onUpdate: (PlayerSettings) -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val backdrop = rememberRuneBackdrop()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val sections = remember(settings, timer, transitions, version) {
        settingsCatalog(settings, timer, transitions, version)
    }
    val visible = remember(sections, query) { sections.matchingSettings(query) }
    val browsing = rememberLazyGridState()
    val results = rememberLazyGridState()
    val searching = query.isNotBlank()

    fun releaseFocus() {
        focus.clearFocus()
        keyboard?.hide()
    }
    fun back() {
        if (focused || query.isNotEmpty()) {
            query = ""
            releaseFocus()
        } else onBack()
    }
    fun open(page: SettingsPage) {
        releaseFocus()
        onOpen(page)
    }

    BackHandler(enabled = focused || query.isNotEmpty()) { back() }
    LaunchedEffect(query) {
        if (searching) results.scrollToItem(0)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale
        val wide = maxWidth >= 760.dp && maxWidth >= 620.dp * scale
        val short = maxHeight < 450.dp
        val contentWidth = if (wide) 1120.dp else 680.dp
        val columns = if (wide) 2 else 1
        val inset = if (wide) 24.dp else 16.dp
        val rowWidth = (minOf(maxWidth, contentWidth) - inset * 2 - 20.dp * (columns - 1)) / columns
        val stacked = rowWidth < 216.dp * scale

        Scaffold(
            containerColor = colors.surface,
            topBar = {
                SettingsHeader(
                    backdrop = backdrop, query = query, onQuery = { query = it },
                    focused = focused, onFocus = { focused = it }, onBack = ::back,
                    onTheme = { open(SettingsPage.Appearance) }, compact = short, wide = wide,
                    modifier = Modifier.widthIn(max = contentWidth).fillMaxWidth().padding(horizontal = inset),
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().runeSource(backdrop).background(colors.surface)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .consumeWindowInsets(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = if (searching) results else browsing,
                    contentPadding = PaddingValues(
                        start = inset, end = inset, top = padding.calculateTopPadding() + 6.dp,
                        bottom = padding.calculateBottomPadding() + 32.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.widthIn(max = contentWidth).fillMaxSize().testTag("settings_list"),
                ) {
                    if (visible.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptySettings { query = ""; releaseFocus() }
                        }
                    }
                    items(visible, key = { it.heading }) { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(group.heading, modifier = Modifier.padding(horizontal = 12.dp).semantics { heading() },
                                fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp, lineHeight = 20.sp, color = settingsAccent(colors.primary, colors))
                            SettingsSection {
                                group.entries.forEach { entry ->
                                    key(entry.key) {
                                        when (val action = entry.key) {
                                            is SettingsPage -> SettingItem(entry, stacked) { open(action) }
                                            is SettingSwitch -> SettingItem(entry, stacked, action.value(settings)) {
                                                onUpdate(action.update(settings, !action.value(settings)))
                                            }
                                            ResetFont -> SettingItem(entry, stacked) {
                                                releaseFocus()
                                                confirmReset = true
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmReset && settings.customFontUri.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Сбросить шрифт?") },
            text = { Text("В приложении снова будет использоваться ${DefaultAppFont.displayName}.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onUpdate(settings.copy(customFontUri = "", selectedFontId = DefaultAppFontId))
                }) { Text("Сбросить") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Отмена") } },
        )
    }
}

// Some custom themes use a bright accent on paper or a dark accent on slate.
internal fun settingsAccent(accent: Color, colors: ColorScheme): Color {
    val base = colors.surface.luminance() + .05f
    for (step in 0..10) {
        val tint = lerp(accent, colors.onSurface, step / 10f)
        val ink = tint.luminance() + .05f
        if (maxOf(base, ink) / minOf(base, ink) >= 4.5f) return tint
    }
    return colors.onSurface
}

@Composable
internal fun SettingItem(
    entry: SettingEntry, stacked: Boolean = false, checked: Boolean? = null, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = if (checked != null) {
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() })
    } else Modifier.clickable(role = Role.Button, onClick = onClick)
    val modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp))
        .background(lerp(colors.surface, colors.surfaceContainerHigh, .66f))
        .then(interaction).heightIn(min = 70.dp).padding(horizontal = 14.dp, vertical = 10.dp)
    if (stacked) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                SettingIcon(entry.key)
                SettingTrailing(entry.key, checked)
            }
            SettingText(entry)
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingIcon(entry.key)
            SettingText(entry, Modifier.weight(1f))
            SettingTrailing(entry.key, checked)
        }
    }
}

@Composable
private fun SettingText(entry: SettingEntry, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(entry.title, fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp, lineHeight = 21.sp,
            color = if (entry.key == ResetFont) settingsAccent(colors.error, colors) else colors.onSurface)
        Text(entry.detail, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal,
            fontSize = 14.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun SettingTrailing(key: SettingKey, checked: Boolean?) {
    if (checked != null) {
        val colors = MaterialTheme.colorScheme
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedTrackColor = colors.surfaceContainerHigh,
                uncheckedBorderColor = lerp(colors.surfaceContainerHigh, colors.onSurfaceVariant, .76f),
            ),
            thumbContent = if (checked) {
                { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
            } else null,
        )
    } else if (key is SettingsPage) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(21.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(.75f))
    }
}

@Composable
private fun EmptySettings(onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.SearchOff, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Ничего не найдено", style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        TextButton(onClick = onClear) { Text("Показать все настройки") }
    }
}
