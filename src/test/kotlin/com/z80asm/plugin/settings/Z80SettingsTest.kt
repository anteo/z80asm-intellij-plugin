package com.z80asm.plugin.settings

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class Z80SettingsTest : BasePlatformTestCase() {

    override fun tearDown() {
        try {
            val settings = Z80ProjectSettings.getInstance(project)
            settings.enableGutter = true
            settings.z80asmPath = "z80asm"
        } finally {
            super.tearDown()
        }
    }

    fun testSettingsDefaultsAndState() {
        val settings = Z80ProjectSettings.getInstance(project)

        assertTrue(settings.enableGutter)
        assertEquals("z80asm", settings.z80asmPath)

        settings.enableGutter = false
        settings.z80asmPath = "/custom/path/z80asm"

        assertEquals(false, settings.enableGutter)
        assertEquals("/custom/path/z80asm", settings.z80asmPath)

        val state = settings.state
        assertEquals(false, state.enableGutter)
        assertEquals("/custom/path/z80asm", state.z80asmPath)
    }

    fun testConfigurableComponentCreationAndModification() {
        val configurable = Z80SettingsConfigurable(project)
        val component = configurable.createComponent()
        assertNotNull(component)

        val settings = Z80ProjectSettings.getInstance(project)
        settings.enableGutter = true
        configurable.reset()

        assertFalse(configurable.isModified)

        configurable.disposeUIResources()
    }
}
