package app.wayfinder

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wayfinder.ui.FocusableGlass
import app.wayfinder.ui.Icon
import app.wayfinder.ui.IisuTab
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Radii
import app.wayfinder.ui.Text
import app.wayfinder.ui.fieldSurface
import app.wayfinder.ui.glassSurface
import app.wayfinder.ui.requestAfterLayout
import app.wayfinder.ui.scrollFade
import kotlinx.coroutines.flow.first

/*
 * iiSU fork: the app as iiSU's settings — a rail of its parts on the left, the part in view beside it. Where the screen is too
 * narrow for both (the Thor's bottom one) the home lists the parts, and each fills the screen.
 */

/** A part of the app: its page, its icon, what its row says in the home's list. */
internal class Door(val page: String, val icon: ImageVector, val says: (android.content.Context) -> String) {
    /** The home is the rail's own "Overview". */
    val name get() = when (page) { HubPage.HOME -> "Overview"; HubPage.HINTS -> "Hints"; HubPage.HELP -> "Help"; else -> NavPages.title(page) }
}

internal object HubRailRules {
    /** Room for the rail and a page as wide as the bottom screen. */
    const val MIN_WIDTH_DP = 700

    /** The pages that keep the whole screen: the tour, the Test page (every button is under test), Game controls over a game. */
    fun shown(page: String, widthDp: Int): Boolean = widthDp >= MIN_WIDTH_DP && page != HubPage.TOUR && page != HubPage.PADTEST &&
        !page.startsWith("padtest:") && !page.startsWith("play:")
}

/** The rail's own focus targets, one a part; a page sends Left to the one it belongs to. null = no rail beside it. */
internal class RailFocus { private val byPage = HashMap<String, FocusRequester>(); fun of(page: String) = byPage.getOrPut(page) { FocusRequester() } }
internal val LocalRail = compositionLocalOf<FocusRequester?> { null }

/** The parts in order: what you set most first; a part turned off (Features) has no door. */
internal fun hubDoors(): List<Door> = listOfNotNull(
    Door(HubPage.SCREENS, Icons.Rounded.ViewAgenda, ::screensSummary),
    Door(HubPage.CONTROLLER, Icons.Rounded.SportsEsports) { controllerSummary() },
    Door(HubPage.APPS, Icons.Rounded.Apps) { appsSummary() },
    Door(HubPage.BATTERY, Icons.Rounded.BatteryChargingFull) { batterySummary() },
    Door(HubPage.PANEL, Icons.Rounded.Dashboard, ::panelSummary),
    Door(HubPage.KEYBOARD, Icons.Rounded.Keyboard, ::keyboardSummary),
    Door(HubPage.SOUND, Icons.AutoMirrored.Rounded.VolumeUp) { soundSummary() },
    Door(HubPage.LIGHTS, Icons.Rounded.Lightbulb) { lightsSummary() }.takeIf { CardVisibility.pageShown(HubPage.LIGHTS) },
    Door(HubPage.APPEARANCE, Icons.Rounded.Palette) { appearanceSummary() },
    Door(HubPage.HINTS, Icons.Rounded.ChatBubble) { hintsSummary() },
    Door(HubPage.FEATURES, Icons.Rounded.ToggleOn) { featuresSummary() },
    Door(HubPage.LANGUAGE, Icons.Rounded.Translate, ::languageSummary),
    Door(HubPage.HELP, Icons.AutoMirrored.Rounded.HelpOutline, ::helpSummary),
)

private val ROW = 47.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun HubRail(page: String, focus: RailFocus, go: (String) -> Unit) {
    val g = LocalGlass.current
    val here = hubTop(page)
    val scroll = rememberScrollState()
    // on the overview the controller is in the rail, on the part it came from (the service off: on the button that turns it on)
    LaunchedEffect(page) {
        if (page == HubPage.HOME && ForegroundAppService.isRunning) focus.of(lastHubCard ?: HubPage.HOME).requestAfterLayout()
    }
    val parts = listOf(Door(HubPage.HOME, Icons.Rounded.Home) { "" }) + hubDoors()
    // the part in view is in sight in the rail too (a link can open one below its edge)
    val row = with(LocalDensity.current) { ROW.roundToPx() }
    LaunchedEffect(here) {
        val top = parts.indexOfFirst { it.page == here } * row
        if (top < 0) return@LaunchedEffect
        val room = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        if (top < scroll.value) scroll.animateScrollTo(top) else if (top + row > scroll.value + room) scroll.animateScrollTo(top + 2 * row - room)
    }
    val open: (String) -> Unit = { p -> lastHubCard = p; go(p) }
    // iiSU's own measures (px on the Thor: 29 from the left, 376 wide, 42 above and below)
    Column(Modifier.statusBarsPadding().padding(start = 12.5.dp, top = 18.dp, bottom = 18.dp).width(164.dp).fillMaxHeight()
        .glassSurface(g, RoundedCornerShape(Radii.Card))
        // Left from a page: the part it belongs to; only Right goes back to the page
        .focusProperties {
            enter = { if (it == FocusDirection.Left) focus.of(here) else FocusRequester.Default }
            // (a page taking the focus as it opens is no direction: it passes)
            exit = { if (it == FocusDirection.Up || it == FocusDirection.Down || it == FocusDirection.Left) FocusRequester.Cancel else FocusRequester.Default }
        }.focusGroup()) {
        FocusableGlass(onClick = { SearchState.query = ""; SearchState.returning = false; open(HubPage.SEARCH) }, radius = 16.dp, bare = true,
            focusRequester = focus.of(HubPage.SEARCH), contentAlignment = Alignment.CenterStart,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp).fillMaxWidth().height(32.dp).fieldSurface(g)) {
            Row(Modifier.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Icon(Icons.Rounded.Search, null, tint = g.icon, modifier = Modifier.size(20.dp))
                Text("Find a setting", color = g.textSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.fillMaxWidth().scrollFade(top = scroll.canScrollBackward, bottom = scroll.canScrollForward, size = 28.dp)
            .verticalScroll(scroll).padding(bottom = 8.dp)) {
            for (d in parts)
                IisuTab(d.name, d.page == here, Modifier.fillMaxWidth().height(ROW).semantics { selected = d.page == here }, d.icon, focus.of(d.page)) { open(d.page) }
        }
    }
}
