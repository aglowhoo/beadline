package com.aglowhoo.beadline.data

import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Day
import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Freq
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Pause
import com.aglowhoo.beadline.core.Rule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

/** 読めないバックアップ。newer は、新しい版のアプリで書き出したもの。 */
class BackupException(val newer: Boolean = false, cause: Throwable? = null) : Exception(cause)

object Backup {
    private const val FORMAT = "beadline-backup"
    private const val VERSION = 1
    private const val MAX_AMOUNT = 99_999

    fun write(data: AppData): String = buildJsonObject {
        put("format", FORMAT)
        put("formatVersion", VERSION)
        put("settings", buildJsonObject {
            put("cutoffMinutes", data.settings.cutoffMinutes)
            put("focusWork", data.settings.focusWork)
            put("focusBreak", data.settings.focusBreak)
            put("focusSets", data.settings.focusSets)
        })
        put("habits", JsonArray(data.habits.map(::habit)))
        // 途中の集中は入れない
        put("focusSessions", JsonArray(data.sessions.filter { !it.active }.map(::session)))
    }.toString()

    private fun habit(h: Habit) = buildJsonObject {
        put("id", h.id)
        put("name", h.name)
        put("color", h.color)
        put("step", h.step)
        h.goalDays?.let { put("goalDays", it) }
        h.goalReachedOn?.let { put("goalReachedOn", it.toString()) }
        put("sortOrder", h.sortOrder)
        put("createdOn", h.createdOn.toString())
        put("rules", JsonArray(h.rules.map { r ->
            buildJsonObject {
                put("from", r.from.toString())
                put("kind", r.kind.name.lowercase())
                put("target", r.target)
                r.unit?.let { put("unit", it.name.lowercase()) }
                put("freq", r.freq.name.lowercase())
                put("weekdays", r.weekdays)
                put("timesPerWeek", r.timesPerWeek)
            }
        }))
        put("records", JsonArray(h.records.toSortedMap().map { (date, d) ->
            buildJsonObject {
                put("date", date.toString())
                put("amount", d.amount)
                put("rest", d.rest)
                put("memo", d.memo)
            }
        }))
        put("pauses", JsonArray(h.pauses.map { p ->
            buildJsonObject {
                put("from", p.from.toString())
                p.until?.let { put("until", it.toString()) }
            }
        }))
        put("reminders", JsonArray(h.reminders.map { JsonPrimitive(it) }))
    }

    private fun session(s: FocusSession) = buildJsonObject {
        put("id", s.id)
        s.habitId?.let { put("habitId", it) }
        put("work", s.work)
        put("rest", s.rest)
        put("sets", s.sets)
        put("startedOn", s.startedOn.toString())
        put("status", s.status.name.lowercase())
        put("doneSets", s.doneSets)
    }

    /** 全部を確かめてから返す。1つでもおかしければ BackupException。 */
    fun read(text: String): AppData {
        try {
            val root = Json.parseToJsonElement(text).jsonObject
            require(root.string("format") == FORMAT)
            val version = root.int("formatVersion", 1..Int.MAX_VALUE)
            if (version > VERSION) throw BackupException(newer = true)
            val s = root.getValue("settings").jsonObject
            val settings = Settings(
                s.int("cutoffMinutes", 0..360), s.int("focusWork", 1..120), s.int("focusBreak", 1..60), s.int("focusSets", 1..8),
            )
            val habits = root.objects("habits").map(::readHabit)
            require(habits.map { it.id }.toSet().size == habits.size)
            val sessions = root.objects("focusSessions").map { o ->
                val status = FocusStatus.valueOf(o.string("status").uppercase())
                require(status == FocusStatus.FINISHED || status == FocusStatus.STOPPED)
                val sets = o.int("sets", 1..8)
                FocusSession(
                    o.string("id"), o.stringOrNull("habitId"), o.int("work", 1..120), o.int("rest", 1..60), sets,
                    o.date("startedOn"), status, doneSets = o.int("doneSets", 0..sets), resultSeen = true,
                )
            }
            require(sessions.map { it.id }.toSet().size == sessions.size)
            return AppData(habits, sessions, settings)
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(cause = e)
        }
    }

    private fun readHabit(o: JsonObject): Habit {
        val rules = o.objects("rules").map { r ->
            val freq = Freq.valueOf(r.string("freq").uppercase())
            val weekdays = r.int("weekdays", 0..127)
            require(freq != Freq.WEEKDAYS || weekdays != 0)
            Rule(
                r.date("from"), Kind.valueOf(r.string("kind").uppercase()), r.int("target", 1..MAX_AMOUNT),
                r.stringOrNull("unit")?.let { AmountUnit.valueOf(it.uppercase()) }, freq, weekdays, r.int("timesPerWeek", 1..7),
            )
        }.sortedBy { it.from }
        require(rules.isNotEmpty() && rules.map { it.from }.toSet().size == rules.size)
        val records = o.objects("records").map { r ->
            r.date("date") to Day(r.int("amount", 0..MAX_AMOUNT), requireNotNull(r.primitive("rest").booleanOrNull), r.string("memo"))
        }
        require(records.map { it.first }.toSet().size == records.size)
        val pauses = o.objects("pauses").map { p -> Pause(p.date("from"), p.stringOrNull("until")?.let(LocalDate::parse)) }
        require(pauses.map { it.from }.toSet().size == pauses.size && pauses.count { it.until == null } <= 1)
        val reminders = o.getValue("reminders").jsonArray.map { requireNotNull((it as JsonPrimitive).intOrNull) }.sorted()
        require(reminders.size <= 3 && reminders.toSet().size == reminders.size && reminders.all { it in 0..1439 })
        val name = o.string("name")
        require(name.isNotBlank())
        return Habit(
            o.string("id"), name, o.int("color", 0..5), o.int("step", 1..MAX_AMOUNT),
            if ("goalDays" in o) o.int("goalDays", 1..9999) else null,
            o.stringOrNull("goalReachedOn")?.let(LocalDate::parse),
            o.int("sortOrder", 0..Int.MAX_VALUE), o.date("createdOn"), rules, records.toMap(), pauses.sortedBy { it.from }, reminders,
        )
    }

    private fun JsonObject.primitive(key: String) = getValue(key) as JsonPrimitive
    private fun JsonObject.string(key: String): String = primitive(key).also { require(it.isString) }.content
    private fun JsonObject.stringOrNull(key: String): String? = if (this[key] == null || this[key] == JsonNull) null else string(key)
    private fun JsonObject.int(key: String, range: IntRange): Int = requireNotNull(primitive(key).intOrNull).also { require(it in range) }
    private fun JsonObject.date(key: String): LocalDate = LocalDate.parse(string(key))
    private fun JsonObject.objects(key: String): List<JsonObject> = getValue(key).jsonArray.map { it.jsonObject }
}
