package dev.titanime.ime

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import dev.titanime.mozc.Frame

internal class CandidateBar(context: Context) : LinearLayout(context) {
    var choose: (Frame, Int) -> Unit = { _, _ -> }
    private fun dp(size: Int) = (size * resources.displayMetrics.density + 0.5f).toInt()
    private val badge = TextView(context)
    private val idle = TextView(context)
    private val scroll = HorizontalScrollView(context)
    private val row = LinearLayout(context)
    private var shown: Frame? = null
    private var centerSelection = false

    init {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(0xff19191b.toInt())
        badge.gravity = Gravity.CENTER
        badge.textSize = 18f
        badge.typeface = Typeface.DEFAULT_BOLD
        badge.setTextColor(0xffffffff.toInt())
        badge.background = GradientDrawable().apply {
            cornerRadius = dp(9).toFloat()
            setColor(0xff414145.toInt())
        }
        addView(badge, LayoutParams(dp(38), dp(34)).apply { setMargins(dp(8), 0, dp(8), 0) })
        idle.textSize = 15f
        idle.setTextColor(0xffccccd0.toInt())
        idle.setPadding(dp(6), 0, 0, 0)
        addView(idle)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.isFocusable = false
        scroll.addView(row, android.widget.FrameLayout.LayoutParams(-2, -1))
        addView(scroll, LayoutParams(0, dp(48), 1f))
    }

    fun mode(japanese: Boolean) {
        badge.text = if (japanese) "あ" else "A"
        idle.text = if (japanese) "日本語" else "英数"
        badge.contentDescription = idle.text
    }

    fun render(frame: Frame?) {
        if (shown === frame) return
        shown = frame
        idle.visibility = if (frame == null) VISIBLE else GONE
        val size = frame?.candidates?.size?.coerceAtLeast(1) ?: 0
        if (row.childCount > size) row.removeViews(size, row.childCount - size)
        if (frame == null) return
        for (position in 0 until size) {
            val cell = row.getChildAt(position) as? TextView ?: addCell()
            val item = frame.candidates.getOrNull(position)
            val active = item != null && item.index == frame.selected
            cell.text = item?.value ?: frame.preedit
            cell.isSelected = active
            cell.setTextColor(if (active) 0xff151517.toInt() else 0xffffffff.toInt())
            cell.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            cell.background = if (active) GradientDrawable().apply {
                cornerRadius = dp(9).toFloat()
                setColor(0xffe4e4e7.toInt())
            } else null
            cell.setOnClickListener(null)
            cell.isClickable = item != null
            if (item != null) cell.setOnClickListener { choose(frame, item.id) }
        }
        centerSelection = true
        requestLayout()
    }

    private fun addCell() = TextView(context).apply {
        isSingleLine = true
        gravity = Gravity.CENTER
        textSize = 18f
        minWidth = dp(48)
        setPadding(dp(14), 0, dp(14), 0)
        row.addView(this, LinearLayout.LayoutParams(-2, -1).apply {
            setMargins(dp(2), dp(4), dp(2), dp(4))
        })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (!centerSelection) return
        centerSelection = false
        val focus = (0 until row.childCount).firstOrNull { row.getChildAt(it).isSelected }
            ?.let(row::getChildAt)
        scroll.scrollTo(if (focus == null) 0 else focus.left - (scroll.width - focus.width) / 2, 0)
    }
}
