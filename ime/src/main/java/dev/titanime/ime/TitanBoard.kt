package dev.titanime.ime

import android.view.KeyEvent.*

internal enum class Layer(val title: String, val modifier: Int? = null) {
    NORMAL("通常"), ALT("Alt", KEYCODE_ALT_RIGHT),
    SHIFT_L("左Shift", KEYCODE_SHIFT_LEFT), SHIFT_R("右Shift", KEYCODE_SHIFT_RIGHT),
    SYM("Sym（英数）", KEYCODE_SYM), SYM_JA("Sym（日本語）", KEYCODE_SYM),
    FUNCTION("Fn", Layout.FN), CHANGES("変更分");

    val japanese get() = this == SYM_JA

    fun combo(key: Int): Combo = if (modifier == null) setOf(key) else setOf(modifier, key)

    fun switchTo(key: Int): Layer = when {
        key == modifier -> NORMAL
        else -> entries.first { it.modifier == key }
    }
}

/** Physical order, including positions Android reserves for navigation. */
internal object TitanBoard {
    private fun letters(row: String) = row.map { KEYCODE_A + (it - 'A') }

    val rows = listOf(
        letters("QWERTYUIOP"),
        letters("ASDFGHJKL") + KEYCODE_DEL,
        listOf(KEYCODE_ALT_RIGHT) +
            letters("ZXCVBNM") + listOf(KEYCODE_SYM, KEYCODE_ENTER),
        listOf(KEYCODE_SHIFT_LEFT, KEYCODE_HOME,
            KEYCODE_BACK, KEYCODE_SPACE, KEYCODE_APP_SWITCH, Layout.FN, KEYCODE_SHIFT_RIGHT)
    )

    fun label(code: Int) = when (code) {
        KEYCODE_SHIFT_LEFT, KEYCODE_SHIFT_RIGHT -> "⇧"
        KEYCODE_ENTER -> "Enter"
        KEYCODE_HOME -> "○"
        KEYCODE_BACK -> "◁"
        KEYCODE_APP_SWITCH -> "□"
        else -> Layout.names.getValue(code)
    }

    fun caption(output: Output?): String = when (output) {
        null -> "·"
        is Output.Text -> Layout.describe(output)
        is Output.Key -> when (output.code) {
            Layout.NONE -> "無効"
            Layout.UNDO -> "戻す"
            Layout.REDO -> "再実行"
            KEYCODE_CUT -> "切取"
            KEYCODE_PASTE -> "貼付"
            KEYCODE_LANGUAGE_SWITCH -> "日英"
            KEYCODE_F7 -> "F7"
            else -> Layout.actions.getValue(output.code)
        }
    }
}

/** Printed keys for the shortcut hints. The firmware translates the actual events. */
internal class SpaceShortcuts(swapped: Boolean) {
    val symbols = if (swapped) "Shift + Space" else "Alt + Space"
    val language = if (swapped) "Alt + Space" else "Shift + Space"
}
