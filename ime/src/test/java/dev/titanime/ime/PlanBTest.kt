package dev.titanime.ime

import android.view.KeyEvent.*
import org.junit.Assert.*
import org.junit.Test

class PlanBTest {
    private val symQ = setOf(KEYCODE_SYM, KEYCODE_Q)
    private val fnA = setOf(Layout.FN, KEYCODE_A)

    @Test fun modesCoverAsciiAndKeepAllLegends() {
        val en = inputMappings(emptyMap(), true)
        val jp = inputMappings(emptyMap(), true, japanese = true)
        val chars = en.values.filterIsInstance<Output.Text>().flatMap { it.value.toList() }.toSet()
        assertTrue((' '..'~').all { it in chars })
        for ((keys, value) in Layout.defaults) {
            assertEquals(value, en[keys])
            assertEquals(value, jp[keys])
        }
        assertEquals(Output.Text("~"), en[symQ])
        assertEquals(Output.Text("〜"), jp[symQ])
        assertEquals(Output.Text("「"), jp[setOf(KEYCODE_SYM, KEYCODE_U)])
        assertEquals(Output.Text("。"), jp[setOf(KEYCODE_SYM, KEYCODE_M)])
        assertEquals(Output.Key(Layout.SELECT_ALL), jp[fnA])
        assertEquals(Output.Key(KEYCODE_COPY), en[setOf(Layout.FN, KEYCODE_C)])
    }

    @Test fun symFollowsPrintedLegends() {
        fun check(key: Int, legend: Char, en: Char, jp: Char) {
            val keys = setOf(KEYCODE_SYM, key)
            assertEquals(legend, Layout.symLegend(keys))
            assertEquals(Output.Text(en.toString()), Layout.englishSymbols[keys])
            assertEquals(Output.Text(jp.toString()), Layout.japaneseSymbols[keys])
        }
        check(KEYCODE_H, ':', ';', '；')
        check(KEYCODE_T, '(', '{', '｛')
        check(KEYCODE_Y, ')', '}', '｝')
        check(KEYCODE_G, '/', '\\', '＼')
        check(KEYCODE_O, '+', '=', '＝')
        check(KEYCODE_N, ',', '<', '、')
        check(KEYCODE_M, '.', '>', '。')
        assertNull(Layout.symLegend(setOf(KEYCODE_H, Layout.FN)))
    }

    @Test fun overridesAreIndependentAndFnIsShared() {
        val settings = Bindings()
        settings.base[symQ] = Output.Text("EN")
        settings.japaneseSym[symQ] = Output.Text("JP")
        settings.base[fnA] = Output.Key(KEYCODE_TAB)
        for (jp in listOf(true, false)) {
            val map = inputMappings(settings.forMode(jp), true, jp)
            assertEquals(Output.Text(if (jp) "JP" else "EN", literal = true), map[symQ])
            assertEquals(Output.Key(KEYCODE_TAB), map[fnA])
        }
    }

    @Test fun pickerIsOptInAndCustomBindingTakesPrecedence() {
        for (enabled in listOf(true, false)) {
            val outputs = mutableListOf<Output>()
            val map = inputMappings(emptyMap(), true, pickerEnabled = enabled)
            val state = Chords(map, Layout.modifiers, outputs::add, {})
            state.down(KEYCODE_ALT_RIGHT)
            assertEquals(!enabled, state.down(KEYCODE_SPACE))
            assertEquals(!enabled, state.up(KEYCODE_SPACE))
            state.up(KEYCODE_ALT_RIGHT)
            assertEquals(if (enabled) emptyList() else listOf(Output.Key(Layout.NONE)), outputs)
            val override = mapOf(Layout.altSpace to Output.Key(KEYCODE_TAB))
            assertEquals(Output.Key(KEYCODE_TAB),
                inputMappings(override, true, pickerEnabled = enabled)[Layout.altSpace])
        }
    }

    @Test fun resetRemovesOverridesAndRestoresPickerBehavior() {
        for (enabled in listOf(true, false)) {
            val bindings = Bindings()
            bindings.base[Layout.altSpace] = Output.Key(KEYCODE_TAB)
            bindings.japaneseSym[symQ] = Output.Text("JP")
            bindings.reset()
            for (jp in listOf(true, false)) {
                val map = inputMappings(bindings.forMode(jp), true, jp, enabled)
                assertEquals(if (enabled) null else Output.Key(Layout.NONE), map[Layout.altSpace])
                assertEquals(Output.Text(if (jp) "〜" else "~"), map[symQ])
            }
        }
    }

    @Test fun remapWithoutLosingShiftRelease() {
        val outputs = mutableListOf<Output>()
        lateinit var state: Chords
        state = Chords(inputMappings(emptyMap(), true), Layout.modifiers, {
            outputs.add(it)
            if (it == Output.Key(KEYCODE_LANGUAGE_SWITCH)) {
                state.remap(inputMappings(emptyMap(), true, true))
            }
        }, {})
        for (key in listOf(KEYCODE_SHIFT_LEFT, KEYCODE_SPACE)) assertTrue(state.down(key))
        for (key in listOf(KEYCODE_SPACE, KEYCODE_SHIFT_LEFT)) assertTrue(state.up(key))
        state.down(KEYCODE_SYM)
        state.down(KEYCODE_Q)
        assertEquals(Output.Text("〜"), outputs.last())
    }
}
