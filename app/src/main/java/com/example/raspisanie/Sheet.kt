package com.example.raspisanie

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.WindowManager
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Панель, выезжающая снизу, в цветах выбранной темы. */
fun Activity.sheet(title: String, hint: String = "", build: LinearLayout.(Dialog) -> Unit): Dialog {
    val colors = palette(this)
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = column(20)
    val r = dp(28).toFloat()
    box.background = GradientDrawable().apply {
        setColor(colors.bg)
        cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
    }
    box.setPadding(dp(20), dp(10), dp(20), dp(24))
    // «ручка» сверху панели
    box.addView(View(this).apply { round(colors.muted, 3); alpha = 0.4f },
        LinearLayout.LayoutParams(dp(40), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(14)
        })
    box.addView(label(title, if (compact()) 20f else 22f, colors.text))
    if (hint.isNotEmpty()) box.addView(label(hint, 14f, colors.muted))
    box.addSpaced(TextView(this))
    box.build(dialog)
    val metrics = resources.displayMetrics
    dialog.setContentView(MaxHeightScroll(this, (metrics.heightPixels * 0.88).toInt()).apply {
        isVerticalScrollBarEnabled = false
        addView(box)
    })
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        // на планшетах панель не растягивается на весь экран
        setLayout(minOf(metrics.widthPixels, dp(560)), ViewGroup.LayoutParams.WRAP_CONTENT)
        setGravity(Gravity.BOTTOM)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    return dialog
}

fun LinearLayout.option(
    icon: String, title: String, subtitle: String = "",
    selected: Boolean = false, onClick: () -> Unit
) {
    val colors = palette(context)
    val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        minimumHeight = context.dp(60)
        round(if (selected) colors.now else colors.card)
        setOnClickListener { onClick() }
    }
    if (icon.isNotEmpty()) row.addView(context.label(icon, 20f, colors.text).apply { setPadding(0, 0, context.dp(14), 0) })
    val texts = context.column()
    texts.addView(context.label(title, 17f, colors.text))
    if (subtitle.isNotEmpty()) texts.addView(context.label(subtitle, 13f, colors.muted))
    row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    row.addView(context.label(if (selected) "✓" else "›", 20f, colors.muted))
    addSpaced(row)
}

fun LinearLayout.action(text: String, primary: Boolean = true, onClick: () -> Unit) {
    val colors = palette(context)
    val view = context.label(text, 16f, if (primary) readable(colors.accent) else colors.text).apply {
        gravity = Gravity.CENTER
        minHeight = context.dp(54)
        round(if (primary) colors.accent else colors.card)
        setOnClickListener { onClick() }
    }
    addSpaced(view)
}

fun LinearLayout.field(hint: String, value: String): EditText {
    val colors = palette(context)
    val input = EditText(context).apply {
        this.hint = hint
        setText(value)
        setSingleLine()
        setTextColor(colors.text)
        setHintTextColor(colors.muted)
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        round(colors.card)
        setPadding(context.dp(16), context.dp(14), context.dp(16), context.dp(14))
    }
    addSpaced(input)
    return input
}
