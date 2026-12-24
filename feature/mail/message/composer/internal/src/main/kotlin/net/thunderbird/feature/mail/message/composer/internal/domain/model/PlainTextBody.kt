package net.thunderbird.feature.mail.message.composer.internal.domain.model

/** Generated ranges (list markers, quote prefixes, link targets) have no width in the rich document. */
internal data class PlainTextBody(
    val text: String,
    private val generated: List<IntRange> = emptyList(),
) {
    fun plainOffset(richOffset: Int): Int = generated.fold(richOffset) { offset, range ->
        if (offset >= range.first) offset + range.last - range.first + 1 else offset
    }

    fun richOffset(plainOffset: Int): Int = plainOffset - generated.sumOf { range ->
        (plainOffset - range.first).coerceIn(0, range.last - range.first + 1)
    }
}

internal fun RichTextDocument.renderPlainText(): PlainTextBody {
    val output = StringBuilder()
    val generated = mutableListOf<IntRange>()
    var number = 0

    fun insert(value: String) {
        val start = output.length
        output.append(value)
        generated.add(start until output.length)
    }

    blocks.forEachIndexed { index, block ->
        if (index > 0) output.append('\n')
        number = if (block.type == BlockType.NumberedListItem) number + 1 else 0
        when (block.type) {
            BlockType.BulletListItem -> insert("• ")
            BlockType.NumberedListItem -> insert("$number. ")
            BlockType.Blockquote -> insert("> ")
            else -> Unit
        }
        block.appendWithLinks(output, ::insert)
    }
    return PlainTextBody(output.toString(), generated)
}

private fun RichTextBlock.appendWithLinks(output: StringBuilder, insert: (String) -> Unit) {
    val links = spans.filter { it.style is InlineStyle.Link && it.end > it.start && it.end <= text.length }
        .sortedWith(compareBy<InlineSpan> { it.start }.thenByDescending { it.end })
    var cursor = 0

    fun appendUntil(end: Int) {
        if (type == BlockType.Blockquote) {
            for (index in cursor until end) {
                if (text[index] == '\n') {
                    output.append(text, cursor, index + 1)
                    cursor = index + 1
                    insert("> ")
                }
            }
        }
        output.append(text, cursor, end)
        cursor = end
    }

    for (span in links) {
        if (span.start < cursor) continue
        appendUntil(span.end)
        val label = text.substring(span.start, span.end).trim()
        val url = (span.style as InlineStyle.Link).url
        if (shouldAppendPlainTextUrl(label, url)) insert(" <$url>")
    }
    appendUntil(text.length)
}

private fun shouldAppendPlainTextUrl(label: String, url: String): Boolean =
    url.isNotBlank() && url != label && url != "mailto:$label" && url != "tel:$label"
