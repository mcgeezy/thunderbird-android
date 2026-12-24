package net.thunderbird.feature.mail.message.composer.internal.ui.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import app.k9mail.core.ui.compose.testing.ComposeTest
import app.k9mail.core.ui.compose.testing.onNodeWithContentDescription
import app.k9mail.core.ui.compose.testing.onNodeWithTag
import app.k9mail.core.ui.compose.testing.onNodeWithText
import app.k9mail.core.ui.compose.testing.setContentWithTheme
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import kotlin.test.Test
import net.thunderbird.feature.mail.message.composer.editor.MessageBodyEditorMode
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.domain.model.BlockType
import net.thunderbird.feature.mail.message.composer.internal.domain.model.InlineStyle
import net.thunderbird.feature.mail.message.composer.internal.domain.model.RichTextBlock
import net.thunderbird.feature.mail.message.composer.internal.domain.model.RichTextDocument
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.Event
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.State

class HtmlMessageEditorScreenTest : ComposeTest() {

    @Test
    fun `should update document when typing into message content`() = runComposeTest {
        // Arrange
        val viewModel = HtmlMessageEditorViewModel(
            codec = FakeHtmlEditorDocumentCodec(),
            sanitizer = FakeHtmlMessageBodySanitizer(),
        )
        setContentWithTheme {
            HtmlMessageEditorScreen(viewModel = viewModel, onContentChange = {}, onFocusChange = {})
        }

        // Act
        onNodeWithTag(MESSAGE_CONTENT_TEST_TAG).performTextInput("Hello")
        waitForIdle()

        // Assert
        assertThat(viewModel.state.value.document.toPlainText()).isEqualTo("Hello")
    }

    @Test
    fun `should show placeholder when empty`() = runComposeTest {
        setContentWithTheme {
            HtmlMessageEditorContent(state = State(), onEvent = {}, onFocusChange = {})
        }

        onNodeWithText(R.string.message_composer_editor_placeholder, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `should dispatch event when toolbar button is clicked`() = runComposeTest {
        // Arrange
        val events = mutableListOf<Event>()
        setContentWithTheme {
            HtmlMessageEditorContent(state = State(), onEvent = { events.add(it) }, onFocusChange = {})
        }

        // Act
        onNodeWithContentDescription(getString(R.string.message_composer_editor_bold))
            .performScrollTo()
            .performClick()

        // Assert
        assertThat(events).containsExactly(Event.ToggleInlineStyle(InlineStyle.Bold))
    }

    @Test
    fun `should hide toolbar when locked to plain text`() = runComposeTest {
        setContentWithTheme {
            HtmlMessageEditorContent(
                state = State(editorMode = MessageBodyEditorMode.PLAIN_TEXT_LOCKED),
                onEvent = {},
                onFocusChange = {},
            )
        }

        onNodeWithContentDescription(getString(R.string.message_composer_editor_bold)).assertDoesNotExist()
    }

    @Test
    fun `should ask before simplifying complex HTML`() = runComposeTest {
        // Arrange
        val events = mutableListOf<Event>()
        setContentWithTheme {
            HtmlMessageEditorContent(
                state = State(showSimplifyHtmlWarningDialog = true),
                onEvent = { events.add(it) },
                onFocusChange = {},
            )
        }

        // Act
        onNodeWithText(R.string.message_composer_editor_simplify_dialog_confirm_action).performClick()

        // Assert
        assertThat(events).containsExactly(Event.ConfirmSimplifyComplexHtml)
    }

    @Test
    fun `should submit display text and URL from link dialog`() = runComposeTest {
        // Arrange
        val events = mutableListOf<Event>()
        setContentWithTheme {
            HtmlMessageEditorContent(
                state = State(showLinkDialog = true),
                onEvent = { events.add(it) },
                onFocusChange = {},
            )
        }

        // Act
        onNodeWithText(R.string.message_composer_editor_link_dialog_text_label).performTextInput("Thunderbird")
        onNodeWithText(R.string.message_composer_editor_link_dialog_url_label)
            .performTextInput("https://thunderbird.net")
        onNodeWithText(R.string.message_composer_editor_link_dialog_confirm_action).performClick()

        // Assert
        assertThat(events).containsExactly(
            Event.ConfirmLink(url = "https://thunderbird.net", displayText = "Thunderbird"),
        )
    }

    @Test
    fun `collapsed button should not overlap the second paragraph`() = runComposeTest {
        // Arrange
        val testSubject = State(document = RichTextDocument.fromPlainText("A\nB"), isToolbarVisible = false)
        setContentWithTheme {
            HtmlMessageEditorContent(state = testSubject, onEvent = {}, onFocusChange = {})
        }

        // Act
        val toggle = onNodeWithContentDescription(getString(R.string.message_composer_editor_show_toolbar))
            .fetchSemanticsNode().boundsInRoot
        val second = onNodeWithText("B").fetchSemanticsNode().boundsInRoot

        // Assert
        assertThat(second.top >= toggle.bottom || second.right <= toggle.left).isTrue()
    }

    @Test
    fun `collapse and undo should stay visible when scrolling to the last action`() = runComposeTest {
        // Arrange
        setContentWithTheme {
            HtmlMessageEditorContent(state = State(canUndo = true), onEvent = {}, onFocusChange = {})
        }

        // Act
        onNodeWithContentDescription(getString(R.string.message_composer_editor_clear_formatting)).performScrollTo()

        // Assert
        onNodeWithContentDescription(getString(R.string.message_composer_editor_hide_toolbar)).assertIsDisplayed()
        onNodeWithContentDescription(getString(R.string.message_composer_editor_undo)).assertIsDisplayed()
    }

    @Test
    fun `headings list markers and link inputs should remain accessible at large font scales`() = runComposeTest {
        // Arrange
        val scale = mutableFloatStateOf(1.5f)
        val testSubject = mutableStateOf(
            State(
                document = RichTextDocument(
                    listOf(
                        RichTextBlock(BlockType.Heading(1), "Title"),
                        RichTextBlock(BlockType.NumberedListItem, "Item"),
                    ),
                ),
                fontSizeSp = 22,
            ),
        )
        setContentWithTheme {
            val density = Density(LocalDensity.current.density, fontScale = scale.floatValue)
            CompositionLocalProvider(LocalDensity provides density) {
                HtmlMessageEditorContent(state = testSubject.value, onEvent = {}, onFocusChange = {})
            }
        }

        for (fontScale in listOf(1.5f, 2f)) {
            // Act
            runOnIdle {
                scale.floatValue = fontScale
                testSubject.value = testSubject.value.copy(showLinkDialog = false)
            }

            // Assert
            onNodeWithText("Title").assertIsDisplayed()
            onNodeWithText("1.").assertIsDisplayed()
            onNodeWithText("Item").assertIsDisplayed()
            runOnIdle { testSubject.value = testSubject.value.copy(showLinkDialog = true) }
            onNodeWithText(R.string.message_composer_editor_link_dialog_text_label)
                .performScrollTo().assertIsDisplayed()
            onNodeWithText(R.string.message_composer_editor_link_dialog_url_label)
                .performScrollTo().assertIsDisplayed()
            onNodeWithText(R.string.message_composer_editor_link_dialog_confirm_action).assertIsDisplayed()
        }
    }

    @Test
    fun `code block and Markdown controls should dispatch distinct actions`() = runComposeTest {
        // Arrange
        val events = mutableListOf<Event>()
        setContentWithTheme {
            HtmlMessageEditorContent(state = State(), onEvent = { events.add(it) }, onFocusChange = {})
        }

        // Act
        onNodeWithText(R.string.message_composer_editor_code_block).performScrollTo().performClick()
        onNodeWithText(R.string.message_composer_editor_disable_markdown).performScrollTo().performClick()

        // Assert
        assertThat(events).containsExactly(Event.ToggleBlockType(BlockType.CodeBlock), Event.ToggleMarkdownShortcuts)
    }

    @Test
    fun `should show compact expand button when toolbar is collapsed and hide button when expanded`() = runComposeTest {
        // Arrange
        val events = mutableListOf<Event>()
        setContentWithTheme {
            HtmlMessageEditorContent(
                state = State(isToolbarVisible = false),
                onEvent = { events.add(it) },
                onFocusChange = {},
            )
        }

        // Assert — full toolbar hidden, compact show button visible
        onNodeWithContentDescription(getString(R.string.message_composer_editor_bold)).assertDoesNotExist()
        onNodeWithContentDescription(getString(R.string.message_composer_editor_show_toolbar)).performClick()
        assertThat(events).containsExactly(Event.ToggleToolbarVisibility)
    }
}
