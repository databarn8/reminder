package com.reminder.app.utils

import android.content.Context
import com.reminder.app.data.AlertConfig
import com.reminder.app.data.Reminder
import com.reminder.app.data.toJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One named alert setup ("S1", "S2", ...): the complete style used by a
 * reminder — flash color/size, sound, vibration and their on/off switches.
 */
@Serializable
data class AlertSetup(
    val id: String,
    val name: String,
    val config: AlertConfig
)

@Serializable
data class AlertSetupState(
    val setups: List<AlertSetup>,
    val defaultId: String
) {
    val defaultSetup: AlertSetup
        get() = setups.firstOrNull { it.id == defaultId } ?: setups.first()

    fun find(id: String?): AlertSetup? = setups.firstOrNull { it.id == id }
}

/** Pure setup collection rules, shared by the UI, the alert resolver and tests. */
object AlertSetups {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    /** First-run setup S1: default style Blue + Tiny. */
    fun seedState(): AlertSetupState {
        val config = AlertConfig(
            flashColor = AlertAppearance.COLOR_BLUE,
            flashSize = AlertAppearance.SIZE_TINY
        )
        return AlertSetupState(
            setups = listOf(AlertSetup(id = "S1", name = "S1", config = config)),
            defaultId = "S1"
        )
    }

    fun normalize(state: AlertSetupState): AlertSetupState {
        val unique = ArrayList<AlertSetup>()
        val seen = HashSet<String>()
        state.setups.forEach { setup ->
            val id = setup.id.trim()
            if (id.isNotEmpty() && seen.add(id)) {
                unique.add(setup.copy(id = id, name = setup.name.trim().ifEmpty { id }))
            }
        }
        if (unique.isEmpty()) return seedState()
        val defaultId = if (unique.any { it.id == state.defaultId }) state.defaultId else unique.first().id
        return AlertSetupState(unique, defaultId)
    }

    /** Next unused sequential name: S1, S2, S3, ... */
    fun nextName(setups: List<AlertSetup>): String {
        val used = setups.mapNotNull { setup ->
            Regex("^S(\\d+)$", RegexOption.IGNORE_CASE)
                .matchEntire(setup.id.trim())
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
        }
        return "S${(used.maxOrNull() ?: 0) + 1}"
    }

    fun addSetup(state: AlertSetupState, copyFromId: String? = null): AlertSetupState {
        val base = state.find(copyFromId) ?: state.defaultSetup
        val name = nextName(state.setups)
        val created = AlertSetup(id = name, name = name, config = base.config)
        return normalize(state.copy(setups = state.setups + created))
    }

    fun deleteSetup(state: AlertSetupState, id: String): AlertSetupState {
        if (state.setups.size <= 1) return state
        val remaining = state.setups.filterNot { it.id == id }
        if (remaining.isEmpty()) return state
        val defaultId = if (state.defaultId == id) remaining.first().id else state.defaultId
        return normalize(state.copy(setups = remaining, defaultId = defaultId))
    }

    fun setDefault(state: AlertSetupState, id: String): AlertSetupState =
        if (state.setups.any { it.id == id }) normalize(state.copy(defaultId = id)) else state

    fun updateConfig(state: AlertSetupState, id: String, config: AlertConfig): AlertSetupState =
        normalize(state.copy(setups = state.setups.map { setup ->
            if (setup.id == id) setup.copy(config = config) else setup
        }))

    /**
     * Resolves the style a reminder should actually use:
     * 1. Captured Yahoo Mail reminders keep the minimal email config their
     *    manager generated (Blue/Tiny etc. live in Email flash style).
     * 2. An explicitly chosen setup wins.
     * 3. Other legacy per-reminder custom configs (non-empty, not `{}`) stay.
     * 4. Otherwise the default setup applies.
     */
    fun resolveConfig(state: AlertSetupState, reminder: Reminder): AlertConfig {
        val normalized = normalize(state)
        if (reminder.isCaptured && reminder.category == "Yahoo Mail") {
            reminder.alertConfig
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { AlertConfig.fromJson(raw) }.getOrNull() }
                ?.let { return it }
        }
        val chosen = reminder.alertSetupId?.trim().orEmpty()
        if (chosen.isNotEmpty()) {
            return normalized.find(chosen)?.config ?: normalized.defaultSetup.config
        }
        val stored = reminder.alertConfig?.trim().orEmpty()
        if (stored.isNotEmpty() && stored != "{}") {
            runCatching { AlertConfig.fromJson(stored) }.getOrNull()?.let { return it }
        }
        return normalized.defaultSetup.config
    }

    fun encodeState(state: AlertSetupState): String =
        json.encodeToString(AlertSetupState.serializer(), normalize(state))

    fun decodeState(raw: String?): AlertSetupState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            normalize(json.decodeFromString(AlertSetupState.serializer(), raw))
        }.getOrNull()
    }
}

/** Stores the named setups on the phone and resolves them for alerts. */
object AlertSetupStore {
    private const val PREFS = "alert_setups"
    private const val KEY_STATE = "state"

    fun load(context: Context): AlertSetupState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return AlertSetups.decodeState(prefs.getString(KEY_STATE, null)) ?: AlertSetups.seedState()
    }

    fun save(context: Context, state: AlertSetupState) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STATE, AlertSetups.encodeState(state))
            .apply()
    }

    fun configFor(context: Context, reminder: Reminder): AlertConfig =
        AlertSetups.resolveConfig(load(context), reminder)

    fun configJsonFor(context: Context, reminder: Reminder): String =
        configFor(context, reminder).toJson()
}
