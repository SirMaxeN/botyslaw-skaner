package eu.komars.forgescanner.ui.tutorial

import android.content.Context
import eu.komars.forgescanner.BuildConfig

/**
 * Which tutorials the player has seen. Local to the phone, never sent anywhere.
 * "Pomiń cały samouczek" marks every tutorial that exists now as seen, so later versions show only the ones added
 * after that ("Nowość"). AUTO Test builds ([BuildConfig.TUTORIAL_TESTING]) start over after every installation.
 */
object TutorialStore {
    /** Every tutorial id in this version. Add new ids here; players who skipped everything still see the new ones. */
    val ALL = listOf(WelcomeTour.ID) + FeatureGuides.IDS
    private const val PREFS = "tutorial"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun seen(context: Context) = prefs(context).getStringSet("seen", emptySet()).orEmpty()

    fun shouldShow(context: Context, id: String) = id !in seen(context)
    fun markSeen(context: Context, id: String) { prefs(context).edit().putStringSet("seen", seen(context) + id).remove(progressKey(id)).apply() }
    fun skipAll(context: Context) { prefs(context).edit().putStringSet("seen", seen(context) + ALL).apply { ALL.forEach { remove(progressKey(it)) } }.apply() }
    fun reset(context: Context) { prefs(context).edit().remove("seen").apply { ALL.forEach { remove(progressKey(it)) } }.apply() }

    /** Where a tour was left (its step's position in the full list), so closing the app does not restart it. */
    private fun progressKey(id: String) = "progress:$id"
    fun progress(context: Context, id: String) = prefs(context).getInt(progressKey(id), 0)
    fun saveProgress(context: Context, id: String, position: Int) { prefs(context).edit().putInt(progressKey(id), position).apply() }

    /**
     * AUTO Test only: once after every installation, start as a new player (Discord pairing removed locally), so the
     * welcome tutorial can be tested from the beginning. Android permissions are reset by the installer script.
     */
    fun resetTestInstallation(context: Context, disconnect: () -> Unit) {
        if (!BuildConfig.TUTORIAL_TESTING) return
        val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val prefs = prefs(context)
        if (prefs.getLong("testInstall", -1L) == installed) return
        disconnect()
        prefs.edit().putLong("testInstall", installed).remove("seen").apply { ALL.forEach { remove(progressKey(it)) } }.apply()
    }
}
