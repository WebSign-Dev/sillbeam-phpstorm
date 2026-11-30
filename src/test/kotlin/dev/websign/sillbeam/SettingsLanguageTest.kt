package dev.websign.sillbeam

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.Component
import java.awt.Container
import javax.swing.JComboBox
import javax.swing.JLabel
import javax.swing.JList

class SettingsLanguageTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    private fun components(component: Component): List<Component> = listOf(component) +
        if (component is Container) component.components.flatMap(::components) else emptyList()

    fun testOutputLanguageHasReadableOptionsAndAssociatedLabel() {
        val configurable = SillbeamConfigurable(project)
        val all = components(configurable.createComponent())
        val combo = all.filterIsInstance<JComboBox<*>>().single { it.itemCount == 3 && it.getItemAt(0) == "auto" }
        assertTrue("Language selector must have an associated label", all.filterIsInstance<JLabel>().any { it.labelFor === combo })
        @Suppress("UNCHECKED_CAST")
        val typed = combo as JComboBox<String>
        for (code in listOf("auto", "de", "en")) {
            val rendered = typed.renderer.getListCellRendererComponent(JList<String>(), code, 0, false, false) as JLabel
            assertEquals(SillbeamBundle.message("settings.language.$code"), rendered.text)
        }
        assertNotNull(combo.accessibleContext.accessibleName)
        assertEquals("Settings rows must share the same left edge", 0f, combo.parent.alignmentX)
    }

    fun testLanguageSelectionPersistsAndResetRestoresSavedValue() {
        val settings = project.getService(SillbeamSettings::class.java)
        settings.automatic = false
        settings.language = "de"
        val configurable = SillbeamConfigurable(project)
        val combo = components(configurable.createComponent()).filterIsInstance<JComboBox<*>>()
            .single { it.itemCount == 3 && it.getItemAt(0) == "auto" }
        assertEquals("de", combo.selectedItem)
        assertFalse(configurable.isModified())
        combo.selectedItem = "en"
        assertTrue(configurable.isModified())
        configurable.apply()
        assertEquals("en", settings.language)
        assertFalse(configurable.isModified())
        combo.selectedItem = "auto"
        configurable.reset()
        assertEquals("en", combo.selectedItem)
        combo.selectedItem = "auto"
        configurable.apply()
        assertEquals("auto", settings.language)
    }
}
