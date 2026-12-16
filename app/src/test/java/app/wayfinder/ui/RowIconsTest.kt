package app.wayfinder.ui

import app.wayfinder.NavCard
import app.wayfinder.NavCards
import org.junit.Assert.assertEquals
import org.junit.Test

class RowIconsTest {
    @Test fun everySettingHasItsPicture() {
        val cards = NavCards::class.java.declaredMethods.filter { it.name.startsWith("get") && it.returnType == NavCard::class.java && it.parameterCount == 0 }
            .map { it.isAccessible = true; it.invoke(NavCards) as NavCard }
        assert(cards.size > 80) { "${cards.size} cards" }
        assertEquals(emptyList<String>(), cards.map { it.title }.distinct().filter { RowIcons.of(it) == null })
    }
}
