package com.photosam84.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.photosam84.app.domain.model.RecentItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Simple JSON backed store for the "recent files" gallery and app settings. */
@Singleton
class RecentsStore @Inject constructor(private val context: Context) {

    private val file = File(context.filesDir, "recents.json")
    private val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }

    fun load(): List<RecentItem> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val path = o.optString("path")
                if (path.isNotEmpty() && !File(path).exists()) return@mapNotNull null
                RecentItem(
                    name = o.optString("name", "Image"),
                    path = path,
                    kind = o.optString("kind", "IMAGE"),
                    timestamp = o.optLong("timestamp"),
                    width = o.optInt("width"),
                    height = o.optInt("height"),
                    thumbPath = o.optString("thumbPath").takeIf { it.isNotEmpty() }
                )
            }.sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    fun saveThumb(key: String, bitmap: Bitmap): String? {
        return runCatching {
            val out = File(thumbDir, "${key.hashCode().toUInt()}.jpg")
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            out.absolutePath
        }.getOrNull()
    }

    fun loadThumb(path: String?): Bitmap? {
        if (path.isNullOrEmpty()) return null
        val f = File(path)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }

    fun add(item: RecentItem) {
        val items = load().filterNot { it.path == item.path }.toMutableList()
        items.add(0, item)
        write(items.take(30))
    }

    fun remove(path: String) {
        write(load().filterNot { it.path == path })
    }

    private fun write(items: List<RecentItem>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { it ->
                arr.put(JSONObject().apply {
                    put("name", it.name)
                    put("path", it.path)
                    put("kind", it.kind)
                    put("timestamp", it.timestamp)
                    put("width", it.width)
                    put("height", it.height)
                    put("thumbPath", it.thumbPath ?: "")
                })
            }
            file.writeText(arr.toString())
        }
    }
}

@Singleton
class SettingsStore @Inject constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("photosam84_settings", Context.MODE_PRIVATE)

    var themeId: Int
        get() = prefs.getInt("theme_id", 1)
        set(v) = prefs.edit().putInt("theme_id", v).apply()
    var darkMode: Int // 0 auto, 1 light, 2 dark
        get() = prefs.getInt("dark_mode", 0)
        set(v) = prefs.edit().putInt("dark_mode", v).apply()
    var dynamicColor: Boolean
        get() = prefs.getBoolean("dynamic_color", false)
        set(v) = prefs.edit().putBoolean("dynamic_color", v).apply()
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(v) = prefs.edit().putBoolean("haptics", v).apply()
    var stylusOnly: Boolean
        get() = prefs.getBoolean("stylus_only", false)
        set(v) = prefs.edit().putBoolean("stylus_only", v).apply()
    var invertGestures: Boolean
        get() = prefs.getBoolean("invert_gestures", false)
        set(v) = prefs.edit().putBoolean("invert_gestures", v).apply()
    var oneHand: Boolean
        get() = prefs.getBoolean("one_hand", false)
        set(v) = prefs.edit().putBoolean("one_hand", v).apply()
    var largeText: Boolean
        get() = prefs.getBoolean("large_text", false)
        set(v) = prefs.edit().putBoolean("large_text", v).apply()
    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(v) = prefs.edit().putBoolean("onboarding_done", v).apply()
    var snapRotation: Boolean
        get() = prefs.getBoolean("snap_rotation", true)
        set(v) = prefs.edit().putBoolean("snap_rotation", v).apply()
}
