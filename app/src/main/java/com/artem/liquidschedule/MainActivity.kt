package com.artem.liquidschedule

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.artem.liquidschedule.data.CustomScheduleRepository
import com.artem.liquidschedule.domain.CustomScheduleStore
import com.artem.liquidschedule.domain.ExactScheduleEngine
import com.artem.liquidschedule.domain.ScheduleEngine
import com.artem.liquidschedule.domain.TimedLesson
import com.artem.liquidschedule.model.*
import com.artem.liquidschedule.ocr.ScheduleOcrParser
import com.artem.liquidschedule.widget.ScheduleAlarmScheduler
import com.artem.liquidschedule.widget.ScheduleGlanceWidget
import com.artem.liquidschedule.widget.WidgetBitmapFactory
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LiquidScheduleApp()
        }
    }
}

@Composable
fun LiquidScheduleApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { CustomScheduleRepository(context) }
    val store by repo.storeFlow.collectAsState(initial = CustomScheduleStore())

    val gifImageLoader = remember {
        ImageLoader.Builder(context)
            .components {
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            kotlinx.coroutines.delay(1000L)
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var ocrStatusMsg by remember { mutableStateOf<String?>(null) }

    val schedulePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                ocrStatusMsg = "Розпізнаю текст з фото..."
                val parsed = ScheduleOcrParser.recognizeFromUri(context, uri)
                parsed.onSuccess { weekMap ->
                    val imported = mutableListOf<TimedLesson>()
                    weekMap.forEach { (dayInt, list) ->
                        list.forEachIndexed { idx, item ->
                            val startHour = 8 + idx
                            imported += TimedLesson(
                                id = "ocr_${dayInt}_${idx}_${System.currentTimeMillis()}",
                                dayOfWeek = dayInt,
                                mode = "Розклад",
                                slotNumber = item.number,
                                startTime = String.format("%02d:15", startHour.coerceAtMost(20)),
                                endTime = String.format("%02d:55", startHour.coerceAtMost(20)),
                                subject = item.subject,
                                room = item.room
                            )
                        }
                    }
                    if (imported.isNotEmpty()) {
                        repo.update { current ->
                            val keptWeekends = current.lessons.filter { it.dayOfWeek >= 6 }
                            current.copy(lessons = imported + keptWeekends)
                        }
                        ScheduleGlanceWidget().updateAll(context)
                        ScheduleAlarmScheduler.scheduleNextBell(context)
                        ocrStatusMsg = "Додано ${imported.size} уроків — перевір час у вкладці «Розклад»"
                    } else {
                        ocrStatusMsg = "Текст не розпізнано — додай або відредагуй вручну"
                    }
                }.onFailure {
                    ocrStatusMsg = "Помилка OCR: ${it.localizedMessage}"
                }
            }
        }
    }

    val status = remember(store, now) { ExactScheduleEngine.evaluate(store, now) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A0E1A),
                        Color(0xFF171E36),
                        Color(0xFF0D111D)
                    )
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                LiquidGlassNavBar(
                    selectedTab = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                when (selectedTab) {
                    0 -> Widget2x2PreviewScreen(
                        store = store,
                        status = status,
                        gifImageLoader = gifImageLoader,
                        ocrStatusMsg = ocrStatusMsg,
                        onPickSchedulePhoto = { schedulePhotoPicker.launch("image/*") },
                        onForceSync = {
                            scope.launch {
                                ScheduleGlanceWidget().updateAll(context)
                                ScheduleAlarmScheduler.scheduleNextBell(context)
                                ocrStatusMsg = "Віджет 2×2 та будильник дзвінків оновлено"
                            }
                        }
                    )
                    1 -> ScheduleEditorScreen(
                        store = store,
                        onSaveLessons = { newList ->
                            scope.launch {
                                repo.update { it.copy(lessons = newList) }
                                ScheduleGlanceWidget().updateAll(context)
                                ScheduleAlarmScheduler.scheduleNextBell(context)
                            }
                        }
                    )
                    2 -> GlassCustomizerScreen(
                        store = store,
                        gifImageLoader = gifImageLoader,
                        onUpdateTheme = { newTheme ->
                            scope.launch {
                                repo.update { it.copy(theme = newTheme) }
                                ScheduleGlanceWidget().updateAll(context)
                            }
                        },
                        onImportMedia = { uri, tag, onDone ->
                            scope.launch {
                                val imported = repo.importMedia(uri, tag)
                                onDone(imported)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Int = 26,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.05f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shape = shape
            )
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun LiquidGlassNavBar(selectedTab: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple(0, "Віджет 2×2", Icons.Rounded.Widgets),
        Triple(1, "Розклад", Icons.Rounded.CalendarMonth),
        Triple(2, "Liquid Glass", Icons.Rounded.Palette)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xCC131828))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEach { (idx, label, icon) ->
            val active = selectedTab == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (active) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) Color.White else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        color = if (active) Color.White else Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun Widget2x2PreviewScreen(
    store: CustomScheduleStore,
    status: ScheduleStatus,
    gifImageLoader: ImageLoader,
    ocrStatusMsg: String?,
    onPickSchedulePhoto: () -> Unit,
    onForceSync: () -> Unit
) {
    val theme = store.theme
    val activeVisual = when (status) {
        is ScheduleStatus.Lesson -> theme.lessonVisual
        is ScheduleStatus.Break -> theme.breakVisual
        is ScheduleStatus.Rest -> theme.restVisual
    }

    val progressBmp = remember(status, theme) {
        WidgetBitmapFactory.createProgressBitmap(
            widthPx = 560,
            heightPx = 44,
            progress = status.progress,
            styleMode = theme.progressMode,
            customColorHex = theme.progressColorHex,
            trackHex = theme.progressTrackHex,
            overlayMode = theme.progressOverlayMode,
            overlayImagePath = theme.progressImagePath,
            overlayAlpha = theme.progressImageAlpha
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Liquid Glass · Віджет 2×2",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(14.dp))

        val bgCol = Color(WidgetBitmapFactory.parseColorSafe(theme.glassBgHex, 0xFF141824.toInt()))
            .copy(alpha = theme.glassAlpha.coerceIn(0.25f, 1f))
        val borderCol = Color(WidgetBitmapFactory.parseColorSafe(theme.borderHex, 0x66FFFFFF))
        val primaryCol = Color(WidgetBitmapFactory.parseColorSafe(theme.textPrimaryHex, 0xFFFFFFFF.toInt()))
        val secondaryCol = Color(WidgetBitmapFactory.parseColorSafe(theme.textSecondaryHex, 0xFFB8C4E0.toInt()))

        Box(
            modifier = Modifier
                .size(210.dp)
                .clip(RoundedCornerShape(theme.cornerRadiusDp.dp))
                .background(bgCol)
                .border(1.5.dp, borderCol, RoundedCornerShape(theme.cornerRadiusDp.dp))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (status) {
                            is ScheduleStatus.Lesson -> "УРОК ${status.lesson.number}"
                            is ScheduleStatus.Break -> "ПЕРЕМЕНА"
                            is ScheduleStatus.Rest -> "ВІДПОЧИНОК"
                        },
                        color = secondaryCol,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if ((activeVisual.type == MediaBadgeType.IMAGE || activeVisual.type == MediaBadgeType.GIF) &&
                        activeVisual.localFilePath != null
                    ) {
                        AsyncImage(
                            model = File(activeVisual.localFilePath),
                            imageLoader = gifImageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Text(text = activeVisual.emoji, fontSize = 26.sp)
                    }
                }

                Column {
                    Text(
                        text = when (status) {
                            is ScheduleStatus.Lesson -> status.lesson.subject
                            is ScheduleStatus.Break -> "Далі: ${status.nextLesson.subject}"
                            is ScheduleStatus.Rest -> "Відпочинок"
                        },
                        color = primaryCol,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (status) {
                            is ScheduleStatus.Lesson -> "Залишилось ${ScheduleEngine.formatMinutes(status.remainingMinutes)}"
                            is ScheduleStatus.Break -> "Через ${ScheduleEngine.formatMinutes(status.remainingMinutes)}"
                            is ScheduleStatus.Rest -> status.subtitle
                        },
                        color = secondaryCol,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }

                Image(
                    bitmap = progressBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Швидкі дії",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPickSchedulePhoto,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.ImageSearch, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Фото розкладу", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onForceSync,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Оновити 2×2", maxLines = 1)
                }
            }
            if (ocrStatusMsg != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = ocrStatusMsg, color = Color(0xFF93C5FD), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ScheduleEditorScreen(
    store: CustomScheduleStore,
    onSaveLessons: (List<TimedLesson>) -> Unit
) {
    var selectedDay by remember { mutableIntStateOf(1) }
    val dayNames = mapOf(
        1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт", 5 to "Пт", 6 to "Сб", 7 to "Нд"
    )
    val dayLessons = remember(store.lessons, selectedDay) {
        store.lessons.filter { it.dayOfWeek == selectedDay }.sortedBy { it.startTime }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text("Розклад і дзвінки", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (1..7).forEach { d ->
                val active = d == selectedDay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color(0xFF3B82F6) else Color.White.copy(alpha = 0.08f))
                        .clickable { selectedDay = d }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(dayNames[d].orEmpty(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (dayLessons.isEmpty()) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Уроків немає — у виджеті буде статус «Відпочинок» 🛏️", color = Color.White)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(dayLessons, key = { it.id }) { item ->
                    LiquidGlassCard(cornerRadius = 18, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${item.startTime}–${item.endTime} · ${item.mode}",
                                    color = Color(0xFF93C5FD),
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = item.subject,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = {
                                    onSaveLessons(store.lessons.filterNot { it.id == item.id })
                                }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFF87171))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassCustomizerScreen(
    store: CustomScheduleStore,
    gifImageLoader: ImageLoader,
    onUpdateTheme: (WidgetThemeConfig) -> Unit,
    onImportMedia: (Uri, String, (Pair<String, MediaBadgeType>?) -> Unit) -> Unit
) {
    val theme = store.theme
    var pendingTarget by remember { mutableStateOf("progress") }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportMedia(uri, pendingTarget) { imported ->
                if (imported != null) {
                    val (path, type) = imported
                    val updated = when (pendingTarget) {
                        "progress" -> theme.copy(
                            progressImagePath = path,
                            progressOverlayMode = if (theme.progressOverlayMode == ProgressOverlayMode.NONE)
                                ProgressOverlayMode.FILL_MASK else theme.progressOverlayMode
                        )
                        "lesson" -> theme.copy(
                            lessonVisual = StateVisualConfig(type = type, emoji = theme.lessonVisual.emoji, localFilePath = path)
                        )
                        "break" -> theme.copy(
                            breakVisual = StateVisualConfig(type = type, emoji = theme.breakVisual.emoji, localFilePath = path)
                        )
                        "rest" -> theme.copy(
                            restVisual = StateVisualConfig(type = type, emoji = theme.restVisual.emoji, localFilePath = path)
                        )
                        else -> theme
                    }
                    onUpdateTheme(updated)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Кастомізація Liquid Glass", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Полоса прогресу", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = theme.progressMode == ProgressStyleMode.RAINBOW,
                    onClick = { onUpdateTheme(theme.copy(progressMode = ProgressStyleMode.RAINBOW)) },
                    label = { Text("Райдуга") }
                )
                FilterChip(
                    selected = theme.progressMode == ProgressStyleMode.CUSTOM_COLOR,
                    onClick = { onUpdateTheme(theme.copy(progressMode = ProgressStyleMode.CUSTOM_COLOR)) },
                    label = { Text("Свій колір") }
                )
            }

            if (theme.progressMode == ProgressStyleMode.CUSTOM_COLOR) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("#38BDF8", "#A855F7", "#22C55E", "#F97316", "#EC4899").forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(WidgetBitmapFactory.parseColorSafe(hex, 0xFF38BDF8.toInt())))
                                .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                .clickable { onUpdateTheme(theme.copy(progressColorHex = hex)) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Знімок на полосі прогресу", color = Color(0xFFCBD5E1), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        pendingTarget = "progress"
                        mediaPicker.launch("image/*")
                    }
                ) {
                    Text("Обрати знімок")
                }
                if (theme.progressImagePath != null) {
                    TextButton(
                        onClick = {
                            onUpdateTheme(theme.copy(progressImagePath = null, progressOverlayMode = ProgressOverlayMode.NONE))
                        }
                    ) {
                        Text("Прибрати", color = Color(0xFFF87171))
                    }
                }
            }

            Text("Прозорість скла: ${(theme.glassAlpha * 100).toInt()}%", color = Color(0xFFCBD5E1), fontSize = 12.sp)
            Slider(
                value = theme.glassAlpha,
                onValueChange = { onUpdateTheme(theme.copy(glassAlpha = it)) },
                valueRange = 0.25f..1.0f
            )
        }

        StateVisualEditorCard(
            title = "Стан: Урок",
            visual = theme.lessonVisual,
            gifImageLoader = gifImageLoader,
            onPickMedia = {
                pendingTarget = "lesson"
                mediaPicker.launch("image/*")
            },
            onChange = { onUpdateTheme(theme.copy(lessonVisual = it)) }
        )

        StateVisualEditorCard(
            title = "Стан: Перемена",
            visual = theme.breakVisual,
            gifImageLoader = gifImageLoader,
            onPickMedia = {
                pendingTarget = "break"
                mediaPicker.launch("image/*")
            },
            onChange = { onUpdateTheme(theme.copy(breakVisual = it)) }
        )

        StateVisualEditorCard(
            title = "Стан: Відпочинок",
            visual = theme.restVisual,
            gifImageLoader = gifImageLoader,
            onPickMedia = {
                pendingTarget = "rest"
                mediaPicker.launch("image/*")
            },
            onChange = { onUpdateTheme(theme.copy(restVisual = it)) }
        )
    }
}

@Composable
private fun StateVisualEditorCard(
    title: String,
    visual: StateVisualConfig,
    gifImageLoader: ImageLoader,
    onPickMedia: () -> Unit,
    onChange: (StateVisualConfig) -> Unit
) {
    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (visual.localFilePath != null) {
                AsyncImage(
                    model = File(visual.localFilePath),
                    imageLoader = gifImageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Text(visual.emoji, fontSize = 24.sp)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPickMedia, shape = RoundedCornerShape(14.dp)) {
                Text("Своє фото / GIF")
            }
            if (visual.localFilePath != null) {
                OutlinedButton(
                    onClick = { onChange(visual.copy(type = MediaBadgeType.EMOJI, localFilePath = null)) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Смайл")
                }
            }
        }
    }
}
