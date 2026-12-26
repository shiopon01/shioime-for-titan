package dev.titanime.ime

import android.text.InputType.*
import android.view.KeyEvent.*
import dev.titanime.mozc.Frame
import dev.titanime.mozc.Special
import org.junit.Assert.*
import org.junit.Test

class JapaneseInputTest {
    private val keys = mutableListOf<Special>()
    private val kana = JapaneseInput(
        { Frame("あ") },
        { command ->
            keys.add(command)
            when (command) {
                Special.ENTER -> Frame("", "亜")
                Special.BACKSPACE -> Frame("")
                Special.ESCAPE -> Frame("あ")
                else -> Frame("亜")
            }
        }
    )

    @Test fun bothShiftsToggleOncePerPress() {
        for (shift in listOf(KEYCODE_SHIFT_LEFT, KEYCODE_SHIFT_RIGHT)) {
            val events = mutableListOf<Output>()
            val chords = Chords(inputMappings(emptyMap(), true), Layout.modifiers, events::add, {})
            chords.down(shift)
            chords.down(KEYCODE_SPACE)
            chords.down(KEYCODE_SPACE, true)
            chords.up(shift)
            chords.up(KEYCODE_SPACE)
            assertEquals(listOf(Output.Key(KEYCODE_LANGUAGE_SWITCH)), events)
        }
    }

    @Test fun customKeysTakePriorityAndStayLiteral() {
        val combo = setOf(KEYCODE_SHIFT_LEFT, KEYCODE_SPACE)
        val mapping = inputMappings(mapOf(combo to Output.Text("a")), true)
        val action = mapping.getValue(combo)
        assertEquals(Output.Text("a", literal = true), kana.accept(action).forward)
        assertEquals(Output.Text("0"), mapping[setOf(KEYCODE_ALT_RIGHT, KEYCODE_Q)])
        assertTrue(keys.isEmpty())
    }

    @Test fun passwordAndNonTextFieldsDisableConversion() {
        assertTrue(allowsJapanese(TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE))
        for (variation in listOf(TYPE_TEXT_VARIATION_PASSWORD, TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                TYPE_TEXT_VARIATION_WEB_PASSWORD)) {
            assertFalse(allowsJapanese(TYPE_CLASS_TEXT or variation or TYPE_TEXT_FLAG_MULTI_LINE))
        }
        assertFalse(allowsJapanese(TYPE_CLASS_NUMBER or TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(allowsJapanese(TYPE_CLASS_PHONE))
        assertFalse(allowsJapanese(TYPE_NULL))
        assertFalse(inputMappings(emptyMap(), false).containsKey(setOf(KEYCODE_SHIFT_LEFT, KEYCODE_SPACE)))
    }

    @Test fun idleJapaneseSpaceIsWideAndExplicitMappingsStayLiteral() {
        val space = Layout.defaults.getValue(setOf(KEYCODE_SPACE))
        assertEquals(Output.Text(" "), space)
        assertEquals(Output.Text("\u3000"), kana.accept(space).forward)
        val literal = Output.Text(" ", literal = true)
        assertEquals(literal, kana.accept(literal).forward)
        assertTrue(keys.isEmpty())
        kana.accept(Output.Text("a"))
        assertNull(kana.accept(space).forward)
        kana.accept(Output.Key(KEYCODE_ENTER))
        assertEquals(Output.Text("\u3000"), kana.accept(space).forward)
        assertEquals(listOf(Special.SPACE, Special.ENTER), keys)
    }

    @Test fun composeConvertCycleAndCommit() {
        assertEquals("あ", kana.accept(Output.Text("a")).frame.preedit)
        repeat(2) { assertNull(kana.accept(Output.Text(" ")).forward) }
        assertEquals("亜", kana.accept(Output.Key(KEYCODE_ENTER)).frame.committed)
        assertEquals(listOf(Special.SPACE, Special.SPACE, Special.ENTER), keys)
        assertEquals(Output.Key(KEYCODE_ENTER), kana.accept(Output.Key(KEYCODE_ENTER)).forward)
    }

    @Test fun backspaceOnlyConsumesPendingInput() {
        kana.accept(Output.Text("a"))
        kana.accept(Output.Key(KEYCODE_ESCAPE))
        assertNull(kana.accept(Output.Key(KEYCODE_DEL)).forward)
        assertEquals(Output.Key(KEYCODE_DEL), kana.accept(Output.Key(KEYCODE_DEL)).forward)
        assertEquals(listOf(Special.ESCAPE, Special.BACKSPACE), keys)
    }

    @Test fun symbolCommitsBeforeAppendingAndModeSwitchFlushesOnce() {
        kana.accept(Output.Text("a"))
        val symbol = Output.Text("~", literal = true)
        val edit = kana.accept(symbol)
        assertEquals("亜", edit.frame.committed)
        assertEquals(symbol, edit.forward)
        kana.accept(Output.Text("a"))
        assertEquals("亜", kana.finish().frame.committed)
        assertEquals("", kana.finish().frame.committed)
        assertEquals(listOf(Special.ENTER, Special.ENTER), keys)
    }

    @Test fun tappingUsesMozcIdAndLeavesNoCompositionAfterCommit() {
        kana.accept(Output.Text("a"))
        val edit = kana.choose(-3) { id ->
            assertEquals(-3, id)
            Frame("", committed = "亜")
        }
        assertEquals("亜", edit.frame.committed)
        assertNull(edit.forward)
        assertEquals(Output.Key(KEYCODE_ENTER), kana.accept(Output.Key(KEYCODE_ENTER)).forward)
        assertTrue(keys.isEmpty())
    }

    @Test fun tappingOneSegmentKeepsTheRemainingPreeditActive() {
        kana.accept(Output.Text("a"))
        kana.choose(12) { Frame("い", committed = "亜") }
        assertNull(kana.accept(Output.Key(KEYCODE_DEL)).forward)
        assertEquals(listOf(Special.BACKSPACE), keys)
    }
}
