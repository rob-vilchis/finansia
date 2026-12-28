package app.finansia.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {
    private fun plain(text: String) = listOf(TextRun(text))

    @Test fun `reads a typical answer`() {
        val blocks = Markdown.parse(
            """
            ## Diciembre
            Gastaste **${'$'}4,210.50** en total.
            Lo más alto fue *Vivienda*.

            - Restaurantes: `620`
              - Café El Árbol
            1. Primero
            2) Segundo

            | Categoría | Total |
            |---|---:|
            | Ocio | **${'$'}240** |
            | Salud |

            ---
            ```
            a | b
            ```
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                Block.Heading(plain("Diciembre")),
                Block.Paragraph(
                    listOf(
                        TextRun("Gastaste "), TextRun("${'$'}4,210.50", bold = true), TextRun(" en total.\nLo más alto fue "),
                        TextRun("Vivienda", italic = true), TextRun("."),
                    ),
                ),
                Block.Item(0, "•", listOf(TextRun("Restaurantes: "), TextRun("620", code = true))),
                Block.Item(1, "•", plain("Café El Árbol")),
                Block.Item(0, "1.", plain("Primero")),
                Block.Item(0, "2.", plain("Segundo")),
                Block.Table(
                    listOf(plain("Categoría"), plain("Total")),
                    listOf(
                        listOf(plain("Ocio"), listOf(TextRun("${'$'}240", bold = true))),
                        listOf(plain("Salud"), emptyList()),
                    ),
                ),
                Block.Rule,
                Block.Code("a | b"),
            ),
            blocks,
        )
    }

    @Test fun `half written or stray marks stay as text`() {
        assertEquals(plain("Gastaste **620"), Markdown.runs("Gastaste **620"))
        assertEquals(plain("5 * 3 * 2"), Markdown.runs("5 * 3 * 2"))
        assertEquals(plain("estado_de_cuenta"), Markdown.runs("estado_de_cuenta"))
        assertEquals(plain("*así*"), Markdown.runs("\\*así\\*"))
        assertEquals(plain("**"), Markdown.runs("**"))
    }

    @Test fun `bold can hold italics, and links keep only their words`() {
        assertEquals(
            listOf(TextRun("a ", bold = true), TextRun("b", bold = true, italic = true)),
            Markdown.runs("**a _b_**"),
        )
        assertEquals(plain("ve a Movimientos ahora"), Markdown.runs("ve a [Movimientos](https://ejemplo.mx/data) ahora"))
    }
}
