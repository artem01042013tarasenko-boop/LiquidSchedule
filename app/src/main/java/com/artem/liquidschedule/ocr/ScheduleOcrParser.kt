package com.artem.liquidschedule.ocr

import android.content.Context
import android.net.Uri
import com.artem.liquidschedule.model.LessonItem
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.DayOfWeek
import kotlin.coroutines.resume

object ScheduleOcrParser {

    private val dayKeywords: Map<Int, List<String>> = mapOf(
        DayOfWeek.MONDAY.value to listOf("понедельник", "понеділок", "пн", "monday", "mon"),
        DayOfWeek.TUESDAY.value to listOf("вторник", "вівторок", "вт", "tuesday", "tue"),
        DayOfWeek.WEDNESDAY.value to listOf("среда", "середа", "ср", "wednesday", "wed"),
        DayOfWeek.THURSDAY.value to listOf("четверг", "четвер", "чт", "thursday", "thu"),
        DayOfWeek.FRIDAY.value to listOf("пятница", "п'ятниця", "пятниця", "пт", "friday", "fri"),
        DayOfWeek.SATURDAY.value to listOf("суббота", "субота", "сб", "saturday", "sat"),
        DayOfWeek.SUNDAY.value to listOf("воскресенье", "неділя", "вс", "нд", "sunday", "sun")
    )

    suspend fun recognizeFromUri(context: Context, uri: Uri): Result<Map<Int, List<LessonItem>>> {
        return runCatching {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            val rawText = suspendCancellableCoroutine<String> { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        cont.resume(visionText.text)
                    }
                    .addOnFailureListener { e ->
                        if (cont.isActive) throw e
                    }
            }

            parseTextToWeekSchedule(rawText)
        }
    }

    fun parseTextToWeekSchedule(rawText: String): Map<Int, List<LessonItem>> {
        val result = mutableMapOf<Int, MutableList<LessonItem>>()
        for (d in 1..7) result[d] = mutableListOf()

        var currentDay = DayOfWeek.MONDAY.value
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.length >= 2 }

        val lessonRegex = Regex("""^(\d{1,2})[.):\-\s]+(.+)$""")
        val roomRegex = Regex("""(?:каб\.?|к\.?|№|#)\s*([0-9а-яА-Яa-zA-Z\-]{1,6})|\b(\d{2,3}[а-яА-Яa-zA-Z]?)$""", RegexOption.IGNORE_CASE)

        for (line in lines) {
            val lower = line.lowercase()

            val matchedDay = dayKeywords.entries.firstOrNull { (_, keys) ->
                keys.any { k ->
                    lower == k || lower.startsWith("$k ") || lower.startsWith("$k:") || lower.startsWith("$k.")
                }
            }?.key

            if (matchedDay != null) {
                currentDay = matchedDay
                continue
            }

            val dayList = result[currentDay] ?: continue
            val m = lessonRegex.find(line)
            val num: Int
            var body: String

            if (m != null) {
                num = m.groupValues[1].toIntOrNull()?.coerceIn(1, 10) ?: (dayList.size + 1)
                body = m.groupValues[2].trim()
            } else {
                if (line.matches(Regex("""^\d{1,2}[:.]\d{2}.*"""))) continue
                num = (dayList.maxOfOrNull { it.number } ?: 0) + 1
                if (num > 10) continue
                body = line
            }

            var room = ""
            val roomMatch = roomRegex.find(body)
            if (roomMatch != null) {
                room = (roomMatch.groupValues[1].ifBlank { roomMatch.groupValues[2] }).trim()
                body = body.removeRange(roomMatch.range).trim(' ', '-', ',', '.', '(', ')')
            }

            if (body.length >= 2) {
                dayList.add(
                    LessonItem(
                        number = num,
                        subject = body.replaceFirstChar { it.uppercase() },
                        room = room
                    )
                )
            }
        }

        return result.mapValues { (_, list) ->
            list.distinctBy { it.number }.sortedBy { it.number }
        }
    }
}
