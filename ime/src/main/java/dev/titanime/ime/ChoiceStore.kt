package dev.titanime.ime

import android.content.Context

internal class ChoiceStore(context: Context) {
    private val prefs = context.getSharedPreferences("choices", Context.MODE_PRIVATE)

    fun lookup(reading: String) = prefs.getString(reading, null)?.substringAfter('|')

    fun remember(choice: Choice) {
        val edit = prefs.edit()
        if (!prefs.contains(choice.reading)) {
            val entries = prefs.all
            if (entries.size >= 1000) {
                entries.minByOrNull { it.value.toString().substringBefore('|') }?.let { edit.remove(it.key) }
            }
        }
        edit.putString(choice.reading, System.currentTimeMillis().toString() + "|" + choice.word).apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
