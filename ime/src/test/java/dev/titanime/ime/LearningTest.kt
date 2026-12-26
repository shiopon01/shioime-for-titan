package dev.titanime.ime

import android.text.InputType.*
import android.view.KeyEvent.*
import android.view.inputmethod.EditorInfo
import dev.titanime.mozc.*
import org.junit.Assert.*
import org.junit.Test

class LearningTest {
    private val words = listOf(Candidate(2, 0, "亜"), Candidate(-4, 1, "阿"))
    private val space = Output.Text(" ")
    private val enter = Output.Key(KEYCODE_ENTER)

    @Test fun privateFieldsAreExcluded() {
        assertTrue(allowsLearning(TYPE_CLASS_TEXT, 0))
        assertFalse(allowsLearning(TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or 5))
        for (flag in listOf(TYPE_TEXT_VARIATION_PASSWORD, TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                TYPE_TEXT_VARIATION_WEB_PASSWORD, TYPE_TEXT_VARIATION_EMAIL_ADDRESS, TYPE_TEXT_VARIATION_URI)) {
            assertFalse(allowsLearning(TYPE_CLASS_TEXT or flag, 0))
        }
    }

    @Test fun predictionSpaceAndEnterUseSameOrderAndRealIds() {
        var selected = words.first()
        fun converted() = Frame(selected.value, candidates = words, selected = selected.index)
        val input = JapaneseInput({ Frame("あ", candidates = words) }, {
            if (it == Special.ENTER) Frame("", selected.value) else converted()
        }, { if (it == "あ") "阿" else null }, { id ->
            selected = words.single { it.id == id }
            converted()
        })
        assertEquals(-4, input.accept(Output.Text("a")).frame.candidates.first().id)
        assertEquals("阿", input.accept(space).frame.preedit)
        assertEquals("亜", input.accept(space).frame.preedit)
        assertEquals(Choice("あ", "亜"), input.accept(enter).choice)
    }

    @Test fun tapAndMissingPrediction() {
        val input = JapaneseInput({ Frame("あ", candidates = words) }, { Frame("", "あ") })
        input.accept(Output.Text("a"))
        val choice = input.choose(-4) { Frame("", "阿") }.choice
        assertEquals(Choice("あ", "阿"), choice)
        val next = JapaneseInput({ Frame("あ") }, { Frame("", "あ") }, { choice?.word })
        val candidate = next.accept(Output.Text("a")).frame.candidates.first()
        assertEquals("阿", next.choose(candidate.id) { error("local candidate") }.frame.committed)
    }

    @Test fun partialAndUnselectedTextNeverLearn() {
        val input = JapaneseInput({ Frame("あ", candidates = words) }, { Frame("", "あ") })
        input.accept(Output.Text("a"))
        assertNull(input.accept(enter).choice)
        input.accept(Output.Text("a"))
        assertNull(input.choose(2) { Frame("い", "亜") }.choice)
        assertNull(input.finish().choice)
    }
}
