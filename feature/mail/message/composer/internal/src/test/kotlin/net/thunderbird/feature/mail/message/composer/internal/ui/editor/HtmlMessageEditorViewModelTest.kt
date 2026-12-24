package net.thunderbird.feature.mail.message.composer.internal.ui.editor

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.ui.testing.coroutines.MainDispatcherHelper
import net.thunderbird.feature.mail.message.composer.editor.ComposedBodyContent
import net.thunderbird.feature.mail.message.composer.editor.MessageBodyEditorMode
import net.thunderbird.feature.mail.message.composer.internal.domain.model.BlockType
import net.thunderbird.feature.mail.message.composer.internal.domain.model.InlineSpan
import net.thunderbird.feature.mail.message.composer.internal.domain.model.InlineStyle
import net.thunderbird.feature.mail.message.composer.internal.html.DefaultHtmlEditorDocumentCodec
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.Effect
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.Event
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.SurfaceMode

class HtmlMessageEditorViewModelTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val mainDispatcher = MainDispatcherHelper(UnconfinedTestDispatcher())

    @BeforeTest
    fun setUp() {
        mainDispatcher.setUp()
    }

    @AfterTest
    fun tearDown() {
        mainDispatcher.tearDown()
    }

    @Test
    fun `should add and remove style on selected range`() {
        // Arrange
        val testSubject = createTestSubject("Hello world")
        testSubject.select(start = 0, end = 5)

        // Act
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))

        // Assert
        assertThat(testSubject.spans()).containsExactly(InlineSpan(0, 5, InlineStyle.Bold))
        assertThat(testSubject.state.value.activeInlineStyles).containsExactlyInAnyOrder(InlineStyle.Bold)

        // Act
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))

        // Assert
        assertThat(testSubject.spans()).isEmpty()
    }

    @Test
    fun `should apply pending style to text typed at collapsed cursor`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Italic))

        // Assert
        assertThat(testSubject.state.value.pendingInlineStyles).containsExactlyInAnyOrder(InlineStyle.Italic)
        assertThat(testSubject.spans()).isEmpty()

        // Act
        testSubject.type("a")
        testSubject.type("ab")

        // Assert
        assertThat(testSubject.spans()).containsExactly(InlineSpan(0, 2, InlineStyle.Italic))
        assertThat(testSubject.state.value.pendingInlineStyles).isEmpty()
    }

    @Test
    fun `should stop inherited style when toggled off at cursor`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))
        testSubject.type("a")

        // Act
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))
        testSubject.type("ab")

        // Assert
        assertThat(testSubject.spans()).containsExactly(InlineSpan(0, 1, InlineStyle.Bold))
    }

    @Test
    fun `should shift span when text is inserted before it`() {
        // Arrange
        val testSubject = createTestSubject("hello world")
        testSubject.select(start = 6, end = 11)
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))
        testSubject.select(start = 0, end = 0)

        // Act
        testSubject.event(Event.BlockTextChanged(0, "my hello world", 3, 3))

        // Assert
        assertThat(testSubject.spans()).containsExactly(InlineSpan(9, 14, InlineStyle.Bold))
    }

    @Test
    fun `should toggle list and cycle heading levels`() {
        // Arrange
        val testSubject = createTestSubject("Title")

        // Act & Assert
        testSubject.event(Event.ToggleBlockType(BlockType.BulletListItem))
        assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.BulletListItem)
        testSubject.event(Event.ToggleBlockType(BlockType.BulletListItem))
        assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.Paragraph)

        val headingTypes = List(4) {
            testSubject.event(Event.ToggleBlockType(BlockType.Heading(1)))
            testSubject.state.value.activeBlockType
        }
        assertThat(headingTypes).containsExactly(
            BlockType.Heading(1),
            BlockType.Heading(2),
            BlockType.Heading(3),
            BlockType.Paragraph,
        )
    }

    @Test
    fun `should split block and request focus on enter`() = runTest {
        // Arrange
        val testSubject = createTestSubject("HelloWorld")

        testSubject.effect.test {
            // Act
            testSubject.event(Event.BlockTextChanged(0, "Hello\nWorld", 6, 6))

            // Assert
            assertThat(awaitItem()).isEqualTo(Effect.NotifyContentChanged(hasRichFormatting = false))
            assertThat(awaitItem()).isEqualTo(Effect.RequestFocus)
        }
        val state = testSubject.state.value
        assertThat(state.document.blocks.map { it.text }).containsExactly("Hello", "World")
        assertThat(state.activeBlockIndex).isEqualTo(1)
        assertThat(state.selectionStart).isEqualTo(0)
    }

    @Test
    fun `should leave list on enter in empty item`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ToggleBlockType(BlockType.NumberedListItem))

        // Act
        testSubject.type("\n")

        // Assert
        val blocks = testSubject.state.value.document.blocks
        assertThat(blocks.map { it.type }).containsExactly(BlockType.Paragraph)
        assertThat(blocks.single().text).isEqualTo("")
    }

    @Test
    fun `should reset block type and then merge blocks on backspace at start`() {
        // Arrange
        val testSubject = createTestSubject("a\nb")
        testSubject.event(Event.BlockTextChanged(1, "b", 0, 0))
        testSubject.event(Event.ToggleBlockType(BlockType.Blockquote))

        // Act
        testSubject.event(Event.BackspaceAtStart(1))

        // Assert
        assertThat(testSubject.state.value.document.blocks.map { it.type })
            .containsExactly(BlockType.Paragraph, BlockType.Paragraph)

        // Act
        testSubject.event(Event.BackspaceAtStart(1))

        // Assert
        val state = testSubject.state.value
        assertThat(state.document.blocks.map { it.text }).containsExactly("ab")
        assertThat(state.activeBlockIndex).isEqualTo(0)
        assertThat(state.selectionStart).isEqualTo(1)
    }

    @Test
    fun `should reject unsafe link and accept https link`() {
        // Arrange
        val testSubject = createTestSubject("site")
        testSubject.select(start = 0, end = 4)
        testSubject.event(Event.OpenLinkDialog)

        // Act
        testSubject.event(Event.ConfirmLink("javascript:alert(1)"))

        // Assert
        assertThat(testSubject.state.value.linkDialogError).isTrue()
        assertThat(testSubject.state.value.showLinkDialog).isTrue()
        assertThat(testSubject.spans()).isEmpty()

        // Act
        testSubject.event(Event.ConfirmLink("https://thunderbird.net"))

        // Assert
        assertThat(testSubject.state.value.showLinkDialog).isFalse()
        assertThat(testSubject.spans())
            .containsExactly(InlineSpan(0, 4, InlineStyle.Link("https://thunderbird.net")))

        // Act
        testSubject.event(Event.RemoveLink)

        // Assert
        assertThat(testSubject.spans()).isEmpty()
    }

    @Test
    fun `should insert custom display text when confirming link at collapsed cursor and update existing link text`() {
        // Arrange
        val testSubject = createTestSubject("Visit ")
        testSubject.select(start = 6, end = 6)
        testSubject.event(Event.OpenLinkDialog)

        // Act
        testSubject.event(Event.ConfirmLink(url = "thunderbird.net", displayText = "Thunderbird"))

        // Assert
        assertThat(testSubject.text()).isEqualTo("Visit Thunderbird")
        assertThat(testSubject.spans())
            .containsExactly(InlineSpan(6, 17, InlineStyle.Link("https://thunderbird.net")))
        assertThat(testSubject.currentComposedBodyContent().plainText)
            .isEqualTo("Visit Thunderbird <https://thunderbird.net>")

        // Act — place cursor inside the existing link, reopen dialog, and rename display text
        testSubject.select(start = 10, end = 10)
        testSubject.event(Event.OpenLinkDialog)
        assertThat(testSubject.state.value.linkDialogInitialText).isEqualTo("Thunderbird")
        assertThat(testSubject.state.value.linkDialogInitialUrl).isEqualTo("https://thunderbird.net")
        testSubject.event(Event.ConfirmLink(url = "https://k9mail.app", displayText = "K-9 Mail"))

        // Assert
        assertThat(testSubject.text()).isEqualTo("Visit K-9 Mail")
        assertThat(testSubject.spans())
            .containsExactly(InlineSpan(6, 14, InlineStyle.Link("https://k9mail.app")))
    }

    @Test
    fun `should only accept allowed link schemes`() {
        assertThat(normalizeLinkUrl("thunderbird.net")).isEqualTo("https://thunderbird.net")
        assertThat(normalizeLinkUrl("example.org:8080/path")).isEqualTo("https://example.org:8080/path")
        assertThat(normalizeLinkUrl("http://example.org")).isEqualTo("http://example.org")
        assertThat(normalizeLinkUrl("mailto:user@example.org")).isEqualTo("mailto:user@example.org")
        assertThat(normalizeLinkUrl("tel:+15555550100")).isEqualTo("tel:+15555550100")
        assertThat(normalizeLinkUrl("data:text/html,x")).isNull()
        assertThat(normalizeLinkUrl("file:///etc/hosts")).isNull()
        assertThat(normalizeLinkUrl("https://")).isNull()
        assertThat(normalizeLinkUrl("not a link")).isNull()
    }

    @Test
    fun `should undo and redo typed word as one step`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.type("a")
        testSubject.type("ab")
        testSubject.type("abc")

        // Act
        testSubject.event(Event.Undo)

        // Assert
        assertThat(testSubject.text()).isEqualTo("")
        assertThat(testSubject.state.value.canUndo).isFalse()
        assertThat(testSubject.state.value.canRedo).isTrue()

        // Act
        testSubject.event(Event.Redo)

        // Assert
        assertThat(testSubject.text()).isEqualTo("abc")
        assertThat(testSubject.state.value.canRedo).isFalse()
    }

    @Test
    fun `should switch between rich text and HTML source`() {
        // Arrange
        val testSubject = createTestSubject("Hi")

        // Act
        testSubject.event(Event.ToggleRawHtmlMode)

        // Assert
        assertThat(testSubject.state.value.surfaceMode).isEqualTo(SurfaceMode.RAW_HTML)
        assertThat(testSubject.state.value.rawHtmlText).isEqualTo("<p>Hi</p>")

        // Act
        testSubject.event(Event.ToggleRawHtmlMode)

        // Assert
        assertThat(testSubject.state.value.surfaceMode).isEqualTo(SurfaceMode.WYSIWYG)
        assertThat(testSubject.text()).isEqualTo("Hi")
    }

    @Test
    fun `should ask before simplifying complex HTML`() {
        // Arrange
        val testSubject = createTestSubject()
        val html = "<table><tr><td>cell</td></tr></table>"
        testSubject.event(Event.ToggleRawHtmlMode)
        testSubject.event(Event.RawHtmlChanged(html, 0))

        // Act
        testSubject.event(Event.ToggleRawHtmlMode)

        // Assert
        assertThat(testSubject.state.value.showSimplifyHtmlWarningDialog).isTrue()
        assertThat(testSubject.state.value.surfaceMode).isEqualTo(SurfaceMode.RAW_HTML)

        // Act
        testSubject.event(Event.CancelSimplifyComplexHtml)

        // Assert
        assertThat(testSubject.state.value.showSimplifyHtmlWarningDialog).isFalse()
        assertThat(testSubject.state.value.rawHtmlText).isEqualTo(html)

        // Act
        testSubject.event(Event.ToggleRawHtmlMode)
        testSubject.event(Event.ConfirmSimplifyComplexHtml)

        // Assert
        assertThat(testSubject.state.value.surfaceMode).isEqualTo(SurfaceMode.WYSIWYG)
        assertThat(testSubject.text()).isEqualTo("cell")

        // Act
        testSubject.event(Event.Undo)

        // Assert
        assertThat(testSubject.state.value.rawHtmlText).isEqualTo(html)
    }

    @Test
    fun `should keep complex HTML content in source surface`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.SetHtmlContent("<table></table>"))

        // Assert
        assertThat(testSubject.state.value.surfaceMode).isEqualTo(SurfaceMode.RAW_HTML)
        assertThat(testSubject.state.value.containsComplexRawHtml).isTrue()
    }

    @Test
    fun `should not allow formatting when locked to plain text`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.SetEditorMode(MessageBodyEditorMode.PLAIN_TEXT_LOCKED))
        testSubject.event(Event.SetPlainText("one\ntwo"))
        testSubject.select(start = 0, end = 3, text = "one\ntwo")

        // Act
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))
        testSubject.event(Event.ToggleBlockType(BlockType.BulletListItem))
        testSubject.event(Event.ToggleRawHtmlMode)

        // Assert
        assertThat(testSubject.state.value.surfaceMode).isEqualTo(SurfaceMode.WYSIWYG)
        assertThat(testSubject.currentComposedBodyContent()).isEqualTo(
            ComposedBodyContent(
                plainText = "one\ntwo",
                htmlFragment = null,
                hasRichFormatting = false,
                cursorPosition = 0,
            ),
        )
    }

    @Test
    fun `should compose rich text body with cursor position across blocks`() {
        // Arrange
        val testSubject = createTestSubject("one\ntwo")

        // Act
        testSubject.event(Event.SetCursorPosition(5))
        val result = testSubject.currentComposedBodyContent()

        // Assert
        assertThat(result).isEqualTo(
            ComposedBodyContent(
                plainText = "one\ntwo",
                htmlFragment = "<p>one</p><p>two</p>",
                hasRichFormatting = false,
                cursorPosition = 5,
            ),
        )
    }

    @Test
    fun `should sanitize HTML source when composing body`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ToggleRawHtmlMode)
        testSubject.event(Event.RawHtmlChanged("<p>Hi</p><script>x()</script>", 0))

        // Act
        val result = testSubject.currentComposedBodyContent()

        // Assert
        assertThat(result).isEqualTo(
            ComposedBodyContent(
                plainText = "Hi",
                htmlFragment = "<p>Hi</p>",
                hasRichFormatting = true,
                cursorPosition = 0,
            ),
        )
    }

    @Test
    fun `should preserve rich formatting and undo history across temporary plain text lock`() {
        // Arrange
        val testSubject = createTestSubject("Item")
        testSubject.select(start = 0, end = 4)
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))
        testSubject.event(Event.ToggleBlockType(BlockType.BulletListItem))

        // Act
        testSubject.event(Event.SetEditorMode(MessageBodyEditorMode.PLAIN_TEXT_LOCKED))
        assertThat(testSubject.currentComposedBodyContent().htmlFragment).isNull()
        assertThat(testSubject.state.value.canUndo).isTrue()

        testSubject.event(Event.SetEditorMode(MessageBodyEditorMode.RICH_HTML_AVAILABLE))

        // Assert
        assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.BulletListItem)
        assertThat(testSubject.spans()).containsExactly(InlineSpan(0, 4, InlineStyle.Bold))
        assertThat(testSubject.state.value.canUndo).isTrue()
    }

    @Test
    fun `should preserve selection range in raw HTML mode`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ToggleRawHtmlMode)

        // Act
        testSubject.event(
            Event.RawHtmlChanged(
                html = "<p>Hello world</p>",
                selectionStart = 3,
                selectionEnd = 8,
            ),
        )

        // Assert
        assertThat(testSubject.state.value.selectionStart).isEqualTo(3)
        assertThat(testSubject.state.value.selectionEnd).isEqualTo(8)
    }

    @Test
    fun `should convert Markdown prefixes typed at start of paragraph and undo back to literal text`() {
        // Arrange
        val cases = listOf(
            listOf("-", "- ") to BlockType.BulletListItem,
            listOf("*", "* ") to BlockType.BulletListItem,
            listOf("1", "1.", "1. ") to BlockType.NumberedListItem,
            listOf(">", "> ") to BlockType.Blockquote,
            listOf("#", "# ") to BlockType.Heading(1),
            listOf("#", "##", "## ") to BlockType.Heading(2),
            listOf("#", "##", "###", "### ") to BlockType.Heading(3),
            listOf("`", "``", "```") to BlockType.CodeBlock,
        )

        for ((keystrokes, expectedType) in cases) {
            val testSubject = createTestSubject()
            val literalBeforeTrigger = keystrokes.dropLast(1).last()

            // Act
            keystrokes.forEach { testSubject.type(it) }

            // Assert
            assertThat(testSubject.state.value.activeBlockType).isEqualTo(expectedType)
            assertThat(testSubject.text()).isEmpty()

            // Undo restores the literal characters typed before conversion
            testSubject.event(Event.Undo)
            assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.Paragraph)
            assertThat(testSubject.text()).isEqualTo(literalBeforeTrigger)
        }
    }

    @Test
    fun `should shift spans when Markdown prefix is typed before styled text and ignore paste or plain-text lock`() {
        // Arrange — styled text already in paragraph, user types "- " at index 0
        val testSubject = createTestSubject("Hello")
        testSubject.select(start = 0, end = 5)
        testSubject.event(Event.ToggleInlineStyle(InlineStyle.Bold))
        testSubject.event(Event.BlockTextChanged(0, "-Hello", 1, 1))

        // Act
        testSubject.event(Event.BlockTextChanged(0, "- Hello", 2, 2))

        // Assert
        assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.BulletListItem)
        assertThat(testSubject.text()).isEqualTo("Hello")
        assertThat(testSubject.spans()).containsExactly(InlineSpan(0, 5, InlineStyle.Bold))

        // Pasting "- pasted item" at once keeps cursor at end and does not strip prefix
        val pasteSubject = createTestSubject()
        pasteSubject.type("- pasted item")
        assertThat(pasteSubject.state.value.activeBlockType).isEqualTo(BlockType.Paragraph)
        assertThat(pasteSubject.text()).isEqualTo("- pasted item")

        // Plain-text locked mode never converts Markdown prefixes
        val lockedSubject = createTestSubject()
        lockedSubject.event(Event.SetEditorMode(MessageBodyEditorMode.PLAIN_TEXT_LOCKED))
        lockedSubject.type("-")
        lockedSubject.type("- ")
        assertThat(lockedSubject.state.value.activeBlockType).isEqualTo(BlockType.Paragraph)
        assertThat(lockedSubject.text()).isEqualTo("- ")
    }

    @Test
    fun `should persist formatting toolbar visibility preference and auto-show on complex HTML`() {
        // Arrange
        val preferences = InMemoryEditorPreferences(toolbarVisible = true)
        val firstSession = HtmlMessageEditorViewModel(
            codec = FakeHtmlEditorDocumentCodec(),
            sanitizer = FakeHtmlMessageBodySanitizer(),
            editorPreferences = preferences,
        )
        assertThat(firstSession.state.value.isToolbarVisible).isTrue()

        // Act — collapse toolbar in first session
        firstSession.event(Event.ToggleToolbarVisibility)

        // Assert
        assertThat(firstSession.state.value.isToolbarVisible).isFalse()
        assertThat(preferences.isToolbarVisible()).isFalse()

        // New plain compose session respects persisted collapsed state
        val secondSession = HtmlMessageEditorViewModel(
            codec = FakeHtmlEditorDocumentCodec(),
            sanitizer = FakeHtmlMessageBodySanitizer(),
            editorPreferences = preferences,
        )
        assertThat(secondSession.state.value.isToolbarVisible).isFalse()

        // Loading rich/complex HTML auto-shows toolbar for the active session without clobbering saved preference
        secondSession.event(Event.SetHtmlContent("<table><tr><td>Rich draft</td></tr></table>"))
        assertThat(secondSession.state.value.isToolbarVisible).isTrue()
        assertThat(preferences.isToolbarVisible()).isFalse()
    }

    @Test
    fun `should retain positive compose font size across content reloads and clear default sentinel`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.SetFontSizeSp(22))
        testSubject.event(Event.SetPlainText("Large accessibility text"))

        // Assert
        assertThat(testSubject.state.value.fontSizeSp).isEqualTo(22)

        // Act — passing -1 or null resets to theme default
        testSubject.event(Event.SetFontSizeSp(-1))

        // Assert
        assertThat(testSubject.state.value.fontSizeSp).isNull()
    }

    @Test
    fun `cursor should follow expanded links and list prefixes in both directions`() {
        // Arrange
        val testSubject = createTestSubject("Docs now\nMore")
        testSubject.select(0, 4)
        testSubject.event(Event.ConfirmLink("example.org/docs"))
        testSubject.event(Event.ToggleBlockType(BlockType.BulletListItem))
        testSubject.event(Event.SetCursorPosition(13))

        // Act
        testSubject.event(Event.SetEditorMode(MessageBodyEditorMode.PLAIN_TEXT_LOCKED))

        // Assert
        assertThat(testSubject.text()).isEqualTo("• Docs <https://example.org/docs> now\nMore")
        assertThat(testSubject.state.value.selectionStart).isEqualTo(testSubject.text().length)

        // Act
        testSubject.event(Event.SetCursorPosition(testSubject.text().indexOf("now")))
        testSubject.event(Event.SetEditorMode(MessageBodyEditorMode.RICH_HTML_AVAILABLE))

        // Assert
        assertThat(testSubject.currentComposedBodyContent().cursorPosition).isEqualTo(5)
    }

    @Test
    fun `editing a URL should update an unchanged URL label but preserve custom text`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ConfirmLink("example.org"))
        testSubject.event(Event.OpenLinkDialog)

        // Act
        testSubject.event(Event.ConfirmLink("example.com", "https://example.org"))

        // Assert
        assertThat(testSubject.text()).isEqualTo("https://example.com")
        testSubject.event(Event.ConfirmLink("example.net", "Custom"))
        testSubject.event(Event.ConfirmLink("example.org", "Custom"))
        assertThat(testSubject.text()).isEqualTo("Custom")
    }

    @Test
    fun `plain text should preserve case sensitive destinations and code block links`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ConfirmLink("example.org/Report", "https://example.org/report"))
        val expected = "https://example.org/report <https://example.org/Report>"

        // Act
        val plainText = testSubject.currentComposedBodyContent().plainText
        testSubject.event(Event.ToggleBlockType(BlockType.CodeBlock))

        // Assert
        assertThat(plainText).isEqualTo(expected)
        assertThat(testSubject.currentComposedBodyContent().plainText).isEqualTo(expected)
    }

    @Test
    fun `code block links should include the URL in plain text`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ToggleBlockType(BlockType.CodeBlock))

        // Act
        testSubject.event(Event.ConfirmLink("example.org", "Docs"))

        // Assert
        assertThat(testSubject.currentComposedBodyContent().plainText).isEqualTo("Docs <https://example.org>")
    }

    @Test
    fun `pasting a complete Markdown marker should keep it literal`() {
        for (marker in listOf("- ", "1. ", "# ", "> ", "```")) {
            // Arrange
            val testSubject = createTestSubject()

            // Act
            testSubject.type(marker)

            // Assert
            assertThat(testSubject.text()).isEqualTo(marker)
            assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.Paragraph)
        }
    }

    @Test
    fun `typing a closing fence should leave code intact and move to a new paragraph`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.ToggleBlockType(BlockType.CodeBlock))
        testSubject.type("sample\n``")

        // Act
        testSubject.type("sample\n```")

        // Assert
        assertThat(testSubject.text()).isEqualTo("sample")
        assertThat(testSubject.state.value.activeBlockIndex).isEqualTo(1)
        assertThat(testSubject.state.value.activeBlockType).isEqualTo(BlockType.Paragraph)
        testSubject.event(Event.Undo)
        assertThat(testSubject.text()).isEqualTo("sample\n``")
    }

    @Test
    fun `a rich draft should respect the collapsed toolbar preference`() {
        // Arrange
        val sanitizer = FakeHtmlMessageBodySanitizer()
        val testSubject = HtmlMessageEditorViewModel(
            codec = DefaultHtmlEditorDocumentCodec(sanitizer),
            sanitizer = sanitizer,
            editorPreferences = InMemoryEditorPreferences(toolbarVisible = false),
        )

        // Act
        testSubject.event(Event.SetHtmlContent("<p><strong>Rich</strong></p>"))

        // Assert
        assertThat(testSubject.state.value.document.hasRichFormatting()).isTrue()
        assertThat(testSubject.state.value.isToolbarVisible).isFalse()
    }

    @Test
    fun `disabled shortcuts should persist after reload and across editors`() {
        // Arrange
        val preferences = InMemoryEditorPreferences()
        fun editor() = HtmlMessageEditorViewModel(
            codec = FakeHtmlEditorDocumentCodec(),
            sanitizer = FakeHtmlMessageBodySanitizer(),
            editorPreferences = preferences,
        )
        val testSubject = editor()

        // Act
        testSubject.event(Event.ToggleMarkdownShortcuts)
        testSubject.event(Event.SetPlainText(""))
        testSubject.type("-")
        testSubject.type("- ")

        // Assert
        assertThat(testSubject.text()).isEqualTo("- ")
        assertThat(editor().state.value.markdownShortcutsEnabled).isFalse()
    }

    private fun createTestSubject(text: String = "") = HtmlMessageEditorViewModel(
        codec = FakeHtmlEditorDocumentCodec(),
        sanitizer = FakeHtmlMessageBodySanitizer(),
    ).apply {
        if (text.isNotEmpty()) event(Event.SetPlainText(text))
    }

    private fun HtmlMessageEditorViewModel.type(text: String) {
        event(Event.BlockTextChanged(0, text, text.length, text.length))
    }

    private fun HtmlMessageEditorViewModel.select(start: Int, end: Int, text: String = text()) {
        event(Event.BlockTextChanged(0, text, start, end))
    }

    private fun HtmlMessageEditorViewModel.text() = state.value.document.blocks.first().text

    private fun HtmlMessageEditorViewModel.spans() = state.value.document.blocks.first().spans
}
