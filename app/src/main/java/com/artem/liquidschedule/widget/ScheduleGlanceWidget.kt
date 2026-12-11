package com.artem.liquidschedule.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.artem.liquidschedule.MainActivity
import com.artem.liquidschedule.data.CustomScheduleRepository
import com.artem.liquidschedule.domain.ExactScheduleEngine
import com.artem.liquidschedule.domain.ScheduleEngine
import com.artem.liquidschedule.model.MediaBadgeType
import com.artem.liquidschedule.model.ScheduleStatus
import java.time.LocalDateTime

class ScheduleGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = CustomScheduleRepository(context)
        val store = repo.getCurrent()
        val status = ExactScheduleEngine.evaluate(store, LocalDateTime.now())

        val theme = store.theme
        val activeVisual = when (status) {
            is ScheduleStatus.Lesson -> theme.lessonVisual
            is ScheduleStatus.Break -> theme.breakVisual
            is ScheduleStatus.Rest -> theme.restVisual
        }

        val mediaBitmap = if (activeVisual.type == MediaBadgeType.IMAGE || activeVisual.type == MediaBadgeType.GIF) {
            WidgetBitmapFactory.loadVisualBitmap(activeVisual, targetPx = 140)
        } else null

        val progressBitmap = WidgetBitmapFactory.createProgressBitmap(
            widthPx = 520,
            heightPx = 38,
            progress = status.progress,
            styleMode = theme.progressMode,
            customColorHex = theme.progressColorHex,
            trackHex = theme.progressTrackHex,
            overlayMode = theme.progressOverlayMode,
            overlayImagePath = theme.progressImagePath,
            overlayAlpha = theme.progressImageAlpha
        )

        provideContent {
            Square2x2GlassContent(
                status = status,
                bgColor = Color(WidgetBitmapFactory.parseColorSafe(theme.glassBgHex, 0xFF141824.toInt()))
                    .copy(alpha = theme.glassAlpha.coerceIn(0.25f, 1f)),
                borderColor = Color(WidgetBitmapFactory.parseColorSafe(theme.borderHex, 0x66FFFFFF)),
                primaryTextColor = Color(WidgetBitmapFactory.parseColorSafe(theme.textPrimaryHex, 0xFFFFFFFF.toInt())),
                secondaryTextColor = Color(WidgetBitmapFactory.parseColorSafe(theme.textSecondaryHex, 0xFFB8C4E0.toInt())),
                emojiText = activeVisual.emoji,
                mediaBitmap = mediaBitmap,
                progressBitmap = progressBitmap
            )
        }
    }
}

@Composable
private fun Square2x2GlassContent(
    status: ScheduleStatus,
    bgColor: Color,
    borderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    emojiText: String,
    mediaBitmap: Bitmap?,
    progressBitmap: Bitmap
) {
    val stateTitle = when (status) {
        is ScheduleStatus.Lesson -> "УРОК ${status.lesson.number}"
        is ScheduleStatus.Break -> "ПЕРЕМЕНА"
        is ScheduleStatus.Rest -> "ВІДПОЧИНОК"
    }

    val mainTitle = when (status) {
        is ScheduleStatus.Lesson -> status.lesson.subject
        is ScheduleStatus.Break -> "Далі: ${status.nextLesson.subject}"
        is ScheduleStatus.Rest -> "Відпочинок"
    }

    val subTitle = when (status) {
        is ScheduleStatus.Lesson -> "Залишилось ${ScheduleEngine.formatMinutes(status.remainingMinutes)}"
        is ScheduleStatus.Break -> "Через ${ScheduleEngine.formatMinutes(status.remainingMinutes)}"
        is ScheduleStatus.Rest -> status.subtitle
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(borderColor))
            .padding(1.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(bgColor))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stateTitle,
                    style = TextStyle(
                        color = ColorProvider(secondaryTextColor),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )

                Spacer(modifier = GlanceModifier.width(8.dp))

                if (mediaBitmap != null) {
                    Image(
                        provider = ImageProvider(mediaBitmap),
                        contentDescription = null,
                        modifier = GlanceModifier.size(34.dp)
                    )
                } else {
                    Text(
                        text = emojiText,
                        style = TextStyle(fontSize = 22.sp),
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            Column(modifier = GlanceModifier.fillMaxWidth()) {
                Text(
                    text = mainTitle,
                    style = TextStyle(
                        color = ColorProvider(primaryTextColor),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = subTitle,
                    style = TextStyle(
                        color = ColorProvider(secondaryTextColor),
                        fontSize = 12.sp
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            Image(
                provider = ImageProvider(progressBitmap),
                contentDescription = null,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(12.dp)
            )
        }
    }
}

class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ScheduleAlarmScheduler.scheduleNextBell(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        ScheduleAlarmScheduler.scheduleNextBell(context)
    }
}
