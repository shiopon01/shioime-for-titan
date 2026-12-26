package dev.titanime.ime

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

object Layout {
    // Observed with the Fn key assigned to Magic Key on Titan 2 Elite.
    const val FN = 403
    val names = buildMap {
        put(KeyEvent.KEYCODE_SHIFT_LEFT, "左Shift")
        put(KeyEvent.KEYCODE_SHIFT_RIGHT, "右Shift")
        put(KeyEvent.KEYCODE_ALT_RIGHT, "Alt")
        put(KeyEvent.KEYCODE_SYM, "Sym")
        put(FN, "Fn")
        put(KeyEvent.KEYCODE_SPACE, "Space")
        put(KeyEvent.KEYCODE_ENTER, "Enter")
        put(KeyEvent.KEYCODE_DEL, "⌫")
        for (c in "QWERTYUIOPASDFGHJKLZXCVBNM") put(KeyEvent.KEYCODE_A + (c - 'A'), c.toString())
    }
    val modifiers = setOf(KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_SYM, FN)
    // Titan 2 Elite, TitanKey.kcm. Each physical row pairs a key with its Alt legend.
    val defaults: Map<Combo, Output> = buildMap {
        fun row(keys: String, legends: String) {
            require(keys.length == legends.length)
            keys.forEachIndexed { index, c ->
                val key = KeyEvent.KEYCODE_A + (c - 'A')
                put(setOf(key), Output.Text(c.lowercase()))
                put(setOf(KeyEvent.KEYCODE_SHIFT_LEFT, key), Output.Text(c.toString()))
                put(setOf(KeyEvent.KEYCODE_SHIFT_RIGHT, key), Output.Text(c.toString()))
                put(setOf(KeyEvent.KEYCODE_ALT_RIGHT, key), Output.Text(legends[index].toString()))
            }
        }
        row("QWERTYUIOP", "0123()_-+@")
        row("ASDFGHJKL", "*456/:#'\"")
        row("ZXCVBNM", "789?!,.")
        put(setOf(KeyEvent.KEYCODE_SPACE), Output.Text(" "))
    }
    const val NONE = -1
    const val SELECT_ALL = -2
    const val UNDO = -3
    const val REDO = -4
    val altSpace = setOf(KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_SPACE)
    val fn = buildMap<Combo, Output> {
        fun bind(c: Char, code: Int) {
            put(setOf(FN, KeyEvent.KEYCODE_A + (c - 'A')), Output.Key(code))
        }
        bind('Q', KeyEvent.KEYCODE_ESCAPE)
        bind('W', KeyEvent.KEYCODE_TAB)
        bind('H', KeyEvent.KEYCODE_DPAD_LEFT)
        bind('J', KeyEvent.KEYCODE_DPAD_DOWN)
        bind('K', KeyEvent.KEYCODE_DPAD_UP)
        bind('L', KeyEvent.KEYCODE_DPAD_RIGHT)
        bind('A', SELECT_ALL)
        bind('C', KeyEvent.KEYCODE_COPY)
        bind('V', KeyEvent.KEYCODE_PASTE)
        bind('X', KeyEvent.KEYCODE_CUT)
        bind('Z', UNDO)
        bind('Y', REDO)
    }
    // Index by the printed Alt legend, keeping the physical layout in one place.
    private val legends = defaults.filterKeys { KeyEvent.KEYCODE_ALT_RIGHT in it }
        .mapKeys { (keys, _) -> keys.single { it != KeyEvent.KEYCODE_ALT_RIGHT } }
        .mapValues { (_, output) -> (output as Output.Text).value.single() }

    fun symLegend(keys: Combo): Char? = if (keys.size == 2 && KeyEvent.KEYCODE_SYM in keys)
        legends[keys.single { it != KeyEvent.KEYCODE_SYM }] else null

    private fun symbols(byLegend: Map<Char, Char>): Map<Combo, Output> = buildMap {
        for ((key, legend) in legends) {
            val value = byLegend[legend] ?: continue
            put(setOf(KeyEvent.KEYCODE_SYM, key), Output.Text(value.toString()))
        }
        require(size == byLegend.size)
    }

    val englishSymbols = symbols(mapOf(
        '0' to '~', '1' to '|', '(' to '{', ')' to '}', '_' to '[', '-' to ']', '+' to '=',
        '4' to '$', '5' to '%', '6' to '^', '/' to '\\', ':' to ';', '\'' to '`',
        '7' to '&', ',' to '<', '.' to '>'
    ))
    val japaneseSymbols = symbols(mapOf(
        '0' to '〜', '1' to '…', '(' to '｛', ')' to '｝', '_' to '「', '-' to '」', '+' to '＝',
        '4' to '￥', '5' to '％', '6' to '＾', '/' to '＼', ':' to '；', '#' to '｜',
        '\'' to '『', '"' to '』', '7' to '＆', '?' to '？', '!' to '！', ',' to '、', '.' to '。'
    ))
    fun initial(japanese: Boolean) = defaults + fn + if (japanese) japaneseSymbols else englishSymbols

    val actions = mapOf(
        SELECT_ALL to "全選択", KeyEvent.KEYCODE_COPY to "コピー", KeyEvent.KEYCODE_PASTE to "貼り付け",
        KeyEvent.KEYCODE_CUT to "切り取り", UNDO to "元に戻す", REDO to "やり直す", NONE to "何もしない",
        KeyEvent.KEYCODE_LANGUAGE_SWITCH to "日英切替", KeyEvent.KEYCODE_F7 to "カタカナ（F7）",
        KeyEvent.KEYCODE_DPAD_LEFT to "←", KeyEvent.KEYCODE_DPAD_DOWN to "↓",
        KeyEvent.KEYCODE_DPAD_UP to "↑", KeyEvent.KEYCODE_DPAD_RIGHT to "→",
        KeyEvent.KEYCODE_DEL to "⌫", KeyEvent.KEYCODE_ENTER to "Enter",
        KeyEvent.KEYCODE_TAB to "Tab", KeyEvent.KEYCODE_ESCAPE to "Esc"
    )
    fun label(keys: Combo) = names.keys.filter { it in keys }.joinToString(" + ") { names.getValue(it) }
    fun describe(output: Output) = when (output) {
        is Output.Text -> output.value.replace(" ", "␣")
        is Output.Key -> "操作  " + actions.getValue(output.code)
    }
}

class MappingStore(context: Context) {
    private val prefs = context.getSharedPreferences("layout", Context.MODE_PRIVATE)

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    var pickerEnabled: Boolean
        get() = prefs.getBoolean("altSpacePicker", false)
        set(value) { prefs.edit().putBoolean("altSpacePicker", value).apply() }

    fun load(): Bindings {
        val base = read("bindings")
        // Pre-0.7 Sym overrides applied in both modes. Migrate on the first edit.
        val jp = if (prefs.contains("japaneseSym")) read("japaneseSym")
            else base.filterKeys { KeyEvent.KEYCODE_SYM in it }.toMutableMap()
        return Bindings(base, jp)
    }

    private fun read(name: String): MutableMap<Combo, Output> {
        val result = linkedMapOf<Combo, Output>()
        val rows = runCatching { JSONArray(prefs.getString(name, "[]")) }.getOrNull() ?: return result
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val codes = row.optJSONArray("keys") ?: continue
            val keys = (0 until codes.length()).map { codes.optInt(it) }.toSet()
            if (keys.size !in 1..3 || !Layout.names.keys.containsAll(keys)) continue
            val text = row.optString("text")
            val code = row.optInt("action")
            if (text.isNotEmpty()) result[keys] = Output.Text(text)
            else if (code in Layout.actions) result[keys] = Output.Key(code)
        }
        return result
    }

    fun save(bindings: Bindings) {
        prefs.edit().putString("bindings", encode(bindings.base))
            .putString("japaneseSym", encode(bindings.japaneseSym)).apply()
    }

    private fun encode(bindings: Map<Combo, Output>): String {
        val rows = JSONArray()
        bindings.forEach { (keys, output) ->
            val row = JSONObject().put("keys", JSONArray(keys))
            when (output) {
                is Output.Text -> row.put("text", output.value)
                is Output.Key -> row.put("action", output.code)
            }
            rows.put(row)
        }
        return rows.toString()
    }
}

class Bindings(
    val base: MutableMap<Combo, Output> = linkedMapOf(),
    val japaneseSym: MutableMap<Combo, Output> = linkedMapOf()
) {
    fun reset() {
        base.clear()
        japaneseSym.clear()
    }

    fun forMode(japanese: Boolean): Map<Combo, Output> = if (japanese)
        base.filterKeys { KeyEvent.KEYCODE_SYM !in it } + japaneseSym else base
}
