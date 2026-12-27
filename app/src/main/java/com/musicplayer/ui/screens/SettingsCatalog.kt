package com.musicplayer.ui.screens

import com.musicplayer.data.PlayerSettings
import com.musicplayer.data.SortOrder
import com.musicplayer.data.TransitionSettings
import com.musicplayer.ui.theme.AppFontList
import com.musicplayer.ui.theme.DefaultAppFont
import com.musicplayer.viewmodel.SleepTimerState
import java.io.File

/** The list and the search results share the same actions, symbols and live values. */
internal sealed interface SettingKey
internal enum class SettingsPage : SettingKey {
    Appearance, Typography, Font, Header, Animations, Transitions, Sleep, Equalizer, Sort, Stats, About
}
internal enum class SettingSwitch(
    val value: (PlayerSettings) -> Boolean,
    val update: (PlayerSettings, Boolean) -> PlayerSettings,
) : SettingKey {
    Shuffle(PlayerSettings::shuffleEnabled, { s, v -> s.copy(shuffleEnabled = v) }),
    Wave(PlayerSettings::useWavySeekBar, { s, v -> s.copy(useWavySeekBar = v) }),
    Buttons(PlayerSettings::coloredPlayerButtons, { s, v -> s.copy(coloredPlayerButtons = v) }),
    Queue(PlayerSettings::coloredQueuePanel, { s, v -> s.copy(coloredQueuePanel = v) }),
}
internal object ResetFont : SettingKey

internal data class SettingEntry(
    val key: SettingKey, val title: String, val detail: String, val keywords: String = "",
) {
    fun matches(words: List<String>): Boolean {
        val text = "$title $detail $keywords".lowercase().replace('ё', 'е')
        return words.all { it in text }
    }
}

internal data class SettingGroup(val heading: String, val entries: List<SettingEntry>)

internal fun List<SettingGroup>.matchingSettings(query: String): List<SettingGroup> {
    if (query.isBlank()) return this
    val words = query.lowercase().replace('ё', 'е').split(' ').filter(String::isNotBlank)
    return mapNotNull { group ->
        val matches = if (words.all { it in group.heading.lowercase() }) group.entries
            else group.entries.filter { it.matches(words) }
        if (matches.isEmpty()) null else group.copy(entries = matches)
    }
}

internal fun sortEntry(order: SortOrder) = SettingEntry(
    SettingsPage.Sort, "Сортировка", librarySortOptions.first { it.order == order }.title,
    "порядок название исполнитель альбом длительность дата добавления",
)

internal fun settingsCatalog(
    settings: PlayerSettings, timer: SleepTimerState, transitions: TransitionSettings, version: String,
): List<SettingGroup> {
    val font = if (settings.customFontUri.isNotBlank()) File(settings.customFontUri).nameWithoutExtension
        else AppFontList.firstOrNull { it.id == settings.selectedFontId }?.displayName ?: DefaultAppFont.displayName
    val remaining = when {
        !timer.isRunning -> "Выключен"
        timer.stopAfterTrack && timer.remainingSeconds <= 0 -> "После текущего трека"
        else -> "Осталось ${formatSleepTimerDuration(timer.remainingSeconds)}"
    }
    val crossfade = if (transitions.isEnabled) "Кроссфейд · ${transitions.formattedDuration()}"
        else "Без кроссфейда"
    return listOf(
        SettingGroup("Персонализация", listOf(
            SettingEntry(SettingsPage.Appearance, "Внешний вид", settings.theme.settingsLabel(),
                "тема темы оформление цветовая схема палитра material you"),
            SettingEntry(SettingsPage.Typography, "Типографика", "Размер и контраст текста",
                "превью шрифт заголовки начертание"),
            SettingEntry(SettingsPage.Font, "Шрифт", font, "выбор шрифта приложения файл"),
            SettingEntry(SettingsPage.Header, "Верхняя панель", "Стиль и фон шапки", "поведение заголовок"),
            SettingEntry(SettingsPage.Animations, "Анимации", "Движение элементов", "плавность ритм поведение"),
        )),
        SettingGroup("Воспроизведение", listOf(
            SettingEntry(SettingsPage.Transitions, "Переходы", crossfade, "кроссфейд смена треков длительность"),
            SettingEntry(SettingsPage.Equalizer, "Эквалайзер", "Пресеты и настройка звука", "звучание бас частоты"),
            SettingEntry(SettingsPage.Sleep, "Таймер сна", remaining, "остановка после трека затухание сон"),
            SettingEntry(SettingSwitch.Shuffle, "Перемешивание", "Случайный порядок треков", "шаффл shuffle"),
        )),
        SettingGroup("Плеер", listOf(
            SettingEntry(SettingSwitch.Wave, "Волнистый ползунок", "Анимация при проигрывании",
                "волна анимированный seek bar в плеере"),
            SettingEntry(SettingSwitch.Buttons, "Кнопки плеера", "В цвет обложки", "раскраска кнопок в цвет трека"),
            SettingEntry(SettingSwitch.Queue, "Панель очереди", "В цвет обложки", "подкраска панели в цвет трека"),
        )),
        SettingGroup("Медиатека и приложение", buildList {
            add(sortEntry(settings.sortOrder))
            add(SettingEntry(SettingsPage.Stats, "Статистика", "История прослушивания", "показатели библиотеки"))
            add(SettingEntry(SettingsPage.About, "О приложении", "Glowpath · v$version", "версия приложения"))
            if (settings.customFontUri.isNotBlank()) {
                add(SettingEntry(ResetFont, "Сбросить шрифт", "Вернуть ${DefaultAppFont.displayName}"))
            }
        }),
    )
}
