package eu.komars.forgescanner

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.*
import eu.komars.forgescanner.automation.GestureConnection
import eu.komars.forgescanner.sync.SupportersClient
import eu.komars.forgescanner.ui.SupportersIntro
import eu.komars.forgescanner.ui.tutorial.MascotWanderer
import eu.komars.forgescanner.ui.tutorial.TutorialOverlay
import eu.komars.forgescanner.ui.tutorial.TutorialStore
import eu.komars.forgescanner.ui.tutorial.WelcomeTour
import eu.komars.forgescanner.ui.ScannerAppearance as S

/** Original scanner appearance, with setup completed before choosing a scanner. */
class HomeActivity : Activity() {
    companion object { const val EXTRA_INTRO = "intro"; const val EXTRA_TUTORIAL = "tutorial" }
    private val app get() = application as ScannerApplication
    private var pairing = false
    private var startupPending = false
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { if (!isFinishing && !isDestroyed) home() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        TutorialStore.resetTestInstallation(this) { app.mobile.disconnect() }
        startupPending = state?.getBoolean("supporters-startup-pending")
            ?: intent.getBooleanExtra(EXTRA_INTRO, false)
        if (startupPending) {
            eu.komars.forgescanner.ui.StartupScreen.show(this, "Rozgrzewam kuźnię…")
            // Admin mode lasts until the app is started again (user decision 2026-12-05).
            if (state == null) AdminMode.appStarted(this)
            val supporters = SupportersClient(this)
            supporters.refresh { list ->
                // Let the hammer strike at least once instead of flashing the start screen.
                handler.postDelayed({
                    if (isFinishing || isDestroyed) return@postDelayed
                    val key = supporters.introKey(BuildConfig.VERSION_CODE, list)
                    if (list.names.isEmpty()) finishStartup()
                    else SupportersIntro.show(this, list, full = supporters.needsFullIntro(key)) {
                        supporters.markIntroSeen(key)
                        handler.postDelayed({ finishStartup() }, 360)
                    }
                }, eu.komars.forgescanner.ui.StartupScreen.remainingMillis())
            }
        } else {
            home()
            if (state == null) welcome(force = intent.getBooleanExtra(EXTRA_TUTORIAL, false))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("supporters-startup-pending", startupPending)
        super.onSaveInstanceState(outState)
    }

    private fun finishStartup() {
        if (isFinishing || isDestroyed || !startupPending) return
        startupPending = false
        MascotWanderer.greet()
        home()
        app.logs.flush()
        checkConnection()
        welcome(force = intent.getBooleanExtra(EXTRA_TUTORIAL, false))
    }

    private fun welcome(force: Boolean = false) {
        if (!startupPending && !isFinishing && !isDestroyed) handler.post { WelcomeTour.showIfNeeded(this, force) { if (!isFinishing && !isDestroyed) home() } }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_TUTORIAL, false)) welcome(force = true)
    }
    @Deprecated("Activity back handling")
    override fun onBackPressed() {
        if (!SupportersIntro.dismissIfShowing(this) && !TutorialOverlay.handleBack(this)) @Suppress("DEPRECATION") super.onBackPressed()
    }
    override fun onResume() {
        super.onResume()
        if (!startupPending) {
            home()
            handler.postDelayed(refresh, 400)
            app.logs.flush()
            checkConnection()
        }
    }

    /** At most once a minute: the bot disconnects players who left the clan server; then show pairing again. */
    private var connectionCheckedAt = 0L
    private fun checkConnection() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!app.mobile.paired || now - connectionCheckedAt < 60_000) return
        connectionCheckedAt = now
        if (!app.mobile.demo) app.mobile.warStatus { result ->
            // The role decides whether "Badania klanu" is shown.
            val manager = result.getOrNull()?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
                ?.let { it.optBoolean("manager", it.optBoolean("can_override")) } ?: return@warStatus
            val before = app.mobile.manager
            app.mobile.rememberManager(manager)
            if (before != manager && !isFinishing && !isDestroyed) home()
        }
        app.mobile.checkSession {
            if (isFinishing || isDestroyed || app.mobile.paired) return@checkSession
            home()
            AlertDialog.Builder(this).setTitle("Odłączono od Discorda")
                .setMessage(app.mobile.revokedReason ?: "Połączenie z Discordem wygasło. Połącz aplikację ponownie.")
                .setPositiveButton("OK", null).show()
        }
    }
    override fun onPause() { handler.removeCallbacks(refresh); super.onPause() }
    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        if (isFinishing && !isChangingConfigurations) app.closeScanner()
        super.onDestroy()
    }
    private fun dp(value: Int) = S.dp(this, value)
    private fun notificationsReady() = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun home() {
        if (startupPending) return
        window.statusBarColor = S.BACKGROUND
        window.navigationBarColor = S.BACKGROUND
        val scroll = ScrollView(this).apply {
            setBackgroundColor(S.BACKGROUND); isFillViewport = true; clipToPadding = false
            setPadding(dp(24), dp(36), dp(24), dp(28))
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body, FrameLayout.LayoutParams(-1, -2)); setContentView(S.pageRoot(this, scroll, dp(24), dp(24), dp(28)))
        fun label(value: String, size: Int = 13, color: Int = S.MUTED, bold: Boolean = false, top: Int = 0, tag: String? = null) {
            body.addView(TextView(this).apply {
                text = value; textSize = size.toFloat(); setTextColor(color); this.tag = tag
                setLineSpacing(dp(3).toFloat(), 1f)
                if (bold) setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
        }
        fun button(value: String, primary: Boolean = false, quiet: Boolean = false, top: Int = 10, tag: String? = null, action: () -> Unit) {
            val control=S.button(this, value, primary, quiet, action).apply { this.tag = tag?.let(WelcomeTour::button) }
            val art=when(value){"Skaner zasobów"->R.drawable.menu_resources;"Walki"->R.drawable.menu_battles;"Badania klanu"->R.drawable.menu_research;"Kontrola klanu"->R.drawable.menu_control;else->0}
            if(art!=0) {
                val icon=getDrawable(art)!!.apply {setBounds(0,0,dp(48),dp(48))}
                control.setCompoundDrawablesRelative(icon,null,null,null)
                control.compoundDrawablePadding=dp(12)
            }
            body.addView(control, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
        }
        body.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher); contentDescription = "Botysław Skaner"
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { bottomMargin = dp(18) })
        label("Botysław Skaner", 28, S.FOREGROUND, true)

        val paired = app.mobile.paired
        val overlay = Settings.canDrawOverlays(this)
        // Enabled in settings counts as ready: after an update or app start Android binds the service a few seconds
        // later, and asking for it again then sends the player to toggle it off and on (user report 2026-12-05).
        // A service that never binds is caught when a scan starts (GestureConnection.awaitConnection).
        val accessibility = GestureConnection.isConnected || GestureConnection.enabledInSettings(this)
        val notifications = notificationsReady()
        val ready = paired && overlay && accessibility && notifications
        if (!ready) {
            label("Połącz konto i przygotuj uprawnienia. Potem wybierzesz skaner zasobów albo walki.", 16, top = 14)
            val pairTag = if (paired) null else WelcomeTour.PAIR
            label(if (paired) "✓ Połączono: ${app.mobile.name}" else "Połącz z Discordem", 17, S.ACCENT, true, 20, pairTag)
            label(if (paired) "Gotowe do wysyłania zatwierdzonych skanów." else "Użyj /mobile pair na swoim serwerze i połącz aplikację otrzymanym kodem.", top = 5, tag = pairTag)
            if (!paired) button("Połącz z Discordem", primary = true, tag = pairTag) { pairPhone() }
            if (!overlay) {
                label("Wyświetlanie nad grą", 17, S.FOREGROUND, true, 22, WelcomeTour.OVERLAY)
                label("Zezwól na wyświetlanie małego okienka skanera nad grą.", top = 5, tag = WelcomeTour.OVERLAY)
                button("Zezwól na wyświetlanie nad aplikacjami", primary = paired, tag = WelcomeTour.OVERLAY) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }
            if (!accessibility) {
                label("Sterowanie skanowaniem", 17, S.FOREGROUND, true, 22, WelcomeTour.GESTURES)
                label("Dostępność pozwala skanerowi otwierać wskazane ekrany i profile, przewijać listy i zamykać okienka gry. STOP kończy działania i odczyt ekranu.", top = 5, tag = WelcomeTour.GESTURES)
                button("Włącz dostępność dla Botysława", tag = WelcomeTour.GESTURES) { startActivity(GestureConnection.settingsIntent()) }
            }
            if (!notifications) {
                label("Powiadomienia skanera", 17, S.FOREGROUND, true, 22, WelcomeTour.NOTIFICATIONS)
                label("W powiadomieniu możesz zakończyć udostępnianie ekranu.", top = 5, tag = WelcomeTour.NOTIFICATIONS)
                button("Zezwól na powiadomienia", tag = WelcomeTour.NOTIFICATIONS) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        if (getPreferences(0).getBoolean("notificationsAsked", false) && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                        } else {
                            getPreferences(0).edit().putBoolean("notificationsAsked", true).apply()
                            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 920)
                        }
                    }
                }
            }
        } else {
            label("Wybierz, co chcesz zeskanować.", 16, top = 14)
            label("✓ Połączono: ${app.mobile.name}", 17, S.ACCENT, true, 20)
            button("Skaner zasobów", primary = true, top = 28, tag = WelcomeTour.RESOURCES) {
                app.battleMode = false; startActivity(Intent(this, MainActivity::class.java))
            }
            button("Walki", primary = true, tag = WelcomeTour.BATTLES) { startActivity(Intent(this, eu.komars.forgescanner.battle.BattleActivity::class.java)) }
            // Only management updates the clan research tree (user decision 2026-12-05); members do not see it.
            if (eu.komars.forgescanner.AdminMode.manager(this, app.mobile.manager)) {
                button("Badania klanu", primary = true, tag = WelcomeTour.RESEARCH) { startActivity(Intent(this, eu.komars.forgescanner.battle.BattleActivity::class.java).putExtra(eu.komars.forgescanner.battle.BattleActivity.EXTRA_RESEARCH, true)) }
                button("Kontrola klanu", primary = true) { startActivity(Intent(this, eu.komars.forgescanner.battle.BattleActivity::class.java).putExtra(eu.komars.forgescanner.battle.BattleActivity.EXTRA_CONTROL, true)) }
            }
        }
        button("Opcje", quiet = true, top = 14, tag = WelcomeTour.OPTIONS) { startActivity(Intent(this, MainActivity::class.java).putExtra("options", true)) }
        eu.komars.forgescanner.ui.SupportFooter.add(this,body)
    }

    private fun pairPhone() {
        if (pairing) return
        val input = EditText(this).apply { hint = "6 znaków z /mobile pair"; isSingleLine = true }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Komenda połączenia", "/mobile pair"))
        // The tutorial waits on this step: tell it at once how the dialog ended instead of letting it poll.
        var sent = false
        AlertDialog.Builder(this).setTitle("Połącz z Discordem")
            .setMessage("Skopiowano /mobile pair. Wklej komendę na dowolnym kanale serwera klanu w Discordzie, potem wróć tutaj z prywatnym kodem.")
            .setView(input).setPositiveButton("Połącz") { _, _ ->
                val code = input.text.toString()
                if (code.isBlank()) return@setPositiveButton
                sent = true; pairing = true
                Toast.makeText(this, "Łączenie…", Toast.LENGTH_SHORT).show()
                app.mobile.pair(code) { result ->
                    pairing = false
                    if (!isFinishing && !isDestroyed) {
                        home()
                        Toast.makeText(this, result.getOrElse { it.message ?: "Błąd połączenia" }, Toast.LENGTH_LONG).show()
                        TutorialOverlay.actionResult(this, result.isSuccess,
                            result.exceptionOrNull()?.let { "Nie udało się połączyć: ${it.message ?: "błędny kod"}." })
                    }
                }
            }.setNegativeButton("Wróć", null)
            .setOnDismissListener {
                if (!sent) TutorialOverlay.actionResult(this, false, if (input.text.isBlank()) "Nie wpisano kodu z /mobile pair." else "Okno zamknięte bez połączenia.")
            }.show()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.com/channels/@me"))
        runCatching { startActivity(Intent(intent).setPackage("com.discord")) }.onFailure { runCatching { startActivity(intent) } }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 920) home()
    }
}
