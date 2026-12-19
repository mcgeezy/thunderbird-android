package net.thunderbird.feature.mail.message.composer.internal.ui.editor

import net.thunderbird.feature.mail.message.composer.editor.MessageBodyEditorMode
import net.thunderbird.feature.mail.message.composer.internal.domain.model.BlockType
import net.thunderbird.feature.mail.message.composer.internal.domain.model.RichTextBlock
import net.thunderbird.feature.mail.message.composer.internal.ui.editor.HtmlMessageEditorContract.State

private data class MarkdownBlockMatch(
    val blockType: BlockType,
    val prefixLength: Int,
)

private val MARKDOWN_SPACE_PREFIXES = listOf(
    MarkdownBlockMatch(BlockType.Heading(level = 3), prefixLength = 4) to "### ",
    MarkdownBlockMatch(BlockType.Heading(level = 2), prefixLength = 3) to "## ",
    MarkdownBlockMatch(BlockType.Heading(level = 1), prefixLength = 2) to "# ",
    MarkdownBlockMatch(BlockType.BulletListItem, prefixLength = 2) to "- ",
    MarkdownBlockMatch(BlockType.BulletListItem, prefixLength = 2) to "* ",
    MarkdownBlockMatch(BlockType.NumberedListItem, prefixLength = 3) to "1. ",
    MarkdownBlockMatch(BlockType.Blockquote, prefixLength = 2) to "> ",
    MarkdownBlockMatch(BlockType.CodeBlock, prefixLength = 4) to "``` ",
    MarkdownBlockMatch(BlockType.CodeBlock, prefixLength = 4) to "```\n",
)

private const val CODE_FENCE = "```"

/**
 * Converts a newly typed Markdown block prefix (`- `, `* `, `1. `, `> `, `#`–`### `, or `` ``` ``) at the start of a
 * plain paragraph into the corresponding [BlockType]. Pasted paragraphs and plain-text locked mode are left untouched.
 */
internal fun State.tryApplyMarkdownBlockShortcut(
    originalBlock: RichTextBlock,
    updatedBlock: RichTextBlock,
    edit: TextEdit,
): State? {
    val isLiveParagraphInsertion = editorMode == MessageBodyEditorMode.RICH_HTML_AVAILABLE &&
        originalBlock.type == BlockType.Paragraph &&
        edit.removed == 0 &&
        edit.inserted > 0
    val match = if (isLiveParagraphInsertion) {
        matchMarkdownBlockPrefix(text = updatedBlock.text, cursor = selectionStart)
            ?.takeIf { edit.start < it.prefixLength }
    } else {
        null
    } ?: return null

    val convertedBlock = RichTextBlock(
        type = match.blockType,
        text = updatedBlock.text.substring(match.prefixLength),
        spans = updatedBlock.spans.slice(match.prefixLength, updatedBlock.text.length),
    )
    val adjustedEnd = (selectionEnd - match.prefixLength).coerceIn(0, convertedBlock.text.length)
    return copy(
        document = document.replaceBlocks(activeBlockIndex, listOf(convertedBlock)),
        selectionStart = 0,
        selectionEnd = adjustedEnd,
    )
}

private fun matchMarkdownBlockPrefix(text: String, cursor: Int): MarkdownBlockMatch? {
    if (text == CODE_FENCE && cursor == CODE_FENCE.length) {
        return MarkdownBlockMatch(BlockType.CodeBlock, prefixLength = CODE_FENCE.length)
    }
    return MARKDOWN_SPACE_PREFIXES.firstOrNull { (match, prefix) ->
        cursor == match.prefixLength && text.startsWith(prefix)
    }?.first
}
