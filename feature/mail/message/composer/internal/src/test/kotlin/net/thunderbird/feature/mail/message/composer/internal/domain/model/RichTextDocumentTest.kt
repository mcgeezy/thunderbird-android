package net.thunderbird.feature.mail.message.composer.internal.domain.model

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import kotlin.test.Test

class RichTextDocumentTest {

    @Test
    fun `isEmpty should return true for default empty paragraph and empty block list`() {
        // Arrange
        val defaultDoc = RichTextDocument()
        val emptyListDoc = RichTextDocument(blocks = emptyList())
        val textDoc = RichTextDocument(blocks = listOf(RichTextBlock(text = "Hello")))
        val headingDoc = RichTextDocument(blocks = listOf(RichTextBlock(type = BlockType.Heading(1), text = "")))

        // Act & Assert
        assertThat(defaultDoc.isEmpty()).isTrue()
        assertThat(emptyListDoc.isEmpty()).isTrue()
        assertThat(textDoc.isEmpty()).isFalse()
        assertThat(headingDoc.isEmpty()).isFalse()
    }

    @Test
    fun `hasRichFormatting should detect non-paragraph blocks and inline spans`() {
        // Arrange
        val plainDoc = RichTextDocument.fromPlainText("Line 1\nLine 2")
        val styledSpanDoc = RichTextDocument(
            blocks = listOf(
                RichTextBlock(
                    type = BlockType.Paragraph,
                    text = "Bold",
                    spans = listOf(InlineSpan(start = 0, end = 4, style = InlineStyle.Bold)),
                ),
            ),
        )
        val listDoc = RichTextDocument(
            blocks = listOf(
                RichTextBlock(type = BlockType.BulletListItem, text = "Item"),
            ),
        )

        // Act & Assert
        assertThat(plainDoc.hasRichFormatting()).isFalse()
        assertThat(styledSpanDoc.hasRichFormatting()).isTrue()
        assertThat(listDoc.hasRichFormatting()).isTrue()
    }

    @Test
    fun `toPlainText should format lists headings code blocks and blockquotes`() {
        // Arrange
        val document = RichTextDocument(
            blocks = listOf(
                RichTextBlock(type = BlockType.Heading(1), text = "Title"),
                RichTextBlock(type = BlockType.BulletListItem, text = "Bullet"),
                RichTextBlock(type = BlockType.NumberedListItem, text = "First"),
                RichTextBlock(type = BlockType.NumberedListItem, text = "Second"),
                RichTextBlock(type = BlockType.Paragraph, text = "Break"),
                RichTextBlock(type = BlockType.NumberedListItem, text = "Restarted"),
                RichTextBlock(type = BlockType.Blockquote, text = "Line A\nLine B"),
                RichTextBlock(type = BlockType.CodeBlock, text = "val a = 1"),
            ),
        )

        // Act
        val result = document.toPlainText()

        // Assert
        assertThat(result).isEqualTo(
            "Title\n• Bullet\n1. First\n2. Second\nBreak\n1. Restarted\n> Line A\n> Line B\nval a = 1",
        )
        assertThat(RichTextDocument(blocks = emptyList()).toPlainText()).isEmpty()
    }

    @Test
    fun `toPlainText should append link URLs when different from visible text`() {
        // Arrange
        val document = RichTextDocument(
            blocks = listOf(
                RichTextBlock(
                    type = BlockType.Paragraph,
                    text = "Visit Thunderbird or https://example.org today",
                    spans = listOf(
                        InlineSpan(6, 17, InlineStyle.Link("https://thunderbird.net")),
                        InlineSpan(21, 40, InlineStyle.Link("https://example.org")),
                    ),
                ),
                RichTextBlock(
                    type = BlockType.BulletListItem,
                    text = "Email support@example.org",
                    spans = listOf(
                        InlineSpan(6, 25, InlineStyle.Link("mailto:support@example.org")),
                    ),
                ),
            ),
        )

        // Act
        val result = document.toPlainText()

        // Assert
        assertThat(result).isEqualTo(
            "Visit Thunderbird <https://thunderbird.net> or https://example.org today\n" +
                "• Email support@example.org",
        )
    }

    @Test
    fun `generated quote prefixes and URLs should map back to the original caret`() {
        // Arrange
        val testSubject = RichTextDocument(
            blocks = listOf(
                RichTextBlock(
                    type = BlockType.Blockquote,
                    text = "A\nB",
                    spans = listOf(
                        InlineSpan(0, 1, InlineStyle.Link("https://example.org/A")),
                        InlineSpan(2, 3, InlineStyle.Link("https://example.org/B")),
                    ),
                ),
            ),
        )

        // Act
        val body = testSubject.renderPlainText()

        // Assert
        assertThat(body.text).isEqualTo("> A <https://example.org/A>\n> B <https://example.org/B>")
        assertThat(body.plainOffset(0)).isEqualTo(2)
        assertThat(body.plainOffset(1)).isEqualTo(body.text.indexOf('\n'))
        assertThat(body.richOffset(body.text.indexOf("https"))).isEqualTo(1)
        assertThat(body.plainOffset(2)).isEqualTo(body.text.indexOf('B'))
        assertThat(body.plainOffset(3)).isEqualTo(body.text.length)
        for (caret in 0..3) {
            assertThat(body.richOffset(body.plainOffset(caret))).isEqualTo(caret)
        }
    }

    @Test
    fun `fromPlainText should normalize line endings and preserve blank lines`() {
        // Arrange
        val emptyInput = ""
        val multilineInput = "First\r\n\r\nSecond\rThird"

        // Act
        val emptyDoc = RichTextDocument.fromPlainText(emptyInput)
        val multilineDoc = RichTextDocument.fromPlainText(multilineInput)

        // Assert
        assertThat(emptyDoc).isEqualTo(RichTextDocument())
        assertThat(multilineDoc.blocks).containsExactly(
            RichTextBlock(type = BlockType.Paragraph, text = "First"),
            RichTextBlock.emptyParagraph(),
            RichTextBlock(type = BlockType.Paragraph, text = "Second"),
            RichTextBlock(type = BlockType.Paragraph, text = "Third"),
        )
    }

    @Test
    fun `heading and inline span should validate bounds`() {
        // Act & Assert
        assertFailure {
            BlockType.Heading(level = 0)
        }.isInstanceOf<IllegalArgumentException>()

        assertFailure {
            BlockType.Heading(level = 4)
        }.isInstanceOf<IllegalArgumentException>()

        assertFailure {
            InlineSpan(start = -1, end = 2, style = InlineStyle.Bold)
        }.isInstanceOf<IllegalArgumentException>()

        assertFailure {
            InlineSpan(start = 3, end = 2, style = InlineStyle.Bold)
        }.isInstanceOf<IllegalArgumentException>()
    }
}
