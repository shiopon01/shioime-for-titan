package dev.titanime.mozc

import android.content.Context
import com.google.android.apps.inputmethod.libs.mozc.session.MozcJni
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.*
import org.mozc.android.inputmethod.japanese.protobuf.ProtoConfig.Config
import java.io.File
import java.io.Closeable

data class Candidate(val id: Int, val index: Int, val value: String)

data class Frame(
    val preedit: String,
    val committed: String = "",
    val candidates: List<Candidate> = emptyList(),
    val selected: Int? = null,
    val consumed: Boolean = true
)

enum class Special { SPACE, ENTER, BACKSPACE, ESCAPE, LEFT, RIGHT, UP, DOWN, F7 }

/** A single process-wide native handler. All calls belong on a worker thread. */
object MozcEngine {
    private var loaded = false

    private fun load(context: Context) {
        if (loaded) return
        System.loadLibrary("mozc")
        check(MozcJni.initialize())
        val root = context.noBackupFilesDir
        val profile = File(root, "profile")
        check(profile.isDirectory || profile.mkdirs())
        // Mozc mmaps a real file. Never replace its contents while the engine is live.
        val dictionary = File(root, "mozc.data")
        val revision = context.assets.open("mozc-revision").bufferedReader().use { it.readText().trim() }
        val marker = File(root, "dictionary-version")
        if (!dictionary.isFile || dictionary.length() == 0L || !marker.isFile || marker.readText() != revision) {
            val temp = File(root, "mozc.data.tmp")
            context.assets.open("mozc.data").use { source ->
                temp.outputStream().use { dest -> source.copyTo(dest) }
            }
            check(temp.length() > 0 && temp.renameTo(dictionary))
            marker.writeText(revision)
        }
        check(MozcJni.onPostLoad(profile.absolutePath, dictionary.absolutePath))
        loaded = true
    }

    private fun execute(input: Input.Builder): Output {
        val bytes = Command.newBuilder().setInput(input).build().toByteArray()
        val response = Command.parseFrom(MozcJni.evalCommand(bytes))
        check(response.hasOutput() && response.output.errorCode == Output.ErrorCode.SESSION_SUCCESS)
        return response.output
    }

    @Synchronized
    fun open(context: Context): Session {
        load(context)
        check(MozcJni.getDataVersion().isNotBlank())
        val config = Config.newBuilder()
            .setIncognitoMode(true)
            .setShiftKeyModeSwitch(Config.ShiftKeyModeSwitch.OFF)
            .setHistoryLearningLevel(Config.HistoryLearningLevel.NO_HISTORY)
            .setPreeditMethod(Config.PreeditMethod.ROMAN)
        execute(Input.newBuilder().setType(Input.CommandType.SET_CONFIG).setConfig(config))
        val id = execute(Input.newBuilder().setType(Input.CommandType.CREATE_SESSION)).id
        check(id != 0L)
        val session = Session(id)
        try {
            val activate = SessionCommand.newBuilder()
                .setType(SessionCommand.CommandType.TURN_ON_IME)
                .setCompositionMode(CompositionMode.HIRAGANA)
            execute(Input.newBuilder().setId(id).setType(Input.CommandType.SEND_COMMAND).setCommand(activate))
            return session
        } catch (error: Throwable) {
            session.close()
            throw error
        }
    }

    class Session internal constructor(private val id: Long) : Closeable {
        private var closed = false

        fun letter(char: Char): Frame = send(KeyEvent.newBuilder().setKeyCode(char.code))

        fun press(key: Special): Frame =
            send(KeyEvent.newBuilder().setSpecialKey(KeyEvent.SpecialKey.valueOf(key.name)))

        fun submitCandidate(id: Int) = candidateCommand(SessionCommand.CommandType.SUBMIT_CANDIDATE, id)

        fun highlightCandidate(id: Int) = candidateCommand(SessionCommand.CommandType.HIGHLIGHT_CANDIDATE, id)

        private fun candidateCommand(type: SessionCommand.CommandType, id: Int): Frame {
            val command = SessionCommand.newBuilder()
                .setType(type).setId(id)
            return dispatch(Input.newBuilder().setType(Input.CommandType.SEND_COMMAND).setCommand(command))
        }

        private fun send(key: KeyEvent.Builder): Frame =
            dispatch(Input.newBuilder().setType(Input.CommandType.SEND_KEY).setKey(key))

        private fun dispatch(input: Input.Builder): Frame = synchronized(MozcEngine) {
            check(!closed)
            val reply = execute(input.setId(id))
            val words = reply.allCandidateWords
            val window = reply.candidateWindow
            Frame(
                preedit = reply.preedit.segmentList.joinToString("") { it.value },
                committed = reply.result.value,
                candidates = words.candidatesList.map { Candidate(it.id, it.index, it.value) }
                    .ifEmpty { window.candidateList.map { Candidate(it.id, it.index, it.value) } },
                selected = when {
                    words.hasFocusedIndex() -> words.focusedIndex
                    window.hasFocusedIndex() -> window.focusedIndex
                    else -> null
                },
                consumed = reply.consumed
            )
        }

        override fun close() {
            synchronized(MozcEngine) {
                if (closed) return
                closed = true
                execute(Input.newBuilder().setType(Input.CommandType.DELETE_SESSION).setId(id))
            }
        }
    }
}
