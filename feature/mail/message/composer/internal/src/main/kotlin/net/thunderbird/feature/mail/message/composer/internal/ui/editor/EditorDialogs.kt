package net.thunderbird.feature.mail.message.composer.internal.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.text.TextBodySmall
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlined
import net.thunderbird.components.ui.bolt.organism.BasicDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.Event
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.State

@Composable
internal fun EditorDialogs(
    onEvent: (Event) -> Unit,
    state: State,
) {
    when {
        state.showLinkDialog -> LinkDialog(
            initialText = state.linkDialogInitialText,
            initialUrl = state.linkDialogInitialUrl,
            hasError = state.linkDialogError,
            onEvent = onEvent,
        )

        state.showSimplifyHtmlWarningDialog -> SimplifyHtmlDialog(onEvent = onEvent)
    }
}

@Composable
private fun LinkDialog(
    initialText: String,
    initialUrl: String,
    hasError: Boolean,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    var displayText by rememberSaveable { mutableStateOf(initialText) }
    var url by rememberSaveable { mutableStateOf(initialUrl) }

    BasicDialog(
        headlineText = stringResource(R.string.message_composer_editor_link_dialog_title),
        onDismissRequest = { onEvent(Event.DismissLinkDialog) },
        content = {
            LinkDialogInputs(
                displayText = displayText,
                onDisplayTextChange = { displayText = it },
                url = url,
                onUrlChange = { url = it },
                hasError = hasError,
            )
        },
        buttons = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                if (initialUrl.isNotEmpty()) {
                    ButtonText(
                        text = stringResource(R.string.message_composer_editor_link_dialog_remove_action),
                        onClick = { onEvent(Event.RemoveLink) },
                        color = BoltTheme.colors.error,
                    )
                }
                ButtonText(
                    text = stringResource(R.string.message_composer_editor_link_dialog_cancel_action),
                    onClick = { onEvent(Event.DismissLinkDialog) },
                )
                ButtonText(
                    text = stringResource(R.string.message_composer_editor_link_dialog_confirm_action),
                    onClick = { onEvent(Event.ConfirmLink(url = url, displayText = displayText)) },
                )
            }
        },
        contentPadding = PaddingValues(horizontal = BoltTheme.spacings.triple),
        modifier = modifier,
    )
}

@Composable
private fun LinkDialogInputs(
    displayText: String,
    onDisplayTextChange: (String) -> Unit,
    url: String,
    onUrlChange: (String) -> Unit,
    hasError: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        TextFieldOutlined(
            value = displayText,
            onValueChange = onDisplayTextChange,
            label = stringResource(R.string.message_composer_editor_link_dialog_text_label),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(BoltTheme.spacings.default))
        TextFieldOutlined(
            value = url,
            onValueChange = onUrlChange,
            label = stringResource(R.string.message_composer_editor_link_dialog_url_label),
            hasError = hasError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        if (hasError) {
            TextBodySmall(
                text = stringResource(R.string.message_composer_editor_link_dialog_error),
                color = BoltTheme.colors.error,
            )
        }
    }
}

@Composable
private fun SimplifyHtmlDialog(
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicDialog(
        headlineText = stringResource(R.string.message_composer_editor_simplify_dialog_title),
        supportingText = stringResource(R.string.message_composer_editor_simplify_dialog_supporting_text),
        onDismissRequest = { onEvent(Event.CancelSimplifyComplexHtml) },
        content = null,
        buttons = {
            ButtonText(
                text = stringResource(R.string.message_composer_editor_simplify_dialog_cancel_action),
                onClick = { onEvent(Event.CancelSimplifyComplexHtml) },
            )
            ButtonText(
                text = stringResource(R.string.message_composer_editor_simplify_dialog_confirm_action),
                onClick = { onEvent(Event.ConfirmSimplifyComplexHtml) },
                color = BoltTheme.colors.error,
            )
        },
        modifier = modifier,
    )
}
