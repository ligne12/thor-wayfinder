package app.wayfinder.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class OpeningLayoutTest {
    @Test fun theDevicesOwnLayoutOpens_untilAnotherIsPickedOverIt() {
        val device = defaultLayoutIds(listOf(Locale.FRANCE)).first()
        assertEquals("fr_FR", device)
        assertEquals(device, openingLayout(null, null, device))               // never picked
        assertEquals(device, openingLayout("en_US", null, device))            // picked before this was kept: the Thor's QWERTY
        assertEquals("en_US", openingLayout("en_US", "fr_FR", device))      // picked with the device in French: kept
        assertEquals(device, openingLayout("en_US", "de_DE", device))         // the device changed language since
    }
}
