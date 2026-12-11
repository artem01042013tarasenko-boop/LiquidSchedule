package com.artem.liquidschedule.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.artem.liquidschedule.domain.CustomScheduleStore
import com.artem.liquidschedule.model.MediaBadgeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

private val Context.artemScheduleStore by preferencesDataStore(name = "artem_schedule_glass_v1")

class CustomScheduleRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val KEY_STORE = stringPreferencesKey("custom_schedule_store_json")

    val storeFlow: Flow<CustomScheduleStore> = context.artemScheduleStore.data.map { prefs ->
        val raw = prefs[KEY_STORE]
        if (raw.isNullOrBlank()) CustomScheduleStore()
        else runCatching { json.decodeFromString<CustomScheduleStore>(raw) }
            .getOrDefault(CustomScheduleStore())
    }

    suspend fun getCurrent(): CustomScheduleStore = storeFlow.first()

    suspend fun update(transform: (CustomScheduleStore) -> CustomScheduleStore) {
        context.artemScheduleStore.edit { prefs ->
            val current = prefs[KEY_STORE]?.let {
                runCatching { json.decodeFromString<CustomScheduleStore>(it) }.getOrNull()
            } ?: CustomScheduleStore()
            prefs[KEY_STORE] = json.encodeToString(transform(current))
        }
    }

    suspend fun importMedia(uri: Uri, tag: String): Pair<String, MediaBadgeType>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri).orEmpty().lowercase()
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                val isGif = mime.contains("gif") || ext == "gif" || uri.toString().lowercase().endsWith(".gif")

                val dir = File(context.filesDir, "glass_assets").apply { mkdirs() }
                val file = File(dir, "${tag}_${System.currentTimeMillis()}.${if (isGif) "gif" else "png"}")

                resolver.openInputStream(uri)?.use { input ->
                    if (isGif) {
                        FileOutputStream(file).use { out -> input.copyTo(out) }
                    } else {
                        val bmp = BitmapFactory.decodeStream(input) ?: return@withContext null
                        val scaled = scaleMax(bmp, 640)
                        FileOutputStream(file).use { out -> scaled.compress(Bitmap.CompressFormat.PNG, 92, out) }
                        if (scaled != bmp) bmp.recycle()
                        scaled.recycle()
                    }
                } ?: return@withContext null

                file.absolutePath to (if (isGif) MediaBadgeType.GIF else MediaBadgeType.IMAGE)
            }.getOrNull()
        }

    private fun scaleMax(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }
}
