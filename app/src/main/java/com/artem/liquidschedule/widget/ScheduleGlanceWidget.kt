package com.artem.liquidschedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.background
import androidx.glance.layout.*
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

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
    mediaBitmap: android.graphics.Bitmap?,
    progressBitmap: android.graphics.Bitmap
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
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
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
        appWidgetManager: android.appwidget.AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        ScheduleAlarmScheduler.scheduleNextBell(context)
    }
}

class ScheduleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduleGlanceWidget().updateAll(context)
                ScheduleAlarmScheduler.scheduleNextBell(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

object ScheduleAlarmScheduler {
    private const val REQ_CODE = 7071

    fun scheduleNextBell(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            val repo = CustomScheduleRepository(context)
            val store = repo.getCurrent()
            val nextTime = ExactScheduleEngine.nextAlarmTrigger(store, LocalDateTime.now())
            val triggerMillis = nextTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ScheduleAlarmReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getBroadcast(context, REQ_CODE, intent, flags)

            alarmManager.cancel(pi)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        }
    }
}
