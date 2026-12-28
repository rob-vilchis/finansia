package app.finansia.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.text.Block
import app.finansia.core.text.Markdown
import app.finansia.core.text.TextRun
import app.finansia.ui.Tokens

@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { Markdown.parse(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is Block.Paragraph -> Line(block.runs)
                is Block.Heading -> Text(
                    block.runs.styled(),
                    color = Tokens.Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                is Block.Item -> Row(Modifier.padding(start = (block.depth * 16).dp)) {
                    Text(block.marker, Modifier.widthIn(min = 18.dp), color = Tokens.AccentText, fontSize = 15.sp)
                    Line(block.runs)
                }
                is Block.Table -> Table(block)
                is Block.Code -> Text(
                    block.text,
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Tokens.SurfaceStrong)
                        .padding(10.dp),
                    color = Tokens.Ink,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                )
                is Block.Rule -> HorizontalDivider(color = Tokens.Edge)
            }
        }
    }
}

@Composable
private fun Line(runs: List<TextRun>) {
    Text(runs.styled(), color = Tokens.Ink, fontSize = 15.sp, lineHeight = 21.sp)
}

@Composable
private fun Table(table: Block.Table) {
    Column(Modifier.fillMaxWidth()) {
        (listOf(table.header) + table.rows).forEachIndexed { index, cells ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cells.forEach { cell ->
                    Text(
                        cell.styled(),
                        Modifier.weight(1f),
                        color = if (index == 0) Tokens.InkMuted else Tokens.Ink,
                        fontSize = 13.sp,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
            if (index < table.rows.size) HorizontalDivider(color = Tokens.EdgeSoft)
        }
    }
}

private fun List<TextRun>.styled(): AnnotatedString = buildAnnotatedString {
    forEach { run ->
        val style = SpanStyle(
            fontWeight = if (run.bold) FontWeight.SemiBold else null,
            fontStyle = if (run.italic) FontStyle.Italic else null,
            fontFamily = if (run.code) FontFamily.Monospace else null,
            color = if (run.code) Tokens.AccentText else Color.Unspecified,
        )
        withStyle(style) { append(run.text) }
    }
}
