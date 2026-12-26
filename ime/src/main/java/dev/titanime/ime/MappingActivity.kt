package dev.titanime.ime

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.KeyEvent.KEYCODE_SPACE
import android.view.KeyEvent.KEYCODE_SYM
import android.view.inputmethod.InputMethodManager
import android.widget.*

class MappingActivity : SettingsPage() {
    private val store by lazy { MappingStore(this) }
    private val bindings by lazy { store.load() }
    private lateinit var rows: LinearLayout
    private var layer = Layer.SYM

    private fun openKeyboardShortcuts() {
        val target = Intent().setClassName("com.agui.keyboard", "com.agui.keyboard.MainActivity")
        try {
            startActivity(target)
            return
        } catch (_: ActivityNotFoundException) {
            // Other firmware may omit or rename the activity.
        } catch (_: SecurityException) {
            // The device may restrict access to system apps.
        }
        Toast.makeText(this, R.string.shortcut_path, Toast.LENGTH_LONG).show()
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }

    private enum class Page { HOME, MAPPING, TEST, INPUT, SETUP }
    private val page by lazy { Page.entries.getOrNull(intent.getIntExtra("page", 0)) ?: Page.HOME }
    private lateinit var status: TextView
    private lateinit var layerTitle: TextView

    private fun open(target: Page) {
        startActivity(Intent(this, MappingActivity::class.java).putExtra("page", target.ordinal))
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        layer = Layer.entries.firstOrNull { it.name == state?.getString("layer") } ?: Layer.SYM
        when (page) {
            Page.HOME -> home()
            Page.MAPPING -> mapping()
            Page.TEST -> testInput()
            Page.INPUT -> inputSettings()
            Page.SETUP -> setup()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("layer", layer.name)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (!::status.isInitialized) return
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val active = current?.substringBefore('/') == packageName
        val enabled = getSystemService(InputMethodManager::class.java)
            .enabledInputMethodList.any { it.packageName == packageName }
        status.text = when {
            active -> "使用中"
            enabled -> "未選択"
            else -> "未設定"
        }
        status.setTextColor(if (active) accent else muted)
        status.background = box(if (active) tint else surface, 20)
    }

    private fun LinearLayout.brandHeader() {
        addView(line().apply {
            addView(ImageView(context).apply {
                setImageResource(R.mipmap.ic_shio)
            }, dp(54), dp(54))
            addView(Space(context), dp(6), 1)
            cell(label(getString(R.string.app_name), 21, true))
            status = label("", 13, true).apply {
                setPadding(dp(12), dp(5), dp(12), dp(5))
            }
            addView(status)
        })
    }

    private fun home() = with(screen()) {
        brandHeader()
        section("キーボード")
        addView(group().apply {
            entry(R.drawable.ic_keys, "キー割り当て") { open(Page.MAPPING) }
            entry(R.drawable.ic_pen, "入力テスト") { open(Page.TEST) }
            entry(R.drawable.ic_sliders, "入力設定と学習") { open(Page.INPUT) }
        })
        section("端末設定")
        addView(group().apply {
            entry(R.drawable.ic_swap, "キーボードの有効化と切り替え") { open(Page.SETUP) }
            entry(R.drawable.ic_bolt, getString(R.string.keyboard_shortcuts), true, ::openKeyboardShortcuts)
        })
        gap(15)
        @Suppress("DEPRECATION")
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        addView(label("Titan 2 Elite   ·   v$version", 12, color = muted).apply { gravity = android.view.Gravity.CENTER })
    }

    private fun setup() = with(screen("キーボードの設定")) {
        brandHeader()
        section("初期設定")
        addView(group().apply {
            entry(R.drawable.ic_keys, "1.  Shio-Keyboard を有効にする", true) {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
            entry(R.drawable.ic_swap, "2.  使用するキーボードを選ぶ") {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        })
        gap(8)
        addView(label("キーボードの一覧で「日本語　Shio-Keyboard」を選択してください。", 14, color = muted))
    }

    private fun spaceShortcuts(): SpaceShortcuts {
        val swapped = try {
            Settings.System.getString(contentResolver, "shift_l_programmable_key_function") == "8" &&
                Settings.System.getString(contentResolver, "alt_l_programmable_key_function") == "7"
        } catch (_: SecurityException) {
            false
        }
        return SpaceShortcuts(swapped)
    }

    private fun testInput() = with(screen("入力テスト")) {
        val editor = EditText(context).apply {
            hint = "ここで入力をテスト"
            textSize = 19f
            minLines = 3
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setTextColor(ink)
            setHintTextColor(muted)
            background = box(surface)
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            showSoftInputOnFocus = false
        }
        addView(editor)
        gap(6)
        addView(button("入力をクリア") {
            editor.text.clear()
            editor.requestFocus()
            getSystemService(InputMethodManager::class.java).restartInput(editor)
        })
        section("日本語入力の操作")
        addView(group().apply {
            for ((keys, action) in listOf(spaceShortcuts().language to "日英切り替え",
                    "Space" to "変換・次の候補", "Enter" to "確定", "Esc" to "変換を取り消す")) {
                divider()
                addView(line().apply {
                    minimumHeight = dp(48)
                    setPadding(dp(10), 0, dp(10), 0)
                    cell(label(keys, 15, true, accent))
                    cell(label(action, 14))
                })
            }
        })
        editor.requestFocus()
    }

    private fun inputSettings() = with(screen("入力設定と学習")) {
        val shortcut = spaceShortcuts().symbols
        section("記号入力")
        addView(group().apply {
            addView(Switch(context).apply {
                text = getString(R.string.symbol_picker, shortcut)
                textSize = 16f
                setTextColor(ink)
                setPadding(dp(16), dp(12), dp(16), dp(12))
                minimumHeight = dp(62)
                isChecked = store.pickerEnabled
                setOnCheckedChangeListener { _, checked -> store.pickerEnabled = checked }
            })
        })
        gap(6)
        addView(label("$shortcut に個別の割り当てがある場合は、そちらが優先されます。", 14, color = muted))
        section("日本語の学習")
        addView(label("同じ読みで最後に選んだ候補を優先します。学習データはこの端末にのみ保存されます。", 14, color = muted))
        gap(10)
        addView(button("学習データを削除") {
            AlertDialog.Builder(this@MappingActivity).setMessage("覚えた読みと候補をすべて削除しますか？")
                .setNegativeButton("キャンセル", null).setPositiveButton("削除") { _, _ ->
                    ChoiceStore(this@MappingActivity).clear()
                    Toast.makeText(context, "学習データを削除しました", Toast.LENGTH_SHORT).show()
                }.show()
        }.apply { setTextColor(getColor(R.color.danger)) })
    }

    private fun mapping() = with(screen("キー割り当て")) {
        layerTitle = label("", 15, true)
        val layerButton = line().apply {
            minimumHeight = dp(50)
            setPadding(dp(8), 0, dp(10), 0)
            cell(layerTitle)
            addView(icon(R.drawable.ic_down), dp(21), dp(21))
            touch(surface) {
                AlertDialog.Builder(this@MappingActivity).setTitle("配列を選択")
                    .setSingleChoiceItems(Layer.entries.map { it.title }.toTypedArray(), layer.ordinal) { dialog, index ->
                        layer = Layer.entries[index]
                        dialog.dismiss()
                        render()
                    }.show()
            }
        }
        addView(line().apply {
            cell(layerButton)
            addView(Space(context), dp(10), 1)
            addView(button("＋  追加", brand) { pickKeys() }.apply {
                setTextColor(Color.WHITE)
                setPadding(dp(20), dp(8), dp(20), dp(8))
            })
        })
        gap(12)
        rows = column()
        addView(rows)
        gap(18)
        addView(button("すべてのキー割り当てを初期値に戻す") {
            AlertDialog.Builder(this@MappingActivity)
                .setTitle("すべてのキー割り当てを初期値に戻しますか？")
                .setMessage("追加・変更した割り当てはすべて削除されます。")
                .setNegativeButton("キャンセル", null).setPositiveButton("初期値に戻す") { _, _ ->
                    bindings.reset()
                    save()
                }.show()
        }.apply { setTextColor(getColor(R.color.danger)) })
        render()
    }

    private fun render() {
        layerTitle.text = layer.title
        rows.removeAllViews()
        if (layer == Layer.CHANGES) {
            rows.background = box(surface)
            for ((keys, output) in bindings.base) addRow(keys, output, false)
            for ((keys, output) in bindings.japaneseSym) addRow(keys, output, true)
            if (rows.childCount == 0) rows.addView(label("変更はありません。初期配列を使用中です。", 14, color = muted).apply {
                setPadding(dp(18), dp(20), dp(18), dp(20))
            })
            return
        }
        rows.background = null
        val changes = bindings.forMode(layer.japanese)
        val defaults = inputMappings(emptyMap(), true, layer.japanese, store.pickerEnabled)
        rows.addView(board { key ->
            val keys = layer.combo(key)
            val modeKey = key in Layout.modifiers
            val japanese = layer.japanese && KEYCODE_SYM in keys
            val output = changes[keys] ?: defaults[keys]
            keycap(key, key == layer.modifier, !modeKey && keys in changes,
                if (modeKey) null else TitanBoard.caption(output),
                if (modeKey) "配列を切り替え" else output?.let(Layout::describe) ?: "未割り当て") {
                if (modeKey) {
                    layer = layer.switchTo(key)
                    render()
                } else edit(keys, japanese)
            }
        })
        rows.gap(10)
        rows.addView(label("キーをタップして編集。修飾キーで配列を切り替えます。", 13, color = muted))
        rows.addView(line().apply {
            cell(label("·  未割り当て", 13, color = muted))
            cell(label("━  変更済み", 13, true, accent))
            addView(button("変更分を見る") { layer = Layer.CHANGES; render() }.apply {
                setPadding(dp(14), 0, dp(14), 0)
            })
        })
    }

    private fun board(makeKey: (Int) -> View): LinearLayout = column().apply {
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR)
        setPadding(dp(4), dp(5), dp(4), dp(5))
        background = box(getColor(R.color.divider), 16)
        for (codes in TitanBoard.rows) {
            addView(line().apply {
                for (key in codes) {
                    val view = if (key in Layout.names) makeKey(key) else
                        label(TitanBoard.label(key), 19, color = muted).apply {
                            alpha = .52f
                            gravity = android.view.Gravity.CENTER
                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        }
                    val weight = if (key == KEYCODE_SPACE) 2.6f else 1f
                    addView(view, LinearLayout.LayoutParams(0, -1, weight).apply {
                        setMargins(dp(2), dp(3), dp(2), dp(3))
                    })
                }
            }, -1, dp(if (codes.size == 10) 72 else 63))
        }
    }

    private fun keycap(key: Int, selected: Boolean, changed: Boolean = false,
                       caption: String? = null, detail: String = "", click: () -> Unit) = column().apply {
        val title = TitanBoard.label(key)
        val foreground = if (selected) Color.WHITE else ink
        val legend = Layout.symLegend(setOf(KEYCODE_SYM, key))
        val named = Layout.names.getValue(key)
        contentDescription = listOfNotNull(named, legend?.let { "刻印 $it" }, detail.takeIf { it.isNotEmpty() },
            if (changed) "変更済み" else null).joinToString("、")
        isSelected = selected
        gravity = android.view.Gravity.CENTER
        elevation = dp(1).toFloat()
        touch(if (selected) brand else if (changed) tint else surface, 9, click)
        setPadding(dp(3), dp(1), dp(3), dp(1))

        fun keyText(text: String, size: Int, color: Int) = label(text, size, true, color).apply {
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 0)
            isSingleLine = true
            setHorizontallyScrolling(false)
            includeFontPadding = false
            ellipsize = android.text.TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(9, size, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        if (legend != null) {
            addView(line().apply {
                cell(keyText(title, 14, foreground))
                cell(keyText(legend.toString(), 12, if (selected) Color.WHITE else muted))
            }, -1, dp(24))
        } else {
            addView(keyText(title, if (title.length == 1) 19 else 14, foreground), -1,
                dp(if (caption == null) 34 else 23))
        }
        if (caption != null) {
            val color = if (caption == "·") muted else accent
            addView(keyText(caption, 21, color), -1, dp(29))
        }
        if (changed) addView(View(context).apply { background = box(accent, 2) }, dp(13), dp(3))
    }

    private fun scope(keys: Combo, japanese: Boolean): String = when {
        KEYCODE_SYM !in keys -> ""
        japanese -> "（日本語）"
        else -> "（英数）"
    }

    private fun addRow(keys: Combo, output: Output, japanese: Boolean) {
        rows.divider()
        rows.addView(line().apply {
            minimumHeight = dp(54)
            setPadding(dp(10), dp(4), dp(12), dp(4))
            cell(label(Layout.label(keys) + scope(keys, japanese), 15, true))
            val action = (output as? Output.Key)?.let { Layout.actions[it.code] }
            addView(label(action ?: Layout.describe(output), if (action == null) 18 else 14, true, accent).apply {
                maxWidth = dp(135)
                minWidth = dp(56)
                gravity = android.view.Gravity.CENTER
            })
            addView(icon(R.drawable.ic_right), dp(18), dp(18))
            touch { edit(keys, japanese) }
        })
    }

    private fun save() {
        store.save(bindings)
        render()
        currentFocus?.clearFocus()
        Toast.makeText(this, "保存しました", Toast.LENGTH_SHORT).show()
    }

    private fun pickKeys() {
        val keys = linkedSetOf<Int>()
        val panel = column().apply { setPadding(dp(12), 0, dp(12), 0) }
        val summary = label("1〜3個のキーを選択", 17, true)
        panel.addView(summary)
        val keyViews = mutableMapOf<Int, View>()
        panel.addView(board { key ->
            keycap(key, false) {
                if (!keys.remove(key) && keys.size < 3) keys.add(key)
                val view = keyViews.getValue(key)
                view.isSelected = key in keys
                view.background = box(if (view.isSelected) tint else surface, 9).apply {
                    if (view.isSelected) setStroke(dp(2), accent)
                }
                summary.text = Layout.label(keys).ifEmpty { "1〜3個のキーを選択" }
            }.also { keyViews[key] = it }
        })
        panel.addView(label("Shift + Sym など端末が優先する操作があります。", 13, color = muted))
        val dialog = AlertDialog.Builder(this).setTitle("入力するキー")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("キャンセル", null).setPositiveButton("次へ", null).show()
        dialog.window?.setLayout(resources.displayMetrics.widthPixels, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (keys.isNotEmpty()) {
                dialog.dismiss()
                if (KEYCODE_SYM in keys) {
                    AlertDialog.Builder(this).setTitle("適用する入力モード")
                        .setItems(arrayOf("英数", "日本語")) { _, index ->
                            edit(keys.toSet(), index == 1, adding = true)
                        }.show()
                } else edit(keys.toSet(), adding = true)
            } else summary.text = "キーを1個以上選んでください"
        }
    }

    private fun edit(keys: Combo, japanese: Boolean = false, adding: Boolean = false) {
        val changes = if (japanese) bindings.japaneseSym else bindings.base
        val initial = inputMappings(emptyMap(), true, japanese, store.pickerEnabled)[keys]
        val previous = changes[keys] ?: initial
        val panel = column().apply { setPadding(dp(14), 0, dp(14), 0) }
        val fallback = if (Layout.FN in keys || KEYCODE_SYM in keys) "何もしない" else "端末の動作に従う"
        val defaultLabel = label("初期値   " + (initial?.let(Layout::describe) ?: fallback), 13, color = muted)
        val mode = Spinner(this)
        mode.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("文字を入力") + Layout.actions.values.map { "キー操作   $it" })
        val input = EditText(this).apply {
            hint = "文字・記号を入力"
            isSingleLine = true
            setText((previous as? Output.Text)?.value.orEmpty())
            selectAll()
        }
        val symbols = column()
        val palette = (Layout.englishSymbols.values + Layout.japaneseSymbols.values)
            .filterIsInstance<Output.Text>().map { it.value }.distinct()
        for (group in palette.chunked(6)) {
            symbols.addView(line().apply {
                group.forEach { symbol ->
                    addView(button(symbol, getColor(R.color.canvas)) { input.setText(symbol); input.selectAll() }.apply {
                        textSize = 19f
                    }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
                }
            })
        }
        mode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                input.visibility = if (position == 0) View.VISIBLE else View.GONE
                symbols.visibility = input.visibility
            }
        }
        if (previous is Output.Key) mode.setSelection(Layout.actions.keys.indexOf(previous.code) + 1)
        if (initial is Output.Text && initial.value.length == 1) {
            panel.addView(line().apply {
                addView(mode, LinearLayout.LayoutParams(0, dp(48), 1f))
                addView(defaultLabel)
            })
        } else {
            panel.addView(defaultLabel)
            panel.addView(mode, -1, dp(48))
        }
        panel.addView(input)
        panel.addView(symbols)
        val builder = AlertDialog.Builder(this).setTitle(Layout.label(keys) + scope(keys, japanese))
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("キャンセル", null).setPositiveButton("保存", null)
        if (keys in changes) builder.setNeutralButton(if (initial == null) "削除" else "初期値") { _, _ ->
            changes.remove(keys)
            save()
        }
        val dialog = builder.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val position = mode.selectedItemPosition
            if (position == 0 && input.text.isEmpty()) {
                input.error = "入力する文字を指定してください"
            } else {
                val output = if (position == 0) Output.Text(input.text.toString())
                    else Output.Key(Layout.actions.keys.elementAt(position - 1))
                if (output == initial) changes.remove(keys) else changes[keys] = output
                dialog.dismiss()
                if (adding && keys in changes) layer = Layer.CHANGES
                save()
            }
        }
    }
}
