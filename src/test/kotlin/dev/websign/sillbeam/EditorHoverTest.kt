package dev.websign.sillbeam

import com.intellij.codeInsight.daemon.impl.AnnotationHolderImpl
import com.intellij.lang.annotation.AnnotationSession
import com.intellij.lang.annotation.Annotator
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Path

@Suppress("DEPRECATION")
class EditorHoverTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR

    fun testActualAnnotationCommunicatesCoreHintContextAndEscapesMarkupWithoutStaleEvidence() {
        val file = myFixture.configureByText("Consumer.php", "<?php\nnew Target();\n")
        val store = project.getService(AnalysisService::class.java).snapshots
        val finding = Finding("future.rule", "error", "Cannot use <Target> & its contract.\nOriginal second line", file.virtualFile.path, 2,
            "Check <Contract> & \"imports\".", linkedMapOf("module" to "App\\A", "target" to "App\\B", "class" to "App\\Target"))
        store.publish(store.invalidate(), Report(false, true, listOf(finding)), mapOf(Path.of(file.virtualFile.path) to file.text))
        val snapshot = store.current!!
        val result = EditorResult(file.text, listOf(finding), snapshot)
        fun apply(): AnnotationHolderImpl = AnnotationHolderImpl(AnnotationSession(file), false).also { holder ->
            holder.runAnnotatorWithContext(file, Annotator { _, annotations -> SillbeamAnnotator().apply(file, result, annotations) })
            holder.assertAllAnnotationsCreated()
        }
        val annotation = apply().single()
        assertEquals("Sillbeam: Cannot use <Target> & its contract.\nOriginal second line", annotation.message)
        val tooltip = annotation.tooltip!!
        assertTrue("Popup must include the actual Core suggestion", tooltip.contains("Check &lt;Contract&gt; &amp;"))
        assertTrue(tooltip.contains("Module")); assertTrue(tooltip.contains("App\\A"))
        assertTrue(tooltip.contains("Target module")); assertTrue(tooltip.contains("App\\B"))
        assertTrue(tooltip.contains("Cannot use &lt;Target&gt; &amp; its contract."))
        assertFalse(tooltip.contains("<Target>")); assertFalse(tooltip.contains("<Contract>"))
        assertTrue(tooltip.contains("Original second line")); assertTrue(tooltip.contains("future.rule"))
        val range = Locations.lineRange(file.text, 2)!!
        assertEquals(range.first, annotation.startOffset); assertEquals(range.second, annotation.endOffset)
        store.invalidate()
        assertTrue("Old hover evidence must disappear after invalidation", apply().isEmpty())
    }
}
