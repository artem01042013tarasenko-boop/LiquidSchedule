package com.artem.liquidschedule.domain

import com.artem.liquidschedule.model.*
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@kotlinx.serialization.Serializable
data class TimedLesson(
    val id: String,
    val dayOfWeek: Int,
    val mode: String,
    val slotNumber: Int,
    val startTime: String,
    val endTime: String,
    val subject: String,
    val room: String = ""
) {
    fun startLocal(): LocalTime = LocalTime.parse(startTime.trim(), DateTimeFormatter.ofPattern("H:mm"))
    fun endLocal(): LocalTime = LocalTime.parse(endTime.trim(), DateTimeFormatter.ofPattern("H:mm"))
}

@kotlinx.serialization.Serializable
data class CustomScheduleStore(
    val lessons: List<TimedLesson> = ExactScheduleEngine.defaultArtemSchedule(),
    val theme: WidgetThemeConfig = WidgetThemeConfig()
)

object ExactScheduleEngine {

    fun evaluate(
        store: CustomScheduleStore,
        now: LocalDateTime = LocalDateTime.now()
    ): ScheduleStatus {
        val day = now.dayOfWeek.value
        val todayLessons = store.lessons
            .filter { it.dayOfWeek == day && it.subject.isNotBlank() }
            .sortedWith(compareBy({ it.startLocal() }, { it.endLocal() }))

        if (todayLessons.isEmpty()) {
            return ScheduleStatus.Rest(subtitle = nextSchoolHint(store, now))
        }

        val currentTime = now.toLocalTime()
        val firstStart = todayLessons.first().startLocal()
        val lastEnd = todayLessons.last().endLocal()

        if (currentTime.isBefore(firstStart)) {
            val mins = Duration.between(currentTime, firstStart).toMinutes().toInt().coerceAtLeast(1)
            val first = todayLessons.first()
            return ScheduleStatus.Rest(
                subtitle = "1-й (${first.mode}): ${first.subject} через ${ScheduleEngine.formatMinutes(mins)}"
            )
        }

        if (!currentTime.isBefore(lastEnd)) {
            return ScheduleStatus.Rest(subtitle = nextSchoolHint(store, now))
        }

        for (i in todayLessons.indices) {
            val item = todayLessons[i]
            val start = item.startLocal()
            val end = item.endLocal()

            if (!currentTime.isBefore(start) && currentTime.isBefore(end)) {
                val totalSec = Duration.between(start, end).seconds.coerceAtLeast(1)
                val passedSec = Duration.between(start, currentTime).seconds.coerceIn(0, totalSec)
                val remainMin = ((totalSec - passedSec + 59) / 60).toInt().coerceAtLeast(1)
                val nextItem = todayLessons.getOrNull(i + 1)

                return ScheduleStatus.Lesson(
                    lesson = LessonItem(item.slotNumber, item.subject, item.room.ifBlank { item.mode }),
                    bell = BellSlot(item.slotNumber, item.startTime, item.endTime),
                    remainingMinutes = remainMin,
                    nextLesson = nextItem?.let { LessonItem(it.slotNumber, it.subject, it.room.ifBlank { it.mode }) },
                    progress = (passedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
                )
            }

            val nextItem = todayLessons.getOrNull(i + 1)
            if (nextItem != null) {
                val nextStart = nextItem.startLocal()
                if (!currentTime.isBefore(end) && currentTime.isBefore(nextStart)) {
                    val totalSec = Duration.between(end, nextStart).seconds.coerceAtLeast(1)
                    val passedSec = Duration.between(end, currentTime).seconds.coerceIn(0, totalSec)
                    val remainMin = ((totalSec - passedSec + 59) / 60).toInt().coerceAtLeast(1)

                    return ScheduleStatus.Break(
                        remainingMinutes = remainMin,
                        nextLesson = LessonItem(nextItem.slotNumber, nextItem.subject, nextItem.room.ifBlank { nextItem.mode }),
                        nextBell = BellSlot(nextItem.slotNumber, nextItem.startTime, nextItem.endTime),
                        progress = (passedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
                    )
                }
            }
        }

        return ScheduleStatus.Rest(subtitle = nextSchoolHint(store, now))
    }

    fun nextAlarmTrigger(
        store: CustomScheduleStore,
        now: LocalDateTime = LocalDateTime.now()
    ): LocalDateTime {
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val dayLessons = store.lessons.filter { it.dayOfWeek == date.dayOfWeek.value && it.subject.isNotBlank() }
            val times = mutableListOf<LocalDateTime>()
            for (l in dayLessons) {
                times += LocalDateTime.of(date, l.startLocal())
                times += LocalDateTime.of(date, l.endLocal())
            }
            val next = times.filter { it.isAfter(now.plusSeconds(1)) }.minOrNull()
            if (next != null) return next
        }
        return now.plusMinutes(15)
    }

    private fun nextSchoolHint(store: CustomScheduleStore, now: LocalDateTime): String {
        for (offset in 1..7) {
            val nextDate = now.toLocalDate().plusDays(offset.toLong())
            val list = store.lessons
                .filter { it.dayOfWeek == nextDate.dayOfWeek.value && it.subject.isNotBlank() }
                .sortedBy { it.startLocal() }
            if (list.isNotEmpty()) {
                val dayLabel = if (offset == 1) {
                    "Завтра"
                } else {
                    nextDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("uk"))
                        .replaceFirstChar { it.uppercase() }
                }
                return "$dayLabel: ${list.first().subject} (${list.first().startTime})"
            }
        }
        return "Уроків немає · Відпочинок"
    }

    fun defaultArtemSchedule(): List<TimedLesson> = listOf(
        TimedLesson("mon_d1", DayOfWeek.MONDAY.value, "Дистанційно", 1, "08:15", "08:50", "ЗБД"),
        TimedLesson("mon_d2", DayOfWeek.MONDAY.value, "Дистанційно", 2, "09:00", "09:35", "Укр.мова"),
        TimedLesson("mon_d3", DayOfWeek.MONDAY.value, "Дистанційно", 3, "09:45", "10:20", "Геогр."),
        TimedLesson("mon_o5", DayOfWeek.MONDAY.value, "ОЧНО", 5, "11:45", "12:30", "Хімія"),
        TimedLesson("mon_o6", DayOfWeek.MONDAY.value, "ОЧНО", 6, "12:45", "13:30", "Іноз.мова"),
        TimedLesson("mon_o7", DayOfWeek.MONDAY.value, "ОЧНО", 7, "13:40", "14:25", "Фіз.культ."),
        TimedLesson("mon_o8", DayOfWeek.MONDAY.value, "ОЧНО", 8, "14:35", "15:20", "Технології"),

        TimedLesson("tue_d1", DayOfWeek.TUESDAY.value, "Дистанційно", 1, "08:15", "08:50", "Мистецтво"),
        TimedLesson("tue_d2", DayOfWeek.TUESDAY.value, "Дистанційно", 2, "09:00", "09:35", "Всесв. Іст"),
        TimedLesson("tue_d3", DayOfWeek.TUESDAY.value, "Дистанційно", 3, "09:45", "10:20", "Біологія"),
        TimedLesson("tue_d4", DayOfWeek.TUESDAY.value, "Дистанційно", 4, "10:30", "11:05", "Фізика"),
        TimedLesson("tue_o5", DayOfWeek.TUESDAY.value, "ОЧНО", 5, "11:45", "12:30", "Іноз.мова"),
        TimedLesson("tue_o6", DayOfWeek.TUESDAY.value, "ОЧНО", 6, "12:45", "13:30", "Укр. літ"),
        TimedLesson("tue_o7", DayOfWeek.TUESDAY.value, "ОЧНО", 7, "13:40", "14:25", "Фізика"),
        TimedLesson("tue_o8", DayOfWeek.TUESDAY.value, "ОЧНО", 8, "14:35", "15:20", "Хімія"),

        TimedLesson("wed_d1", DayOfWeek.WEDNESDAY.value, "Дистанційно", 1, "08:15", "08:50", "Інформат. 1"),
        TimedLesson("wed_d2", DayOfWeek.WEDNESDAY.value, "Дистанційно", 2, "09:00", "09:35", "Іст. Укр"),
        TimedLesson("wed_d3", DayOfWeek.WEDNESDAY.value, "Дистанційно", 3, "09:45", "10:20", "Зар. літ"),
        TimedLesson("wed_d4", DayOfWeek.WEDNESDAY.value, "Дистанційно", 4, "10:30", "11:05", "Фіз.культ"),
        TimedLesson("wed_o4", DayOfWeek.WEDNESDAY.value, "ОЧНО", 4, "11:45", "12:05", "ВИХОВНА"),
        TimedLesson("wed_o5", DayOfWeek.WEDNESDAY.value, "ОЧНО", 5, "12:10", "12:50", "Укр.мова"),
        TimedLesson("wed_o6", DayOfWeek.WEDNESDAY.value, "ОЧНО", 6, "13:05", "13:45", "Геогр."),
        TimedLesson("wed_o7", DayOfWeek.WEDNESDAY.value, "ОЧНО", 7, "13:55", "14:35", "Алгебра"),
        TimedLesson("wed_o8", DayOfWeek.WEDNESDAY.value, "ОЧНО", 8, "14:45", "15:20", "Геометрія"),

        TimedLesson("thu_d1", DayOfWeek.THURSDAY.value, "Дистанційно", 1, "08:15", "08:50", "Інформ 2"),
        TimedLesson("thu_d2", DayOfWeek.THURSDAY.value, "Дистанційно", 2, "09:00", "09:35", "Фіз.культ"),
        TimedLesson("thu_d3", DayOfWeek.THURSDAY.value, "Дистанційно", 3, "09:45", "10:20", "Зар. літ"),
        TimedLesson("thu_o4", DayOfWeek.THURSDAY.value, "ОЧНО", 4, "10:50", "11:35", "Інформ1"),
        TimedLesson("thu_o5", DayOfWeek.THURSDAY.value, "ОЧНО", 5, "11:45", "12:30", "Укр.мова"),
        TimedLesson("thu_o6", DayOfWeek.THURSDAY.value, "ОЧНО", 6, "12:45", "13:30", "Іноз.мова"),
        TimedLesson("thu_o7", DayOfWeek.THURSDAY.value, "ОЧНО", 7, "13:40", "14:25", "Фізика"),
        TimedLesson("thu_o8", DayOfWeek.THURSDAY.value, "ОЧНО", 8, "14:35", "15:20", "Інформ 2"),

        TimedLesson("fri_d1", DayOfWeek.FRIDAY.value, "Дистанційно", 1, "08:15", "08:50", "Алгебра."),
        TimedLesson("fri_d2", DayOfWeek.FRIDAY.value, "Дистанційно", 2, "09:00", "09:35", "Укр. літ"),
        TimedLesson("fri_d3", DayOfWeek.FRIDAY.value, "Дистанційно", 3, "09:45", "10:20", "Біологія"),
        TimedLesson("fri_o5", DayOfWeek.FRIDAY.value, "ОЧНО", 5, "11:45", "12:30", "Алгебра."),
        TimedLesson("fri_o6", DayOfWeek.FRIDAY.value, "ОЧНО", 6, "12:45", "13:30", "Геометрія"),
        TimedLesson("fri_o7", DayOfWeek.FRIDAY.value, "ОЧНО", 7, "13:40", "14:25", "Укр.мова"),
        TimedLesson("fri_o8", DayOfWeek.FRIDAY.value, "ОЧНО", 8, "14:35", "15:20", "Іст. Укр./")
    )
}
