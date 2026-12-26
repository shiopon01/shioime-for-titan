package dev.titanime.ime

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

/** Shared view styles for the settings screens. Sizes other than text are in dp. */
abstract class SettingsPage : Activity() {
    protected val ink get() = getColor(R.color.ink)
    protected val muted get() = getColor(R.color.muted)
    protected val accent get() = getColor(R.color.accent)
    protected val surface get() = getColor(R.color.surface)
    protected val tint get() = getColor(R.color.tint)
    protected val brand get() = getColor(R.color.shio_background)

    protected fun dp(n: Int) = (resources.displayMetrics.density * n + .5f).toInt()
    protected fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    protected fun line() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    protected fun LinearLayout.cell(view: View) {
        addView(view, LinearLayout.LayoutParams(0, -2, 1f))
    }
    protected fun LinearLayout.gap(size: Int) = addView(Space(context), 1, dp(size))
    protected fun box(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    protected fun View.touch(color: Int = Color.TRANSPARENT, radius: Int = 12, action: () -> Unit) {
        background = RippleDrawable(ColorStateList.valueOf((ink and 0xffffff) or 0x20000000),
            box(color, radius), box(Color.WHITE, radius))
        isFocusable = true
        setOnClickListener { action() }
    }
    protected fun label(value: String, size: Int = 15, bold: Boolean = false, color: Int = ink) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

    protected fun button(title: String, fill: Int = surface, click: () -> Unit) = Button(this).apply {
        text = title
        textSize = 15f
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        minimumHeight = dp(48)
        minHeight = dp(48)
        setTextColor(accent)
        stateListAnimator = null
        setPadding(dp(4), dp(6), dp(4), dp(6))
        touch(fill, 12, click)
    }

    protected fun icon(id: Int, color: Int = muted, padding: Int = 0) = ImageView(this).apply {
        setImageResource(id)
        setColorFilter(color)
        setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    protected fun group() = column().apply {
        background = box(surface, 18)
        clipToOutline = true
    }

    protected fun LinearLayout.divider(indent: Int = 16) {
        if (childCount == 0) return
        addView(View(context).apply { setBackgroundColor(getColor(R.color.divider)) },
            LinearLayout.LayoutParams(-1, dp(1)).apply { marginStart = dp(indent) })
    }

    protected fun LinearLayout.section(title: String) {
        gap(14)
        addView(label(title, 13, true, muted).apply { isAccessibilityHeading = true })
        gap(4)
    }

    protected fun LinearLayout.entry(image: Int, title: String, external: Boolean = false,
                                     action: () -> Unit) {
        divider(65)
        addView(line().apply {
            minimumHeight = dp(65)
            setPadding(dp(15), dp(8), dp(14), dp(8))
            addView(icon(image, accent, 8).apply { background = box(tint, 11) }, dp(38), dp(38))
            addView(Space(context), dp(7), 1)
            cell(label(title, 16, true))
            addView(icon(if (external) R.drawable.ic_out else R.drawable.ic_right), dp(20), dp(20))
            touch(action = action)
        })
    }

    protected fun screen(titleText: String? = null): LinearLayout {
        val root = column()
        root.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        if (titleText != null) {
            title = titleText
            root.addView(line().apply {
                setPadding(dp(6), dp(4), dp(16), dp(4))
                addView(icon(R.drawable.ic_back, ink, 12).apply {
                    contentDescription = "戻る"
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    touch { finish() }
                }, dp(48), dp(48))
                cell(label(titleText, 20, true).apply { isAccessibilityHeading = true })
            })
        }
        val body = column().apply {
            setPadding(dp(18), dp(if (titleText == null) 20 else 8), dp(18), dp(24))
            isFocusableInTouchMode = true
        }
        root.addView(ScrollView(this).apply { addView(body) }, -1, -1)
        setContentView(root)
        return body
    }
}
