package com.rmc8.mionmobile.ui

import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import com.rmc8.mionmobile.R

enum class ThemeMode(val storageValue: String, val labelRes: Int) {
    SYSTEM("system", R.string.settings_theme_system),
    LIGHT("light", R.string.settings_theme_light),
    DARK("dark", R.string.settings_theme_dark),
    ;

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

enum class AccentColor(
    val storageValue: String,
    val labelRes: Int,
    val lightPrimary: Color?,
    val darkPrimary: Color?,
) {
    NEUTRAL("neutral", R.string.accent_neutral, null, null),
    ROSE("rose", R.string.accent_rose, Color(0xFFBE123C), Color(0xFFFDA4AF)),
    RED("red", R.string.accent_red, Color(0xFFB91C1C), Color(0xFFFCA5A5)),
    ORANGE("orange", R.string.accent_orange, Color(0xFFC2410C), Color(0xFFFDBA74)),
    AMBER("amber", R.string.accent_amber, Color(0xFFB45309), Color(0xFFFCD34D)),
    GREEN("green", R.string.accent_green, Color(0xFF15803D), Color(0xFF86EFAC)),
    EMERALD("emerald", R.string.accent_emerald, Color(0xFF047857), Color(0xFF6EE7B7)),
    TEAL("teal", R.string.accent_teal, Color(0xFF0F766E), Color(0xFF5EEAD4)),
    CYAN("cyan", R.string.accent_cyan, Color(0xFF0E7490), Color(0xFF67E8F9)),
    BLUE("blue", R.string.accent_blue, Color(0xFF1D4ED8), Color(0xFF93C5FD)),
    INDIGO("indigo", R.string.accent_indigo, Color(0xFF4338CA), Color(0xFFA5B4FC)),
    PURPLE("purple", R.string.accent_purple, Color(0xFF6D28D9), Color(0xFFC4B5FD)),
    ;

    companion object {
        fun fromStorage(value: String?): AccentColor =
            entries.firstOrNull { it.storageValue == value } ?: NEUTRAL
    }
}

enum class AppLanguage(val tag: String, val nativeLabel: String) {
    SYSTEM("", ""),
    JA("ja", "日本語"),
    EN("en", "English"),
    DE("de", "Deutsch"),
    ZH_CN("zh-CN", "简体中文"),
    ZH_TW("zh-TW", "繁體中文"),
    FR("fr", "Français"),
    ES("es", "Español"),
    KO("ko", "한국어"),
    PT_BR("pt-BR", "Português (BR)"),
    IT("it", "Italiano"),
    RU("ru", "Русский"),
    NL("nl", "Nederlands"),
    PL("pl", "Polski"),
    TR("tr", "Türkçe"),
    VI("vi", "Tiếng Việt"),
    ID("id", "Bahasa Indonesia"),
    TH("th", "ไทย"),
    HI("hi", "हिन्दी"),
    UK("uk", "Українська"),
    ;

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.trim().orEmpty()
            if (normalized.isEmpty()) return SYSTEM
            return entries.firstOrNull { it.tag.equals(normalized, ignoreCase = true) }
                ?: entries.firstOrNull { it.tag.isNotEmpty() && normalized.startsWith(it.tag, ignoreCase = true) }
                ?: SYSTEM
        }
    }
}

enum class SwipeAction(val storageValue: String, val labelRes: Int) {
    QUEUE("queue", R.string.queue_add),
    PLAY_NEXT("play_next", R.string.action_play_next),
    FAVORITE("favorite", R.string.favorite_add),
    MARK_PLAYED("mark_played", R.string.episode_mark_completed),
    NONE("none", R.string.swipe_none),
    ;

    companion object {
        fun fromStorage(value: String?, default: SwipeAction): SwipeAction =
            entries.firstOrNull { it.storageValue == value } ?: default
    }
}

data class PlaybackSettings(
    val defaultSpeed: Float = 1.0f,
    val skipBackSeconds: Int = 15,
    val skipForwardSeconds: Int = 30,
    val autoCompleteRemainingSeconds: Int = 15,
    val skipIntroSeconds: Int = 0,
    val skipOutroSeconds: Int = 0,
    val swipeRightAction: SwipeAction = SwipeAction.QUEUE,
    val swipeLeftAction: SwipeAction = SwipeAction.MARK_PLAYED,
    val bluetoothAutoPause: Boolean = true,
    val bluetoothAutoPlay: Boolean = false,
    val skipSilence: Boolean = false,
    val volumeBoostDb: Int = 0,
    val resumeRewindSeconds: Int = 0,
) {
    companion object {
        private const val KEY_DEFAULT_SPEED = "mion-default-speed"
        private const val KEY_SKIP_BACK = "mion-skip-back-sec"
        private const val KEY_SKIP_FORWARD = "mion-skip-forward-sec"
        private const val KEY_AUTO_COMPLETE = "mion-auto-complete-sec"
        private const val KEY_SKIP_INTRO = "mion-skip-intro-sec"
        private const val KEY_SKIP_OUTRO = "mion-skip-outro-sec"
        private const val KEY_SWIPE_RIGHT = "mion-swipe-right-action"
        private const val KEY_SWIPE_LEFT = "mion-swipe-left-action"
        private const val KEY_BT_AUTO_PAUSE = "mion-bt-auto-pause"
        private const val KEY_BT_AUTO_PLAY = "mion-bt-auto-play"
        private const val KEY_SKIP_SILENCE = "mion-skip-silence"
        private const val KEY_VOLUME_BOOST_DB = "mion-volume-boost-db"
        private const val KEY_RESUME_REWIND = "mion-resume-rewind-sec"

        fun load(prefs: SharedPreferences): PlaybackSettings = PlaybackSettings(
            defaultSpeed = prefs.getFloat(KEY_DEFAULT_SPEED, 1.0f),
            skipBackSeconds = prefs.getInt(KEY_SKIP_BACK, 15),
            skipForwardSeconds = prefs.getInt(KEY_SKIP_FORWARD, 30),
            autoCompleteRemainingSeconds = prefs.getInt(KEY_AUTO_COMPLETE, 15),
            skipIntroSeconds = prefs.getInt(KEY_SKIP_INTRO, 0),
            skipOutroSeconds = prefs.getInt(KEY_SKIP_OUTRO, 0),
            swipeRightAction = SwipeAction.fromStorage(prefs.getString(KEY_SWIPE_RIGHT, null), SwipeAction.QUEUE),
            swipeLeftAction = SwipeAction.fromStorage(prefs.getString(KEY_SWIPE_LEFT, null), SwipeAction.MARK_PLAYED),
            bluetoothAutoPause = prefs.getBoolean(KEY_BT_AUTO_PAUSE, true),
            bluetoothAutoPlay = prefs.getBoolean(KEY_BT_AUTO_PLAY, false),
            skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false),
            volumeBoostDb = prefs.getInt(KEY_VOLUME_BOOST_DB, 0),
            resumeRewindSeconds = prefs.getInt(KEY_RESUME_REWIND, 0),
        )

        fun save(prefs: SharedPreferences, settings: PlaybackSettings) {
            prefs.edit()
                .putFloat(KEY_DEFAULT_SPEED, settings.defaultSpeed)
                .putInt(KEY_SKIP_BACK, settings.skipBackSeconds)
                .putInt(KEY_SKIP_FORWARD, settings.skipForwardSeconds)
                .putInt(KEY_AUTO_COMPLETE, settings.autoCompleteRemainingSeconds)
                .putInt(KEY_SKIP_INTRO, settings.skipIntroSeconds)
                .putInt(KEY_SKIP_OUTRO, settings.skipOutroSeconds)
                .putString(KEY_SWIPE_RIGHT, settings.swipeRightAction.storageValue)
                .putString(KEY_SWIPE_LEFT, settings.swipeLeftAction.storageValue)
                .putBoolean(KEY_BT_AUTO_PAUSE, settings.bluetoothAutoPause)
                .putBoolean(KEY_BT_AUTO_PLAY, settings.bluetoothAutoPlay)
                .putBoolean(KEY_SKIP_SILENCE, settings.skipSilence)
                .putInt(KEY_VOLUME_BOOST_DB, settings.volumeBoostDb)
                .putInt(KEY_RESUME_REWIND, settings.resumeRewindSeconds)
                .apply()
        }
    }
}
