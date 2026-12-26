package dev.titanime.ime

import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.KeyEvent.*
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import dev.titanime.mozc.Frame
import dev.titanime.mozc.MozcEngine
import java.util.concurrent.Executors

class TitanIme : InputMethodService() {
    private var chords: Chords? = null
    private val store by lazy { MappingStore(this) }
    private var bindings = Bindings()

    private fun mappings(allowed: Boolean) =
        inputMappings(bindings.forMode(japanese), allowed, japanese, store.pickerEnabled)

    private val onLayoutChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        field?.let {
            bindings = store.load()
            chords?.remap(mappings(it.allowed))
        }
    }

    override fun onCreate() {
        super.onCreate()
        store.observe(onLayoutChanged)
    }

    private val originals = mutableMapOf<Int, KeyEvent>()
    private val intercepted = mutableSetOf<Int>()
    private var device: Int? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var field: Field? = null
    private var japanese = false
    private val preferences by lazy { getSharedPreferences("input_mode", MODE_PRIVATE) }
    private var strip: CandidateBar? = null
    private var currentFrame: Frame? = null
    private val choices by lazy { ChoiceStore(applicationContext) }
    private val composing get() = currentFrame != null
    private var message: Toast? = null

    private inner class Field(val allowed: Boolean, val learn: Boolean) {
        // session and input are confined to the worker. pending is main-thread only.
        var pending = 0
        var session: MozcEngine.Session? = null
        var input: JapaneseInput? = null
        @Volatile var retired = false

        fun engine(): JapaneseInput = input ?: MozcEngine.open(applicationContext).let {
            session = it
            JapaneseInput(it::letter, it::press, { reading ->
                if (learn) choices.lookup(reading) else null
            }, it::highlightCandidate).also { router -> input = router }
        }

        fun close() {
            retired = true
            worker.execute { runCatching { session?.close() } }
        }
    }

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return field != null
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onCreateInputView(): android.view.View = CandidateBar(this).also {
        it.choose = ::choose
        strip = it
        it.mode(japanese)
        it.render(currentFrame)
    }

    private fun candidates(frame: Frame?) {
        currentFrame = frame?.takeIf { it.preedit.isNotEmpty() }
        strip?.render(currentFrame)
        if (composing && !isInputViewShown) requestShowSelf(0)
    }

    private fun choose(frame: Frame, id: Int) {
        val target = field ?: return
        if (!japanese || currentFrame !== frame || target.pending != 0) return
        enqueue(target) {
            target.engine().choose(id, checkNotNull(target.session)::submitCandidate)
        }
    }

    private fun modeIcon() {
        strip?.mode(japanese)
        showStatusIcon(if (japanese) R.drawable.mode_japanese else R.drawable.mode_english)
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        startField(attribute)
    }

    private fun startField(attribute: EditorInfo) {
        retire()
        if (attribute.inputType == InputType.TYPE_NULL) return
        val allowed = allowsJapanese(attribute.inputType)
        val target = Field(allowed, allowsLearning(attribute.inputType, attribute.imeOptions))
        field = target
        main.post { if (field === target) requestShowSelf(0) }
        japanese = allowed && preferences.getBoolean("japanese", false)
        modeIcon()
        bindings = store.load()
        chords = Chords(mappings(allowed), Layout.modifiers, ::emit, ::replay)
    }

    private fun announce(text: String) {
        message?.cancel()
        message = Toast.makeText(this, text, Toast.LENGTH_SHORT).also { it.show() }
    }

    private fun emit(output: Output) {
        val target = field ?: return
        if (output is Output.Key && output.code == Layout.NONE) return
        val toggle = output is Output.Key && output.code == KEYCODE_LANGUAGE_SWITCH
        if (toggle) {
            if (!target.allowed) return
            japanese = !japanese
            chords?.remap(mappings(target.allowed))
            preferences.edit().putBoolean("japanese", japanese).apply()
            modeIcon()
        }
        val inJapanese = japanese
        if (!inJapanese && !toggle && target.pending == 0) {
            direct(output)
            return
        }
        enqueue(target) {
            when {
                toggle && inJapanese -> { target.engine(); null }
                toggle -> target.input?.finish()
                inJapanese -> target.engine().accept(output)
                else -> Edit(Frame(""), output)
            }
        }
    }

    // Keep touch, physical keys and switches in order, even during cold start.
    private fun enqueue(target: Field, operation: () -> Edit?) {
        target.pending++
        worker.execute {
            if (target.retired) return@execute
            val result = runCatching(operation)
            main.post {
                if (field !== target) return@post
                target.pending--
                result.onSuccess { edit -> if (edit != null) applyEdit(edit) }
                    .onFailure {
                        currentInputConnection?.finishComposingText()
                        currentInputEditorInfo?.let(::startField) ?: retire()
                        japanese = false
                        chords?.remap(mappings(target.allowed))
                        modeIcon()
                        announce("日本語変換を開始できません。英数に戻しました")
                    }
            }
        }
    }

    private fun applyEdit(edit: Edit) {
        val connection = currentInputConnection ?: return
        val frame = edit.frame
        connection.beginBatchEdit()
        try {
            if (frame.committed.isNotEmpty() && connection.commitText(frame.committed, 1) &&
                field?.learn == true) {
                edit.choice?.let { choices.remember(it) }
            }
            if (frame.preedit.isNotEmpty()) connection.setComposingText(frame.preedit, 1)
            else if (composing && frame.committed.isEmpty()) connection.commitText("", 1)
            edit.forward?.let(::direct)
        } finally {
            connection.endBatchEdit()
        }
        candidates(frame)
    }

    private fun direct(output: Output) {
        when (output) {
            is Output.Text -> currentInputConnection?.commitText(output.value, 1)
            is Output.Key -> {
                val action = when (output.code) {
                    Layout.SELECT_ALL -> android.R.id.selectAll
                    KEYCODE_COPY -> android.R.id.copy
                    KEYCODE_CUT -> android.R.id.cut
                    KEYCODE_PASTE -> android.R.id.paste
                    Layout.UNDO -> android.R.id.undo
                    Layout.REDO -> android.R.id.redo
                    else -> null
                }
                if (action != null) currentInputConnection?.performContextMenuAction(action)
                else sendDownUpKeyEvents(output.code)
            }
        }
    }

    private fun replay(code: Int) {
        val event = originals[code] ?: return
        if (japanese) return emit(Output.Key(code))
        val connection = currentInputConnection ?: return
        connection.sendKeyEvent(event)
        connection.sendKeyEvent(KeyEvent.changeAction(event, KeyEvent.ACTION_UP))
    }

    private fun clearKeys() {
        chords?.reset()
        originals.clear()
        intercepted.clear()
        device = null
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (!composing || candidatesEnd < 0 || newSelStart == candidatesEnd && newSelEnd == candidatesEnd) return
        // The editor moved the caret. Leave the displayed text in place and
        // discard the old native session before composing at the new position.
        val previous = field ?: return
        previous.close()
        field = Field(previous.allowed, previous.learn)
        currentInputConnection?.finishComposingText()
        candidates(null)
    }

    private fun retire() {
        clearKeys()
        if (field != null) {
            hideStatusIcon()
            main.post { if (field == null && isInputViewShown) requestHideSelf(0) }
        }
        field?.close()
        field = null
        chords = null
        japanese = false
        candidates(null)
    }

    override fun onFinishInput() {
        retire()
        super.onFinishInput()
    }

    override fun onUnbindInput() {
        retire()
        super.onUnbindInput()
    }

    override fun onDestroy() {
        store.stopObserving(onLayoutChanged)
        retire()
        worker.shutdown()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val state = chords ?: return false
        if (event.deviceId != device) {
            clearKeys()
            device = event.deviceId
        }
        if (event.isCtrlPressed || event.isMetaPressed || event.isCapsLockOn) {
            clearKeys()
            return false
        }
        val key = Chords.logicalKey(keyCode)
        if (key in Layout.names) {
            if (event.repeatCount == 0) originals[key] = KeyEvent(event)
            if (state.down(key, event.repeatCount > 0, event.metaState)) return true
        }
        if ((japanese || (field?.pending ?: 0) > 0) && keyCode in Layout.actions && keyCode != KEYCODE_LANGUAGE_SWITCH) {
            intercepted.add(keyCode)
            emit(Output.Key(keyCode))
            return true
        }
        return false
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (device != event.deviceId) return false
        if (event.isCanceled) {
            clearKeys()
            return false
        }
        val key = Chords.logicalKey(keyCode)
        val handled = chords?.up(key) == true
        originals.remove(key)
        return intercepted.remove(keyCode) || handled
    }
}
