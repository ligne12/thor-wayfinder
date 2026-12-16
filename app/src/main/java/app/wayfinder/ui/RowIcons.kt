package app.wayfinder.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

/** iiSU fork: every row of iiSU's settings begins with its picture: ours by the row's title (RowIconsTest: every card has one). */
internal object RowIcons {
    fun of(title: String): ImageVector? = BY_TITLE[title]

    private val BY_TITLE: Map<String, ImageVector> by lazy { mapOf(
        // Controller
        "Settings for every controller" to Icons.Rounded.SettingsInputComponent, "Combos" to Icons.Rounded.Link,
        "Where Game controls work" to Icons.Rounded.Tune, "Open on the other screen" to Icons.Rounded.SwapVert,
        "Which screen has the controller" to Icons.Rounded.SportsEsports, "Stays where you send it" to Icons.Rounded.PushPin,
        "Home needs two presses" to Icons.Rounded.Home, "Names as printed" to Icons.Rounded.Abc, "Its name in games" to Icons.Rounded.Badge,
        "Test it" to Icons.Rounded.Gamepad, "Its buttons in games" to Icons.Rounded.Apps, "Set up its buttons" to Icons.Rounded.AutoFixHigh,
        "Plays as the Thor's controller" to Icons.Rounded.SportsEsports, "Touchpad moves the pointer" to Icons.Rounded.Mouse,
        "Wayfinder handles controllers" to Icons.Rounded.SportsEsports, "Player order" to Icons.Rounded.FormatListNumbered,
        "Keep a player's place" to Icons.Rounded.EventSeat, "On a TV or monitor" to Icons.Rounded.Tv, "Combine Joy-Cons" to Icons.Rounded.JoinFull,
        "New controllers play as Thor's" to Icons.Rounded.PersonAdd, "Face buttons: every app" to Icons.Rounded.Gamepad,
        "Held sideways" to Icons.Rounded.ScreenRotation, "Aim with motion" to Icons.Rounded.ScreenRotation, "More combos" to Icons.Rounded.Link,
        "Home, Back and AYN buttons" to Icons.Rounded.RadioButtonChecked,
        // Screens
        "App pairs" to Icons.Rounded.ViewAgenda, "Open a pair from anywhere" to Icons.AutoMirrored.Rounded.OpenInNew, "Opens on" to Icons.Rounded.ViewAgenda,
        "Screens back after a restart" to Icons.Rounded.RestartAlt, "Screenshots" to Icons.Rounded.PhotoCamera, "Brightness" to Icons.Rounded.LightMode,
        "Off with 3 fingers" to Icons.Rounded.TouchApp, "Wake with a double tap" to Icons.Rounded.AdsClick, "Off when unused" to Icons.Rounded.Timer,
        "Colour" to Icons.Rounded.Palette, "Do not disturb while playing" to Icons.Rounded.DoNotDisturbOn, "Stay awake" to Icons.Rounded.Coffee,
        "Show the frame rate" to Icons.Rounded.Insights, "Keep the navigation bar hidden" to Icons.Rounded.Fullscreen,
        "Where Wayfinder opens" to Icons.Rounded.Explore, "With a TV plugged in" to Icons.Rounded.Tv, "Bottom screen stays black" to Icons.Rounded.DarkMode,
        // Sound
        "Volume" to Icons.AutoMirrored.Rounded.VolumeUp, "Speaker sound fix" to Icons.Rounded.Speaker, "Headphones & Bluetooth EQ" to Icons.Rounded.Headphones,
        "Volume boost" to Icons.AutoMirrored.Rounded.TrendingUp, "Volume buttons change both screens" to Icons.Rounded.UnfoldMore, "JamesDSP" to Icons.Rounded.GraphicEq,
        "Equalizer" to Icons.Rounded.GraphicEq,
        // Appearance
        "Theme" to Icons.Rounded.Palette, "Animate apps moving between screens" to Icons.Rounded.Animation, "Button colours" to Icons.Rounded.Colorize,
        "Your own colours" to Icons.Rounded.Palette, "Colour set" to Icons.Rounded.Palette, "Style" to Icons.Rounded.Style,
        "High contrast" to Icons.Rounded.Contrast, "Glass backdrop" to Icons.Rounded.BlurOn, "See-through glass" to Icons.Rounded.BlurOn,
        "Light refraction" to Icons.Rounded.BlurOn, "Hub screen" to Icons.Rounded.Explore,
        // Hints
        "Recent apps: the controller hint" to Icons.Rounded.GridView, "Combo list while holding" to Icons.AutoMirrored.Rounded.FormatListBulleted,
        "Combos on the other screen" to Icons.Rounded.ViewAgenda, "Pop-ups that confirm what you did" to Icons.Rounded.ChatBubble,
        // Battery, sleep
        "Stop charging at 80 %" to Icons.Rounded.BatterySaver, "Direct power when plugged in" to Icons.Rounded.Power,
        "Sleep actions" to Icons.Rounded.Bedtime, "Sleep & standby" to Icons.Rounded.Bedtime, "Stay asleep, lid closed" to Icons.Rounded.Bedtime,
        "Lid closed: pause media" to Icons.Rounded.PauseCircle, "Magnetic charging cable" to Icons.Rounded.Cable, "Wi-Fi scanner guard" to Icons.Rounded.WifiFind,
        "Only below a battery level" to Icons.Rounded.BatteryAlert, "Only when not charging" to Icons.Rounded.PowerOff, "Only in Battery Saver" to Icons.Rounded.BatterySaver,
        "Only at these hours" to Icons.Rounded.Schedule, "What it did" to Icons.Rounded.History, "After the screen goes off" to Icons.Rounded.Timer,
        "Sleep when undocked" to Icons.Rounded.Bedtime, "Bluetooth" to Icons.Rounded.Bluetooth, "Wi-Fi" to Icons.Rounded.Wifi, "Syncthing" to Icons.Rounded.Sync,
        "Tailscale" to Icons.Rounded.VpnLock, "Credit: SleepManager" to Icons.Rounded.Favorite,
        // Lights
        "Stick lights" to Icons.Rounded.Lightbulb, "Follow the screens' brightness" to Icons.Rounded.LightMode, "Blink on low battery" to Icons.Rounded.BatteryAlert,
        "Same colour on both sticks" to Icons.Rounded.Colorize, "Each stick its own side" to Icons.Rounded.Splitscreen, "Colour from" to Icons.Rounded.Screenshot,
        "Rings in step" to Icons.Rounded.Sync, "Effect" to Icons.Rounded.AutoAwesome, "At or below" to Icons.Rounded.BatteryAlert,
        // Keyboard
        "Keyboard & mouse" to Icons.Rounded.Mouse, "Where it opens" to Icons.Rounded.ViewAgenda, "The D-pad picks the keys" to Icons.Rounded.Gamepad,
        "Keyboard & mouse for games" to Icons.Rounded.Mouse, "Pointer speed" to Icons.Rounded.Speed, "Each app's pad" to Icons.Rounded.Apps, "My pad" to Icons.Rounded.Dialpad,
        "Which pads show" to Icons.Rounded.Dialpad, "Keep a thin bar" to Icons.Rounded.HorizontalRule, "Number row above the letters" to Icons.Rounded.Pin,
        "Swipe to type" to Icons.Rounded.Gesture, "Block offensive words" to Icons.Rounded.Block, "How the keys look" to Icons.Rounded.Keyboard,
        "Key colours" to Icons.Rounded.Palette, "See-through keys" to Icons.Rounded.BlurOn,
        // Quick panel, features
        "AYN button opens the panel" to Icons.Rounded.Dashboard, "Tap, hold and double tap" to Icons.Rounded.TouchApp, "The panel takes the controller" to Icons.Rounded.SportsEsports,
        "Panel cards" to Icons.Rounded.Dashboard, "Arrange the panel" to Icons.Rounded.Edit, "AYN button double tap" to Icons.Rounded.AdsClick,
        "AYN combos with sticks" to Icons.Rounded.Gamepad, "Game controls" to Icons.Rounded.Tune, "Quick panel" to Icons.Rounded.Dashboard,
        "Notification center" to Icons.Rounded.Notifications, "Guide & notes" to Icons.AutoMirrored.Rounded.MenuBook,
        // Help, language
        "Wayfinder's language" to Icons.Rounded.Translate, "Input layer" to Icons.Rounded.Layers, "System access" to Icons.Rounded.AdminPanelSettings,
        "Screen log" to Icons.AutoMirrored.Rounded.Article, "Check for updates" to Icons.Rounded.SystemUpdate, "Back up now" to Icons.Rounded.CloudUpload,
        "Accessibility service" to Icons.Rounded.AccessibilityNew, "Clear the Guide's site data" to Icons.Rounded.CleaningServices,
        "Remove the offline copies" to Icons.Rounded.DeleteSweep, "Automatic backups" to Icons.Rounded.CloudSync,
        // a game's page
        "Wayfinder combos" to Icons.Rounded.Link, "When the app moves" to Icons.Rounded.SwapVert, "Back button" to Icons.AutoMirrored.Rounded.Undo,
        "Player 1" to Icons.Rounded.Person, "Game controls in this app" to Icons.Rounded.Tune, "Controller when the app moves" to Icons.Rounded.SportsEsports,
        "Bring back" to Icons.Rounded.SettingsBackupRestore, "Gyro" to Icons.Rounded.ScreenRotation,
    ) }
}
