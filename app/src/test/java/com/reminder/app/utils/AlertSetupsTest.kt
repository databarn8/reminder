package com.reminder.app.utils

import com.reminder.app.data.AlertConfig
import com.reminder.app.data.Reminder
import com.reminder.app.data.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertSetupsTest {

    private fun reminder(
        id: Int = 1,
        alertConfig: String? = null,
        alertSetupId: String? = null,
        isCaptured: Boolean = false,
        category: String = "Personal"
    ) = Reminder(
        id = id,
        content = "test",
        category = category,
        importance = 5,
        reminderTime = 1_800_000_000_000L,
        alertConfig = alertConfig,
        alertSetupId = alertSetupId,
        isCaptured = isCaptured
    )

    @Test
    fun `seed state is one default setup S1 with Blue Tiny flash`() {
        val state = AlertSetups.seedState()
        assertEquals(listOf("S1"), state.setups.map { it.id })
        assertEquals("S1", state.defaultId)
        assertEquals(AlertAppearance.COLOR_BLUE, state.defaultSetup.config.flashColor)
        assertEquals(AlertAppearance.SIZE_TINY, state.defaultSetup.config.flashSize)
        assertTrue(state.defaultSetup.config.flashEnabled)
    }

    @Test
    fun `normalize drops duplicates and repairs an invalid default`() {
        val one = AlertSetups.seedState().setups.first()
        val broken = AlertSetupState(
            setups = listOf(one, one.copy(config = one.config.copy(flashColor = AlertAppearance.COLOR_RED))),
            defaultId = "missing"
        )
        val fixed = AlertSetups.normalize(broken)
        assertEquals(1, fixed.setups.size)
        assertEquals("S1", fixed.defaultId)
        assertEquals(AlertAppearance.COLOR_BLUE, fixed.defaultSetup.config.flashColor)

        val empty = AlertSetups.normalize(AlertSetupState(emptyList(), "none"))
        assertEquals(listOf("S1"), empty.setups.map { it.id })
    }

    @Test
    fun `adding setups makes S2 S3 and copies the chosen style`() {
        var state = AlertSetups.seedState()
        state = AlertSetups.updateConfig(
            state,
            "S1",
            state.defaultSetup.config.copy(flashColor = AlertAppearance.COLOR_GREEN)
        )
        state = AlertSetups.addSetup(state, copyFromId = "S1")
        assertEquals(listOf("S1", "S2"), state.setups.map { it.id })
        assertEquals(AlertAppearance.COLOR_GREEN, state.find("S2")!!.config.flashColor)

        state = AlertSetups.addSetup(state, copyFromId = "S2")
        assertEquals(listOf("S1", "S2", "S3"), state.setups.map { it.id })
        assertEquals("S4", AlertSetups.nextName(state.setups))
    }

    @Test
    fun `delete moves the default and never removes the last setup`() {
        var state = AlertSetups.seedState()
        state = AlertSetups.addSetup(state)
        state = AlertSetups.addSetup(state)
        state = AlertSetups.setDefault(state, "S2")

        val withoutDefault = AlertSetups.deleteSetup(state, "S2")
        assertEquals(listOf("S1", "S3"), withoutDefault.setups.map { it.id })
        assertEquals("S1", withoutDefault.defaultId)

        val oneLeft = AlertSetups.deleteSetup(AlertSetups.seedState(), "S1")
        assertEquals(listOf("S1"), oneLeft.setups.map { it.id })
    }

    @Test
    fun `encode and decode keep every setup and the default`() {
        var state = AlertSetups.seedState()
        state = AlertSetups.addSetup(state)
        state = AlertSetups.updateConfig(
            state,
            "S2",
            state.find("S2")!!.config.copy(
                flashColor = AlertAppearance.COLOR_PINK,
                flashSize = AlertAppearance.SIZE_ONE_THIRD,
                flashEnabled = false
            )
        )
        state = AlertSetups.setDefault(state, "S2")
        val restored = AlertSetups.decodeState(AlertSetups.encodeState(state))!!
        assertEquals(state, restored)
        assertEquals(AlertAppearance.COLOR_PINK, restored.find("S2")!!.config.flashColor)
        assertEquals(AlertAppearance.SIZE_ONE_THIRD, restored.find("S2")!!.config.flashSize)
        assertEquals(false, restored.find("S2")!!.config.flashEnabled)
    }

    @Test
    fun `an explicit setup wins over the default`() {
        var state = AlertSetups.seedState()
        state = AlertSetups.addSetup(state)
        state = AlertSetups.updateConfig(
            state,
            "S2",
            state.find("S2")!!.config.copy(flashColor = AlertAppearance.COLOR_RED)
        )
        val picked = AlertSetups.resolveConfig(state, reminder(alertSetupId = "S2"))
        assertEquals(AlertAppearance.COLOR_RED, picked.flashColor)
        val unpicked = AlertSetups.resolveConfig(state, reminder(alertSetupId = null))
        assertEquals(AlertAppearance.COLOR_BLUE, unpicked.flashColor)
        val two = AlertSetups.resolveConfig(state, reminder(alertSetupId = "S2"))
        assertNotEquals(unpicked.flashColor, two.flashColor)
    }

    @Test
    fun `existing empty or null alert config uses the default setup`() {
        val state = AlertSetups.updateConfig(
            AlertSetups.seedState(),
            "S1",
            AlertConfig(flashColor = AlertAppearance.COLOR_TEAL, flashSize = AlertAppearance.SIZE_FULL)
        )
        assertEquals(
            AlertAppearance.COLOR_TEAL,
            AlertSetups.resolveConfig(state, reminder(alertConfig = "{}")).flashColor
        )
        assertEquals(
            AlertAppearance.COLOR_TEAL,
            AlertSetups.resolveConfig(state, reminder(alertConfig = null)).flashColor
        )
    }

    @Test
    fun `legacy custom config stays until a setup is chosen`() {
        val state = AlertSetups.seedState()
        val custom = AlertConfig(
            flashColor = AlertAppearance.COLOR_ORANGE,
            flashSize = AlertAppearance.SIZE_FULL
        ).toJson()
        assertEquals(
            AlertAppearance.COLOR_ORANGE,
            AlertSetups.resolveConfig(state, reminder(alertConfig = custom)).flashColor
        )
        // Choosing a setup beats the legacy custom config.
        assertEquals(
            AlertAppearance.COLOR_BLUE,
            AlertSetups.resolveConfig(
                state,
                reminder(alertConfig = custom, alertSetupId = "S1")
            ).flashColor
        )
        // A setup id that was deleted falls back to default, not the legacy config.
        assertEquals(
            AlertAppearance.COLOR_BLUE,
            AlertSetups.resolveConfig(
                state,
                reminder(alertConfig = custom, alertSetupId = "S9")
            ).flashColor
        )
    }

    @Test
    fun `captured Yahoo Mail keeps its own minimal alert config`() {
        val state = AlertSetups.seedState()
        val emailConfig = AlertConfig(
            flashColor = AlertAppearance.COLOR_PURPLE,
            flashSize = AlertAppearance.SIZE_TINY,
            flashEnabled = false
        ).toJson()
        val email = reminder(
            alertConfig = emailConfig,
            isCaptured = true,
            category = "Yahoo Mail"
        )
        val resolved = AlertSetups.resolveConfig(state, email)
        assertEquals(AlertAppearance.COLOR_PURPLE, resolved.flashColor)
        assertEquals(false, resolved.flashEnabled)
        // A normal reminder in another captured category follows the default.
        val other = reminder(alertConfig = null, isCaptured = true, category = "Photo OCR")
        assertEquals(AlertAppearance.COLOR_BLUE, AlertSetups.resolveConfig(state, other).flashColor)
    }
}
