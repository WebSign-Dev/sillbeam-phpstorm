package dev.websign.sillbeam

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.ui.JBColor
import com.intellij.ui.scale.JBUIScale
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.Font
import javax.swing.AbstractButton
import javax.swing.JComponent

/** Native theme tokens shared by editor, empty state and location/evidence surfaces. */
object SillbeamUi {
    val contentBackground = JBColor.lazy { EditorColorsManager.getInstance().globalScheme.defaultBackground }
    val contentForeground = JBColor.lazy { EditorColorsManager.getInstance().globalScheme.defaultForeground }
    val warningForeground = JBColor.namedColor("Component.warningFocusColor", JBColor.ORANGE)
    val panelBackground = JBColor.lazy { UIUtil.getPanelBackground() }
    fun font(): Font {
        val native = UIUtil.getLabelFont()
        return native.deriveFont(maxOf(native.size2D, JBUIScale.scale(13f)))
    }
    fun titleFont(): Font = font().deriveFont(Font.BOLD, font().size2D + JBUIScale.scale(1f))
    fun control(button: AbstractButton) {
        button.font = font()
        button.margin = JBUI.insets(2, 6)
        button.preferredSize = null
        button.minimumSize = null
        val preferred = button.preferredSize
        button.preferredSize = java.awt.Dimension(preferred.width, maxOf(preferred.height, JBUI.scale(24)))
        button.minimumSize = button.preferredSize
    }
    fun compactControl(button: AbstractButton) {
        control(button)
        val textWidth = button.getFontMetrics(button.font).stringWidth(button.text ?: "")
        val width = maxOf(button.preferredSize.height, textWidth + button.insets.left + button.insets.right + JBUI.scale(8))
        button.preferredSize = java.awt.Dimension(width, button.preferredSize.height)
        button.minimumSize = button.preferredSize
    }
    fun surface(component: JComponent) {
        component.background = contentBackground
        component.foreground = contentForeground
    }
}
