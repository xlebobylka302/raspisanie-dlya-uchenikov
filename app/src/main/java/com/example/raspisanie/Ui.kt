package com.example.raspisanie

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun View.round(color: Int, radius: Int = 18) {
    background = GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.dp(radius).toFloat()
    }
}

fun Context.label(s: String, size: Float, color: Int) = TextView(this).apply {
    text = s
    textSize = size
    setTextColor(color)
    setPadding(0, dp(2), 0, dp(2))
}

fun Context.column(padding: Int = 0) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
}

fun LinearLayout.addSpaced(v: View) {
    val params = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    params.bottomMargin = context.dp(10)
    addView(v, params)
}

/** Узкий экран (меньше 360dp): уменьшаем подписи, чтобы всё помещалось. */
fun Context.compact() = resources.configuration.screenWidthDp < 360

/** Круглая цветная метка для палитры. */
fun Context.swatch(color: Int, selected: Boolean, ring: Int) = View(this).apply {
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(dp(if (selected) 3 else 1), if (selected) ring else 0x44808080)
    }
}

/** ScrollView, который не выше заданного размера (панель не вылезает за экран). */
class MaxHeightScroll(c: Context, private val maxHeight: Int) : ScrollView(c) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST))
    }
}
