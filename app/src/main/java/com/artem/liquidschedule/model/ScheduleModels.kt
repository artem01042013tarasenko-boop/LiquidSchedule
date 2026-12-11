package com.artem.liquidschedule.model

import kotlinx.serialization.Serializable

@Serializable
data class LessonItem(
    val number: Int,
    val subject: String,
    val room: String = ""
)

@Serializable
data class BellSlot(
    val number: Int,
    val startTime: String,
    val endTime: String
)

@Serializable
enum class MediaBadgeType {
    EMOJI,
    IMAGE,
    GIF
}

@Serializable
data class StateVisualConfig(
    val type: MediaBadgeType = MediaBadgeType.EMOJI,
    val emoji: String = "📚",
    val localFilePath: String? = null
)

@Serializable
enum class ProgressStyleMode {
    RAINBOW,
    CUSTOM_COLOR
}

@Serializable
enum class ProgressOverlayMode {
    NONE,
    FILL_MASK,
    FULL_TRACK,
    THUMB_BADGE
}

@Serializable
data class WidgetThemeConfig(
    val glassBgHex: String = "#141824",
    val glassAlpha: Float = 0.72f,
    val borderHex: String = "#66FFFFFF",
    val textPrimaryHex: String = "#FFFFFF",
    val textSecondaryHex: String = "#B8C4E0",
    val cornerRadiusDp: Int = 26,
    val progressMode: ProgressStyleMode = ProgressStyleMode.RAINBOW,
    val progressColorHex: String = "#4DA6FF",
    val progressTrackHex: String = "#2A3248",
    val progressImagePath: String? = null,
    val progressOverlayMode: ProgressOverlayMode = ProgressOverlayMode.FILL_MASK,
    val progressImageAlpha: Float = 0.85f,
    val lessonVisual: StateVisualConfig = StateVisualConfig(MediaBadgeType.EMOJI, "📘", null),
    val breakVisual: StateVisualConfig = StateVisualConfig(MediaBadgeType.EMOJI, "☕", null),
    val restVisual: StateVisualConfig = StateVisualConfig(MediaBadgeType.EMOJI, "🛏️", null),
    val soundOnBell: Boolean = false
)

sealed interface ScheduleStatus {
    val progress: Float

    data class Lesson(
        val lesson: LessonItem,
        val bell: BellSlot,
        val remainingMinutes: Int,
        val nextLesson: LessonItem?,
        override val progress: Float
    ) : ScheduleStatus

    data class Break(
        val remainingMinutes: Int,
        val nextLesson: LessonItem,
        val nextBell: BellSlot,
        override val progress: Float
    ) : ScheduleStatus

    data class Rest(
        val subtitle: String,
        override val progress: Float = 1f
    ) : ScheduleStatus
}
