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
        "All controllers" to Icons.Rounded.SettingsInputComponent, "Combos" to Icons.Rounded.Link,
        "Game controls" to Icons.Rounded.Tune, "Open on the other screen" to Icons.Rounded.SwapVert,
        "Controller screen" to Icons.Rounded.SportsEsports, "Stays where you send it" to Icons.Rounded.PushPin,
        "Double-press Home" to Icons.Rounded.Home, "Printed button names" to Icons.Rounded.Abc, "Name in games" to Icons.Rounded.Badge,
        "Controller test" to Icons.Rounded.Gamepad, "Buttons in games" to Icons.Rounded.Apps, "Button setup" to Icons.Rounded.AutoFixHigh,
        "Use as built-in controller" to Icons.Rounded.SportsEsports, "Touchpad moves the pointer" to Icons.Rounded.Mouse,
        "Controller support" to Icons.Rounded.SportsEsports, "Player order" to Icons.Rounded.FormatListNumbered,
        "Keep player slots" to Icons.Rounded.EventSeat, "On a TV or monitor" to Icons.Rounded.Tv, "Home opens the panel" to Icons.Rounded.Home, "Combine Joy-Cons" to Icons.Rounded.JoinFull,
        "Use new ones as built-in" to Icons.Rounded.PersonAdd, "Face buttons" to Icons.Rounded.Gamepad,
        "Held sideways" to Icons.Rounded.ScreenRotation, "Aim with motion" to Icons.Rounded.ScreenRotation, "More combos" to Icons.Rounded.Link,
        "Home, Back and AYN buttons" to Icons.Rounded.RadioButtonChecked,
        // Screens
        "App pairs" to Icons.Rounded.ViewAgenda, "Open a pair from anywhere" to Icons.AutoMirrored.Rounded.OpenInNew, "Opens on" to Icons.Rounded.ViewAgenda,
        "Restore apps after a restart" to Icons.Rounded.RestartAlt, "Screenshots" to Icons.Rounded.PhotoCamera, "Brightness" to Icons.Rounded.LightMode,
        "3-finger screen off" to Icons.Rounded.TouchApp, "Double tap to wake" to Icons.Rounded.AdsClick, "Auto off" to Icons.Rounded.Timer,
        "Colour" to Icons.Rounded.Palette, "Do not disturb while playing" to Icons.Rounded.DoNotDisturbOn, "Stay awake" to Icons.Rounded.Coffee,
        "Frame rate" to Icons.Rounded.Insights, "Hide the navigation bar" to Icons.Rounded.Fullscreen,
        "Open Wayfinder on" to Icons.Rounded.Explore, "When docked" to Icons.Rounded.Tv, "Bottom screen stays black" to Icons.Rounded.DarkMode,
        // Sound
        "Volume" to Icons.AutoMirrored.Rounded.VolumeUp, "Speaker sound fix" to Icons.Rounded.Speaker, "Headphones & Bluetooth EQ" to Icons.Rounded.Headphones,
        "Volume boost" to Icons.AutoMirrored.Rounded.TrendingUp, "Link both volumes" to Icons.Rounded.UnfoldMore, "JamesDSP" to Icons.Rounded.GraphicEq,
        "Equalizer" to Icons.Rounded.GraphicEq,
        // Appearance
        "Theme" to Icons.Rounded.Palette, "Swap animation" to Icons.Rounded.Animation, "Button colours" to Icons.Rounded.Colorize,
        "Custom colours" to Icons.Rounded.Palette, "Colour set" to Icons.Rounded.Palette, "Style" to Icons.Rounded.Style,
        "High contrast" to Icons.Rounded.Contrast, "Glass backdrop" to Icons.Rounded.BlurOn, "See-through glass" to Icons.Rounded.BlurOn,
        "Light refraction" to Icons.Rounded.BlurOn, "Hub screen" to Icons.Rounded.Explore,
        // Hints
        "Recent apps hint" to Icons.Rounded.GridView, "Combo list while holding" to Icons.AutoMirrored.Rounded.FormatListBulleted,
        "Combos on the other screen" to Icons.Rounded.ViewAgenda, "Confirmation pop-ups" to Icons.Rounded.ChatBubble,
        // Battery, sleep
        "Stop charging at 80 %" to Icons.Rounded.BatterySaver, "Direct power when plugged in" to Icons.Rounded.Power,
        "Sleep actions" to Icons.Rounded.Bedtime, "Sleep & standby" to Icons.Rounded.Bedtime, "Stay asleep when closed" to Icons.Rounded.Bedtime,
        "Pause media when closed" to Icons.Rounded.PauseCircle, "Magnetic charging cable" to Icons.Rounded.Cable, "Wi-Fi scanner guard" to Icons.Rounded.WifiFind,
        "Only below a battery level" to Icons.Rounded.BatteryAlert, "Only when not charging" to Icons.Rounded.PowerOff, "Only in Battery Saver" to Icons.Rounded.BatterySaver,
        "Only at these hours" to Icons.Rounded.Schedule, "History" to Icons.Rounded.History, "After the screen goes off" to Icons.Rounded.Timer,
        "Sleep when undocked" to Icons.Rounded.Bedtime, "Bluetooth" to Icons.Rounded.Bluetooth, "Wi-Fi" to Icons.Rounded.Wifi, "Syncthing" to Icons.Rounded.Sync,
        "Tailscale" to Icons.Rounded.VpnLock, "Rest the battery by itself" to Icons.Rounded.BatterySaver, "Gentler memory killer" to Icons.Rounded.Memory, "Credit: SleepManager" to Icons.Rounded.Favorite,
        // Lights
        "Stick lights" to Icons.Rounded.Lightbulb, "Follow the screens' brightness" to Icons.Rounded.LightMode, "Blink on low battery" to Icons.Rounded.BatteryAlert,
        "Same colour on both sticks" to Icons.Rounded.Colorize, "Each stick its own side" to Icons.Rounded.Splitscreen, "Colour from" to Icons.Rounded.Screenshot,
        "Rings in step" to Icons.Rounded.Sync, "Effect" to Icons.Rounded.AutoAwesome, "At or below" to Icons.Rounded.BatteryAlert,
        // Keyboard
        "Keyboard & mouse" to Icons.Rounded.Mouse, "Keyboard screen" to Icons.Rounded.ViewAgenda, "D-pad typing" to Icons.Rounded.Gamepad,
        "Keyboard & mouse for games" to Icons.Rounded.Mouse, "Pointer speed" to Icons.Rounded.Speed, "Pad per app" to Icons.Rounded.Apps, "Custom pad" to Icons.Rounded.Dialpad,
        "Visible pads" to Icons.Rounded.Dialpad, "Thin bar" to Icons.Rounded.HorizontalRule, "Number row" to Icons.Rounded.Pin,
        "Auto-correction" to Icons.Rounded.Spellcheck, "Half-screen keys" to Icons.Rounded.Splitscreen, "Scroll strip" to Icons.Rounded.SwapVert,
        "Swipe to type" to Icons.Rounded.Gesture, "Block offensive words" to Icons.Rounded.Block, "Key style" to Icons.Rounded.Keyboard,
        "Key colours" to Icons.Rounded.Palette, "See-through keys" to Icons.Rounded.BlurOn,
        // Quick panel, features
        "Open with the AYN button" to Icons.Rounded.Dashboard, "Tap, hold and double tap" to Icons.Rounded.TouchApp, "Controller in the panel" to Icons.Rounded.SportsEsports,
        "Panel cards" to Icons.Rounded.Dashboard, "Arrange the panel" to Icons.Rounded.Edit, "AYN button double tap" to Icons.Rounded.AdsClick,
        "AYN combos with sticks" to Icons.Rounded.Gamepad, "Game controls" to Icons.Rounded.Tune, "Quick panel" to Icons.Rounded.Dashboard,
        "Notification center" to Icons.Rounded.Notifications, "Guide & notes" to Icons.AutoMirrored.Rounded.MenuBook,
        // Help, language
        "Wayfinder's language" to Icons.Rounded.Translate, "Input layer" to Icons.Rounded.Layers, "System access" to Icons.Rounded.AdminPanelSettings,
        "Screen log" to Icons.AutoMirrored.Rounded.Article, "Check for updates" to Icons.Rounded.SystemUpdate, "Back up now" to Icons.Rounded.CloudUpload,
        "Accessibility service" to Icons.Rounded.AccessibilityNew, "Clear the Guide's site data" to Icons.Rounded.CleaningServices,
        "Remove the offline copies" to Icons.Rounded.DeleteSweep, "Automatic backups" to Icons.Rounded.CloudSync,
        // a game's page
        "When the app moves" to Icons.Rounded.Autorenew, "Back button" to Icons.AutoMirrored.Rounded.Undo,
        "Player 1" to Icons.Rounded.Person, "Controller when it moves" to Icons.Rounded.SwapVert, "Performance" to Icons.Rounded.Speed, "Power" to Icons.Rounded.Bolt, "Fan" to Icons.Rounded.Air, "Refresh rate" to Icons.Rounded.Autorenew,
        "Bottom screen" to Icons.Rounded.ViewAgenda, "Colours and brightness" to Icons.Rounded.Palette,
        "Layout" to Icons.Rounded.SportsEsports, "Edit its combos" to Icons.Rounded.Edit, "Open the guide" to Icons.AutoMirrored.Rounded.OpenInNew,
        "Shift button" to Icons.Rounded.Layers, "Presets" to Icons.Rounded.AutoFixHigh, "Share these controls" to Icons.Rounded.Share,
        "Bring back its earlier controls" to Icons.Rounded.SettingsBackupRestore,
        "Bring back" to Icons.Rounded.SettingsBackupRestore, "Gyro" to Icons.Rounded.ScreenRotation,
    ) }
}
