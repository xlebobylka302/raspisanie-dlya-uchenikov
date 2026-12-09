package com.example.raspisanie

import android.app.Activity
import android.content.res.ColorStateList
import android.net.Uri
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
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.util.ArrayDeque

class SyncActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var takeButton: Button
    private val diary by lazy { intent.getBooleanExtra("diary", false) }
    private var diaryScan: DiaryScan? = null

    private data class DiaryPage(val week: String, val rows: List<JSONObject>)

    private class DiaryScan(val startUrl: String) {
        val queue = ArrayDeque<String>().apply { add(startUrl) }
        val visited = mutableSetOf<String>()
        val pages = linkedMapOf<String, DiaryPage>()
        var currentUrl: String? = null
        var invalidPages = 0
        var truncated = false
    }

    private companion object {
        const val MAX_DIARY_PAGES = 80
    }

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

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                val scan = diaryScan ?: return
                if (view === web && url.withoutFragment() == scan.currentUrl?.withoutFragment()) {
                    readDiaryPage(scan, url)
                }
            }
        }
        val colors = palette(this)
        window.statusBarColor = colors.bg
        window.navigationBarColor = colors.bg
        takeButton = Button(this).apply {
            text = if (diary) "Синхронизировать дневник" else "Взять расписание с этой страницы"
            transformationMethod = null
            textSize = 15f
            setTextColor(readable(colors.accent))
            round(colors.accent, 16)
            setOnClickListener { if (diary) readDiary() else read() }
        }
        val box = column()
        box.setBackgroundColor(colors.bg)
        box.addView(takeButton, LinearLayout.LayoutParams(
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
        val url = web.url?.withoutFragment()
        if (url == null || !isDiaryUrl(url, url)) {
            Toast.makeText(this, "Откройте вкладку «Дневник» и дождитесь её загрузки",
                Toast.LENGTH_LONG).show()
            return
        }
        settings(this).edit().putString("diaryUrl", url).apply()
        diaryScan = DiaryScan(url)
        takeButton.isEnabled = false
        takeButton.text = "Ищу недели дневника…"
        loadNextDiaryPage(diaryScan!!)
    }

    private fun loadNextDiaryPage(scan: DiaryScan) {
        if (diaryScan !== scan) return
        while (scan.queue.isNotEmpty()) {
            val next = scan.queue.removeFirst().withoutFragment()
            if (!isDiaryUrl(next, scan.startUrl) || next in scan.visited) continue
            if (scan.visited.size >= MAX_DIARY_PAGES) {
                scan.truncated = true
                scan.queue.clear()
                break
            }
            scan.visited.add(next)
            scan.currentUrl = next
            if (web.url?.withoutFragment() == next) readDiaryPage(scan, next)
            else web.loadUrl(next)
            return
        }
        finishDiaryScan(scan)
    }

    private fun readDiaryPage(scan: DiaryScan, url: String) {
        val script = assets.open("diary.js").bufferedReader().use { it.readText() }
        web.evaluateJavascript(script) { result ->
            if (diaryScan !== scan || scan.currentUrl?.withoutFragment() != url.withoutFragment()) return@evaluateJavascript
            val page = if (result != null && result.startsWith("{")) {
                try {
                    JSONObject(result)
                } catch (_: JSONException) {
                    scan.invalidPages++
                    loadNextDiaryPage(scan)
                    return@evaluateJavascript
                }
            } else null
            val week = page?.optString("week").orEmpty()
            val rows = page?.optJSONArray("rows")
            if (week.isEmpty() || rows == null || rows.length() == 0) {
                scan.invalidPages++
                loadNextDiaryPage(scan)
                return@evaluateJavascript
            }

            val parsedRows = (0 until rows.length()).map { rows.getJSONObject(it) }
            scan.pages.putIfAbsent(week, DiaryPage(week, parsedRows))
            val links = page.optJSONArray("links") ?: JSONArray()
            for (i in 0 until links.length()) {
                val candidate = links.optString(i).withoutFragment()
                if (isDiaryUrl(candidate, scan.startUrl) &&
                    candidate !in scan.visited && !scan.queue.contains(candidate)) {
                    scan.queue.addLast(candidate)
                }
            }
            loadNextDiaryPage(scan)
        }
    }

    private fun finishDiaryScan(scan: DiaryScan) {
        if (diaryScan !== scan) return
        diaryScan = null
        takeButton.isEnabled = true
        takeButton.text = "Синхронизировать дневник"
        if (web.url?.withoutFragment() != scan.startUrl) web.loadUrl(scan.startUrl)

        if (scan.pages.isEmpty()) {
            Toast.makeText(this,
                "Не удалось прочитать дневник. Проверьте вход и откройте нужную неделю.",
                Toast.LENGTH_LONG).show()
            return
        }

        val pages = scan.pages.values.sortedBy { diaryMonday(it.week) ?: LocalDate.MAX }
        val updates = linkedMapOf<String, Pair<String, List<Int>>>()
        pages.forEach { page ->
            page.rows.forEach { row ->
                val marks = row.optString("mark").split(Regex("[^0-9]+"))
                    .mapNotNull { it.toIntOrNull() }.filter { it in 1..10 }
                val key = "${page.week}|${row.getInt("day")}|${row.getInt("number")}"
                updates[key] = row.getString("title") to marks
            }
        }
        val gradeCount = updates.values.sumOf { it.second.size }
        val homeworkCount = pages.sumOf { page ->
            page.rows.count { it.optString("homework").isNotBlank() }
        }
        val weekNames = pages.map { it.week }
        val shownWeeks = weekNames.take(8).joinToString("\n")
        val remaining = weekNames.size - minOf(weekNames.size, 8)
        val details = buildString {
            append("Найдено недель: ${pages.size}\n")
            append("Оценок: $gradeCount · заданий: $homeworkCount\n\n")
            append(shownWeeks)
            if (remaining > 0) append("\n…и ещё $remaining")
            if (scan.invalidPages > 0) {
                append("\n\nНе удалось прочитать страниц: ${scan.invalidPages}.")
            }
            if (pages.size == 1) {
                append("\n\nНайдена только эта неделя. Если в дневнике есть другие, проверьте, что открыта страница дневника с навигацией по неделям.")
            }
            if (scan.truncated) append("\n\nПроверено максимум $MAX_DIARY_PAGES страниц.")
            append("\n\nПодтвердите обновление оценок и ДЗ из дневника.")
        }
        sheet("Проверить синхронизацию", details) { dialog ->
            action("Сохранить найденное") {
                dialog.dismiss()
                Store.syncGrades(this@SyncActivity, updates)
                val taskCount = pages.sumOf { page ->
                    val monday = diaryMonday(page.week) ?: return@sumOf 0
                    applyHomework(monday, page.rows)
                }
                Toast.makeText(this@SyncActivity,
                    "Синхронизировано недель: ${pages.size}, оценок: $gradeCount, уроков с ДЗ: $taskCount",
                    Toast.LENGTH_LONG).show()
            }
            action("Отмена", false) { dialog.dismiss() }
        }
    }

    private fun isDiaryUrl(candidate: String, startUrl: String): Boolean {
        val uri = Uri.parse(candidate)
        val start = Uri.parse(startUrl)
        return uri.scheme == "https" && uri.host == start.host &&
            uri.host.orEmpty().endsWith(".schools.by") &&
            uri.path.orEmpty().startsWith("/pupil/")
    }

    private fun String.withoutFragment() = substringBefore('#')

    override fun onBackPressed() {
        if (diaryScan != null) {
            val scan = diaryScan
            diaryScan = null
            takeButton.isEnabled = true
            takeButton.text = "Синхронизировать дневник"
            if (scan != null && web.url?.withoutFragment() != scan.startUrl) web.loadUrl(scan.startUrl)
        } else if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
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
