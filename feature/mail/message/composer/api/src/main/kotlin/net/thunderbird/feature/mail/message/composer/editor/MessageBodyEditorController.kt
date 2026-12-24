package net.thunderbird.feature.mail.message.composer.editor

import android.os.Bundle
import android.view.View

/**
 * Bridge controller allowing View-based composer screens to host and interact with the message body editor
 * without depending on `:feature:mail:message:composer:internal`.
 */
@Suppress("TooManyFunctions")
interface MessageBodyEditorController {
    val view: View

    fun getContent(): ComposedBodyContent

    /** Whether the current body requires HTML, without building the outgoing message. */
    fun hasRichFormatting(): Boolean

    fun isEmpty(): Boolean

    fun setPlainText(text: String)

    fun setHtmlContent(html: String)

    fun setCursorPosition(position: Int)

    fun setEditorMode(mode: MessageBodyEditorMode)

    fun setIncognitoKeyboardEnabled(enabled: Boolean)

    fun setUseFixedWidthFont(enabled: Boolean)

    fun setFontSizeSp(fontSizeSp: Int?)

    fun requestEditorFocus()

    fun saveInstanceState(outState: Bundle)

    fun restoreInstanceState(savedInstanceState: Bundle)
}
