package com.palan.hisaab.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "hisaab_settings")

enum class ThemeMode { LIGHT, DARK, SYSTEM }

enum class AccentColor { GOLD, BLUE, GREEN, ROSE }

/** What swiping a row in Home's History lists can do. Not every action fits both lists — see [SINGULAR_SWIPE_OPTIONS] and [SPLIT_SWIPE_OPTIONS]. */
enum class HistorySwipeAction(val label: String) {
    NONE("None"),
    EDIT("Edit"),
    DELETE("Delete"),
    STAR("Star"),
    SHARE("Share")
}

val SINGULAR_SWIPE_OPTIONS = listOf(HistorySwipeAction.NONE, HistorySwipeAction.EDIT, HistorySwipeAction.DELETE, HistorySwipeAction.STAR)
val SPLIT_SWIPE_OPTIONS = listOf(HistorySwipeAction.NONE, HistorySwipeAction.EDIT, HistorySwipeAction.DELETE, HistorySwipeAction.SHARE)

/** Left-to-right drags toward the right edge; right-to-left toward the left. */
data class HistorySwipeConfig(val leftToRight: HistorySwipeAction, val rightToLeft: HistorySwipeAction)

/** Default for both History lists: swipe right to edit, swipe left to delete. */
val DEFAULT_HISTORY_SWIPE = HistorySwipeConfig(HistorySwipeAction.EDIT, HistorySwipeAction.DELETE)

/** Which service reads bill photos, if any. The key is the user's own and is only ever sent to that service. */
enum class AiProvider(val label: String, val defaultModel: String) {
    OFF("Off", ""),
    CLAUDE("Claude (Anthropic)", "claude-sonnet-5-5"),
    OPENAI("ChatGPT (OpenAI)", "gpt-4o-mini")
}

/** How often the app nudges you about accounts with a pending balance. */
enum class ReminderFrequency(val label: String, val days: Long) {
    OFF("Off", 0),
    DAILY("Every day", 1),
    WEEKLY("Every week", 7),
    MONTHLY("Every month", 30)
}

/** What the account screen's Message button does: ask each time, or always open one app. */
enum class MessageApp(val label: String) { ASK("Ask every time"), SMS("SMS"), WHATSAPP("WhatsApp") }

/** What a swipe on a transaction row can do. NONE leaves that direction unassigned. */
enum class SwipeAction(val label: String) {
    NONE("None"),
    SETTLE("Settle"),
    RESTORE("Restore"),
    STAR("Star"),
    PIN("Pin"),
    ARCHIVE("Archive"),
    DELETE("Delete")
}

/** The three transaction tabs on an account screen, each with its own swipe assignments. */
enum class SwipeTab(val label: String) { ACTIVE("Active"), ALL("All"), CLEARED("Cleared") }

/** [leftToRight] fires on a swipe toward the right edge; [rightToLeft] on a swipe toward the left. */
data class SwipeGestureConfig(val leftToRight: SwipeAction, val rightToLeft: SwipeAction)

/** Defaults preserve the original behaviour: Active settles on swipe-right, Cleared restores on swipe-left, All has none. */
fun defaultSwipeConfig(tab: SwipeTab): SwipeGestureConfig = when (tab) {
    SwipeTab.ACTIVE -> SwipeGestureConfig(SwipeAction.SETTLE, SwipeAction.NONE)
    SwipeTab.ALL -> SwipeGestureConfig(SwipeAction.NONE, SwipeAction.NONE)
    SwipeTab.CLEARED -> SwipeGestureConfig(SwipeAction.NONE, SwipeAction.RESTORE)
}

data class HisaabSettings(
    // Appearance
    val useMaterialYou: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentColor: AccentColor = AccentColor.GOLD,
    // Transaction display
    val groupByMonth: Boolean = true,
    val showCategories: Boolean = true,
    val sortNewestFirst: Boolean = true,
    // Settlement
    /** Master switch for all swipe gestures (the original "swipe to settle" setting, kept under the same stored key). */
    val swipeToSettleEnabled: Boolean = true,
    val swipeActions: Map<SwipeTab, SwipeGestureConfig> = SwipeTab.entries.associateWith { defaultSwipeConfig(it) },
    val confirmBeforeSettle: Boolean = false,
    val undoEnabled: Boolean = true,
    // Account list
    val hideZeroBalanceAccounts: Boolean = false,
    /** Keeps the protected "Me" account at the very top of the Home list, above pinned accounts. */
    val pinMeToTop: Boolean = true,
    /** Whether the first-run guide has been shown. Defaults to true so nothing flashes before settings finish loading; a fresh install reads false. */
    val guideSeen: Boolean = true,
    /** Swipe actions in Home's History > Singular Transaction list. */
    val historySwipeSingular: HistorySwipeConfig = DEFAULT_HISTORY_SWIPE,
    /** Swipe actions in Home's History > Split Transaction list. */
    val historySwipeSplit: HistorySwipeConfig = DEFAULT_HISTORY_SWIPE,
    val reminderFrequency: ReminderFrequency = ReminderFrequency.OFF,
    val aiProvider: AiProvider = AiProvider.OFF,
    val aiApiKey: String = "",
    /** Blank means the provider's default model. */
    val aiModel: String = "",
    /** Read a bill automatically when a photo is saved without details. */
    val aiAutoFill: Boolean = true,
    // Sharing
    val messageApp: MessageApp = MessageApp.ASK,
    // Misc (existing)
    val autoFillTodayDate: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MATERIAL_YOU = booleanPreferencesKey("use_material_you")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val GROUP_BY_MONTH = booleanPreferencesKey("group_by_month")
        val SHOW_CATEGORIES = booleanPreferencesKey("show_categories")
        val SORT_NEWEST_FIRST = booleanPreferencesKey("sort_newest_first")
        val SWIPE_TO_SETTLE = booleanPreferencesKey("swipe_to_settle_enabled")
        val CONFIRM_BEFORE_SETTLE = booleanPreferencesKey("confirm_before_settle")
        val UNDO_ENABLED = booleanPreferencesKey("undo_enabled")
        val HIDE_ZERO_BALANCE = booleanPreferencesKey("hide_zero_balance_accounts")
        val PIN_ME_TO_TOP = booleanPreferencesKey("pin_me_to_top")
        val GUIDE_SEEN = booleanPreferencesKey("guide_seen")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val REMINDER_FREQUENCY = stringPreferencesKey("reminder_frequency")
        fun historySwipeKey(splits: Boolean, leftToRight: Boolean) =
            stringPreferencesKey("hswipe_${if (splits) "split" else "singular"}_${if (leftToRight) "ltr" else "rtl"}")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_AUTO_FILL = booleanPreferencesKey("ai_auto_fill")
        fun swipeKey(tab: SwipeTab, leftToRight: Boolean) =
            stringPreferencesKey("swipe_${tab.name.lowercase()}_${if (leftToRight) "ltr" else "rtl"}")
        val MESSAGE_APP = stringPreferencesKey("message_app")
        val AUTO_FILL_DATE = booleanPreferencesKey("auto_fill_today_date")
    }

    private fun readHistorySwipe(prefs: androidx.datastore.preferences.core.Preferences, splits: Boolean): HistorySwipeConfig {
        fun read(ltr: Boolean, fallback: HistorySwipeAction) =
            prefs[Keys.historySwipeKey(splits, ltr)]?.let { runCatching { HistorySwipeAction.valueOf(it) }.getOrNull() } ?: fallback
        return HistorySwipeConfig(read(true, DEFAULT_HISTORY_SWIPE.leftToRight), read(false, DEFAULT_HISTORY_SWIPE.rightToLeft))
    }

    val settings: Flow<HisaabSettings> = context.settingsDataStore.data.map { prefs ->
        HisaabSettings(
            useMaterialYou = prefs[Keys.MATERIAL_YOU] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            accentColor = prefs[Keys.ACCENT_COLOR]?.let { runCatching { AccentColor.valueOf(it) }.getOrNull() } ?: AccentColor.GOLD,
            groupByMonth = prefs[Keys.GROUP_BY_MONTH] ?: true,
            showCategories = prefs[Keys.SHOW_CATEGORIES] ?: true,
            sortNewestFirst = prefs[Keys.SORT_NEWEST_FIRST] ?: true,
            swipeToSettleEnabled = prefs[Keys.SWIPE_TO_SETTLE] ?: true,
            swipeActions = SwipeTab.entries.associateWith { tab ->
                val default = defaultSwipeConfig(tab)
                fun read(ltr: Boolean, fallback: SwipeAction) =
                    prefs[Keys.swipeKey(tab, ltr)]?.let { runCatching { SwipeAction.valueOf(it) }.getOrNull() } ?: fallback
                SwipeGestureConfig(read(true, default.leftToRight), read(false, default.rightToLeft))
            },
            confirmBeforeSettle = prefs[Keys.CONFIRM_BEFORE_SETTLE] ?: false,
            undoEnabled = prefs[Keys.UNDO_ENABLED] ?: true,
            hideZeroBalanceAccounts = prefs[Keys.HIDE_ZERO_BALANCE] ?: false,
            pinMeToTop = prefs[Keys.PIN_ME_TO_TOP] ?: true,
            guideSeen = prefs[Keys.GUIDE_SEEN] ?: false,
            historySwipeSingular = readHistorySwipe(prefs, splits = false),
            historySwipeSplit = readHistorySwipe(prefs, splits = true),
            reminderFrequency = prefs[Keys.REMINDER_FREQUENCY]?.let { runCatching { ReminderFrequency.valueOf(it) }.getOrNull() } ?: ReminderFrequency.OFF,
            aiProvider = prefs[Keys.AI_PROVIDER]?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() } ?: AiProvider.OFF,
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            aiModel = prefs[Keys.AI_MODEL] ?: "",
            aiAutoFill = prefs[Keys.AI_AUTO_FILL] ?: true,
            messageApp = prefs[Keys.MESSAGE_APP]?.let { runCatching { MessageApp.valueOf(it) }.getOrNull() } ?: MessageApp.ASK,
            autoFillTodayDate = prefs[Keys.AUTO_FILL_DATE] ?: true
        )
    }

    suspend fun setUseMaterialYou(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.MATERIAL_YOU] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentColor(color: AccentColor) {
        context.settingsDataStore.edit { it[Keys.ACCENT_COLOR] = color.name }
    }

    suspend fun setGroupByMonth(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.GROUP_BY_MONTH] = enabled }
    }

    suspend fun setShowCategories(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_CATEGORIES] = enabled }
    }

    suspend fun setSortNewestFirst(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SORT_NEWEST_FIRST] = enabled }
    }

    suspend fun setSwipeToSettleEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SWIPE_TO_SETTLE] = enabled }
    }

    suspend fun setSwipeAction(tab: SwipeTab, leftToRight: Boolean, action: SwipeAction) {
        context.settingsDataStore.edit { it[Keys.swipeKey(tab, leftToRight)] = action.name }
    }

    suspend fun setHistorySwipe(splits: Boolean, leftToRight: Boolean, action: HistorySwipeAction) {
        context.settingsDataStore.edit { it[Keys.historySwipeKey(splits, leftToRight)] = action.name }
    }

    suspend fun setReminderFrequency(frequency: ReminderFrequency) { context.settingsDataStore.edit { it[Keys.REMINDER_FREQUENCY] = frequency.name } }

    suspend fun setAiProvider(provider: AiProvider) { context.settingsDataStore.edit { it[Keys.AI_PROVIDER] = provider.name } }
    suspend fun setAiApiKey(key: String) { context.settingsDataStore.edit { it[Keys.AI_API_KEY] = key.trim() } }
    suspend fun setAiModel(model: String) { context.settingsDataStore.edit { it[Keys.AI_MODEL] = model.trim() } }
    suspend fun setAiAutoFill(enabled: Boolean) { context.settingsDataStore.edit { it[Keys.AI_AUTO_FILL] = enabled } }

    suspend fun setGuideSeen(seen: Boolean) {
        context.settingsDataStore.edit { it[Keys.GUIDE_SEEN] = seen }
    }

    suspend fun setPinMeToTop(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PIN_ME_TO_TOP] = enabled }
    }

    suspend fun setConfirmBeforeSettle(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CONFIRM_BEFORE_SETTLE] = enabled }
    }

    suspend fun setUndoEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.UNDO_ENABLED] = enabled }
    }

    suspend fun setHideZeroBalanceAccounts(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HIDE_ZERO_BALANCE] = enabled }
    }

    suspend fun setMessageApp(app: MessageApp) {
        context.settingsDataStore.edit { it[Keys.MESSAGE_APP] = app.name }
    }

    suspend fun setAutoFillTodayDate(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_FILL_DATE] = enabled }
    }
}
