package eu.komars.forgescanner.battle

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*
import android.view.View
import eu.komars.forgescanner.ScannerApplication
import eu.komars.forgescanner.MainActivity
import eu.komars.forgescanner.automation.GestureConnection
import eu.komars.forgescanner.capture.CaptureConnection
import eu.komars.forgescanner.capture.CaptureState
import eu.komars.forgescanner.capture.FrameCaptureService
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import eu.komars.forgescanner.ui.ScannerAppearance as Style
import android.view.Gravity
import android.graphics.Typeface
import android.os.Build

class BattleActivity: Activity() {
    companion object { const val EXTRA_RESEARCH = "research"; const val EXTRA_CONTROL = "control" }
    private val app get()=application as ScannerApplication
    private lateinit var body:LinearLayout
    private var pending:String?=null
    private var requested=false
    private val listener:(CaptureState,String?)->Unit = { state,detail ->
        if(state==CaptureState.READY && requested) {
            requested=false
            val side=pending ?: "self"
            if(side=="clan-tech")app.warOverlay.offerClanTech() else if(side=="clan-control")app.warOverlay.offerControl() else if(side=="clan-ranking")app.warOverlay.offer(false,full=true,ranking=true)else if(side=="war-list"||side=="war-brawl")app.warOverlay.offer(true,test=WarPreparationModel.day()==null,full=true,brawl=side=="war-brawl")else if(side=="war-prep")app.warOverlay.offer(false) else app.battleOverlay.show(side)
            packageManager.getLaunchIntentForPackage("com.hariwn.legendofcivilizations")?.let { startActivity(it) }
                ?: Toast.makeText(this,"Otwórz Forge Master ręcznie",Toast.LENGTH_LONG).show()
        } else if(state==CaptureState.ERROR) { requested=false; message(detail ?: "Nie udało się uruchomić odczytu") }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        if(!app.requirePairing(this)) return
        pending=state?.getString("pending"); requested=state?.getBoolean("requested") ?: false
        app.battleMode=true
        app.overlay.hide(); app.autoOverlay.hide()
        home()
    }
    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) app.closeScanner()
        super.onDestroy()
    }
    override fun onStart() { super.onStart(); CaptureConnection.addStateListener(listener) }
    override fun onResume() {
        super.onResume(); home(); (application as eu.komars.forgescanner.ScannerApplication).logs.flush()
    }
    override fun onStop() { CaptureConnection.removeStateListener(listener); super.onStop() }
    override fun onSaveInstanceState(out:Bundle) { out.putString("pending",pending); out.putBoolean("requested",requested); super.onSaveInstanceState(out) }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent); setIntent(intent); home()
    }
    private fun dp(value:Int)=Style.dp(this,value)
    private fun page(title:String) {
        window.statusBarColor=Style.BACKGROUND; window.navigationBarColor=Style.BACKGROUND
        val scroll=ScrollView(this).apply {
            setBackgroundColor(Style.BACKGROUND);isFillViewport=true;clipToPadding=false;setPadding(dp(24),dp(36),dp(24),dp(28))
        }
        body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        scroll.addView(body);setContentView(eu.komars.forgescanner.ui.ScannerAppearance.pageRoot(this,scroll,dp(24),dp(24),dp(28)))
        val art=when(title){"Symulator walki","Walki"->eu.komars.forgescanner.R.drawable.menu_battles;"Badania klanu"->eu.komars.forgescanner.R.drawable.menu_research;else->0}
        if(art!=0) body.addView(ImageView(this).apply {
            setImageResource(art);contentDescription="Botysław Skaner"
        },LinearLayout.LayoutParams(dp(76),dp(76)).apply { bottomMargin=dp(18) })
        label(title,28);label("Botysław Skaner",13)
    }
    private fun label(text:String,size:Int=15) { body.addView(TextView(this).apply {
        this.text=text;textSize=size.toFloat();setTextColor(if(size<=13) Style.MUTED else Style.FOREGROUND)
        setLineSpacing(dp(3).toFloat(),1f);setPadding(0,dp(10),0,dp(6))
        if(size>=20) setTypeface(typeface,Typeface.BOLD)
    }) }
    private fun button(text:String,enabled:Boolean=true,primary:Boolean=false,action:()->Unit):Button {
        val control=Style.button(this,text,primary,quiet=text.startsWith("Wróć"),action=action).apply {
            isEnabled=enabled;layoutParams=LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12) }
        }
        body.addView(control)
        return control
    }
    private fun input(title:String,value:String=""):EditText {
        label(title,14)
        return EditText(this).apply {
            setText(value);setTextColor(Style.FOREGROUND);setHintTextColor(Style.MUTED);textSize=18f
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;isSingleLine=true
            setPadding(dp(14),dp(11),dp(14),dp(11));background=Style.rounded(this@BattleActivity,Style.INPUT_BACKGROUND,10,Style.BORDER)
            setSelectAllOnFocus(true);contentDescription=title
            body.addView(this,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(7) })
        }
    }
    private fun message(text:String) { if(!isFinishing) AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK",null).show() }
    private fun home() {
        if(intent?.getBooleanExtra(EXTRA_RESEARCH,false)==true){research();return}
        if(intent?.getBooleanExtra(EXTRA_CONTROL,false)==true){control();return}
        page("Walki")
        label("Przygotuj postać i sprawdź szanse w starciu",16)
        label("Odczyt ekranu gry",16)
        label("Po zgodzie Androida analizujemy obraz Forge Master na telefonie. Obrazy nie trafiają do serwera. STOP lub Wróć do aplikacji kończy udostępnianie.",13)
        body.getChildAt(body.childCount-1).tag=eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_CAPTURE
        if(!app.battleOverlay.isConfigured()) button("Konfiguracja",primary=true) { eu.komars.forgescanner.ui.tutorial.FeatureGuides.guard(this,eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_SETUP_GUIDE) { prepare("setup") } }.tag=eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_SETUP
        else {
            button("Symulator walki",primary=true) { eu.komars.forgescanner.ui.tutorial.FeatureGuides.guard(this,eu.komars.forgescanner.ui.tutorial.FeatureGuides.SIMULATOR) { prepare("menu") } }.tag=eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_SIM
        }
        val open=WarPreparationModel.day()!=null
        if(app.battleOverlay.isConfigured()) {
            var status:JSONObject?=null
            // War lists are management only: the button appears once Discord confirms the role (read live on every visit).
            val listButton=button("Odczyt listy wojennej",enabled=app.mobile.paired) { eu.komars.forgescanner.ui.tutorial.FeatureGuides.guard(this,eu.komars.forgescanner.ui.tutorial.FeatureGuides.WAR_LIST) { confirmWarList(status) } }.apply {visibility=View.GONE;tag=eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_WAR}
            // The brawl simulation is management only too (user decision 2026-12-05): shown from the role Discord last
            // reported, then updated with the live check below.
            val brawlButton=button("Symulacja bitki",enabled=app.mobile.paired) { eu.komars.forgescanner.ui.tutorial.FeatureGuides.guard(this,eu.komars.forgescanner.ui.tutorial.FeatureGuides.BRAWL) { prepare("war-brawl") } }.apply {
                tag=eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_BRAWL
                visibility=if(eu.komars.forgescanner.AdminMode.manager(this@BattleActivity,app.mobile.manager)) View.VISIBLE else View.GONE
            }
            val rankingButton=button("Odczyt rankingu klanu",enabled=app.mobile.paired) { eu.komars.forgescanner.ui.tutorial.FeatureGuides.guard(this,eu.komars.forgescanner.ui.tutorial.FeatureGuides.RANKING) { confirmRanking(status) } }.apply {tag=eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLE_RANKING}
            label(if(open) "Niedziela: odczytam też bonusy rywala. Listę na tę wojnę można utworzyć tylko raz." else "Poza niedzielą rywal dostaje takie same bonusy jak nasz klan. Odczyt można powtarzać; lista znika po resecie tygodnia.",13)
            val listNote=body.getChildAt(body.childCount-1).apply {visibility=View.GONE}
            val discord=TextView(this).apply {textSize=13f;setTextColor(Style.MUTED);setLineSpacing(dp(3).toFloat(),1f);setPadding(0,dp(6),0,dp(6))}
            if(app.mobile.paired) {
                body.addView(discord)
                discord.text="Discord: sprawdzam ostatnie aktualizacje…"
                listButton.isEnabled=false;rankingButton.isEnabled=false
                app.mobile.warStatus { result ->
                    if(isFinishing||isDestroyed||listButton.parent!==body)return@warStatus
                    listButton.isEnabled=true;rankingButton.isEnabled=true
                    result.fold({
                        val s=JSONObject(it);status=s
                        app.mobile.rememberManager(s.optBoolean("manager",s.optBoolean("can_override")))
                        val manager=eu.komars.forgescanner.AdminMode.manager(this,s.optBoolean("manager",s.optBoolean("can_override")))
                        listButton.visibility=if(manager) View.VISIBLE else View.GONE
                        brawlButton.visibility=listButton.visibility
                        listNote.visibility=listButton.visibility
                        val locked=open&&s.optBoolean("locked")&&!s.optBoolean("can_override")
                        listButton.isEnabled=!locked
                        listButton.text=if(locked) "Lista na tę wojnę już utworzona" else if(open&&s.optBoolean("locked")) "Odczyt listy wojennej (zarząd: aktualizacja)" else "Odczyt listy wojennej"
                        listButton.contentDescription=if(locked) "Lista na tę wojnę została już utworzona na tym serwerze Discorda. Nie nadpisujemy jej." else "Odczyt listy wojennej"
                        val list=ago(s.optString("list_updated_at"))?.let {"$it${if(s.optBoolean("list_sunday")) " (niedzielna, zablokowana)" else ""}"}?:"brak"
                        val ranking=ago(s.optString("ranking_updated_at"))?.let {"$it (${s.optInt("ranking_members")} graczy)"}?:"brak"
                        discord.text="Na Discordzie (/report):\n• lista wojenna: $list\n• ranking klanu: $ranking"
                    },{discord.text="Nie udało się sprawdzić Discorda. Odczyt nadal możliwy."})
                }
            }
        }
        if(!app.mobile.paired) label("Lista wojenna i ranking wymagają połączenia z Discordem w menu głównym.",13)
        button("Menu główne") { app.closeScanner();startActivity(Intent(this,eu.komars.forgescanner.HomeActivity::class.java)) }
        eu.komars.forgescanner.ui.SupportFooter.add(this,body)
        eu.komars.forgescanner.ui.tutorial.FeatureGuides.showScreenTour(this,eu.komars.forgescanner.ui.tutorial.FeatureGuides.BATTLES)
    }
    /** Main menu → "Badania klanu": scans the clan research tree (same route as the war list) and sends it to Discord. */
    private fun research() {
        page("Badania klanu")
        label("Odczyt drzewa badań klanu",16)
        label("Konfiguracja zapisuje trasę i pola 18 badań: od początku sekcji „Wojna klanów” do dnia 6 oraz dwie ostatnie ikony w sekcji „Klanowe mikstury techniczne”.",13)
        label("Zatwierdź zaproponowane ramki na kolejnych widokach. Skan odtwarza zapisane przesunięcia i kliknięcia. Potwierdzone premie trafiają do /tech show na Discordzie.",13)
        button("Badania klanu: konfiguracja / skan",primary=true,enabled=app.mobile.paired) { prepare("clan-tech") }
        if(!app.mobile.paired) label("Wymaga połączenia z Discordem w menu głównym.",13)
        button("Menu główne") { app.closeScanner();startActivity(Intent(this,eu.komars.forgescanner.HomeActivity::class.java)) }
        eu.komars.forgescanner.ui.SupportFooter.add(this,body)
    }
    /** Main menu → "Kontrola klanu": a screenshot of every member's profile, sorted into the records on Discord. */
    private fun control() {
        page("Kontrola klanu")
        label("Screeny wszystkich graczy klanu",16)
        label("Botysław otworzy po kolei profil każdego gracza i zrobi screen. Na końcu pokaże listę: zaznaczonym graczom zrobi screen jeszcze raz, wolniej. Po „Wszystko OK” bot posortuje screeny do kartotek i napisze przy każdym, czy zmienił się ekwipunek.",13)
        label("Najpierw jednorazowa konfiguracja: na jednym graczu zatwierdzisz zakładkę Członkowie, listę, avatar w okienku i oba czerwone X. Potem skan klika zapisane pola bez pytania. Botysław nigdy nie naciska „Awansuj/Degraduj” ani „Usuń Gracza”.",13)
        label("Kanał wybiera zarząd na Discordzie: /setup → Kanał kontroli. Obrazy trafiają na ten kanał w tle, już podczas skanu.",13)
        button("Kontrola klanu: konfiguracja / skan",primary=true,enabled=app.mobile.paired) { prepare("clan-control") }
        if(!app.mobile.paired) label("Wymaga połączenia z Discordem w menu głównym.",13)
        button("Menu główne") { app.closeScanner();startActivity(Intent(this,eu.komars.forgescanner.HomeActivity::class.java)) }
        eu.komars.forgescanner.ui.SupportFooter.add(this,body)
    }
    /** "2 godz. temu" for an ISO time from the server, null when nothing was saved. */
    private fun ago(iso:String?):String? {
        val at=runCatching {java.time.Instant.parse(iso).toEpochMilli()}.getOrNull()?:return null
        return android.text.format.DateUtils.getRelativeTimeSpanString(at,System.currentTimeMillis(),android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()
    }
    private fun confirmRanking(status:JSONObject?) {
        val last=ago(status?.optString("ranking_updated_at"))
        AlertDialog.Builder(this).setTitle("Odczyt rankingu klanu")
            .setMessage("To tylko aktualizacja danych — trwa około 30 minut (profile wszystkich członków klanu).\n\n" +
                "Aktualny ranking jest już dostępny dla wszystkich na Discordzie: /report → Ranking klanu" +
                (last?.let {" (zaktualizowany $it)."}?:".") +
                "\n\nUruchamiaj tylko, gdy dane są nieaktualne. Niezmienione profile z ostatnich 30 dni nie są czytane ponownie.")
            .setPositiveButton("Aktualizuj") {_,_ -> prepare("clan-ranking")}
            .setNegativeButton("Anuluj",null).show()
    }
    private fun confirmWarList(status:JSONObject?) {
        val open=WarPreparationModel.day()!=null
        if(open&&status?.optBoolean("locked")==true&&status.optBoolean("can_override")) {
            AlertDialog.Builder(this).setTitle("Aktualizacja listy wojennej")
                .setMessage("Niedzielna lista już istnieje. Jako zarząd możesz zrobić nowy odczyt — na końcu zapytam, czy zastąpić listę na Discordzie. Odczyt trwa około godziny (niezmienione profile są pomijane).")
                .setPositiveButton("Odczytaj") {_,_ -> prepare("war-list")}.setNegativeButton("Anuluj",null).show();return
        }
        if(open&&status?.optBoolean("locked")==true) {message("Lista na tę wojnę została już utworzona w niedzielę. Nie tworzymy nowej — sprawdź /report → Lista wojenna na Discordzie.");return}
        val last=ago(status?.optString("list_updated_at"))
        AlertDialog.Builder(this).setTitle("Odczyt listy wojennej")
            .setMessage("Aktualizacja trwa około godziny (profile obu klanów).\n\n" +
                (if(open) "Niedziela: lista tworzona jest tylko raz. Po zapisie nikt jej nie nadpisze aż do końca wojny." else "Poza niedzielą rywal dostaje takie same bonusy jak nasz klan. W niedzielę listę można utworzyć tylko raz.") +
                (if(open) "\n\nOficjalna lista jest dostępna dla wszystkich na Discordzie: /start → Lista wojenna lub /report war-list"
                 else "\n\nLista poglądowa będzie na Discordzie w /report war-list-preview. Zarząd może ją tam ustawić jako oficjalną — wtedy /copy war-list skopiuje ją do czatu gry.") +
                (last?.let {" (zaktualizowana $it)."}?:" (jeszcze jej nie ma)."))
            .setPositiveButton(if(open) "Utwórz listę" else "Aktualizuj") {_,_ -> prepare("war-list")}
            .setNegativeButton("Anuluj",null).show()
    }
    private fun prepare(side:String) {
        pending=side
        if(!Settings.canDrawOverlays(this)) {
            message("Zezwól Botysławowi na wyświetlanie nad grą, następnie wróć i wybierz skan ponownie.")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))); return
        }
        if(!GestureConnection.isConnected && GestureConnection.enabledInSettings(this)) {
            // Enabled but still binding after an update/app start: wait instead of asking to enable it again.
            Toast.makeText(this,"Łączę sterowanie gestami…",Toast.LENGTH_SHORT).show()
            GestureConnection.awaitConnection(this,connected={if(!isFinishing)prepare(side)},missing={
                if(!isFinishing)AlertDialog.Builder(this).setTitle("Sterowanie gestami nie odpowiada")
                    .setMessage("Usługa dostępności Botysława jest włączona, ale Android jej nie uruchomił. Wyłącz ją i włącz ponownie w ustawieniach dostępności, potem wróć tutaj.")
                    .setPositiveButton("Ustawienia") { _,_ -> startActivity(GestureConnection.settingsIntent()) }.setNegativeButton("Anuluj",null).show()
            });return
        }
        if(!GestureConnection.isConnected) {
            AlertDialog.Builder(this).setTitle("Sterowanie skanowaniem")
                .setMessage("Botysław odczytuje obraz wybranej gry na telefonie i wykonuje zatwierdzone kliknięcia oraz przewijanie. Włącz usługę dostępności Botysława i wróć do aplikacji. Skan zaczyna się dopiero po naciśnięciu przycisku. STOP zatrzymuje działania; skaner nie wykonuje walk, zakupów ani zmian wyposażenia.")
                .setPositiveButton("Włącz sterowanie") { _,_ -> startActivity(GestureConnection.settingsIntent()) }
                .setNegativeButton("Anuluj",null).show(); return
        }
        app.battleMode=true; requested=true
        if(CaptureConnection.state==CaptureState.READY) listener(CaptureState.READY,null)
        else startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(),810)
    }
    @Deprecated("Activity result API")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==810) {
            if(resultCode!=RESULT_OK || data==null) { requested=false; return }
            try { FrameCaptureService.start(this,resultCode,data) }
            catch (_: Exception) { requested=false; message("Nie udało się rozpocząć udostępniania. Spróbuj ponownie.") }
        }
    }
}
