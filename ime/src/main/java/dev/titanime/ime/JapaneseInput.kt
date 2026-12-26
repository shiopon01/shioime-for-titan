package dev.titanime.ime

import android.text.InputType.*
import android.view.KeyEvent.*
import android.view.inputmethod.EditorInfo
import dev.titanime.mozc.Candidate
import dev.titanime.mozc.Frame
import dev.titanime.mozc.Special

// Android constants are inlined. No editor or native state is needed for routing tests.
fun allowsJapanese(type: Int): Boolean =
    type and TYPE_MASK_CLASS == TYPE_CLASS_TEXT &&
        type and TYPE_MASK_VARIATION !in setOf(
            TYPE_TEXT_VARIATION_PASSWORD, TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            TYPE_TEXT_VARIATION_WEB_PASSWORD
        )

fun inputMappings(
    changes: Map<Combo, Output>, allowJapanese: Boolean,
    japanese: Boolean = false, pickerEnabled: Boolean = false
): Map<Combo, Output> = buildMap {
    putAll(Layout.initial(japanese && allowJapanese))
    if (!pickerEnabled) put(Layout.altSpace, Output.Key(Layout.NONE))
    if (allowJapanese) {
        for (shift in listOf(KEYCODE_SHIFT_LEFT, KEYCODE_SHIFT_RIGHT)) {
            put(setOf(shift, KEYCODE_SPACE), Output.Key(KEYCODE_LANGUAGE_SWITCH))
        }
    }
    changes.forEach { (keys, output) ->
        put(keys, if (output is Output.Text) output.copy(literal = true) else output)
    }
}

fun allowsLearning(type: Int, options: Int) = allowsJapanese(type) &&
    options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0 &&
    type and TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0 &&
    type and TYPE_MASK_VARIATION !in setOf(TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
        TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, TYPE_TEXT_VARIATION_URI)

data class Choice(val reading: String, val word: String)
data class Edit(val frame: Frame, val forward: Output? = null, val choice: Choice? = null)

// Reserved for a learned word outside Mozc's short prediction list. Never sent to JNI.
private const val LOCAL_WORD = Int.MIN_VALUE

class JapaneseInput(
    private val letter: (Char) -> Frame,
    private val special: (Special) -> Frame,
    private val lookup: (String) -> String? = { null },
    private val highlight: ((Int) -> Frame)? = null
) {
    private var current = Frame("")
    private val composing get() = current.preedit.isNotEmpty()
    private var reading = ""
    private var preferred: String? = null

    fun accept(output: Output): Edit {
        val text = output as? Output.Text
        val char = text?.value?.singleOrNull()
        val key = (output as? Output.Key)?.code
        val command = when (key) {
            KEYCODE_ENTER -> Special.ENTER
            KEYCODE_DEL -> Special.BACKSPACE
            KEYCODE_ESCAPE -> Special.ESCAPE
            KEYCODE_DPAD_LEFT -> Special.LEFT
            KEYCODE_DPAD_RIGHT -> Special.RIGHT
            KEYCODE_DPAD_UP -> Special.UP
            KEYCODE_DPAD_DOWN -> Special.DOWN
            KEYCODE_F7 -> Special.F7
            else -> if (char == ' ' && !text.literal) Special.SPACE else null
        }
        if (char != null && !text.literal && (char in 'a'..'z' || char in 'A'..'Z')) {
            return update(letter(char), output)
        }
        if (!composing && command == Special.SPACE) {
            return Edit(Frame(""), Output.Text("\u3000"))
        }
        if (composing && command != null) {
            val selected = current.candidates.firstOrNull { it.index == current.selected }
            if (command == Special.ENTER) return commit(special(command), selected, output)
            if (command == Special.SPACE && highlight != null) {
                val list = current.candidates
                if (selected != null && preferred != null && list.first().value == preferred) {
                    val next = list[(list.indexOf(selected) + 1) % list.size]
                    return update(highlight(next.id), output)
                }
                val converted = special(command)
                val best = converted.candidates.firstOrNull { it.value == preferred }
                if (selected == null && best != null && converted.selected != null &&
                    best.index != converted.selected && converted.committed.isEmpty()) {
                    return update(highlight(best.id), output)
                }
                return update(converted, output)
            }
            return update(special(command), output)
        }
        val end = finish()
        return end.copy(forward = output)
    }

    fun choose(id: Int, submit: (Int) -> Frame): Edit {
        check(composing)
        val item = current.candidates.firstOrNull { it.id == id }
        val result = if (id == LOCAL_WORD) {
            val end = special(Special.ENTER)
            if (end.preedit.isEmpty() && end.committed.isNotEmpty()) {
                end.copy(committed = checkNotNull(item).value)
            } else end
        } else submit(id)
        return commit(result, item, null)
    }

    private fun commit(result: Frame, item: Candidate?, fallback: Output?): Edit {
        val choice = if (reading.isNotEmpty() && result.preedit.isEmpty() &&
            result.committed == item?.value && result.committed.isNotEmpty()) {
            Choice(reading, result.committed)
        } else null
        return update(result, fallback).copy(choice = choice)
    }

    fun finish(): Edit {
        if (!composing) return Edit(Frame(""))
        return update(special(Special.ENTER), null)
    }

    private fun update(frame: Frame, fallback: Output?): Edit {
        if (frame.selected == null || frame.preedit.isEmpty() || frame.committed.isNotEmpty()) {
            reading = frame.preedit.takeIf { it.length in 1..64 &&
                it.all { c -> c in 'ぁ'..'ゖ' || c == 'ー' } } ?: ""
            preferred = if (reading.isEmpty()) null else lookup(reading)
        }
        val word = preferred
        val match = frame.candidates.firstOrNull { it.value == word }
        current = when {
            word == null -> frame
            match != null -> frame.copy(candidates = listOf(match) + (frame.candidates - match))
            frame.selected == null -> frame.copy(candidates =
                listOf(Candidate(LOCAL_WORD, -1, word)) + frame.candidates)
            else -> frame
        }
        return Edit(current, if (frame.consumed) null else fallback)
    }
}
