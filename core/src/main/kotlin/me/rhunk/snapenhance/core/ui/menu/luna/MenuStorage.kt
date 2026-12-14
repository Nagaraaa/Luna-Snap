package me.rhunk.snapenhance.core.ui.menu.luna

import android.content.Context

// Private to this process's host application. Never put media, names or raw IDs here.
internal class MenuStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("luna_menu_v1", Context.MODE_PRIVATE)

    fun read(key: String?) = key?.let { runCatching { SendPreset.decode(prefs.getString(it, null)) }.getOrNull() }
    fun save(key: String?, preset: SendPreset?) {
        if (key == null) return
        val editor = prefs.edit()
        if (preset == null) editor.remove(key) else editor.putString(key, preset.encode())
        editor.apply()
    }

    var pin: String?
        get() = runCatching { prefs.getString("pin", null) }.getOrNull()
        set(value) { prefs.edit().putString("pin", value).apply() }

    private fun fraction(key: String, fallback: Float) =
        dockFraction(runCatching { prefs.getFloat(key, fallback) }.getOrDefault(fallback), fallback)

    val x get() = fraction("x", 1f)
    val y get() = fraction("y", .38f)
    fun place(x: Float, y: Float) { prefs.edit().putFloat("x", x).putFloat("y", y).apply() }
}
