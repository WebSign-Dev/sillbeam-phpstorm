package dev.websign.sillbeam

/** Typography/folding of Core section labels, never diagnosis parsing. */
data class CliSection(val start: Int, val end: Int, val title: String, val foldEnd: Int? = null)
data class CliTextLayout(val text: String, val sections: List<CliSection>, val proseJoins: List<IntRange> = emptyList()) {
    companion object {
        private val bodyHeadings = setOf("WHAT IS WRONG", "! IMPORTANT CONTEXT", "POSSIBLE NEXT STEPS", "TECHNICAL DETAILS", "ORIGINAL FINDINGS")
        private val technical = setOf("TECHNICAL DETAILS", "ORIGINAL FINDINGS")
        fun prepare(text: String): CliTextLayout {
            data class Line(val start: Int, val end: Int, val value: String)
            val lines = ArrayList<Line>()
            var start = 0
            while (start < text.length) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException()
                val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
                lines.add(Line(start, end, text.substring(start, end).removeSuffix("\r")))
                start = end + 1
            }
            val sections = ArrayList<CliSection>()
            for ((index, line) in lines.withIndex()) {
                val title = line.value.trim()
                val exact = line.value == "    $title" && title in bodyHeadings || line.value == "  DIAGNOSIS OVERVIEW"
                if (!exact) continue
                var foldEnd: Int? = null
                if (title in technical) {
                    // Fixed CLI renderer indentation only controls visual folding. Never assigns findings/groups.
                    var next = index + 1
                    while (next < lines.size) {
                        val value = lines[next].value
                        if (value.isNotBlank() && value.takeWhile { it == ' ' }.length <= 4) break
                        next++
                    }
                    val end = if (next < lines.size) lines[next].start else text.length
                    if (end > line.end + 1) foldEnd = end - if (text.getOrNull(end - 1) == '\n') 1 else 0
                }
                sections.add(CliSection(line.start, line.end, title, foldEnd))
            }
            // Reversible visual whitespace folds in exact Core prose sections only.
            // No words, rule identifiers, findings or diagnosis associations are parsed.
            val joins = ArrayList<IntRange>()
            var prose = false
            for (index in lines.indices) {
                val line = lines[index]
                val title = line.value.trim()
                if (line.value == "    $title" && title in bodyHeadings) {
                    prose = title in setOf("WHAT IS WRONG", "! IMPORTANT CONTEXT", "POSSIBLE NEXT STEPS")
                    continue
                }
                if (line.value.isNotBlank() && line.value.takeWhile { it == ' ' }.length < 6) prose = false
                if (!prose || index == 0) continue
                val previous = lines[index - 1]
                fun body(value: String) = value.isNotBlank() && value.takeWhile { it == ' ' }.length == 6
                val content = line.value.trimStart()
                val startsItem = content.startsWith("- ") || content.startsWith("* ") ||
                    content.takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }?.let { content.drop(it.length).startsWith(". ") || content.drop(it.length).startsWith(") ") } == true
                val codeBoundary = previous.value.trimEnd().lastOrNull() in setOf(';', '{', '}') || content.startsWith("<?")
                if (body(previous.value) && body(line.value) && !startsItem && !codeBoundary) {
                    val from = previous.end - if (text.getOrNull(previous.end - 1) == '\r') 1 else 0
                    val until = line.start + 6
                    if (text.substring(from, until).all { it.isWhitespace() }) joins.add(from until until)
                }
            }
            return CliTextLayout(text, sections, joins)
        }
    }
}
