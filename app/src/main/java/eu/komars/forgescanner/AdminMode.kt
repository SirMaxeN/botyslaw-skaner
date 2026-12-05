package eu.komars.forgescanner

import android.content.Context

/**
 * Hidden admin mode for the app author (user request 2026-12-05). Unlocked in Options → Pomoc: tap the "Pomoc" title
 * exactly 5 times, leave the help screen, open it again, tap exactly 5 times once more and leave it. A 6th tap on
 * either visit, or a visit in between without exactly 5 taps, starts the sequence over (user rule 2026-12-05).
 * Every app start (launcher → home screen) turns it off again, together with the chosen role. Local to this phone; it only
 * changes what the app shows (for example the role preview). The bot still checks permissions on the server.
 */
object AdminMode {
    enum class Role(val label: String) { AUTO("Jak na Discordzie"), MEMBER("Członek klanu"), MANAGER("Zarząd") }

    private const val TAPS = 5
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("admin_mode", Context.MODE_PRIVATE)

    fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)
    fun disable(context: Context) { prefs(context).edit().clear().apply() }

    /**
     * Prefs files kept by [startAsMember]: the Discord pairing, this mode, and the tutorial store (only its progress is
     * reset; its install marker must stay, or the test build would disconnect Discord on the next start).
     */
    val KEPT_ON_RESET = setOf("mobile_sync", "admin_mode", "tutorial")

    /** Admin "start as a member": the next app start keeps admin mode with the member role (once). */
    fun startAsMember(context: Context) {
        prefs(context).edit().clear().putBoolean("enabled", true).putString("role", Role.MEMBER.name).putBoolean("keep_once", true).commit()
    }

    /** Each app start: admin mode ends, except right after [startAsMember]. */
    fun appStarted(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("keep_once", false)) p.edit().remove("keep_once").apply() else disable(context)
    }

    fun role(context: Context) = Role.entries.firstOrNull { it.name == prefs(context).getString("role", null) } ?: Role.AUTO
    fun setRole(context: Context, role: Role) { prefs(context).edit().putString("role", role.name).apply() }

    /** Management features shown for this phone: the admin's choice, otherwise what Discord said. */
    fun manager(context: Context, fromDiscord: Boolean) = if (!enabled(context)) fromDiscord else when (role(context)) {
        Role.AUTO -> fromDiscord
        Role.MEMBER -> false
        Role.MANAGER -> true
    }

    // Unlock sequence; kept in memory, so it starts over when the app restarts.
    private var visit = 0
    private var taps = 0
    private var armedVisit = -1

    /** Call each time the help screen opens. */
    fun helpOpened() { visit++; taps = 0 }

    /** Call on each tap on the help title. */
    fun titleTapped() { taps++ }

    /**
     * Call when the help screen is left; true when this turned admin mode on. Counted on leaving, so a 6th tap still
     * spoils the visit.
     */
    fun helpClosed(context: Context): Boolean {
        if (enabled(context)) return false
        val exact = taps == TAPS
        taps = 0
        if (!exact) { armedVisit = -1; return false }
        if (armedVisit < 0 || armedVisit != visit - 1) { armedVisit = visit; return false }
        armedVisit = -1
        prefs(context).edit().putBoolean("enabled", true).apply()
        return true
    }
}
