package dev.websign.sillbeam

import com.intellij.openapi.util.IconLoader
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

class BrandingPlatformTest : BasePlatformTestCase() {
    fun testBrandIconsRenderAtNativeSizesInBothThemes() {
        val variants = listOf(
            "META-INF/pluginIcon" to 40,
            "icons/sillbeam" to 16,
            "icons/toolWindowSillbeam" to 13,
            "icons/expui/toolWindowSillbeam" to 16,
            "icons/expui/toolWindowSillbeam@20x20" to 20,
        )
        val out = Path.of(System.getProperty("sillbeam.screenshots"))
        Files.createDirectories(out)
        val image = BufferedImage(300, 100, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            for ((row, suffix) in listOf("", "_dark").withIndex()) {
                graphics.color = if (row == 0) java.awt.Color(247,247,247) else java.awt.Color(43,45,48)
                graphics.fillRect(0, row * 50, 300, 50)
                for ((index, variant) in variants.withIndex()) {
                    val (base, size) = variant
                    val icon = IconLoader.getIcon("/$base$suffix.svg", ProblemsWindow::class.java)
                    assertEquals(base, size, icon.iconWidth)
                    assertEquals(base, size, icon.iconHeight)
                    icon.paintIcon(null, graphics, index * 60 + 8, row * 50 + 5)
                }
            }
        } finally { graphics.dispose() }
        ImageIO.write(image, "png", out.resolve("sillbeam-brand-icons.png").toFile())
    }
}
