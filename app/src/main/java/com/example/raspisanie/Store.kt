package com.example.raspisanie

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** week: 0 каждую неделю, 1 нечётные, 2 чётные (режим студента). */
data class Lesson(val day: Int, val start: Int, val end: Int, val title: String, val room: String,
    val homework: String = "", val done: Boolean = false, val week: Int = 0) {
    fun time() = "${fmt(start)}–${fmt(end)}"
}

fun fmt(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

/** Одна оценка: key == null для ручной, иначе ключ недели из дневника. */
data class Mark(val value: Int, val key: String?, val index: Int)

object Store {
    // у школьника и студента свои расписания и оценки
    private fun prefs(c: Context) = c.getSharedPreferences(
        if (isStudent(c)) "student" else "schedule", Context.MODE_PRIVATE)

    /** Недельный шаблон расписания. */
    fun load(c: Context): List<Lesson> {
        val a = JSONArray(prefs(c).getString("lessons", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Lesson(o.getInt("day"), o.getInt("start"), o.getInt("end"),
                o.getString("title"), o.getString("room"),
                o.optString("hw"), o.optBoolean("done"), o.optInt("week"))
        }.sortedWith(compareBy({ it.day }, { it.start }))
    }

    fun save(c: Context, list: List<Lesson>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("day", it.day).put("start", it.start)
                .put("end", it.end).put("title", it.title).put("room", it.room)
                .put("week", it.week))
        }
        prefs(c).edit().putString("lessons", a.toString()).apply()
        ScheduleWidget.refresh(c)
    }

    private fun key(date: LocalDate, l: Lesson) = "$date|${l.start}|${l.title}"

    /** Уроки конкретной даты вместе с домашним заданием на неё. */
    fun forDate(c: Context, date: LocalDate): List<Lesson> {
        if (!isStudent(c) && quarterOf(date) == null) return emptyList()
        val parity = if (studyWeek(date) % 2 != 0) 1 else 2
        val tasks = JSONObject(prefs(c).getString("tasks", "{}"))
        return load(c)
            .filter { it.day == date.dayOfWeek.value }
            .filter { !isStudent(c) || it.week == 0 || it.week == parity }
            .map {
                val task = tasks.optJSONObject(key(date, it))
                it.copy(homework = task?.optString("text") ?: "",
                    done = task?.optBoolean("done") ?: false)
            }
    }

    fun setTask(c: Context, date: LocalDate, lesson: Lesson, text: String, done: Boolean) {
        val tasks = JSONObject(prefs(c).getString("tasks", "{}"))
        if (text.isEmpty()) tasks.remove(key(date, lesson))
        else tasks.put(key(date, lesson), JSONObject().put("text", text).put("done", done))
        prefs(c).edit().putString("tasks", tasks.toString()).apply()
        ScheduleWidget.refresh(c)
    }

    /** Переносит данные прошлой версии на текущую неделю и четверть. */
    fun migrate(c: Context) {
        val p = prefs(c)
        if (p.getBoolean("migrated", false)) return
        val monday = LocalDate.now().monday()
        load(c).filter { it.homework.isNotEmpty() }.forEach {
            setTask(c, monday.plusDays(it.day - 1L), it, it.homework, it.done)
        }
        val old = p.getString("grades", null)
        if (old != null && !isStudent(c)) {
            p.edit().putString("grades${nearestQuarter(LocalDate.now()).number}", old)
                .remove("grades").apply()
        }
        p.edit().putBoolean("migrated", true).apply()
    }

    private fun gradesKey(quarter: Int) = if (quarter == 0) "grades" else "grades$quarter"

    /** Оценки из дневника: ключ "неделя|день|урок", чтобы повторная загрузка не дублировала. */
    fun syncGrades(c: Context, updates: Map<String, Pair<String, List<Int>>>) {
        val o = JSONObject(prefs(c).getString("synced", "{}"))
        updates.forEach { (key, value) ->
            if (value.second.isEmpty()) o.remove(key)
            else o.put(key, JSONObject().put("subject", value.first).put("marks", JSONArray(value.second)))
        }
        prefs(c).edit().putString("synced", o.toString()).apply()
    }

    /** Оценки за четверть (0 для студента): из дневника и добавленные вручную. */
    fun grades(c: Context, quarter: Int): Map<String, List<Int>> {
        val result = sortedMapOf<String, List<Int>>()
        val o = JSONObject(prefs(c).getString("synced", "{}"))
        o.keys().asSequence().sorted().forEach { key ->
            val parts = key.split("|")
            val date = diaryMonday(parts[0])?.plusDays(parts[1].toLong() - 1)
            if (quarter != 0 && date != null && quarterOf(date)?.number == quarter) {
                val item = o.getJSONObject(key)
                val a = item.getJSONArray("marks")
                val subject = item.getString("subject")
                result[subject] = result[subject].orEmpty() + (0 until a.length()).map { a.getInt(it) }
            }
        }
        manualGrades(c, quarter).forEach { (subject, marks) ->
            result[subject] = result[subject].orEmpty() + marks
        }
        return result
    }

    fun manualGrades(c: Context, quarter: Int): Map<String, List<Int>> {
        val o = JSONObject(prefs(c).getString(gradesKey(quarter), "{}"))
        return o.keys().asSequence().sorted().associateWith { key ->
            val a = o.getJSONArray(key)
            (0 until a.length()).map { a.getInt(it) }
        }
    }

    fun saveGrades(c: Context, quarter: Int, grades: Map<String, List<Int>>) {
        val o = JSONObject()
        grades.forEach { (subject, marks) -> o.put(subject, JSONArray(marks)) }
        prefs(c).edit().putString(gradesKey(quarter), o.toString()).apply()
    }

    /** Все оценки предмета за четверть по отдельности, чтобы их можно было менять. */
    fun marks(c: Context, quarter: Int, subject: String): List<Mark> {
        val result = mutableListOf<Mark>()
        val o = JSONObject(prefs(c).getString("synced", "{}"))
        o.keys().asSequence().sorted().forEach { key ->
            val parts = key.split("|")
            val date = diaryMonday(parts[0])?.plusDays(parts[1].toLong() - 1)
            if (quarter != 0 && date != null && quarterOf(date)?.number == quarter) {
                val item = o.getJSONObject(key)
                if (item.getString("subject") == subject) {
                    val a = item.getJSONArray("marks")
                    (0 until a.length()).forEach { result += Mark(a.getInt(it), key, it) }
                }
            }
        }
        manualGrades(c, quarter)[subject].orEmpty()
            .forEachIndexed { i, v -> result += Mark(v, null, i) }
        return result
    }

    fun addMark(c: Context, quarter: Int, subject: String, value: Int) {
        val all = manualGrades(c, quarter).toMutableMap()
        all[subject] = all[subject].orEmpty() + value
        saveGrades(c, quarter, all)
    }

    /** Меняет оценку на другую, а при value == null удаляет её. */
    fun setMark(c: Context, quarter: Int, subject: String, mark: Mark, value: Int?) {
        fun change(list: List<Int>): List<Int> = list.toMutableList().also {
            if (mark.index !in it.indices) return list
            if (value == null) it.removeAt(mark.index) else it[mark.index] = value
        }
        if (mark.key == null) {
            val all = manualGrades(c, quarter).toMutableMap()
            all[subject] = change(all[subject].orEmpty())
            saveGrades(c, quarter, all)
        } else {
            val o = JSONObject(prefs(c).getString("synced", "{}"))
            val item = o.optJSONObject(mark.key) ?: return
            val a = item.getJSONArray("marks")
            item.put("marks", JSONArray(change((0 until a.length()).map { a.getInt(it) })))
            o.put(mark.key, item)
            prefs(c).edit().putString("synced", o.toString()).apply()
        }
    }
}
