package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test

class CliTextLayoutTest {
    @Test fun actualCoreTextRetainsAllBytesAndOnlyTechnicalEvidenceIsFolded() {
        for (name in listOf("valid", "violations", "multiple", "related", "cycle", "private", "incomplete", "unavailable-config")) {
            val text = javaClass.getResource("/cli/$name.txt")!!.readText()
            val layout = CliTextLayout.prepare(text)
            assertEquals(text, layout.text)
            if (name != "valid") {
                assertTrue(name, layout.sections.any { it.title == "WHAT IS WRONG" })
                assertTrue(name, layout.sections.any { it.title == "POSSIBLE NEXT STEPS" })
                assertTrue(name, layout.sections.any { it.title == "ORIGINAL FINDINGS" && it.foldEnd != null })
            }
            layout.sections.filter { it.foldEnd != null }.forEach { section ->
                assertTrue(section.title in setOf("TECHNICAL DETAILS", "ORIGINAL FINDINGS"))
                val hidden = text.substring(section.end, section.foldEnd!!)
                assertFalse(hidden.contains("WHAT IS WRONG"))
                assertFalse(hidden.contains("IMPORTANT CONTEXT"))
                assertFalse(hidden.contains("POSSIBLE NEXT STEPS"))
            }
            if (name in listOf("cycle", "private", "incomplete", "unavailable-config")) {
                assertTrue(name, layout.sections.any { it.title.endsWith("IMPORTANT CONTEXT") && it.foldEnd == null })
            }
        }
    }
    @Test fun unknownFormattingIsPlainTextWithoutInventedGroupsOrHiddenContent() {
        val text = "unrecognised output\ncode.undeclared_dependency A B\n    A different heading\ntext\n"
        val layout = CliTextLayout.prepare(text)
        assertEquals(text, layout.text)
        assertTrue(layout.sections.isEmpty())
    }
}
