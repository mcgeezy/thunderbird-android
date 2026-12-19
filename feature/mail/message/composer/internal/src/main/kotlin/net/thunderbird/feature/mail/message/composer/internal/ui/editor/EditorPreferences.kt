package net.thunderbird.feature.mail.message.composer.internal.ui.editor

import android.content.Context

internal interface EditorPreferences {
    fun isToolbarVisible(): Boolean
    fun setToolbarVisible(visible: Boolean)
}

internal class SharedPreferencesEditorPreferences(
    context: Context,
) : EditorPreferences {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun isToolbarVisible(): Boolean =
        preferences.getBoolean(KEY_FORMATTING_TOOLBAR_VISIBLE, true)

    override fun setToolbarVisible(visible: Boolean) {
        preferences.edit().putBoolean(KEY_FORMATTING_TOOLBAR_VISIBLE, visible).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "message_composer_html_editor"
        const val KEY_FORMATTING_TOOLBAR_VISIBLE = "formatting_toolbar_visible"
    }
}

internal class InMemoryEditorPreferences(
    private var toolbarVisible: Boolean = true,
) : EditorPreferences {
    override fun isToolbarVisible(): Boolean = toolbarVisible

    override fun setToolbarVisible(visible: Boolean) {
        toolbarVisible = visible
    }
}
