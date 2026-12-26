package dev.titanime.ime

import android.view.KeyEvent.*
import org.junit.Assert.*
import org.junit.Test

class ChordsTest {
    private val emitted = mutableListOf<Output>()
    private val replayed = mutableListOf<Int>()
    private val q = KEYCODE_Q
    private val w = KEYCODE_W
    private val alt = KEYCODE_ALT_RIGHT
    private val sym = KEYCODE_SYM
    private val fn = Layout.FN
    private val shift = KEYCODE_SHIFT_LEFT

    private fun state(vararg overrides: Pair<Combo, Output>) =
        Chords(Layout.defaults + overrides.toMap(), Layout.modifiers, emitted::add, replayed::add)
    private fun checkText(vararg values: String) {
        assertEquals(values.map { Output.Text(it) }, emitted)
        emitted.clear()
    }

    @Test fun altFromLetterDoesNotStickOrEmitTap() {
        val s = state(setOf(alt) to Output.Text("tap"))
        for (meta in listOf(META_ALT_ON, META_ALT_LEFT_ON, META_ALT_RIGHT_ON or META_ALT_ON)) {
            assertTrue(s.down(KEYCODE_H, metaState = meta))
            s.down(KEYCODE_H, true, meta)
            s.up(KEYCODE_H)
            s.up(alt)
            s.down(KEYCODE_H)
            s.up(KEYCODE_H)
            checkText(":", ":", "h")
        }
    }

    @Test fun bothAltCodesUseExistingCustomBindings() {
        val s = state(setOf(alt, q) to Output.Text("custom"))
        for (code in listOf(KEYCODE_ALT_LEFT, KEYCODE_ALT_RIGHT)) {
            s.down(Chords.logicalKey(code))
            s.down(q)
            s.up(q)
            s.up(Chords.logicalKey(code))
            s.down(q)
            s.up(q)
            checkText("custom", "q")
        }
    }

    @Test fun flagsRespectShiftSideSymAndHeldFn() {
        val s = state(setOf(KEYCODE_SHIFT_RIGHT, q) to Output.Text("right"),
            setOf(sym, q) to Output.Text("~"), setOf(fn, alt, q) to Output.Text("combo"))
        s.down(q, metaState = META_SHIFT_ON)
        s.up(q)
        s.down(q, metaState = META_SHIFT_RIGHT_ON or META_SHIFT_ON)
        s.up(q)
        s.down(KEYCODE_SHIFT_RIGHT)
        s.down(q, metaState = META_SHIFT_ON)
        s.up(q)
        s.up(KEYCODE_SHIFT_RIGHT)
        s.down(q, metaState = META_SYM_ON)
        s.up(q)
        assertTrue(s.down(w, metaState = META_SYM_ON))
        s.up(w)
        s.down(fn)
        s.down(q, metaState = META_ALT_ON)
        s.up(q)
        s.up(fn)
        checkText("Q", "right", "right", "~", "combo")
    }

    @Test fun inferredAltWorksWithPendingMultiKeyBindings() {
        val s = state(setOf(alt, q, w) to Output.Text("combo"))
        s.down(q, metaState = META_ALT_ON)
        s.down(w, metaState = META_ALT_ON)
        s.up(q)
        s.up(w)
        s.down(q, metaState = META_ALT_ON)
        s.down(w)
        s.up(q)
        s.up(w)
        checkText("combo", "0", "w")
    }

    @Test fun legendsAndLettersAreExplicitAndImmediate() {
        val s = state()
        assertEquals(105, Layout.defaults.size)
        val legends = "*!9526/:-#'\".,+@034(_?18)7"
        for ((i, c) in ('A'..'Z').withIndex()) {
            val key = KEYCODE_A + i
            assertTrue(s.down(key))
            checkText(c.lowercase())
            assertTrue(s.up(key))
            for (mod in listOf(shift, KEYCODE_SHIFT_RIGHT, alt)) {
                s.down(mod)
                s.down(key)
                checkText(if (mod == alt) legends[i].toString() else c.toString())
                s.up(key)
                s.up(mod)
            }
        }
    }

    @Test fun symAndFnAndThreeKeys() {
        val s = state(setOf(sym, q) to Output.Text("~"), setOf(fn, q) to Output.Text("〜"),
            setOf(shift, fn, q) to Output.Text("{"))
        for (keys in listOf(listOf(sym,q), listOf(fn,q), listOf(fn,shift,q))) {
            keys.forEach { s.down(it) }
            keys.reversed().forEach { s.up(it) }
        }
        checkText("~", "〜", "{")
    }

    @Test fun modifierTapDoesNotFireWhenUsedOrRepeated() {
        val s = state(setOf(alt) to Output.Text("|"))
        s.down(alt)
        s.down(alt, true)
        s.up(alt)
        s.down(alt)
        s.down(q)
        s.up(alt)
        s.up(q)
        checkText("|", "0")
    }

    @Test fun overlappingKeysPreferLongestAndPreserveSingles() {
        val s = state(setOf(q,w) to Output.Text("["), setOf(w,q,KEYCODE_E) to Output.Text("]"))
        s.down(q)
        s.up(q)
        s.down(w)
        s.down(q)
        s.up(q)
        s.up(w)
        s.down(q)
        s.down(w)
        s.down(KEYCODE_E)
        s.reset()
        checkText("q", "[", "]")
    }

    @Test fun heldAltOverridesOneLegendOnlyAndRepeats() {
        val s = state(setOf(alt,q) to Output.Text("~"))
        s.down(alt)
        s.down(q)
        s.down(q,true)
        s.up(q)
        s.down(w)
        checkText("~", "~", "1")
    }

    @Test fun restartAndOrphanReleaseDoNotEmit() {
        val s = state(setOf(fn) to Output.Text("!"))
        s.down(fn)
        s.reset()
        assertFalse(s.up(fn))
        assertFalse(s.up(sym))
        s.down(q)
        checkText("q")
    }

    @Test fun unusedLayerKeysSwallowDownRepeatAndUpInBothModes() {
        for (jp in listOf(false, true)) {
            val map = inputMappings(emptyMap(), true, jp)
            val s = Chords(map, Layout.modifiers, emitted::add, replayed::add)
            for (mod in listOf(sym, fn)) {
                for (key in Layout.names.keys - Layout.modifiers) {
                    if (setOf(mod, key) in map) continue
                    assertTrue(s.down(mod))
                    assertTrue(s.down(key))
                    assertTrue(s.down(key, true))
                    assertTrue(s.up(mod))
                    assertTrue(s.down(key, true))
                    assertTrue(s.up(key))
                }
            }
            assertTrue(emitted.isEmpty())
            assertTrue(replayed.isEmpty())
            s.down(KEYCODE_L)
            s.up(KEYCODE_L)
            checkText("l")
        }
    }

    @Test fun incompleteLayerChordNeverReplaysOrTriggersModifierTap() {
        val s = state(setOf(sym) to Output.Text("tap"),
            setOf(sym, KEYCODE_L, w) to Output.Text("custom"))
        s.down(sym)
        s.down(KEYCODE_L)
        s.up(KEYCODE_L)
        s.up(sym)
        assertTrue(replayed.isEmpty())
        assertTrue(emitted.isEmpty())
        s.down(sym)
        s.down(KEYCODE_L)
        s.down(w)
        s.up(w)
        s.up(KEYCODE_L)
        s.up(sym)
        checkText("custom")
    }

    @Test fun unusedKeyDoesNotPreventNextAssignedChord() {
        val s = Chords(Layout.initial(false), Layout.modifiers, emitted::add, replayed::add)
        s.down(sym)
        s.down(KEYCODE_L)
        s.up(KEYCODE_L)
        s.down(w)
        s.up(w)
        s.up(sym)
        checkText("|")
        s.down(fn)
        s.down(KEYCODE_E)
        s.up(KEYCODE_E)
        s.down(KEYCODE_H)
        s.up(KEYCODE_H)
        s.up(fn)
        assertEquals(listOf(Output.Key(KEYCODE_DPAD_LEFT)), emitted)
    }

    @Test fun unassignedEditKeysPassThroughAndDeferredKeysReplay() {
        val s = state(setOf(KEYCODE_DEL, w) to Output.Key(KEYCODE_DPAD_LEFT))
        assertFalse(s.down(KEYCODE_ENTER))
        assertFalse(s.up(KEYCODE_ENTER))
        s.down(KEYCODE_DEL)
        s.up(KEYCODE_DEL)
        assertEquals(listOf(KEYCODE_DEL), replayed)
        s.down(w)
        s.down(KEYCODE_DEL)
        assertEquals(listOf(Output.Key(KEYCODE_DPAD_LEFT)), emitted)
    }
}
