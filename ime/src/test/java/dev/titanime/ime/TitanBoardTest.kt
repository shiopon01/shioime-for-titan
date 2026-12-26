package dev.titanime.ime

import android.view.KeyEvent.*
import org.junit.Assert.assertEquals
import org.junit.Test

class TitanBoardTest {
    @Test fun spaceHintsFollowPrintedKeys() {
        assertEquals("Shift + Space", SpaceShortcuts(true).symbols)
        assertEquals("Alt + Space", SpaceShortcuts(true).language)
        assertEquals("Alt + Space", SpaceShortcuts(false).symbols)
        assertEquals("Shift + Space", SpaceShortcuts(false).language)
    }

    @Test fun physicalPositions() {
        val rows = TitanBoard.rows
        assertEquals(listOf(10, 10, 10, 7), rows.map { it.size })
        assertEquals(listOf("QWERTYUIOP", "ASDFGHJKL⌫", "AltZXCVBNMSymEnter"),
            rows.take(3).map { it.joinToString("") { code -> TitanBoard.label(code) } })
        assertEquals(listOf(KEYCODE_SHIFT_LEFT, KEYCODE_HOME, KEYCODE_BACK, KEYCODE_SPACE,
            KEYCODE_APP_SWITCH, Layout.FN, KEYCODE_SHIFT_RIGHT), rows.last())
        assertEquals("Alt", TitanBoard.label(rows[2].first()))
        assertEquals("⇧", TitanBoard.label(rows[3].first()))
        assertEquals(Layer.ALT, Layer.NORMAL.switchTo(rows[2].first()))
        assertEquals(Layer.SHIFT_L, Layer.NORMAL.switchTo(rows[3].first()))
        assertEquals(Layout.names.keys.sorted(), rows.flatten().filter { it in Layout.names }.sorted())
    }

    @Test fun modifierSelectionAndOutputs() {
        for (key in Layout.modifiers) {
            val layer = Layer.NORMAL.switchTo(key)
            assertEquals(setOf(key, KEYCODE_Q), layer.combo(KEYCODE_Q))
            assertEquals(Layer.NORMAL, layer.switchTo(key))
        }
        fun caption(layer: Layer, key: Int) = TitanBoard.caption(
            inputMappings(emptyMap(), true, layer.japanese)[layer.combo(key)])
        assertEquals("~", caption(Layer.SYM, KEYCODE_Q))
        assertEquals("〜", caption(Layer.SYM_JA, KEYCODE_Q))
        assertEquals("·", caption(Layer.SYM, KEYCODE_E))
        assertEquals("←", caption(Layer.FUNCTION, KEYCODE_H))
        assertEquals("日英", caption(Layer.SHIFT_L, KEYCODE_SPACE))
        assertEquals(":", caption(Layer.ALT, KEYCODE_H))
    }
}
