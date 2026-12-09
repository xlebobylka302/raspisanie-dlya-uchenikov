package com.example.raspisanie

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (palette(this).light) R.style.AppThemeLight else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        build()
    }

    private fun build() {
        val colors = palette(this)
        window.statusBarColor = colors.bg
        window.navigationBarColor = colors.bg
        window.decorView.systemUiVisibility =
            if (colors.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0
        val page = column(20)
        page.addView(label("‹  Назад", 16f, colors.muted).apply {
            minHeight = dp(48)
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { finish() }
        })
        page.addView(label("Настройки", 32f, colors.text))

        val student = isStudent(this)
        page.section("Оформление")
        page.row("Тема", colors.name) { chooseTheme() }
        page.row("Свои цвета", "Фон, карточки, акцент") { editColors() }

        page.section("Учёба")
        page.row("Режим", if (student) "Студент" else "Школьник") { chooseMode() }
        page.row("Длительность занятия", "${lessonLength(this)} мин") { chooseLength() }

        if (!student) {
            page.section("Schools.by")
            page.row("Оценки и домашнее задание", "") {
                startActivity(Intent(this, SyncActivity::class.java).putExtra("diary", true))
            }
            page.row("Расписание класса", "") {
                startActivity(Intent(this, SyncActivity::class.java))
            }
            page.row("Выйти из дневника", "") { logout() }
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(colors.bg)
            addView(page)
        })
    }

    private fun LinearLayout.section(name: String) {
        addView(label(name, 13f, palette(context).accent).apply {
            setPadding(0, dp(28), 0, dp(4))
        })
    }

    // плоские строки с тонким разделителем вместо отдельных карточек
    private fun LinearLayout.row(title: String, value: String, onClick: () -> Unit) {
        val colors = palette(context)
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setOnClickListener { onClick() }
        }
        line.addView(label(title, 16f, colors.text),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(label(value, 14f, colors.muted).apply { setPadding(dp(12), 0, 0, 0) })
        addView(line)
        addView(View(context).apply { setBackgroundColor(colors.muted); alpha = 0.2f },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
    }

    private fun changed() {
        ScheduleWidget.refresh(this)
        recreate()
    }

    private fun chooseTheme() {
        val chosen = settings(this).getInt("theme", 0)
        sheet("Тема") { dialog ->
            palettes.indices.chunked(4).forEach { indices ->
                val line = LinearLayout(this@SettingsActivity)
                (0 until 4).forEach { slot ->
                    val cell = column()
                    cell.gravity = Gravity.CENTER_HORIZONTAL
                    val i = indices.getOrNull(slot)
                    if (i != null) {
                        val theme = palettes[i]
                        val circle = View(this@SettingsActivity).apply {
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(theme.bg)
                                setStroke(dp(if (i == chosen) 6 else 3), theme.accent)
                            }
                        }
                        cell.addView(circle, LinearLayout.LayoutParams(dp(52), dp(52)))
                        cell.addView(label(theme.name, 12f, palette(this@SettingsActivity).text)
                            .apply { gravity = Gravity.CENTER })
                        cell.setOnClickListener {
                            settings(this@SettingsActivity).edit().putInt("theme", i).apply()
                            dialog.dismiss()
                            changed()
                        }
                    }
                    line.addView(cell, LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
                addSpaced(line)
            }
        }
    }

    private fun editColors() {
        sheet("Свои цвета", "Цвет текста подбирается сам") { dialog ->
            val ui = palette(this@SettingsActivity)
            listOf("bg" to "Фон", "card" to "Карточки", "accent" to "Акцент")
                .forEach { (key, name) ->
                    val color = customColor(this@SettingsActivity, key)
                    val line = LinearLayout(this@SettingsActivity).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(16), dp(8), dp(16), dp(8))
                        minimumHeight = dp(60)
                        round(ui.card, 14)
                        setOnClickListener { dialog.dismiss(); pickColor(key, name) }
                    }
                    line.addView(swatch(color, true, ui.text), LinearLayout.LayoutParams(dp(36), dp(36)))
                    line.addView(label(name, 16f, ui.text).apply { setPadding(dp(14), 0, 0, 0) },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    line.addView(label(hex(color), 14f, ui.muted))
                    addSpaced(line)
                }
            action("Применить") {
                settings(this@SettingsActivity).edit().putInt("theme", CUSTOM).apply()
                dialog.dismiss()
                changed()
            }
        }
    }

    private fun pickColor(key: String, name: String) {
        val hsv = FloatArray(3)
        Color.colorToHSV(customColor(this, key), hsv)
        sheet(name, "Выберите цвет в палитре или задайте код") { dialog ->
            val ui = palette(this@SettingsActivity)
            val preview = label("", 18f, Color.WHITE).apply {
                gravity = Gravity.CENTER
                minHeight = dp(72)
            }
            addSpaced(preview)

            val circles = mutableListOf<Pair<View, Int>>()
            lateinit var code: EditText
            lateinit var bars: List<SeekBar>
            var typing = false

            // обновляет предпросмотр, кружки, ползунки и (если нужно) поле с кодом
            fun refresh(updateCode: Boolean) {
                val color = Color.HSVToColor(hsv)
                preview.text = hex(color)
                preview.setTextColor(readable(color))
                preview.round(color, 12)
                circles.forEach { (view, tint) ->
                    view.background = swatch(tint, hex(tint) == hex(color), ui.text).background
                }
                typing = true
                bars.forEachIndexed { i, bar ->
                    bar.progress = Math.round(if (i == 0) hsv[0] else hsv[i] * 100)
                }
                if (updateCode) code.setText(hex(color))
                typing = false
            }

            addView(label("Палитра", 13f, ui.muted))
            val list = if (key == "accent") accentSwatches else surfaceSwatches
            val perRow = 6
            list.chunked(perRow).forEach { part ->
                val line = LinearLayout(this@SettingsActivity)
                (0 until perRow).forEach { slot ->
                    val cell = LinearLayout(this@SettingsActivity).apply { gravity = Gravity.CENTER }
                    part.getOrNull(slot)?.let { text ->
                        val swatchColor = Color.parseColor(text)
                        val circle = View(this@SettingsActivity)
                        circles += circle to swatchColor
                        cell.addView(circle, LinearLayout.LayoutParams(dp(40), dp(40)))
                        cell.setOnClickListener {
                            Color.colorToHSV(swatchColor, hsv)
                            refresh(true)
                        }
                    }
                    line.addView(cell, LinearLayout.LayoutParams(0, dp(52), 1f))
                }
                addView(line)
            }
            addSpaced(TextView(this@SettingsActivity))

            addView(label("Код цвета", 13f, ui.muted))
            code = field("#RRGGBB", hex(Color.HSVToColor(hsv)))
            addView(label("Точная настройка", 13f, ui.muted))
            bars = listOf("Оттенок" to 360, "Насыщенность" to 100, "Яркость" to 100)
                .mapIndexed { i, (title, max) ->
                    addView(label(title, 12f, ui.muted))
                    SeekBar(this@SettingsActivity).apply {
                        this.max = max
                        progressTintList = ColorStateList.valueOf(ui.accent)
                        thumbTintList = ColorStateList.valueOf(ui.accent)
                        minimumHeight = dp(44)
                    }.also { addSpaced(it) }
                }
            bars.forEachIndexed { i, bar ->
                bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, value: Int, fromUser: Boolean) {
                        if (!fromUser || typing) return
                        hsv[i] = if (i == 0) value.toFloat() else value / 100f
                        refresh(true)
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
            }
            // если ввести код вручную, палитра и ползунки подстраиваются сами
            code.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (typing) return
                    val typed = s.toString().trim()
                    if (typed.matches(Regex("#[0-9a-fA-F]{6}"))) {
                        Color.colorToHSV(Color.parseColor(typed), hsv)
                        refresh(false)
                    }
                }
            })
            refresh(false)

            action("Готово") {
                val typed = code.text.toString().trim()
                if (!typed.matches(Regex("#[0-9a-fA-F]{6}"))) {
                    Toast.makeText(this@SettingsActivity, "Формат цвета: #RRGGBB",
                        Toast.LENGTH_SHORT).show()
                } else {
                    settings(this@SettingsActivity).edit()
                        .putInt("custom_$key", Color.parseColor(typed)).apply()
                    dialog.dismiss()
                    editColors()
                }
            }
        }
    }

    private fun chooseMode() {
        val student = isStudent(this)
        sheet("Режим") { dialog ->
            listOf("pupil" to "Школьник", "student" to "Студент").forEach { (mode, name) ->
                option("", name, selected = (mode == "student") == student) {
                    settings(this@SettingsActivity).edit().putString("mode", mode).apply()
                    Store.migrate(this@SettingsActivity)
                    dialog.dismiss()
                    changed()
                }
            }
        }
    }

    private fun chooseLength() {
        val current = lessonLength(this)
        sheet("Длительность занятия", "Подставляется в новые") { dialog ->
            listOf(35, 40, 45, 60, 80, 90).forEach { value ->
                option("", "$value минут", selected = value == current) {
                    settings(this@SettingsActivity).edit()
                        .putInt(isStudentLengthKey(this@SettingsActivity), value).apply()
                    dialog.dismiss()
                    changed()
                }
            }
        }
    }

    private fun logout() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        settings(this).edit().remove("school").remove("diaryUrl").apply()
        Toast.makeText(this, "Вход забыт", Toast.LENGTH_SHORT).show()
    }
}
