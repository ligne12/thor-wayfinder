package app.wayfinder.deck

import org.junit.Assert.assertEquals
import org.junit.Test

/** iiSU fork: PC and Pads never open over a game that has its own page on the bottom screen. */
class GameScreenTest {
    private fun screen(used: Int, app: String?, topApp: String?, game: Boolean = true, picture: Boolean = false) =
        DeckHoldRules.overItsPage(used, 0, app, topApp, game) { picture }

    @Test fun theGameIsOverItsPage() = assertEquals(0, screen(4, "droiddeck", "droiddeck"))

    @Test fun aDesktopOnTheBottomIsTheGame() = assertEquals(4, screen(4, "droiddeck", "droiddeck", picture = true))

    @Test fun anythingElseIsTheScreenInUse() {
        assertEquals(0, screen(0, "droiddeck", "droiddeck"))
        assertEquals(4, screen(4, "chrome", "droiddeck"))
        assertEquals(4, screen(4, "chrome", "chrome", game = false))
        assertEquals(4, screen(4, null, null))
    }
}
