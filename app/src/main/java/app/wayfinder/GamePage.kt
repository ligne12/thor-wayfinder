package app.wayfinder

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * dev build 17 (WP11, D11): a game's or an app's page, ONE page from the Games tile ("remap:<key>") and from Home + the top button in a
 * game ("play:<key>"): Game controls and the app's own settings. iiSU fork: the two pages of [GameControls], Buttons and Settings (the
 * app's settings were a screen below the drawing). It opens on Buttons, or on Settings for an app that isn't a game, with Game controls
 * switched off, or back from one of its rows ([GamePageRules.start]). In a game the rows that would leave the page say where they are
 * instead (critique K13: the in-game window stays one page; Home + the top button again, a touch on the game or Home close it).
 */
@Composable
fun GamePage(myDisplayId: Int, key: String, inGame: Boolean, openedBy: String?, onBack: () -> Unit,
             onSwitchApp: (String) -> Unit, onAllApps: () -> Unit, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val appPkg = GameProfiles.pkgOf(key)
    // the row the page comes back to (Back from its combos or lights), or none: taken once
    val returnTo = remember { app.wayfinder.ui.ReturnFocus.take() }
    val start = remember {
        val isGameApp = runCatching { GameApps.isGame(ctx.packageManager.getApplicationInfo(appPkg, 0), appPkg) }.getOrDefault(true)
        GamePageRules.start(inGame, GamePageRules.gamey(isGameApp, GameProfiles.isGame(key) || GameProfiles.forApp(appPkg).isNotEmpty(),
            GameProfiles.runningIn(appPkg) != null, Profiles.get(key).let { it.remap != null || it.face != null }),
            Features.gameControls, returnTo)
    }
    // device test S15 (debug log): how it opened, which app (a hash, never its name)
    if (BuildConfig.DEBUG) LaunchedEffect(key) {
        Log.d("ThorGamePage", "in=${if (inGame) 1 else 0} app=%04x start=%s".format(appPkg.hashCode() and 0xffff, start.name.lowercase()))
    }
    SettingsFrame(onBack, bareX = false) {
        GameControls(myDisplayId, key, onBack, inGame, onSwitchApp, onAllApps, openedBy,
            if (start == GamePageRules.Start.APP) GamePages.SETTINGS else GamePages.BUTTONS, go, returnTo)
    }
}
