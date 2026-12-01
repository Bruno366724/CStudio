package com.example.cstudio.color

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class SavedPalette(
    val name: String,
    val colors: List<Int>
)

class SavedPalettesRepository(
    private val preferences: SharedPreferences
) {
    fun getPalettes(): List<SavedPalette> {
        val stored = preferences.getString(KEY_PALETTES, null) ?: return emptyList()
        val palettes = try {
            JSONArray(stored)
        } catch (_: JSONException) {
            return emptyList()
        }

        val result = ArrayList<SavedPalette>(palettes.length())
        val names = HashSet<String>()
        for (index in 0 until palettes.length()) {
            val palette = palettes.optJSONObject(index) ?: continue
            val name = palette.optString("name").trim()
            val normalizedName = name.lowercase()
            if (name.isEmpty() || !names.add(normalizedName)) continue

            val storedColors = palette.optJSONArray("colors") ?: continue
            val colors = ArrayList<Int>(storedColors.length())
            val seenColors = HashSet<Int>()
            for (colorIndex in 0 until storedColors.length()) {
                val color = (storedColors.opt(colorIndex) as? String)
                    ?.let(ColorUtils::parseHex)
                    ?: continue
                if (seenColors.add(color)) colors.add(color)
            }
            result.add(SavedPalette(name, colors))
        }
        return result
    }

    fun createPalette(name: String, initialColor: Int): Boolean {
        val normalizedName = name.trim()
        if (normalizedName.isEmpty()) return false
        val palettes = getPalettes()
        if (palettes.any { it.name.equals(normalizedName, ignoreCase = true) }) return false
        savePalettes(palettes + SavedPalette(normalizedName, listOf(initialColor)))
        return true
    }

    fun addColor(name: String, color: Int): Boolean {
        val palettes = getPalettes().toMutableList()
        val index = palettes.indexOfFirst { it.name == name }
        if (index < 0 || color in palettes[index].colors) return false
        palettes[index] = palettes[index].copy(colors = palettes[index].colors + color)
        savePalettes(palettes)
        return true
    }

    fun deletePalette(name: String): Boolean {
        val palettes = getPalettes()
        val remaining = palettes.filterNot { it.name == name }
        if (remaining.size == palettes.size) return false
        savePalettes(remaining)
        return true
    }

    private fun savePalettes(palettes: List<SavedPalette>) {
        val serialized = JSONArray().apply {
            palettes.forEach { palette ->
                put(
                    JSONObject()
                        .put("name", palette.name)
                        .put(
                            "colors",
                            JSONArray().apply {
                                palette.colors.forEach {
                                    put(ColorUtils.toHex(it, includeAlpha = true))
                                }
                            }
                        )
                )
            }
        }
        preferences.edit().putString(KEY_PALETTES, serialized.toString()).apply()
    }

    private companion object {
        const val KEY_PALETTES = "cstudio_saved_palettes"
    }
}
