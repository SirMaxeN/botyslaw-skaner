package eu.komars.forgescanner.battle

import eu.komars.forgescanner.sync.MobileHttpException
import java.io.IOException

/**
 * Sends the saved screenshots, already during the scan the user started, and sorts them only after the user's own press.
 * Blocking; call from a worker.
 */
internal class ClanControlUpload(private val store:ClanControlStore,private val request:(route:String,session:String,player:Int?,revision:Int,image:ByteArray?)->Reply,
 private val sleep:(Long)->Unit=Thread::sleep,private val cancelled:()->Boolean={false},private val progress:(String)->Unit={}) {
 class Result(val filed:Int,val questions:Int,val failed:Int,val compared:Int,val changed:Int)
 /** One answer of the bot; [state] is empty for an upload. */
 class Reply(val state:String="",val error:String="",val result:Result=Result(0,0,0,0,0))

 fun run():Result {
  if(!store.sorting) {
   send()
   progress("Screeny są na Discordzie. Uruchamiam sortowanie…")
  }
  var reply=retrying {request("control-sort",store.session,null,0,null)}
  store.markSorting()
  var waited=0
  while(reply.state=="running") {
   check(++waited<=MAX_POLLS) {"Sortowanie trwa zbyt długo. Sprawdź kanał na Discordzie."}
   progress("Bot sortuje screeny na Discordzie…")
   pause(5000)
   reply=retrying {request("control-status",store.session,null,0,null)}
  }
  check(reply.state=="done") {reply.error.ifBlank {"Sortowanie się nie udało. Spróbuj ponownie."}}
  return reply.result
 }
 /** Sends every screenshot soon after it is taken, until it is cancelled. */
 fun follow() {while(true){if(send())progress("Wszystkie dotychczasowe screeny są wysłane.");pause(700)}}
 private var first=true
 /** True when anything was sent. */
 private fun send():Boolean {
  var any=false
  while(true) {
   val check=store.session;val shot=store.unsent().firstOrNull()?:return any
   // The hosting blocks an address that sends many requests at once, so images go out at a steady pace.
   if(!first)pause(GAP)
   first=false
   val image=store.read(shot)?:continue
   val total=store.shots.size;progress("Wysyłam na Discorda: ${total-store.unsent().size+1}/$total")
   retrying {request("control-upload",check,shot.number,shot.revision,image)}
   store.markSent(shot.number,shot.revision,check);any=true
  }
 }
 /** Waits in short pieces, so STOP works during a long wait too. */
 private fun pause(millis:Long) {
  var left=millis
  while(left>0) {val part=minOf(left,1000L);sleep(part);left-=part;if(cancelled())throw java.util.concurrent.CancellationException()}
 }
 /** Repeats only what may pass later: a lost connection, a busy server, too many requests. */
 private fun <T> retrying(action:()->T):T {
  var attempt=0
  while(true) {
   if(cancelled())throw java.util.concurrent.CancellationException()
   var wait=0L
   try {return action()}
   catch(error:IOException) {if(attempt>=WAITS.size)throw IllegalStateException("Brak połączenia z botem. Screeny są zapisane, wyślij je ponownie.",error)}
   catch(error:MobileHttpException) {if(attempt>=WAITS.size||(error.status!=429&&error.status<500))throw error;wait=error.retryAfter.coerceIn(0,MAX_WAIT_SECONDS)*1000L}
   wait=maxOf(wait,WAITS[attempt++])
   if(wait>=60000)progress("Serwer prosi o przerwę. Wznowię sam za ok. ${(wait+59999)/60000} min. Nie zamykaj aplikacji.")
   pause(wait)
  }
 }
 private companion object {val WAITS=listOf(2000L,6000L,20000L,40000L);const val MAX_POLLS=280;const val GAP=1500L;const val MAX_WAIT_SECONDS=600}
}
