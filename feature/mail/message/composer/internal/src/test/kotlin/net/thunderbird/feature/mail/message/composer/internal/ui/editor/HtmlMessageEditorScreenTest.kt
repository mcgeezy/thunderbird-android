package net.thunderbird.feature.mail.message.composer.internal.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.k9mail.core.ui.compose.testing.ComposeTest
import app.k9mail.core.ui.compose.testing.onNodeWithContentDescription
import app.k9mail.core.ui.compose.testing.onNodeWithTag
import app.k9mail.core.ui.compose.testing.onNodeWithText
import app.k9mail.core.ui.compose.testing.setContentWithTheme
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import kotlin.test.Test
import net.thunderbird.feature.mail.message.composer.editor.MessageBodyEditorMode
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.domain.model.BlockType
import net.thunderbird.feature.mail.message.composer.internal.domain.model.InlineStyle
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
