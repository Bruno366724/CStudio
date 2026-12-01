package com.example.cstudio

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cstudio.color.SavedPalettesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedPalettesRepositoryTest {
    @Test
    fun namedPalettesPersistColorsAndRejectDuplicates() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences(
            "palette-test",
            Context.MODE_PRIVATE
        )
        preferences.edit().clear().commit()
        val repository = SavedPalettesRepository(preferences)

        try {
            assertTrue(repository.createPalette("Tonos cálidos", 0xFFFF0000.toInt()))
            assertFalse(repository.createPalette(" tonos cálidos ", 0xFF00FF00.toInt()))
            assertTrue(repository.addColor("Tonos cálidos", 0xFF00FF00.toInt()))
            assertFalse(repository.addColor("Tonos cálidos", 0xFF00FF00.toInt()))

            val restored = SavedPalettesRepository(preferences).getPalettes()
            assertEquals("Tonos cálidos", restored.single().name)
            assertEquals(
                listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt()),
                restored.single().colors
            )
        } finally {
            preferences.edit().clear().commit()
        }
    }
}
