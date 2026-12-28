package app.finansia.core.text

/** A stretch of text with one look. */
data class TextRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
)

sealed interface Block {
    data class Paragraph(val runs: List<TextRun>) : Block
    data class Heading(val runs: List<TextRun>) : Block

    /** [marker] is "•", or "2." in a numbered list. */
    data class Item(val depth: Int, val marker: String, val runs: List<TextRun>) : Block
    data class Table(val header: List<List<TextRun>>, val rows: List<List<List<TextRun>>>) : Block
    data class Code(val text: String) : Block
    data object Rule : Block
}

/**
 * The Markdown the assistant writes: paragraphs, headings, lists, tables, bold,
 * italics and code. Anything else, or anything still half written, stays as text.
 */
object Markdown {
    private val HEADING = Regex("^#{1,6}\\s+(.+?)\\s*#*$")
    private val ITEM = Regex("^(\\s*)([-*+]|\\d{1,3}[.)])\\s+(.+)$")
    private val RULE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val TABLE_RULE = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
    private val LINK = Regex("^\\[([^\\]]+)]\\(([^)\\s]+)\\)")

    fun parse(text: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = mutableListOf<String>()
        fun endParagraph() {
            if (paragraph.isNotEmpty()) blocks += Block.Paragraph(runs(paragraph.joinToString("\n")))
            paragraph.clear()
        }

        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val heading = HEADING.find(line)
            val item = ITEM.find(line)
            when {
                line.isBlank() -> endParagraph()
                line.trimStart().startsWith("```") -> {
                    endParagraph()
                    val code = lines.drop(i + 1).takeWhile { !it.trimStart().startsWith("```") }
                    blocks += Block.Code(code.joinToString("\n"))
                    i += code.size + 1
                }
                heading != null -> {
                    endParagraph()
                    blocks += Block.Heading(runs(heading.groupValues[1]))
                }
                RULE.matches(line) -> {
                    endParagraph()
                    blocks += Block.Rule
                }
                '|' in line && lines.getOrNull(i + 1).orEmpty().let { '|' in it && TABLE_RULE.matches(it) } -> {
                    endParagraph()
                    val header = cells(line)
                    val rows = lines.drop(i + 2).takeWhile { '|' in it }.map { row ->
                        cells(row).let { cells -> List(header.size) { cells.getOrElse(it) { emptyList() } } }
                    }
                    blocks += Block.Table(header, rows)
                    i += rows.size + 1
                }
                item != null -> {
                    endParagraph()
                    val (indent, marker, rest) = item.destructured
                    val shown = if (marker[0].isDigit()) marker.dropLast(1) + "." else "•"
                    blocks += Block.Item(indent.replace("\t", "  ").length / 2, shown, runs(rest))
                }
                else -> paragraph += line.trim()
            }
            i++
        }
        endParagraph()
        return blocks
    }

    private fun cells(row: String): List<List<TextRun>> =
        row.trim().removePrefix("|").removeSuffix("|").split('|').map { runs(it.trim()) }

    fun runs(text: String): List<TextRun> {
        val runs = mutableListOf<TextRun>()
        val plain = StringBuilder()
        fun add(run: TextRun) {
            if (run.text.isNotEmpty()) runs += run
        }
        fun endPlain() {
            add(TextRun(plain.toString()))
            plain.clear()
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            val before = text.getOrNull(i - 1)
            if (c == '\\' && text.getOrNull(i + 1)?.isLetterOrDigit() == false) {
                plain.append(text[i + 1])
                i += 2
                continue
            }
            if (c == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    endPlain()
                    add(TextRun(text.substring(i + 1, end), code = true))
                    i = end + 1
                    continue
                }
            }
            if (c == '[') {
                val link = LINK.find(text.substring(i))
                if (link != null) {
                    // Only its words: a tap on something the assistant wrote shouldn't leave the app.
                    plain.append(link.groupValues[1])
                    i += link.value.length
                    continue
                }
            }
            // "_" inside a word is part of it, like in a file name.
            if (c == '*' || (c == '_' && before?.isLetterOrDigit() != true)) {
                val mark = if (text.startsWith("$c$c", i)) "$c$c" else "$c"
                val start = i + mark.length
                val end = if (text.getOrNull(start)?.isWhitespace() == false) closing(text, mark, start) else -1
                if (end > start) {
                    endPlain()
                    runs(text.substring(start, end)).forEach {
                        add(if (mark.length == 2) it.copy(bold = true) else it.copy(italic = true))
                    }
                    i = end + mark.length
                    continue
                }
                plain.append(mark)
                i = start
                continue
            }
            plain.append(c)
            i++
        }
        endPlain()
        return runs
    }

    private fun closing(text: String, mark: String, from: Int): Int {
        var i = text.indexOf(mark, from)
        while (i >= 0) {
            val inside = !text[i - 1].isWhitespace()
            val alone = mark.length == 2 || (text.getOrNull(i + 1) != mark[0] && text[i - 1] != mark[0])
            val ends = mark[0] == '*' || text.getOrNull(i + mark.length)?.isLetterOrDigit() != true
            if (inside && alone && ends) return i
            i = text.indexOf(mark, i + 1)
        }
        return -1
    }
}
