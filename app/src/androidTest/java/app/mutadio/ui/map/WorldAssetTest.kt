package app.mutadio.ui.map

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mutadio.core.geo.WorldDots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens the packaged asset exactly as the app does. This is the only test that
 * proves the binary is merged into the APK with the right byte order and bit
 * packing.
 */
@RunWith(AndroidJUnit4::class)
class WorldAssetTest {

    @Test
    fun assetParsesWithDimensionsAndKnownLandSeaSamples() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("world_dots.bin").use { it.readBytes() }

        val dots = WorldDots.parse(bytes)

        assertEquals(720, dots.width)
        assertEquals(360, dots.height)
        assertEquals(32_408, bytes.size)
        assertEquals(85_959, dots.dotCount())
        assertTrue(dots.isLand(x = 386, y = 74)) // Berlin
        assertTrue(dots.isLand(x = 380, y = 134)) // Sahara
        assertTrue(dots.isLand(x = 360, y = 340)) // Antarctica
        assertFalse(dots.isLand(x = 300, y = 180)) // mid-Atlantic
        assertFalse(dots.isLand(x = 60, y = 180)) // mid-Pacific
    }
}
