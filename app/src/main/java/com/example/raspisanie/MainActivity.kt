package com.example.raspisanie

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.widget.CheckBox
import android.graphics.Color
import android.view.Gravity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.view.View
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val days = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private val names = listOf("Понедельник", "Вторник", "Среда", "Четверг",
        "Пятница", "Суббота", "Воскресенье")
    private var shownLook = ""
    private fun look() = settings(this).all.filterKeys {
        it == "theme" || it == "mode" || it.startsWith("custom_")
    }.toSortedMap().toString()
    private var date: LocalDate = LocalDate.now()
    private var showingHomework = false
    private val short = DateTimeFormatter.ofPattern("d MMM", Locale("ru"))
    private val noun: String get() = if (isStudent(this)) "пару" else "урок"

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (palette(this).light) R.style.AppThemeLight else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("date")?.let { date = LocalDate.parse(it) }
        showingHomework = savedInstanceState?.getBoolean("showingHomework") ?: false
        setContentView(R.layout.activity_main)
        shownLook = look()
        val colors = palette(this)
        window.statusBarColor = colors.bg
        window.navigationBarColor = colors.bg
        findViewById<View>(R.id.screen).setBackgroundColor(colors.bg)
        findViewById<TextView>(R.id.date).setTextColor(colors.muted)
        findViewById<TextView>(R.id.heading).setTextColor(colors.text)
        findViewById<TextView>(R.id.timer).setTextColor(colors.accent)
        findViewById<Button>(R.id.add).apply {
            text = "+  Добавить $noun"
            setTextColor(readable(colors.accent))
            round(colors.accent)
            setOnClickListener { edit(null) }
        }
        findViewById<Button>(R.id.grades).apply {
            round(colors.card)
            setTextColor(colors.text)
            setOnClickListener { showGrades(nearestQuarter(date).number) }
        }
        findViewById<Button>(R.id.settings).apply {
            round(colors.card)
            setTextColor(colors.text)
            setOnClickListener {
                openingSync = true
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        if (settings(this).getString("mode", "").isNullOrEmpty()) chooseMode(true)
        else Store.migrate(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("date", date.toString())
        outState.putBoolean("showingHomework", showingHomework)
    }

    private val ticker = object : Runnable {
        override fun run() {
            render()
            findViewById<View>(R.id.screen).postDelayed(this, 30_000)
        }
    }

    override fun onResume() {
        super.onResume()
        openingSync = false
        // тему или режим могли сменить в настройках
        if (shownLook != look()) recreate()
        ticker.run()
        ScheduleWidget.refresh(this)
    }

    // ярлык меняем только при выходе из приложения: иначе некоторые телефоны его закрывают
    override fun onStop() {
        super.onStop()
        if (!openingSync && !isChangingConfigurations) applyIcon(this)
    }

    private var openingSync = false

    private fun openSync(diary: Boolean) {
        openingSync = true
        startActivity(Intent(this, SyncActivity::class.java).putExtra("diary", diary))
    }

    override fun onPause() {
        findViewById<View>(R.id.screen).removeCallbacks(ticker)
        super.onPause()
    }

    private fun chooseMode(first: Boolean) {
        val current = settings(this).getString("mode", "")
        val dialog = sheet("Кто вы?", "Режим можно сменить в настройках") { dialog ->
            listOf(Triple("pupil", "", "Школьник"), Triple("student", "", "Студент"))
                .forEach { (mode, icon, title) ->
                    val about = if (mode == "pupil") "Четверти, недели и schools.by"
                        else "Пары, чётные и нечётные недели"
                    option(icon, title, about, current == mode) {
                        settings(this@MainActivity).edit().putString("mode", mode).apply()
                        dialog.dismiss()
                        Store.migrate(this@MainActivity)
                        ScheduleWidget.refresh(this@MainActivity)
                        recreate()
                    }
                }
        }
        dialog.setCancelable(!first)
    }

    private fun chip(text: String, selected: Boolean, highlight: Boolean, onClick: () -> Unit): TextView {
        val colors = palette(this)
        return label(text, if (compact()) 12f else 14f,
            if (selected) readable(colors.accent) else if (highlight) colors.accent else colors.muted).apply {
            gravity = Gravity.CENTER
            round(if (selected) colors.accent else colors.card, 16)
            setOnClickListener { onClick() }
        }
    }

    private fun LinearLayout.addChip(view: View, weight: Float = 1f) {
        val params = LinearLayout.LayoutParams(0, dp(48), weight)
        params.setMargins(dp(2), 0, dp(2), 0)
        addView(view, params)
    }

    private fun renderNavigation() {
        val student = isStudent(this)
        val today = LocalDate.now()
        val quarter = nearestQuarter(date)

        val mainTabs = findViewById<LinearLayout>(R.id.mainTabs)
        mainTabs.removeAllViews()
        mainTabs.addChip(chip("Расписание", !showingHomework, false) {
            showingHomework = false
            render()
        })
        mainTabs.addChip(chip("Домашние задания", showingHomework, false) {
            showingHomework = true
            render()
        })

        val periods = findViewById<LinearLayout>(R.id.periods)
        periods.removeAllViews()
        periods.visibility = if (student) View.GONE else View.VISIBLE
        if (!student) quarters.forEach { q ->
            periods.addChip(chip("${q.number} четв.", q == quarter, q == quarterOf(today)) {
                date = if (quarterOf(today) == q) today else q.start
                render()
            })
        }

        val monday = date.monday()
        val range = "${monday.format(short)} – ${monday.plusDays(6).format(short)}"
        val title = if (student) {
            val number = studyWeek(date)
            "$number-я неделя, ${if (number % 2 != 0) "нечётная" else "чётная"}\n$range"
        } else {
            val index = quarter.weeks.indexOf(monday)
            (if (index < 0) "Каникулы" else "Неделя ${index + 1} из ${quarter.weeks.size}") + "\n$range"
        }
        val nav = findViewById<LinearLayout>(R.id.weeknav)
        nav.removeAllViews()
        nav.addChip(chip("‹", false, true) { date = date.minusWeeks(1); render() })
        nav.addChip(chip(title, false, false) { chooseWeek() }, 4f)
        nav.addChip(chip("›", false, true) { date = date.plusWeeks(1); render() })

        val tabs = findViewById<LinearLayout>(R.id.tabs)
        tabs.removeAllViews()
        tabs.visibility = if (showingHomework) View.GONE else View.VISIBLE
        days.forEachIndexed { i, name ->
            val day = monday.plusDays(i.toLong())
            tabs.addChip(chip("$name\n${day.dayOfMonth}", day == date, day == today) {
                date = day
                render()
            })
        }
    }

    private fun chooseWeek() {
        val student = isStudent(this)
        val monday = date.monday()
        val weeks = if (student) (-2..8).map { monday.plusWeeks(it.toLong()) }
            else nearestQuarter(date).weeks
        sheet("Выберите неделю") { dialog ->
            action("Сегодня") { date = LocalDate.now(); dialog.dismiss(); render() }
            weeks.forEachIndexed { i, week ->
                val name = if (student) "${studyWeek(week)}-я неделя" else "Неделя ${i + 1}"
                option("", name, "${week.format(short)} – ${week.plusDays(6).format(short)}",
                    week == monday) {
                    val first = if (student) week else nearestQuarter(date).start
                    date = if (week < first) first else week
                    dialog.dismiss()
                    render()
                }
            }
        }
    }

    private fun render() {
        val colors = palette(this)
        val today = LocalDate.now()
        val long = DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))
        findViewById<TextView>(R.id.date).text = if (showingHomework) {
            "ПЛАН НА НЕДЕЛЮ"
        } else {
            (if (date == today) "Сегодня " else "") + date.format(long)
        }
        findViewById<TextView>(R.id.heading).text =
            if (showingHomework) "Домашние задания" else names[date.dayOfWeek.value - 1]
        renderNavigation()

        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        val todays = Store.forDate(this, today)
        val current = todays.firstOrNull { now >= it.start && now < it.end }
        val next = todays.firstOrNull { it.start > now }
        findViewById<TextView>(R.id.timer).apply {
            visibility = if (showingHomework) View.GONE else View.VISIBLE
            text = when {
                current != null -> "До конца «${current.title}» ${current.end - now} мин"
                next != null -> "«${next.title}» начнётся в ${fmt(next.start)}"
                todays.isNotEmpty() -> "Занятия на сегодня закончились"
                else -> "Сегодня занятий нет"
            }
        }

        val list = findViewById<LinearLayout>(R.id.list)
        list.removeAllViews()
        findViewById<Button>(R.id.add).visibility =
            if (showingHomework) View.GONE else View.VISIBLE
        if (showingHomework) {
            renderHomework(list)
            return
        }
        val lessons = Store.forDate(this, date)
        if (lessons.isEmpty()) {
            val empty = if (!isStudent(this) && quarterOf(date) == null) "Каникулы "
                else "Свободный день "
            list.addView(label(empty, 18f, colors.muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(56), 0, 0)
            })
        }
        lessons.forEach { l ->
            val active = date == today && now >= l.start && now < l.end
            val card = column(16)
            card.round(if (active) colors.now else colors.card, 20)
            card.setOnClickListener { edit(l) }
            card.addView(label(l.time() + if (active) "  •  сейчас" else "", 13f, colors.muted))
            card.addView(label(l.title, 19f, colors.text))
            if (l.room.isNotEmpty()) card.addView(label(l.room, 14f, colors.muted))
            if (l.homework.isNotEmpty()) {
                card.addView(CheckBox(this).apply {
                    text = "ДЗ: ${l.homework}"
                    setTextColor(if (l.done) colors.muted else colors.text)
                    isChecked = l.done
                    setOnClickListener {
                        Store.setTask(this@MainActivity, date, l, l.homework, isChecked)
                        render()
                    }
                })
            }
            list.addSpaced(card)
        }
    }

    private fun renderHomework(list: LinearLayout) {
        val colors = palette(this)
        val monday = date.monday()
        val tasks = (0..6).flatMap { offset ->
            val taskDate = monday.plusDays(offset.toLong())
            Store.forDate(this, taskDate)
                .filter { it.homework.isNotBlank() }
                .map { taskDate to it }
        }
        val completed = tasks.count { it.second.done }
        list.addView(label(
            if (tasks.isEmpty()) "Задания на выбранную неделю"
            else "Выполнено $completed из ${tasks.size}",
            14f, colors.muted
        ).apply {
            setPadding(dp(4), dp(4), 0, dp(12))
        })

        if (tasks.isEmpty()) {
            val empty = column(20).apply {
                round(colors.card, 20)
                addView(label("Пока нет домашних заданий", 18f, colors.text))
                addView(label(
                    "Добавьте ДЗ к занятию в расписании — оно появится здесь.",
                    14f, colors.muted
                ))
            }
            list.addSpaced(empty)
            return
        }

        val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("ru"))
        tasks.forEach { (taskDate, lesson) ->
            val card = column(16)
            card.round(if (lesson.done) colors.now else colors.card, 20)
            card.setOnClickListener {
                date = taskDate
                showingHomework = false
                render()
                edit(lesson)
            }
            card.addView(label(
                "${taskDate.format(dateFormat)}  ·  ${fmt(lesson.start)}",
                13f, colors.muted
            ))
            card.addView(label(lesson.title, 18f, colors.text))
            card.addView(label(lesson.homework, 15f, colors.text))
            card.addView(CheckBox(this).apply {
                text = "Выполнено"
                setTextColor(if (lesson.done) colors.muted else colors.text)
                isChecked = lesson.done
                setOnClickListener {
                    Store.setTask(this@MainActivity, taskDate, lesson, lesson.homework, isChecked)
                    render()
                }
            })
            list.addSpaced(card)
        }
    }

    private fun showGrades(selected: Int) {
        val student = isStudent(this)
        val quarter = if (student) 0 else selected
        val grades = Store.grades(this, quarter)
        val subjects = (Store.load(this).map { it.title } + grades.keys).distinct().sorted()
        val total = grades.values.flatten()
        val hint = if (subjects.isEmpty()) "Сначала добавьте расписание"
            else if (total.isEmpty()) "Выберите предмет, чтобы поставить оценку"
            else "Общий средний балл: ${"%.1f".format(total.average())}"
        sheet("Оценки", hint) { dialog ->
            if (!student) {
                val line = LinearLayout(this@MainActivity)
                quarters.forEach { q ->
                    line.addChip(chip("${q.number} четв.", q.number == quarter, false) {
                        dialog.dismiss()
                        showGrades(q.number)
                    })
                }
                addSpaced(line)
                action("Синхронизировать с дневником") {
                    dialog.dismiss()
                    openSync(true)
                }
            }
            subjects.forEach { subject ->
                val marks = grades[subject].orEmpty()
                option(
                    if (marks.isEmpty()) "+" else "%.1f".format(marks.average()), subject,
                    if (marks.isEmpty()) "Оценок пока нет" else marks.joinToString("  ")
                ) { dialog.dismiss(); addGrade(subject, quarter) }
            }
        }
    }

    private fun addGrade(subject: String, quarter: Int) {
        val marks = Store.marks(this, quarter, subject)
        val hint = if (marks.isEmpty()) "Оценок пока нет"
            else "Средний балл: ${"%.1f".format(marks.map { it.value }.average())}"
        sheet(subject, hint) { dialog ->
            val colors = palette(this@MainActivity)
            if (marks.isNotEmpty()) {
                addView(label("Нажмите на оценку, чтобы изменить или удалить", 13f, colors.muted))
                marks.chunked(6).forEach { part ->
                    val line = LinearLayout(this@MainActivity)
                    part.forEach { m ->
                        line.addChip(chip(m.value.toString(), false, true) {
                            dialog.dismiss()
                            editMark(subject, quarter, m)
                        })
                    }
                    repeat(6 - part.size) { line.addChip(View(this@MainActivity)) }
                    addSpaced(line)
                }
            }
            addView(label("Добавить оценку", 13f, colors.muted))
            listOf(1..5, 6..10).forEach { range ->
                val line = LinearLayout(this@MainActivity)
                range.forEach { mark ->
                    line.addChip(chip(mark.toString(), false, true) {
                        Store.addMark(this@MainActivity, quarter, subject, mark)
                        dialog.dismiss()
                        addGrade(subject, quarter)
                    })
                }
                addSpaced(line)
            }
            action("Готово", false) { dialog.dismiss(); showGrades(quarter) }
        }
    }

    private fun editMark(subject: String, quarter: Int, mark: Mark) {
        val source = if (mark.key == null) "Поставлена вручную"
            else "Из дневника (при новой загрузке недели вернётся как в дневнике)"
        sheet("Оценка ${mark.value}", "$subject\n$source") { dialog ->
            fun commit(value: Int?) {
                Store.setMark(this@MainActivity, quarter, subject, mark, value)
                dialog.dismiss()
                addGrade(subject, quarter)
            }
            addView(label("Выберите новую оценку", 13f, palette(this@MainActivity).muted))
            listOf(1..5, 6..10).forEach { range ->
                val line = LinearLayout(this@MainActivity)
                range.forEach { value ->
                    line.addChip(chip(value.toString(), value == mark.value, true) { commit(value) })
                }
                addSpaced(line)
            }
            action("Удалить оценку", false) { commit(null) }
            action("‹ Назад", false) { dialog.dismiss(); addGrade(subject, quarter) }
        }
    }

    private fun edit(old: Lesson?) {
        var start = old?.start ?: (9 * 60)
        val length = lessonLength(this)
        val student = isStudent(this)
        var week = old?.week ?: 0
        var end = old?.end ?: (start + length)
        val day = date.dayOfWeek.value
        sheet(if (old == null) "Добавить $noun" else "Изменить $noun",
            names[day - 1]) { dialog ->
            val title = field("Название", old?.title ?: "")
            val room = field("Кабинет (необязательно)", old?.room ?: "")
            val homework = field("ДЗ на ${date.format(short)}", old?.homework ?: "")
            lateinit var startRow: TextView
            lateinit var endRow: TextView
            fun update() {
                startRow.text = "Начало: ${fmt(start)}"
                endRow.text = "Конец: ${fmt(end)}"
            }
            fun timeRow(pick: () -> Unit) = label("", 16f, palette(this@MainActivity).text).apply {
                gravity = Gravity.CENTER
                minHeight = dp(54)
                round(palette(this@MainActivity).card)
                setOnClickListener { pick() }
            }.also { addSpaced(it) }
            fun pickTime(initial: Int, done: (Int) -> Unit) {
                TimePickerDialog(this@MainActivity, { _, h, min -> done(h * 60 + min); update() },
                    initial / 60, initial % 60, true).show()
            }
            startRow = timeRow {
                pickTime(start) { start = it; end = minOf(it + length, 23 * 60 + 59) }
            }
            endRow = timeRow { pickTime(end) { end = it } }
            update()
            if (student) {
                val options = listOf("Каждую неделю", "Только нечётные", "Только чётные")
                lateinit var weekRow: TextView
                weekRow = timeRow { week = (week + 1) % 3; weekRow.text = "${options[week]}" }
                weekRow.text = "${options[week]}"
            }
            action("Сохранить") {
                val name = title.text.toString().trim()
                if (name.isEmpty() || end <= start) {
                    Toast.makeText(this@MainActivity,
                        "Нужно название, а конец позже начала", Toast.LENGTH_SHORT).show()
                } else {
                    val task = homework.text.toString().trim()
                    val new = Lesson(day, start, end, name, room.text.toString().trim(), week = week)
                    val done = old != null && old.done && old.homework == task
                    if (old != null) Store.setTask(this@MainActivity, date, old, "", false)
                    Store.setTask(this@MainActivity, date, new, task, done)
                    replace(old, new)
                    dialog.dismiss()
                }
            }
            if (old != null) action("Удалить из расписания", false) {
                AlertDialog.Builder(this@MainActivity)
                    .setMessage("Удалить «${old.title}» из всех недель?")
                    .setPositiveButton("Удалить") { _, _ -> replace(old, null); dialog.dismiss() }
                    .setNegativeButton("Отмена", null)
                    .show()
            }
        }
    }

    private fun replace(old: Lesson?, new: Lesson?) {
        val list = Store.load(this).toMutableList()
        if (old != null) {
            val index = list.indexOfFirst {
                it.day == old.day && it.start == old.start && it.title == old.title && it.week == old.week
            }
            if (index >= 0) list.removeAt(index)
        }
        if (new != null) list.add(new)
        Store.save(this, list)
        render()
    }
}
