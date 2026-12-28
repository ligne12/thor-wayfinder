package app.wayfinder

/** iiSU fork: the power menu's rules ([PowerMenu]), pure so they are tested off the device. */
object PowerMenuRules {
    enum class Hold { START, CANCEL, NONE }

    /**
     * The raw power and volume keys. A press made with the screen on starts a hold, its release ends it. One that wakes the
     * Thor opens nothing, as Android's; nor one with a volume key down: that is Android's screenshot. One thread.
     */
    class Keys {
        private val volume = mutableSetOf<Int>()
        private var holding = false
        fun on(code: Int, value: Int, screenOn: Boolean): Hold = when (code) {
            ThorInput.KEY_VOL_UP, ThorInput.KEY_VOL_DOWN -> when (value) {
                1 -> { volume += code; end() }
                0 -> { volume -= code; Hold.NONE }
                else -> Hold.NONE
            }
            ThorInput.KEY_POWER -> when (value) {
                1 -> if (screenOn && volume.isEmpty()) { holding = true; Hold.START } else Hold.NONE
                0 -> end()
                else -> Hold.NONE
            }
            else -> Hold.NONE
        }
        private fun end() = if (holding) { holding = false; Hold.CANCEL } else Hold.NONE
    }

    enum class Act { SLEEP, RESTART, SHUT_DOWN }

    /** True: [act] runs on this press; false: it asks first. What a [game] open hasn't saved is lost, except by Sleep. */
    fun acts(act: Act, asked: Act?, game: String?): Boolean = act == Act.SLEEP || game == null || asked == act

    /** Restart's are the stuck Wi-Fi notice's ([WifiScanRules.RESTART], [WifiScanRules.REBOOT]): the same two steps. */
    const val SHUT_DOWN = "(svc power shutdown >/dev/null 2>&1 &)"
    const val POWER_OFF = "getprop sys.shutdown.requested | grep -q . || reboot -p"
}
