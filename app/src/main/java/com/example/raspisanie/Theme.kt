package com.example.raspisanie

import android.content.Context
import android.graphics.Color

class Palette(
    val name: String, bg: String, card: String, accent: String, text: String,
    muted: String, now: String, val light: Boolean,
    val widgetBg: Int, val widgetRow: Int, val widgetNow: Int,
    val custom: Boolean = false
) {
    val bg = Color.parseColor(bg)
    val card = Color.parseColor(card)
    val accent = Color.parseColor(accent)
    val text = Color.parseColor(text)
    val muted = Color.parseColor(muted)
    val now = Color.parseColor(now)
}

val palettes = listOf(
    Palette("Тёмная", "#121019", "#1D1A29", "#7C5CFF", "#FFFFFF", "#9D98B3", "#32275C",
        false, R.drawable.w_bg_0, R.drawable.w_row_0, R.drawable.w_now_0),
    Palette("Светлая", "#F6F5FA", "#FFFFFF", "#6A4BE8", "#1B1826", "#6E6985", "#E4DDFF",
        true, R.drawable.w_bg_1, R.drawable.w_row_1, R.drawable.w_now_1),
    Palette("Розовая", "#FFF0F5", "#FFFFFF", "#D6336C", "#3B1524", "#8A5C6E", "#FFD6E5",
        true, R.drawable.w_bg_2, R.drawable.w_row_2, R.drawable.w_now_2),
    Palette("Океан", "#0B1B26", "#122A39", "#0E8C9E", "#FFFFFF", "#8FB0C0", "#12475A",
        false, R.drawable.w_bg_3, R.drawable.w_row_3, R.drawable.w_now_3),
    Palette("Лаванда", "#F3EFFF", "#FFFFFF", "#7048C9", "#261A45", "#746890", "#DFD2FF",
        true, R.drawable.w_bg_4, R.drawable.w_row_4, R.drawable.w_now_4),
    Palette("Мята", "#EDF9F4", "#FFFFFF", "#10795A", "#10302A", "#557A6E", "#CBF0E0",
        true, R.drawable.w_bg_5, R.drawable.w_row_5, R.drawable.w_now_5),
    Palette("Персик", "#FFF3EA", "#FFFFFF", "#C2521B", "#3D2214", "#8C6552", "#FFDDC7",
        true, R.drawable.w_bg_6, R.drawable.w_row_6, R.drawable.w_now_6),
    Palette("Небо", "#EEF6FF", "#FFFFFF", "#1D6FD1", "#10243B", "#566F8C", "#D2E7FF",
        true, R.drawable.w_bg_7, R.drawable.w_row_7, R.drawable.w_now_7),
    Palette("Закат", "#231327", "#35203A", "#D9485F", "#FFF1EC", "#C4A0AE", "#5C2A45",
        false, R.drawable.w_bg_8, R.drawable.w_row_8, R.drawable.w_now_8),
    Palette("Лес", "#101A13", "#1B2A20", "#3E8E52", "#F1FAF2", "#93AE99", "#274A31",
        false, R.drawable.w_bg_9, R.drawable.w_row_9, R.drawable.w_now_9),
    Palette("Чёрная AMOLED", "#000000", "#121212", "#3D6BE0", "#FFFFFF", "#9A9A9A", "#1B2A52",
        false, R.drawable.w_bg_10, R.drawable.w_row_10, R.drawable.w_now_10),
    Palette("Неон", "#0A0A14", "#16162A", "#B517B0", "#EFFFFF", "#7FD8E0", "#33124A",
        false, R.drawable.w_bg_11, R.drawable.w_row_11, R.drawable.w_now_11),
    Palette("Кофе", "#1C1410", "#2C211A", "#A8673C", "#FBF1E8", "#BBA393", "#4A3224",
        false, R.drawable.w_bg_12, R.drawable.w_row_12, R.drawable.w_now_12),
    Palette("Вишня", "#1F0B10", "#32141C", "#C22645", "#FFF0F2", "#C99AA3", "#571D2B",
        false, R.drawable.w_bg_13, R.drawable.w_row_13, R.drawable.w_now_13)
)

/** Готовые цвета для выбора акцента (коды остаются доступны в поле и ползунках). */
val accentSwatches = listOf(
    "#E5484D", "#FF6A3D", "#F59F00", "#F5C400", "#8DB600", "#3E8E52",
    "#10795A", "#0E8C9E", "#1D6FD1", "#3D6BE0", "#6A4BE8", "#7C5CFF",
    "#B517B0", "#D6336C", "#C22645", "#C2521B", "#A8673C", "#6B7280"
)

/** Готовые цвета для фона и карточек: тёмные и светлые. */
val surfaceSwatches = listOf(
    "#000000", "#0A0A14", "#101418", "#121019", "#0B1B26", "#101A13",
    "#1C1410", "#1F0B10", "#231327", "#1B2229", "#1D1A29", "#2C211A",
    "#FFFFFF", "#F6F5FA", "#F3EFFF", "#FFF0F5", "#FFF3EA", "#EEF6FF",
    "#EDF9F4", "#F4F1E8", "#E9EDF2", "#FFF8DC", "#E8F5E9", "#FDE8E8"
)

fun settings(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

const val CUSTOM = 100

fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

fun customColor(c: Context, key: String): Int = settings(c).getInt(
    "custom_$key", Color.parseColor(mapOf("bg" to "#101418", "card" to "#1B2229",
        "accent" to "#FF6A3D").getValue(key)))

private fun mix(a: Int, b: Int, share: Float) = Color.rgb(
    (Color.red(a) * (1 - share) + Color.red(b) * share).toInt(),
    (Color.green(a) * (1 - share) + Color.green(b) * share).toInt(),
    (Color.blue(a) * (1 - share) + Color.blue(b) * share).toInt())

private fun bright(color: Int) =
    Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114 > 150_000

/** Цвет текста, который читается на данном фоне. */
fun readable(background: Int) = if (bright(background)) Color.rgb(24, 24, 28) else Color.WHITE

private fun customPalette(c: Context): Palette {
    val bg = customColor(c, "bg")
    val card = customColor(c, "card")
    val accent = customColor(c, "accent")
    val text = readable(card)
    val light = bright(bg)
    val base = palettes[if (light) 1 else 0]
    return Palette("Своя", hex(bg), hex(card), hex(accent), hex(text),
        hex(mix(text, card, 0.35f)), hex(mix(card, accent, 0.3f)), light,
        base.widgetBg, base.widgetRow, base.widgetNow, true)
}

fun palette(c: Context): Palette {
    val index = settings(c).getInt("theme", 0)
    return if (index == CUSTOM) customPalette(c)
        else palettes[index.coerceIn(0, palettes.size - 1)]
}

fun isStudentLengthKey(c: Context) = if (isStudent(c)) "pairLength" else "length"

fun lessonLength(c: Context) =
    settings(c).getInt(isStudentLengthKey(c), if (isStudent(c)) 80 else 45)
