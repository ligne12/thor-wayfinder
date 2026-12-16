package app.wayfinder.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** iiSU's settings, measured on the Thor in both themes (0.0.7.5, 2026-12-16). */
class IisuSurfacesTest {
    private fun close(a: Color, b: Long, by: Int = 3) = maxOf(abs(a.red - Color(b).red), abs(a.green - Color(b).green), abs(a.blue - Color(b).blue)) <= by / 255f
    private fun contrast(a: Color, b: Color) = TokenArgb.contrast(TokenArgb.of(a.toArgb()), TokenArgb.of(b.toArgb()))
    private val dark = IisuLook().glass(true); private val light = IisuLook().glass(false)

    @Test fun pageAndCard_areIisus() {
        assertTrue(close(menuPage(dark), 0xFF252526)); assertTrue(close(menuPage(light), 0xFFDFE3E7))
        assertTrue(close(menuCard(dark), 0xFF2D2F32)); assertTrue(close(menuCard(light), 0xFFF4F7F8))
    }

    /** A card stands apart by its tone, lighter than its page in both themes: it was the page's own colour, and needed a heavy line. */
    @Test fun card_isLighterThanItsPage() {
        for (g in listOf(dark, light)) assertTrue(contrast(menuCard(g), menuPage(g)) >= 1.12)
    }

    @Test fun text_readsOnTheCardAndOnThePage() {
        for (g in listOf(dark, light)) for (under in listOf(menuCard(g), menuPage(g))) {
            assertTrue(contrast(g.textPrimary.compositeOver(under), under) >= 6.0)
            assertTrue(contrast(g.textSecondary.compositeOver(under), under) >= 4.5)
            assertTrue(contrast(g.textTertiary.compositeOver(under), under) >= 3.0)
        }
    }

    @Test fun haptics_readFromIisusFile() {
        val entry = { k: String, v: String -> byteArrayOf(0x0A, (k.length + v.length + 6).toByte(), 0x0A, k.length.toByte()) + k.toByteArray() +
            byteArrayOf(0x12, (v.length + 2).toByte(), 0x2A, v.length.toByte()) + v.toByteArray() }
        assertEquals("strong", IisuLookParser.parse(entry("haptic_feedback_level", "strong")).haptics)
        assertEquals(null, IisuLookParser.parse(entry("theme_mode", "DARK")).haptics)
    }

    // Thomas's own selection gradient on the Thor (pale pink to light green), and dark ones
    @Test fun selectionGradient_fillsWhatIsOn_andStaysReadable() {
        assertEquals(listOf(Color(IisuLook.SKY), Color(IisuLook.ACCENT), Color(IisuLook.ACCENT2)), IisuLook().glass(true).accentStops)
        for ((from, to) in listOf(0xFFFFEEEE to 0xFFA4FF77, 0xFF1E3A8A to 0xFF6B21A8, 0xFF000000 to 0xFF222222)) for (isDark in listOf(true, false)) {
            val g = IisuLook(customGradient = true, focus = from.toInt(), focusSecondary = to.toInt()).glass(isDark)
            assertEquals(Color(from), g.accentStops.first()); assertEquals(Color(to), g.accentStops.last())
            for (under in listOf(menuCard(g), menuPage(g))) {
                assertTrue("icon %08X dark=$isDark".format(from), contrast(g.accent, under) >= 3.0)
                assertTrue("word %08X dark=$isDark".format(from), contrast(g.accentInk, under) >= 4.5)
            }
            for (stop in g.accentStops) assertTrue("on it %08X".format(from), contrast(g.onAccent, stop) >= 4.5)
        }
    }
}
