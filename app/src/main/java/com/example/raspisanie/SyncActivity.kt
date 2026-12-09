package com.example.raspisanie

import android.app.Activity
import android.content.res.ColorStateList
import android.widget.CheckBox
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

class SyncActivity : Activity() {
    private lateinit var web: WebView
    private val diary by lazy { intent.getBooleanExtra("diary", false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (palette(this).light) R.style.AppThemeLight else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        // открываем только schools.by по https
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host.orEmpty()
                return !(request.url.scheme == "https" &&
                    (host == "schools.by" || host.endsWith(".schools.by")))
            }
        }
        val colors = palette(this)
        window.statusBarColor = colors.bg
        window.navigationBarColor = colors.bg
        val take = Button(this).apply {
            text = if (diary) "Взять оценки и ДЗ за эту неделю" else "Взять расписание с этой страницы"
            transformationMethod = null
            textSize = 15f
            setTextColor(readable(colors.accent))
            round(colors.accent, 16)
            setOnClickListener { if (diary) readDiary() else read() }
        }
        val box = column()
        box.setBackgroundColor(colors.bg)
        box.addView(take, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { setMargins(dp(12), dp(8), dp(12), dp(8)) })
        box.addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(box)
        val school = settings(this).getString("school", "").orEmpty()
        if (school.isEmpty()) askSchool() else open(school)
    }

    private fun askSchool() {
        var opened = false
        val dialog = sheet("Ваша школа", "Начало адреса до .schools.by") { dialog ->
            val input = field("например, 90minsk",
                settings(this@SyncActivity).getString("school", "").orEmpty())
            action("Открыть сайт") {
                val school = input.text.toString().trim().lowercase()
                    .removePrefix("https://").substringBefore(".schools.by")
                if (school.matches(Regex("[a-z0-9-]+"))) {
                    settings(this@SyncActivity).edit().putString("school", school).apply()
                    open(school)
                    opened = true
                    dialog.dismiss()
                } else {
                    Toast.makeText(this@SyncActivity, "Проверьте адрес", Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.setOnDismissListener { if (!opened) finish() }
    }

    private fun open(school: String) {
        val home = "https://$school.schools.by/"
        // после первой синхронизации сразу открываем свой профиль
        val url = if (diary) settings(this).getString("diaryUrl", home) ?: home
            else home + "timetables/classes"
        web.loadUrl(url)
        if (diary && url == home) Toast.makeText(this,
            "Войдите, откройте свой профиль и вкладку «Дневник»", Toast.LENGTH_LONG).show()
    }

    private fun read() {
        val script = assets.open("parse.js").bufferedReader().use { it.readText() }
        web.evaluateJavascript(script) { result ->
            if (result == null || !result.startsWith("[") || result == "[]") {
                Toast.makeText(this, "На этой странице не нашлось расписания",
                    Toast.LENGTH_LONG).show()
            } else {
                chooseClass(JSONArray(result))
            }
        }
    }

    private fun readDiary() {
        val script = assets.open("diary.js").bufferedReader().use { it.readText() }
        web.evaluateJavascript(script) { result ->
            val page = if (result != null && result.startsWith("{")) JSONObject(result) else null
            val rows = page?.getJSONArray("rows")
            if (page == null || rows == null || rows.length() == 0 || page.getString("week").isEmpty()) {
                Toast.makeText(this, "Не вижу дневник. Дождитесь загрузки вкладки «Дневник»",
                    Toast.LENGTH_LONG).show()
            } else {
                web.url?.substringBefore('#')?.takeIf { "/pupil/" in it }?.let {
                    settings(this).edit().putString("diaryUrl", it).apply()
                }
                saveDiary(page.getString("week"), (0 until rows.length()).map { rows.getJSONObject(it) })
            }
        }
    }

    private fun saveDiary(week: String, rows: List<JSONObject>) {
        val updates = rows.associate { row ->
            val marks = row.getString("mark").split(Regex("[^0-9]+"))
                .mapNotNull { it.toIntOrNull() }.filter { it in 1..10 }
            "$week|${row.getInt("day")}|${row.getInt("number")}" to (row.getString("title") to marks)
        }
        sheet("Неделя $week",
            "Найдено оценок: ${updates.values.sumOf { it.second.size }}") { dialog ->
            action("Загрузить") {
                dialog.dismiss()
                Store.syncGrades(this@SyncActivity, updates)
                val monday = diaryMonday(week)
                val count = if (monday == null) 0 else applyHomework(monday, rows)
                Toast.makeText(this@SyncActivity,
                    "Оценки загружены, уроков с ДЗ: $count. Можно листать дальше", Toast.LENGTH_LONG).show()
            }
            action("Отмена", false) { dialog.dismiss() }
        }
    }

    // одинаковые предметы в один день сопоставляются по порядку
    private fun applyHomework(monday: LocalDate, rows: List<JSONObject>): Int {
        var count = 0
        (0L..5L).forEach { offset ->
            val date = monday.plusDays(offset)
            val used = mutableSetOf<JSONObject>()
            Store.forDate(this, date).forEach { lesson ->
                val row = rows.firstOrNull {
                    it !in used && it.getInt("day") == date.dayOfWeek.value &&
                        it.getString("title") in lesson.title.split(" / ")
                }
                if (row != null) {
                    used.add(row)
                    val task = row.getString("homework")
                    if (task.isNotEmpty()) count++
                    Store.setTask(this, date, lesson, task, lesson.done && lesson.homework == task)
                }
            }
        }
        return count
    }

    private fun chooseClass(tables: JSONArray) {
        val names = (0 until tables.length()).map {
            tables.getJSONObject(it).getString("name").ifEmpty { "Таблица ${it + 1}" }
        }
        sheet("Выберите класс") { dialog ->
            names.forEachIndexed { i, name ->
                option("", name) {
                    dialog.dismiss()
                    val a = tables.getJSONObject(i).getJSONArray("lessons")
                    chooseGroups((0 until a.length()).map { a.getJSONObject(it) })
                }
            }
        }
    }

    private fun key(o: JSONObject) =
        if (o.getString("group").isEmpty()) "" else "${o.getString("title")} (${o.getString("group")})"

    private fun chooseGroups(all: List<JSONObject>) {
        val groups = all.map { key(it) }.filter { it.isNotEmpty() }.distinct().sorted()
        val mine = mutableSetOf<String>()
        val title = if (groups.isEmpty()) "Заменить расписание?" else "Отметьте свои группы"
        sheet(title, "Нынешние уроки будут заменены, оценки останутся") { dialog ->
            groups.forEach { group ->
                addSpaced(CheckBox(this@SyncActivity).apply {
                    text = group
                    textSize = 16f
                    val colors = palette(this@SyncActivity)
                    setTextColor(colors.text)
                    buttonTintList = ColorStateList.valueOf(colors.accent)
                    round(colors.card)
                    setPadding(dp(8), dp(14), dp(12), dp(14))
                    setOnCheckedChangeListener { _, on -> if (on) mine.add(group) else mine.remove(group) }
                })
            }
            action("Заменить расписание") { dialog.dismiss(); save(all, mine) }
            action("Отмена", false) { dialog.dismiss() }
        }
    }

    private fun save(all: List<JSONObject>, mine: Set<String>) {
        val old = Store.load(this)
        val lessons = all.filter { key(it).isEmpty() || key(it) in mine }
            .groupBy { it.getInt("day") to it.getInt("start") }
            .map { (slot, items) ->
                val title = items.map { it.getString("title") }.distinct().joinToString(" / ")
                // кабинет и ДЗ сохраняем, если урок остался на том же месте
                val same = old.firstOrNull {
                    it.day == slot.first && it.start == slot.second && it.title == title
                }
                Lesson(slot.first, slot.second, items[0].getInt("end"), title, same?.room ?: "")
            }
        Store.save(this, lessons)
        Toast.makeText(this, "Расписание загружено", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onPause() {
        // сохраняем cookies, чтобы не входить заново
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
