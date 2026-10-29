package dev.websign.sillbeam

/** Typography/folding of fixed Core v0.2.0 section labels, never diagnosis parsing. */
data class CliSection(val start: Int, val end: Int, val title: String, val foldEnd: Int? = null)
data class CliTextLayout(val text: String, val sections: List<CliSection>) {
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
            return CliTextLayout(text, sections)
        }
    }
}
