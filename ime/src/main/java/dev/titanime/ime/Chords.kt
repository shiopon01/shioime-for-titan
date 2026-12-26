package dev.titanime.ime

import android.view.KeyEvent.*

typealias Combo = Set<Int>

sealed interface Output {
    data class Text(val value: String, val literal: Boolean = false) : Output
    data class Key(val code: Int) : Output
}

// Sym and Fn reserve their layer, including unused combinations.
// Other unassigned keys continue to pass through to the editor.
class Chords(
    private var mappings: Map<Combo, Output>,
    private val modifiers: Set<Int>,
    private val emit: (Output) -> Unit,
    private val replay: (Int) -> Unit
) {
    private val held = mutableSetOf<Int>()
    // Flags on a letter are evidence for this chord only, never a modifier tap.
    private var inferred: Combo = emptySet()
    private val captured = mutableSetOf<Int>()
    private val pending = linkedSetOf<Int>()
    private val used = mutableSetOf<Int>()
    private var repeating: Pair<Int, Output>? = null
    // A modifier must already be down when a letter arrives. Consequently
    // Alt+Q never delays a plain Q. Non-modifier chords accept either order.
    private var prefixes = buildPrefixes()

    companion object {
        // Existing preferences use ALT_RIGHT for the single logical Alt key.
        fun logicalKey(code: Int) = if (code == KEYCODE_ALT_LEFT) KEYCODE_ALT_RIGHT else code
    }

    fun remap(next: Map<Combo, Output>) {
        mappings = next
        prefixes = buildPrefixes()
    }

    private fun buildPrefixes() = buildSet<Combo> {
        for (combo in mappings.keys) {
            val list = combo.toList()
            for (mask in 1 until (1 shl list.size) - 1) {
                val part = list.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
                if (modifiers.containsAll(part) || (combo - part).none { it in modifiers }) add(part)
            }
        }
    }

    fun reset() {
        held.clear()
        inferred = emptySet()
        captured.clear()
        pending.clear()
        used.clear()
        repeating = null
    }

    private fun missingModifiers(meta: Int): Combo {
        if (meta == 0) return emptySet()
        return buildSet {
            if (meta and (META_ALT_ON or META_ALT_LEFT_ON or META_ALT_RIGHT_ON) != 0 &&
                KEYCODE_ALT_RIGHT !in held) add(KEYCODE_ALT_RIGHT)
            if (meta and META_SYM_ON != 0 && KEYCODE_SYM !in held) add(KEYCODE_SYM)
            if (KEYCODE_SHIFT_LEFT !in held && KEYCODE_SHIFT_RIGHT !in held) {
                if (meta and META_SHIFT_RIGHT_ON != 0) add(KEYCODE_SHIFT_RIGHT)
                if (meta and META_SHIFT_LEFT_ON != 0 ||
                    meta and META_SHIFT_ON != 0 && meta and META_SHIFT_RIGHT_ON == 0) add(KEYCODE_SHIFT_LEFT)
            }
        }
    }

    private fun group() = held + pending + inferred

    private fun reservedLayer(keys: Combo) = KEYCODE_SYM in keys || Layout.FN in keys

    private fun resolve(release: Boolean = false) {
        if (pending.isEmpty()) return
        val keys = group()
        val action = mappings[keys]
        if (action != null && (pending.any { it !in modifiers } || release && keys.none { it in used })) {
            emit(action)
            val trigger = pending.last()
            if (trigger !in modifiers && action != Output.Key(android.view.KeyEvent.KEYCODE_LANGUAGE_SWITCH)) {
                repeating = trigger to action
            }
        } else {
            for (key in pending) {
                if (key in modifiers) continue
                val single = mappings[held + inferred + key]
                if (single != null) emit(single)
                else if (!reservedLayer(keys)) replay(key)
            }
        }
        used.addAll(held)
        pending.clear()
        inferred = emptySet()
    }

    fun down(key: Int, repeat: Boolean = false, metaState: Int = 0): Boolean {
        if (mappings.isEmpty()) return false
        if (repeat || key in captured || key in held) {
            if (key in pending && key !in modifiers) resolve()
            if (key in captured && key !in modifiers) {
                val action = repeating?.takeIf { it.first == key }?.second
                if (action != null) emit(action)
            }
            return key in captured
        }
        repeating = null
        val extra = if (key in modifiers) emptySet() else missingModifiers(metaState)
        if (pending.any { it !in modifiers } && inferred != extra) resolve()
        val candidate = group() + extra + key
        if (candidate !in mappings && candidate !in prefixes ||
            key in modifiers && pending.any { it !in modifiers }) resolve()
        if (key in modifiers) held.add(key)
        val keys = group() + extra + key
        if (keys !in mappings && keys !in prefixes) {
            used.addAll(held)
            if (!reservedLayer(keys)) return false
            // Consume repeats and UP even if the modifier is released first.
            captured.add(key)
            return true
        }
        inferred = extra
        pending.add(key)
        captured.add(key)
        if (keys !in prefixes && keys.any { it !in modifiers }) resolve()
        return true
    }

    fun up(key: Int): Boolean {
        if (key in pending || key in held) resolve(release = true)
        held.remove(key)
        used.remove(key)
        if (repeating?.first == key) repeating = null
        return captured.remove(key)
    }
}
