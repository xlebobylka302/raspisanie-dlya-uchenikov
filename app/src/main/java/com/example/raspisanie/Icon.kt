package com.example.raspisanie

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color

/** Включает ярлык в цвет выбранной темы и выключает остальные. */
fun applyIcon(c: Context) {
    val theme = palette(c)
    // у своей темы берём значок с самым близким акцентом
    val chosen = palettes.indices.minByOrNull { i ->
        val a = palettes[i].accent
        val b = theme.accent
        val index = settings(c).getInt("theme", 0)
        if (index != CUSTOM) kotlin.math.abs(i - index.coerceIn(0, palettes.size - 1))
        else kotlin.math.abs(Color.red(a) - Color.red(b)) +
            kotlin.math.abs(Color.green(a) - Color.green(b)) +
            kotlin.math.abs(Color.blue(a) - Color.blue(b))
    } ?: 0
    val manager = c.packageManager
    fun set(i: Int, state: Int) {
        val name = ComponentName(c.packageName, "com.example.raspisanie.Icon$i")
        if (manager.getComponentEnabledSetting(name) != state) {
            manager.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP)
        }
    }
    // сначала включаем новый, чтобы приложение не пропадало из меню
    set(chosen, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
    palettes.indices.filter { it != chosen }
        .forEach { set(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
}
