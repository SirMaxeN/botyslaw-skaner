package eu.komars.forgescanner.battle
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId

/** Separate storage: no accepted self/opponent profile, pairing or calibration is overwritten. */
internal class FullWarStore(context:Context,namespace:String="full_war") {
 private val appContext=context.applicationContext
 private val logFile=java.io.File(context.cacheDir,"${namespace}-events.jsonl")
 private val fairyProgressions=FairyProgressionCatalog(context)
 private val prefs=context.getSharedPreferences("${namespace}_profiles_v1",0)
 private val freshPrefs=context.getSharedPreferences("${namespace}_fresh",0)
 /**
  * Clean scan: profiles saved before this moment (on the phone or as the server backup) are not used, without
  * deleting them; profiles read during the clean scan are reused as usual (STOP and resume). 0 = normal reuse.
  */
 var freshSince:Long
  get()=freshPrefs.getLong("since",0L)
  set(value) {freshPrefs.edit().putLong("since",value).commit()}
 init {
  // Profiles saved before the readable copy existed are exported once, in the background.
  Thread {runCatching {
   val dir=java.io.File(appContext.getExternalFilesDir(null)?:return@runCatching,"profiles")
   if(dir.list().isNullOrEmpty())prefs.all.values.forEach {value->runCatching {mirror(JSONObject(value.toString()))}}
  }}.start()
 }
 private val pairs by lazy {
  val file=context.getDatabasePath("${namespace}_pairs_v1.db");file.parentFile?.mkdirs()
  android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null).apply {
   enableWriteAheadLogging();execSQL("CREATE TABLE IF NOT EXISTS pair_results(cache_key TEXT PRIMARY KEY,payload TEXT NOT NULL,saved_at INTEGER NOT NULL)")
   execSQL("CREATE TABLE IF NOT EXISTS run_state(id INTEGER PRIMARY KEY,payload TEXT NOT NULL)")
   execSQL("CREATE TABLE IF NOT EXISTS roster_state(side INTEGER NOT NULL,slot INTEGER NOT NULL,visual BLOB NOT NULL,reading TEXT NOT NULL,PRIMARY KEY(side,slot))")
  }
 }
 companion object {
  const val MODEL="pvp-full-v1"
  /** Unchanged power means the same profile; a month bounds season rule changes (2026-11-08: was 7 days). */
  const val REUSE_MILLIS=30*24*60*60*1000L
  /** Roster powers are rounded to three significant digits (e.g. 424m), so allow that rounding only. */
  fun samePower(saved:Double,current:Double)=saved.isFinite()&&current.isFinite()&&current>0&&kotlin.math.abs(saved-current)<=maxOf(saved,current)*0.006
  /**
   * A saved profile whose damage or health is half of the power or more was misread (power taken as a stat), unless
   * the player confirmed it by hand: then the roster power is the wrong number (2026-12-27: "1.31q" saved as 131m).
   */
  fun plausible(record:JSONObject):Boolean {
   if(record.optBoolean("confirmed"))return true
   val profile=record.optJSONObject("profile")?:return true
   return BattleHeaderText.plausible(profile.optDouble("damage",0.0),profile.optDouble("health",0.0),record.optDouble("power",0.0))
  }
  fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString(""){"%02x".format(it)}
 }
 private fun key(enemy:Boolean,clan:String,name:String)=hash("${state()?.optString("date")?:LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()}|$enemy|${WarResumePolicy.clanKey(clan)}|${BattleText.normalize(name)}")
 /**
  * Incremental reuse: a saved profile is reused when the roster still shows the same nickname and power
  * (within display rounding). Any power change means equipment/stats changed, so that member alone is
  * scanned again. The same clan is preferred but not required: its name is read by OCR, and one different
  * character used to throw away all fifty saved profiles (2026-12-27).
  */
 @Synchronized fun entry(enemy:Boolean,clan:String,member:WarMember):JSONObject? {
  val now=System.currentTimeMillis()
  val since=freshSince
  fun fits(record:JSONObject)=record.optString("model")==MODEL&&record.optLong("savedAt")>=since&&now-record.optLong("savedAt") in 0..REUSE_MILLIS&&samePower(record.optDouble("power"),member.power)&&plausible(record)
  val direct=runCatching {JSONObject(prefs.getString(key(enemy,clan,member.name),null)!!)}.getOrNull()?.takeIf(::fits)
  if(direct?.optBoolean("complete")==true)return checkFairyConfidence(direct)
  return prefs.all.values.asSequence().mapNotNull {runCatching {JSONObject(it.toString())}.getOrNull()}
   .filter {record->fits(record)&&(!record.has("enemy")||record.optBoolean("enemy")==enemy)&&WarResumePolicy.playerKey(record.optString("name"))==WarResumePolicy.playerKey(member.name)}
   .sortedWith(compareByDescending<JSONObject> {it.optBoolean("complete")}.thenByDescending {WarResumePolicy.sameClan(it.optString("clan"),clan)}.thenByDescending {it.optLong("savedAt")}).firstOrNull()?.let {named(it,member.name)}?.let(::checkFairyConfidence)
 }
 /** The report must carry the nickname of the current roster, also when the saved one was read slightly differently. */
 private fun named(record:JSONObject,name:String):JSONObject {
  if(record.optString("name")==name)return record
  val copy=JSONObject(record.toString()).put("name",name)
  copy.optJSONObject("profile")?.put("name",name);copy.optJSONObject("draft")?.put("name",name)
  return copy
 }
 /** Complete profiles of one clan kept for reuse, newest per nickname. */
 @Synchronized fun completeProfiles(enemy:Boolean,clan:String):List<JSONObject> {
  val now=System.currentTimeMillis();val since=freshSince
  return prefs.all.values.asSequence().mapNotNull {runCatching {JSONObject(it.toString())}.getOrNull()}
   .filter {it.optString("model")==MODEL&&it.optBoolean("complete")&&plausible(it)&&it.optLong("savedAt")>=since&&now-it.optLong("savedAt") in 0..REUSE_MILLIS&&(!it.has("enemy")||it.optBoolean("enemy")==enemy)&&WarResumePolicy.sameClan(it.optString("clan"),clan)}
   .groupBy {BattleText.normalize(it.optString("name"))}.values.map {group->group.maxBy {it.optLong("savedAt")}}.toList()
 }
 private fun checkFairyConfidence(record:JSONObject):JSONObject {
  if(record.optBoolean("confirmed"))return record
  val fairy=(record.optJSONObject("profile")?:record.optJSONObject("draft"))?.optJSONObject("fairy")?:return record
  val calculated=fairyProgressions.infer(fairy.optString("type"),fairy.optString("detailRaw"))
  val mismatched=calculated!=null&&fairy.optInt("level")!=calculated.level&&!fairy.optBoolean("levelConfirmed")
  val suspect=mismatched||(fairy.optInt("level") in setOf(3,5,8)&&!fairy.optBoolean("levelConfirmed")&&!fairy.optBoolean("levelByEffect")&&fairy.optString("levelSource") !in setOf("effect","glyph","manual","progression"))
  if(!suspect)return record
  val copy=JSONObject(record.toString());val draft=copy.optJSONObject("draft")?:copy.optJSONObject("profile")?:return record
  draft.optJSONObject("fairy")?.remove("level")
  return copy.put("draft",draft).put("complete",false).put("error","Poziom wróżki wymaga sprawdzenia z jej bonusem i przyrostem.").apply {remove("profile")}
 }
 /** [confirmed]: the player filled in or accepted this profile by hand, so it is never questioned again. */
 @Synchronized fun save(enemy:Boolean,clan:String,member:WarMember,profile:JSONObject?,draft:JSONObject?,error:String?,confirmed:Boolean=false) {
  // Damage/health at the size of the power: keep it as a draft to check, never as a complete profile.
  val misread=profile!=null&&!confirmed&&!BattleHeaderText.plausible(profile.optDouble("damage",0.0),profile.optDouble("health",0.0),member.power)
  val record=JSONObject().put("model",MODEL).put("enemy",enemy).put("clan",clan).put("name",member.name).put("power",member.power).put("savedAt",System.currentTimeMillis()).put("complete",profile!=null&&!misread)
  if(profile!=null&&!misread)record.put("profile",profile)
  if(profile!=null&&confirmed)record.put("confirmed",true)
  if(draft!=null||misread)record.put("draft",draft?:profile)
  if(error!=null||misread)record.put("error",error?:"Obrażenia lub zdrowie odczytane jako moc — sprawdź profil.")
  if(misread)log("misread-totals",JSONObject().put("name",member.name).put("power",member.power).put("damage",profile!!.optDouble("damage")).put("health",profile.optDouble("health")))
  // A complete profile (scanned or filled in by hand) is never replaced by a failed read of the same, unchanged player
  // (2026-11-21: a manual H8fakeBongers profile was overwritten by the retry after a capture stall, so it was asked again).
  val existing=runCatching {JSONObject(prefs.getString(key(enemy,clan,member.name),null)!!)}.getOrNull()
  if(!record.optBoolean("complete")&&existing!=null&&existing.optBoolean("complete")&&existing.optLong("savedAt")>=freshSince&&System.currentTimeMillis()-existing.optLong("savedAt") in 0..REUSE_MILLIS&&samePower(existing.optDouble("power"),member.power)&&plausible(existing)) {
   log("kept-complete",JSONObject().put("name",member.name).put("error",record.optString("error")));return
  }
  check(prefs.edit().putString(key(enemy,clan,member.name),record.toString()).commit()) {"Nie zapisano postępu skanu."}
  mirror(record)
  if(profile!=null)runCatching {queueShare(record)}
 }
 private val share=context.getSharedPreferences("${namespace}_share_v1",0)
 /** Complete profiles waiting for the bot server backup (sent in batches). */
 @Synchronized private fun queueShare(record:JSONObject) {
  val list=JSONArray(share.getString("pending","[]"))
  list.put(JSONObject().put("enemy",record.optBoolean("enemy")).put("clan",record.optString("clan")).put("name",record.optString("name"))
   .put("power",record.optDouble("power")).put("savedAt",record.optLong("savedAt")).put("profile",record.optJSONObject("profile")))
  val kept=JSONArray();for(i in maxOf(0,list.length()-200) until list.length())kept.put(list.get(i))
  share.edit().putString("pending",kept.toString()).apply()
 }
 @Synchronized fun pendingShare():JSONArray=JSONArray(share.getString("pending","[]"))
 @Synchronized fun clearShared(count:Int) {
  val list=JSONArray(share.getString("pending","[]"));val kept=JSONArray();for(i in count until list.length())kept.put(list.get(i))
  share.edit().putString("pending",kept.toString()).apply()
 }
 /** A complete profile from the bot server backup; never replaces one read on this phone. */
 @Synchronized fun importShared(enemy:Boolean,clan:String,member:WarMember,profile:JSONObject,savedAt:Long) {
  if(freshSince>0||entry(enemy,clan,member)?.optBoolean("complete")==true)return
  if(!BattleHeaderText.plausible(profile.optDouble("damage",0.0),profile.optDouble("health",0.0),member.power))return
  val record=JSONObject().put("model",MODEL).put("enemy",enemy).put("clan",clan).put("name",member.name).put("power",member.power)
   .put("savedAt",savedAt).put("complete",true).put("profile",profile).put("shared",true)
  prefs.edit().putString(key(enemy,clan,member.name),record.toString()).commit()
  mirror(record)
 }
 /**
  * Readable copy of every profile in Android/data/<package>/files/profiles (one JSON per member),
  * so saved scans can be recovered over USB even from the store build. Never blocks the scan.
  */
 private fun mirror(record:JSONObject) {runCatching {
  val dir=java.io.File(appContext.getExternalFilesDir(null)?:return,"profiles").apply {mkdirs()}
  fun safe(s:String)=BattleText.normalize(s).replace(Regex("[^a-z0-9]+"),"_").trim('_').take(40).ifEmpty {"x"}
  val name="${if(record.optBoolean("enemy"))"rywal" else "nasi"}-${safe(record.optString("clan"))}-${safe(record.optString("name"))}-${hash(record.optString("name")).take(8)}.json"
  val tmp=java.io.File(dir,"$name.tmp");tmp.writeText(record.toString(1));tmp.renameTo(java.io.File(dir,name))
 }}

 @Synchronized fun log(event:String,details:JSONObject=JSONObject()) {runCatching {
  if(logFile.exists()&&logFile.length()>512*1024)logFile.writeText(logFile.readLines().takeLast(1000).joinToString("\n",postfix="\n"))
  val line=JSONObject().put("at",java.time.Instant.now().toString()).put("event",event).put("data",details).toString()+"\n"
  logFile.appendText(line)
  // Same event log next to the profile copies, readable over USB from the store build too.
  runCatching {
   val shared=java.io.File(appContext.getExternalFilesDir(null)?:return@runCatching,"logs/${logFile.name}").apply {parentFile?.mkdirs()}
   if(shared.exists()&&shared.length()>1024*1024)shared.writeText(shared.readLines().takeLast(2000).joinToString("\n",postfix="\n"))
   shared.appendText(line)
  }
 }}
 @Synchronized fun state():JSONObject?=pairs.rawQuery("SELECT payload FROM run_state WHERE id=1",null).use {if(!it.moveToFirst())null else runCatching {JSONObject(it.getString(0))}.getOrNull()?.takeIf {System.currentTimeMillis()-it.optLong("updatedAt") in 0..86_400_000L}}
 @Synchronized fun checkpoint(value:JSONObject,ours:List<RosterSavedRow>,enemies:List<RosterSavedRow>,saveRoster:Boolean=true) {
  value.put("date",state()?.optString("date")?:LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()).put("updatedAt",System.currentTimeMillis())
  pairs.beginTransaction();try {
   pairs.execSQL("INSERT OR REPLACE INTO run_state VALUES(1,?)",arrayOf(value.toString()))
   for((side,rows) in if(saveRoster)listOf(0 to ours,1 to enemies)else emptyList()) {
    pairs.execSQL("DELETE FROM roster_state WHERE side=?",arrayOf(side))
    rows.forEachIndexed {slot,row->val buffer=java.io.ByteArrayOutputStream();java.io.DataOutputStream(buffer).use {out->out.writeInt(row.visual.background);out.writeDouble(row.visual.nameAspect);row.visual.avatar.forEach(out::writeInt);row.visual.name.forEach(out::writeByte)}
     val reading=JSONObject().put("name",row.reading.name?:JSONObject.NULL).put("power",row.reading.power?:JSONObject.NULL)
     pairs.execSQL("INSERT INTO roster_state VALUES(?,?,?,?)",arrayOf(side,slot,buffer.toByteArray(),reading.toString()))
    }
   };pairs.setTransactionSuccessful()
  }finally {pairs.endTransaction()}
 }
 @Synchronized fun roster(enemy:Boolean):List<RosterSavedRow> {
  val result=mutableListOf<RosterSavedRow>();pairs.rawQuery("SELECT visual,reading FROM roster_state WHERE side=? ORDER BY slot",arrayOf(if(enemy)"1"else"0")).use {cursor->while(cursor.moveToNext()) {
   val input=java.io.DataInputStream(java.io.ByteArrayInputStream(cursor.getBlob(0)));val bg=input.readInt();val aspect=input.readDouble();val avatar=IntArray(1024){input.readInt()};val name=IntArray(4096){input.readUnsignedByte()};input.close()
   val reading=JSONObject(cursor.getString(1));result+=RosterSavedRow(RosterVisual(avatar,name,bg,aspect),RosterReading(if(reading.isNull("name"))null else reading.getString("name"),if(reading.isNull("power"))null else reading.getDouble("power")))
  }};return result
 }
 @Synchronized fun attempted(enemy:Boolean,clan:String,member:WarMember)=entry(enemy,clan,member)?.let {it.optJSONObject("draft")!=null||it.optBoolean("complete")}==true
 @Synchronized fun pair(key:String):JSONObject? = pairs.rawQuery("SELECT payload FROM pair_results WHERE cache_key=?",arrayOf(key)).use {if(it.moveToFirst())runCatching {JSONObject(it.getString(0))}.getOrNull()else null}
 @Synchronized fun pair(key:String,value:JSONObject) {pairs.execSQL("INSERT OR REPLACE INTO pair_results VALUES(?,?,?)",arrayOf(key,value.toString(),System.currentTimeMillis()))}
 @Synchronized fun prune() {val boundary=System.currentTimeMillis()-REUSE_MILLIS-24*60*60*1000L;val edit=prefs.edit();prefs.all.forEach {(key,value)->if(runCatching {JSONObject(value.toString()).optLong("savedAt",0)<boundary}.getOrDefault(true))edit.remove(key)};edit.apply();pairs.execSQL("DELETE FROM pair_results WHERE saved_at<?",arrayOf(boundary))}
 /** Start a new navigation run but keep every saved profile and cached pair for incremental reuse. */
 @Synchronized fun resetRun() {pairs.execSQL("DELETE FROM run_state");pairs.execSQL("DELETE FROM roster_state")}
 @Synchronized fun clear() {prefs.edit().clear().commit();pairs.execSQL("DELETE FROM pair_results");pairs.execSQL("DELETE FROM run_state");pairs.execSQL("DELETE FROM roster_state")}
}
