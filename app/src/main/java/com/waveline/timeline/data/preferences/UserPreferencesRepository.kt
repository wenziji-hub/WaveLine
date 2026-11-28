package com.waveline.timeline.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waveline.timeline.domain.model.AppThemePalette
import com.waveline.timeline.domain.model.TaskEditorDraft
import com.waveline.timeline.domain.model.ThemeMode
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineOrientationMode
import com.waveline.timeline.domain.model.UserPreferences
import com.waveline.timeline.domain.model.WaveCurveStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.waveLineDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "waveline_user_preferences"
)

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.waveLineDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val CURVE_STYLE = stringPreferencesKey("curve_style")
        val ORIENTATION_MODE = stringPreferencesKey("orientation_mode")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val TIME_SCALE = stringPreferencesKey("time_scale")
        val SHOW_COMPLETED = booleanPreferencesKey("show_completed")
        val FILTER_ISOLATE = booleanPreferencesKey("filter_isolate")
        val PROXIMITY_POP_OUT_CARDS = booleanPreferencesKey("proximity_pop_out_cards")
        val ENABLE_3D_GYRO_PARALLAX = booleanPreferencesKey("enable_3d_gyro_parallax")
        val SHOW_3D_FLOATING_ARCHES = booleanPreferencesKey("show_3d_floating_arches")
        val DEFAULT_START_REMINDER = intPreferencesKey("default_start_reminder")
        val DEFAULT_DEADLINE_REMINDER = intPreferencesKey("default_deadline_reminder")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val UPDATE_MIRROR_PREFIX = stringPreferencesKey("update_mirror_prefix")
        val IGNORED_UPDATE_TAG = stringPreferencesKey("ignored_update_tag")
        val SEEDED_ONCE = booleanPreferencesKey("seeded_once")
        val DEFAULT_CURVE_MIGRATED_V52 = booleanPreferencesKey("default_curve_migrated_v52")
        val NEW_TASK_DRAFT_V1 = stringPreferencesKey("task_editor_new_draft_v1")
        val EDIT_TASK_DRAFT_V1 = stringPreferencesKey("task_editor_edit_draft_v1")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            palette = prefs[Keys.THEME_PALETTE]?.let { runCatching { AppThemePalette.valueOf(it) }.getOrNull() }
                ?: AppThemePalette.AURORA,
            curveStyle = prefs[Keys.CURVE_STYLE]?.let { runCatching { WaveCurveStyle.valueOf(it) }.getOrNull() }
                ?: WaveCurveStyle.ORGANIC_HILLS,
            orientationMode = prefs[Keys.ORIENTATION_MODE]?.let {
                runCatching { TimelineOrientationMode.valueOf(it) }.getOrNull()
            } ?: TimelineOrientationMode.AUTO,
            layoutMode = prefs[Keys.LAYOUT_MODE]?.let { runCatching { TimelineLayoutMode.valueOf(it) }.getOrNull() }
                ?: TimelineLayoutMode.PEAK_TROUGH,
            timeScale = prefs[Keys.TIME_SCALE]?.let { runCatching { TimeScale.valueOf(it) }.getOrNull() }
                ?: TimeScale.DAY,
            showCompletedOnTimeline = prefs[Keys.SHOW_COMPLETED] ?: true,
            filterIsolateCategory = prefs[Keys.FILTER_ISOLATE] ?: false,
            proximityPopOutCards = prefs[Keys.PROXIMITY_POP_OUT_CARDS] ?: true,
            enable3DGyroParallax = prefs[Keys.ENABLE_3D_GYRO_PARALLAX] ?: true,
            show3DFloatingArches = prefs[Keys.SHOW_3D_FLOATING_ARCHES] ?: true,
            defaultStartReminderMinutes = (prefs[Keys.DEFAULT_START_REMINDER] ?: 15).takeIf { it >= 0 },
            defaultDeadlineReminderMinutes = (prefs[Keys.DEFAULT_DEADLINE_REMINDER] ?: 30).takeIf { it >= 0 },
            githubRepo = prefs[Keys.GITHUB_REPO]
                ?.takeIf { it.isNotBlank() && !it.equals("wenziji/WaveLine", ignoreCase = true) }
                ?: "wenziji-hub/WaveLine",
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            updateMirrorPrefix = prefs[Keys.UPDATE_MIRROR_PREFIX] ?: "",
            ignoredUpdateTag = prefs[Keys.IGNORED_UPDATE_TAG] ?: ""
        )
    }

    suspend fun hasSeededOnce(): Boolean {
        return dataStore.data.first()[Keys.SEEDED_ONCE] ?: false
    }

    suspend fun markSeeded() {
        dataStore.edit { it[Keys.SEEDED_ONCE] = true }
    }

    suspend fun migrateDefaultCurveToOrganicHillsOnce() {
        dataStore.edit { prefs ->
            if (prefs[Keys.DEFAULT_CURVE_MIGRATED_V52] != true) {
                val existing = prefs[Keys.CURVE_STYLE]
                if (existing == null || existing == WaveCurveStyle.HORIZON_ARC.name) {
                    prefs[Keys.CURVE_STYLE] = WaveCurveStyle.ORGANIC_HILLS.name
                }
                prefs[Keys.DEFAULT_CURVE_MIGRATED_V52] = true
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPalette(palette: AppThemePalette) {
        dataStore.edit { it[Keys.THEME_PALETTE] = palette.name }
    }

    suspend fun setCurveStyle(style: WaveCurveStyle) {
        dataStore.edit { it[Keys.CURVE_STYLE] = style.name }
    }

    suspend fun setOrientationMode(mode: TimelineOrientationMode) {
        dataStore.edit { it[Keys.ORIENTATION_MODE] = mode.name }
    }

    suspend fun setLayoutMode(mode: TimelineLayoutMode) {
        dataStore.edit { it[Keys.LAYOUT_MODE] = mode.name }
    }

    suspend fun setTimeScale(scale: TimeScale) {
        dataStore.edit { it[Keys.TIME_SCALE] = scale.name }
    }

    suspend fun setShowCompletedOnTimeline(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_COMPLETED] = show }
    }

    suspend fun setFilterIsolateCategory(isolate: Boolean) {
        dataStore.edit { it[Keys.FILTER_ISOLATE] = isolate }
    }

    suspend fun setProximityPopOutCards(enabled: Boolean) {
        dataStore.edit { it[Keys.PROXIMITY_POP_OUT_CARDS] = enabled }
    }

    suspend fun setEnable3DGyroParallax(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLE_3D_GYRO_PARALLAX] = enabled }
    }

    suspend fun setShow3DFloatingArches(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_3D_FLOATING_ARCHES] = enabled }
    }

    suspend fun setDefaultStartReminder(minutes: Int?) {
        dataStore.edit { it[Keys.DEFAULT_START_REMINDER] = minutes ?: -1 }
    }

    suspend fun setDefaultDeadlineReminder(minutes: Int?) {
        dataStore.edit { it[Keys.DEFAULT_DEADLINE_REMINDER] = minutes ?: -1 }
    }

    suspend fun setGithubRepo(repo: String) {
        val cleaned = repo.trim().ifEmpty { "wenziji-hub/WaveLine" }
        dataStore.edit { it[Keys.GITHUB_REPO] = cleaned }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setUpdateMirrorPrefix(prefix: String) {
        dataStore.edit { it[Keys.UPDATE_MIRROR_PREFIX] = prefix.trim() }
    }

    val newTaskDraftFlow: Flow<TaskEditorDraft?> = dataStore.data.map { prefs ->
        TaskEditorDraft.decode(prefs[Keys.NEW_TASK_DRAFT_V1])
    }

    val editTaskDraftFlow: Flow<TaskEditorDraft?> = dataStore.data.map { prefs ->
        TaskEditorDraft.decode(prefs[Keys.EDIT_TASK_DRAFT_V1])
    }

    suspend fun saveNewTaskDraft(draft: TaskEditorDraft?) {
        dataStore.edit { prefs ->
            if (draft == null) prefs.remove(Keys.NEW_TASK_DRAFT_V1)
            else prefs[Keys.NEW_TASK_DRAFT_V1] = draft.encode()
        }
    }

    suspend fun saveEditTaskDraft(draft: TaskEditorDraft?) {
        dataStore.edit { prefs ->
            if (draft == null) prefs.remove(Keys.EDIT_TASK_DRAFT_V1)
            else prefs[Keys.EDIT_TASK_DRAFT_V1] = draft.encode()
        }
    }

    suspend fun setIgnoredUpdateTag(tag: String) {
        dataStore.edit { it[Keys.IGNORED_UPDATE_TAG] = tag.trim() }
    }
}
