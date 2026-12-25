package eu.komars.forgescanner.battle

import android.graphics.Bitmap
import android.graphics.Rect
import eu.komars.forgescanner.model.GameNavigationGraph.Screen
import eu.komars.forgescanner.vision.CloseButtonDetector
import java.io.ByteArrayOutputStream

/**
 * "Kontrola": walks through our clan's member list and keeps one screenshot of every player's profile window.
 * Per player: avatar on the list → the same avatar in the member window → screenshot → close. Every step is checked on
 * a fresh frame; nothing but avatars and the red X is ever tapped.
 *
 * The configuration ([configure]) opens one player step by step, confirms every field and learns where the windows
 * appear; it takes no screenshots. The scan ([start]) then opens everybody through [quick]: the same places are tapped at once, and only those places are looked at in between. When
 * something is not there in time, that player falls back to the step-by-step way.
 */
internal class ClanControlRun(private val host:Host,private val store:ClanControlStore) {
 /** What the overlay provides: frames without the panel, checked taps, scrolling and messages. */
 interface Host {
  val width:Int
  val height:Int
  fun say(text:String)
  fun step(title:String)
  fun fail(text:String)
  /** Work repeated by "Kontynuuj" after a failure or a pause. */
  fun retryWith(action:()->Unit)
  fun later(delay:Long,action:()->Unit)
  /** The callback owns the bitmap. */
  fun cleanFrame(next:(Bitmap)->Unit)
  /** Runs [work] off the main thread, then [next] on it, unless the run ended meanwhile. */
  fun <T> analyse(work:()->T,next:(T)->Unit)
  fun saved(key:String):Rect?
  /** The saved field, or a proposal for the user to confirm. */
  fun field(key:String,title:String,proposal:Rect?,next:(Rect)->Unit)
  fun tap(key:String,target:Rect,next:()->Unit)
  /** Like [tap], for a place already known: no pauses before or after it. */
  fun quickTap(key:String,target:Rect,next:()->Unit)
  /** The newest frame as it is, with the panel where it is. The callback owns the bitmap. */
  fun watch(next:(Bitmap)->Unit)
  fun hidePanel()
  /** Shows or hides the "list is at the top" button, like the war lists do. */
  fun rewinding(on:Boolean)
  /** The user pressed that button. */
  fun atTop():Boolean
  /** A frame with the panel visible but moved off [list], so its button can be pressed while the list moves. */
  fun listFrame(list:Rect,next:(Bitmap)->Unit)
  fun observed(screen:Screen)
  fun openMembers(next:(tab:Rect)->Unit)
  fun memberCount(image:Bitmap,above:Int,next:(Int?)->Unit)
  fun rewind(list:Rect,next:()->Unit)
  /** [next] receives true when the end of the list is in view. */
  fun scrollDown(list:Rect,anchors:List<Int>,next:(Boolean)->Unit)
  fun profileClose(image:Bitmap):Rect?
  /** [failed] players could not be photographed again. */
  fun finished(missing:Int,failed:Int)
  /** The open profile was photographed; [replaced] when the player already had a screenshot. */
  fun added(replaced:Boolean)
  /** Everything is confirmed and saved; the scan may start. */
  fun configured()
  /** What the configuration learned besides the fields, kept between scans for this screen size. */
  fun remember(key:String,value:String)
  fun recall(key:String):String?
 }
 private class View(val cards:List<RosterCard>,val covered:List<RosterCard>,val sample:IntArray,val width:Int,val pixels:IntArray)
 private sealed class Place {
  class Profile(val close:Rect):Place()
  class Window(val avatar:Rect,val close:Rect?,val mark:IntArray?):Place()
  object Members:Place()
  object Unknown:Place()
 }

 private var list=Rect()
 /** Players that could not be opened in this pass; tried again once from the top. */
 private val skipped=mutableListOf<RosterVisual>()
 private var secondPass=false
 private var failures=0
 private var pages=0
 private var end=RosterEndGate(1)
 private var top=RosterEndGate(1,6)
 private var configuring=false
 @Volatile private var fixing:List<ClanControlStore.Shot>?=null
 private val settle get()=if(fixing==null)SETTLE else SLOW_SETTLE
 private class Spot(val rect:Rect,val mark:IntArray)
 private var windowAvatar:Rect?=null
 private var windowClose:Spot?=null
 private var profileClose:Spot?=null
 private var quickMisses=0
 private var current:View?=null
 private var currentAtEnd=false

 private val done get()=store.shots.size
 private val total get()=if(store.expected>0)"/${store.expected}" else ""

 fun configure() {configuring=true;skipped.clear();open()}
 /** Only [again] when given: those players are opened once more, slower, and their screenshots replaced. */
 fun start(again:List<ClanControlStore.Shot>?=null) {
  fixing=again;configuring=false;secondPass=false;skipped.clear()
  windowAvatar=recall(AVATAR)?.rect;windowClose=recall(WINDOW_CLOSE);profileClose=recall(PROFILE_CLOSE)
  open()
 }
 /** Photographs the profile the user has opened. Nothing in the game is tapped. */
 fun single() {
  fixing=null;configuring=false
  steady(0,SINGLE_SETTLE,failed={host.fail("Nie widzę otwartego profilu gracza. Otwórz go w grze i wybierz Kontynuuj.")}) {image,_->
   host.analyse({
    val strip=ClanControlGeometry.HEADER.let {Rect((it[0]*image.width).toInt(),(it[1]*image.height).toInt(),(it[2]*image.width).toInt(),(it[3]*image.height).toInt())}
    val label=Bitmap.createBitmap(image,strip.left,strip.top,strip.width(),strip.height()).let {part->
     ByteArrayOutputStream().also {part.compress(Bitmap.CompressFormat.JPEG,88,it);part.recycle()}.toByteArray()
    }
    val bytes=jpeg(image);val same=samePhoto(bytes,store.shots)
    if(same!=null)store.replace(same.number,bytes)else store.add(RosterVisual(IntArray(0),IntArray(0),0),bytes,label)
    same!=null
   }) {host.added(it)}
  }
 }
 private val headers=HashMap<Pair<Int,Int>,IntArray>()
 /** Players already photographed whose row looked like somebody new; a second screenshot would end the scan too early. */
 @Volatile private var repeated=emptyList<RosterVisual>()
 private fun header(bytes:ByteArray):IntArray? {
  val image=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,android.graphics.BitmapFactory.Options().apply {inSampleSize=2})?:return null
  return ClanControlGeometry.header(image.width,image.height,crop(image,Rect(0,0,image.width,image.height))).also {image.recycle()}
 }
 private fun samePhoto(bytes:ByteArray,among:List<ClanControlStore.Shot>):ClanControlStore.Shot? {
  if(among.isEmpty())return null
  val wanted=header(bytes)?:return null
  return among.firstOrNull {shot->
   val known=headers.getOrPut(shot.number to shot.revision) {store.read(shot)?.let(::header)?:IntArray(0)}
   ClanControlGeometry.sameHeader(known,wanted)
  }
 }
 private fun remember(key:String,spot:Spot) =
  host.remember(key,(listOf(spot.rect.left,spot.rect.top,spot.rect.right,spot.rect.bottom)+spot.mark.toList()).joinToString(","))
 private fun recall(key:String):Spot? {
  val v=host.recall(key)?.split(",")?.map {it.toIntOrNull()?:return null}?:return null
  if(v.size!=4+144)return null
  return Spot(Rect(v[0],v[1],v[2],v[3]),v.drop(4).toIntArray()).takeIf {!it.rect.isEmpty&&Rect(0,0,host.width,host.height).contains(it.rect)}
 }
 private fun open() {
  host.retryWith(::open)
  host.step("Lista członków")
  host.openMembers {tab ->host.later(350) {locateList(tab)}}
 }
 private fun locateList(tab:Rect) {
  host.retryWith {locateList(tab)}
  host.cleanFrame {image ->
   host.analyse({
    val proposal=reduced(image) {w,h,p,scale ->
     ClanControlGeometry.list(w,h,p,eu.komars.forgescanner.model.PixelRegion((tab.left*scale).toInt(),(tab.top*scale).toInt(),(tab.right*scale).toInt(),(tab.bottom*scale).toInt()))
      ?.let {Rect((it.left/scale).toInt(),(it.top/scale).toInt(),(it.right/scale).toInt(),(it.bottom/scale).toInt())}
    }
    proposal
   }) {proposal ->
    host.field("controlMembers","Lista członków — od pierwszego gracza do paska zakładek",proposal) {r ->
     list=r
     host.memberCount(image,r.top) {count ->
      image.recycle()
      if(count!=null&&count!=store.expected)store.expected=count
      if(configuring)view {page(it,false)}else fromTop()
     }
    }
   }
  }
 }
 private fun fromTop() {
  pages=0;end=RosterEndGate(1);top=RosterEndGate(1,6)
  host.say("Wracam na początek listy. Nie dotykaj gry.");host.rewinding(true);rewind(0)
 }
 private fun rewind(at:Int) {
  view(host::listFrame) {view ->
   if(top.add(view.sample)||host.atTop()){host.rewinding(false);view {page(it,false)};return@view}
   if(at>=12){host.fail("Nie potwierdzono początku listy członków. Popraw pole listy albo wybierz Kontynuuj.");return@view}
   host.rewind(list){rewind(at+1)}
  }
 }

 private fun view(next:(View)->Unit)=view({_,ready->host.cleanFrame(ready)},next)
 private fun view(frame:(Rect,(Bitmap)->Unit)->Unit,next:(View)->Unit) {
  frame(list) {image ->
   host.analyse({
    val r=list;val pixels=IntArray(r.width()*r.height())
    image.getPixels(pixels,0,r.width(),r.left,r.top,r.width(),r.height());image.recycle()
    val cards=ClanControlGeometry.cards(r.width(),r.height(),pixels)
    View(cards,ClanControlGeometry.coveredCards(r.width(),r.height(),pixels,cards),IntArray(64*128) {i ->
     val x=((.18+(i%64+.5)*.77/64)*r.width()).toInt();val y=((i/64+.5)*r.height()/128).toInt()
     val c=pixels[y.coerceIn(0,r.height()-1)*r.width()+x.coerceIn(0,r.width()-1)]
     ((c ushr 16 and 255)*299+(c ushr 8 and 255)*587+(c and 255)*114)/1000
    },r.width(),pixels)
   },next)
  }
 }
 private fun known(visual:RosterVisual)=(skipped+repeated).any {ClanControlGeometry.samePlayer(it,visual)}||
  (fixing?.none {ClanControlGeometry.samePlayer(it.visual,visual)}?:store.knows(visual))
 private val absent get()=if(store.expected>0)(store.expected-done).coerceAtLeast(0)else skipped.size

 /** Opens the first player on screen that is still missing; when there is none, moves the list on. */
 private fun page(view:View,atEnd:Boolean) {
  current=view;currentAtEnd=atEnd
  host.retryWith(::recover)
  if(configuring) {
   val one=view.cards.firstOrNull {card->skipped.none {ClanControlGeometry.samePlayer(it,card.visual)}}
   if(one==null)host.fail("Nie widzę gracza, na którym mogę pokazać okienka. Popraw pole listy albo wybierz Kontynuuj.")else visit(one)
   return
  }
  val next=view.cards.firstOrNull {!known(it.visual)}
  if(next!=null){visit(next);return}
  if(fixing?.isEmpty()?:(store.expected>0&&done>=store.expected)){host.finished(absent,0);return}
  if(atEnd||end.add(view.sample)||++pages>60) {
   // The list cannot move further: now also open players whose avatar is partly under the game's arrow.
   val covered=view.covered.firstOrNull {!known(it.visual)}
   if(covered!=null){visit(covered,ClanControlGeometry.coveredTarget(covered.avatar))}else finishPass()
   return
  }
  if(view.cards.isEmpty()){host.fail("Nie widzę graczy na liście. Popraw pole listy albo wybierz Kontynuuj.");return}
  host.say("Screeny: $done$total. Przewijam listę dalej.")
  host.scrollDown(list,view.cards.map {it.name.top}) {last ->host.later(60){view {page(it,last)}}}
 }
 private fun finishPass() {
  val missing=fixing?.size?:absent
  if(missing>0&&!secondPass) {
   secondPass=true;skipped.clear();host.say("Brakuje $missing graczy. Sprawdzam listę jeszcze raz.")
   fromTop()
  } else host.finished(absent,fixing?.size?:0)
 }

 private val progress get()=fixing?.let {"Poprawiam screeny, zostało: ${it.size}"}?:"Gracz ${done+1}$total"
 private fun visit(card:RosterCard,target:RosterBox=card.avatar) {
  val player=card.visual
  val avatar=windowAvatar;val close=profileClose
  if(configuring)skipped+=player
  if(!configuring&&avatar!=null&&close!=null&&quickMisses<4){quick(card,target,avatar,close);return}
  host.step(if(configuring)"Konfiguracja okienek" else progress)
  host.say("Otwieram profil gracza. Nie dotykaj gry.")
  host.observed(Screen.CLAN_MEMBERS)
  host.tap("controlMember",onScreen(target)) {host.later(120){openWindow(player,0)}}
 }
 /** Looks only at [rect] of the newest frame, again and again, until [test] accepts it or the time is over. */
 private fun <T> await(limit:Long,test:(Bitmap)->T?,next:(T?)->Unit) {
  val end=android.os.SystemClock.uptimeMillis()+limit
  fun look() {
   host.watch {image ->
    host.analyse({test(image).also {if(it!==image)image.recycle()}}) {found ->
     if(found!=null||android.os.SystemClock.uptimeMillis()>=end)next(found)else host.later(40,::look)
    }
   }
  }
  look()
 }
 private fun crop(image:Bitmap,r:Rect)=IntArray(r.width()*r.height()).also {image.getPixels(it,0,r.width(),r.left,r.top,r.width(),r.height())}
 private fun mark(image:Bitmap,r:Rect)=ClanControlGeometry.mark(r.width(),r.height(),crop(image,r))
 private fun shows(image:Bitmap,spot:Spot)=ClanControlGeometry.sameMark(mark(image,spot.rect),spot.mark)
 private fun shows(image:Bitmap,r:Rect,player:RosterVisual,window:Boolean)=ClanControlGeometry.showsPlayer(r.width(),r.height(),crop(image,r),player,window)

 private fun quick(card:RosterCard,target:RosterBox,avatar:Rect,close:Spot) {
  val player=card.visual;val row=onScreen(card.avatar)
  fun missed(next:()->Unit) {quickMisses++;next()}
  host.say("$progress. Nie dotykaj gry.")
  host.observed(Screen.CLAN_MEMBERS)
  host.quickTap("controlMember",onScreen(target)) {
   // The one check that is never left out: rank and remove buttons are right next to this avatar.
   await(2500,{if(shows(it,avatar,player,true))true else null}) {window ->
    if(window==null){missed {openWindow(player,0)};return@await}
    host.observed(Screen.MEMBER_WINDOW)
    host.quickTap("controlWindowAvatar",avatar) {
     host.hidePanel()
     await(LOADING,{image ->if(shows(image,close)&&loaded(image,close.rect))true else null}) {open ->
      if(open==null){missed {openProfile(player,0)};return@await}
      // The window is filled in steps, so the picture is taken a moment after the first content.
      host.later(settle) {await(3000,{image ->if(shows(image,close)&&loaded(image,close.rect))image else null}) {image ->
       if(image==null){missed {openProfile(player,0)};return@await}
       var left=2
       fun ready() {if(--left==0)quickBack(player,row)}
       host.analyse({save(player,image)}) {ready()}
       host.observed(Screen.PROFILE);host.quickTap("controlProfileClose",close.rect){ready()}
      }}
     }
    }
   }
  }
 }
 /** The inside of the profile window, from below its top edge to above the X. */
 private fun loaded(image:Bitmap,close:Rect):Boolean {
  val r=Rect((image.width*.08).toInt(),(image.height*.2).toInt(),(image.width*.92).toInt(),close.top-close.height()/4)
  return r.height()>60&&ClanControlGeometry.profileLoaded(r.width(),r.height(),crop(image,r))
 }
 private fun quickBack(player:RosterVisual,row:Rect) {
  val window=windowClose
  var closed=false
  fun wait() {
   await(2500,{image ->if(shows(image,row,player,false))1 else if(!closed&&window!=null&&shows(image,window))2 else null}) {found ->
    when(found) {
     1->{failures=0;host.observed(Screen.CLAN_MEMBERS);val view=current;if(view==null)backToList(0)else page(view,currentAtEnd)}
     2->{closed=true;host.observed(Screen.MEMBER_WINDOW);host.quickTap("controlWindowClose",requireNotNull(window).rect,::wait)}
     else->{quickMisses++;backToList(0)}
    }
   }
  }
  wait()
 }
 private fun jpeg(image:Bitmap):ByteArray {
  val scale=minOf(1f,MAX_WIDTH.toFloat()/image.width)
  val output=if(scale<1f)Bitmap.createScaledBitmap(image,MAX_WIDTH,(image.height*scale).toInt(),true)else image
  val bytes=ByteArrayOutputStream().also {output.compress(Bitmap.CompressFormat.JPEG,88,it)}.toByteArray()
  if(output!==image)output.recycle();image.recycle()
  return bytes
 }
 private fun save(player:RosterVisual,image:Bitmap) {
  val bytes=jpeg(image)
  val again=fixing?.firstOrNull {ClanControlGeometry.samePlayer(it.visual,player)}
  val same=if(again==null)samePhoto(bytes,store.shots)else null
  if(same!=null) {
   if(same.manual)store.replace(same.number,bytes,player)else repeated+=player
   return
  }
  if(again==null)store.add(player,bytes,label(player))
  else {store.replace(again.number,bytes);fixing=fixing?.minus(again)}
 }
 /** The avatar and nickname as the list shows them. */
 private fun label(player:RosterVisual):ByteArray? {
  val view=current?:return null
  val card=(view.cards+view.covered).firstOrNull {it.visual===player}?:return null
  val left=card.avatar.left;val top=minOf(card.avatar.top,card.name.top).coerceAtLeast(0)
  val w=card.name.right-left;val h=minOf(maxOf(card.avatar.bottom,card.name.bottom),view.pixels.size/view.width)-top
  if(w<=0||h<=0)return null
  val strip=Bitmap.createBitmap(view.pixels,top*view.width+left,view.width,w,h,Bitmap.Config.ARGB_8888)
  return ByteArrayOutputStream().also {strip.compress(Bitmap.CompressFormat.JPEG,88,it);strip.recycle()}.toByteArray()
 }
 private fun onScreen(box:RosterBox)=Rect(list.left+box.left,list.top+box.top,list.left+box.right,list.top+box.bottom)

 private fun openWindow(player:RosterVisual,at:Int) {
  look(player) {place ->
   when(place) {
    is Place.Profile->shoot(player,0)
    is Place.Window->confirmWindow(place) {avatar ->learn(place);host.observed(Screen.MEMBER_WINDOW);host.tap("controlWindowAvatar",avatar){host.later(150){openProfile(player,0)}}}
    else->if(at<14)host.later(120){openWindow(player,at+1)}else if(configuring&&host.saved("controlWindowAvatar")==null)markWindow(player)else giveUp(player)
   }
  }
 }
 private fun learn(place:Place.Window) {
  windowAvatar=place.avatar;remember(AVATAR,Spot(place.avatar,IntArray(144)))
  if(place.close!=null&&place.mark!=null)windowClose=Spot(place.close,place.mark).also {remember(WINDOW_CLOSE,it)}
 }
 /** The configuration confirms both places of this window; later they are only a fallback for unusual themes. */
 private fun confirmWindow(place:Place.Window,next:(Rect)->Unit) {
  if(!configuring){next(place.avatar);return}
  host.field("controlWindowAvatar","Avatar gracza w okienku — NIE przyciski Awansuj ani Usuń",place.avatar) {
   host.field("controlWindowClose","Czerwony X zamykający okienko gracza",place.close){next(place.avatar)}
  }
 }
 private fun markWindow(player:RosterVisual) {
  host.field("controlWindowAvatar","Avatar gracza w okienku — NIE przyciski Awansuj ani Usuń",null) {
   // The marked field is still compared with the chosen player before any tap.
   openWindow(player,14)
  }
 }
 private fun openProfile(player:RosterVisual,at:Int) {
  look(player) {place ->
   when {
    place is Place.Profile->shoot(player,0)
    place is Place.Window&&at==10->{host.observed(Screen.MEMBER_WINDOW);host.tap("controlWindowAvatar",place.avatar){host.later(150){openProfile(player,at+1)}}}
    at<28->host.later(150){openProfile(player,at+1)}
    else->giveUp(player)
   }
  }
 }
 /** Waits until the window stopped moving: its X must be at the same place twice. */
 private fun shoot(player:RosterVisual,at:Int) {
  steady(at,settle,failed={giveUp(player)}) {image,found->
   host.analyse({mark(image,found).also {if(configuring)image.recycle()else save(player,image)}}) {seen ->
    failures=0;if(!configuring)host.say("Screeny: $done$total.")
    host.field("controlProfileClose","Czerwony X zamykający profil gracza",found) {
     profileClose=Spot(found,seen).also {remember(PROFILE_CLOSE,it)}
     host.observed(Screen.PROFILE);host.tap("controlProfileClose",found){host.later(100){backToList(0)}}
    }
   }
  }
 }
 /** Waits until the open profile stands still and its content is there. */
 private fun steady(at:Int,wait:Long,previous:Rect?=null,settled:Boolean=false,failed:()->Unit,ready:(Bitmap,Rect)->Unit) {
  host.cleanFrame {image ->
   host.analyse({host.profileClose(image).let {it to (it!=null&&loaded(image,it))}}) {(close,loaded) ->
    val still=close!=null&&previous!=null&&kotlin.math.abs(close.centerX()-previous.centerX())<=3&&kotlin.math.abs(close.centerY()-previous.centerY())<=3
    if(!still) {
     image.recycle()
     if(at<16)host.later(120){steady(at+1,wait,close,false,failed,ready)}else failed()
     return@analyse
    }
    // First wait for the content, then once more for the pictures inside it.
    if(!loaded||!settled) {
     image.recycle()
     if(at<40)host.later(if(loaded)wait else 200){steady(at+1,wait,close,loaded,failed,ready)}else failed()
     return@analyse
    }
    ready(image,requireNotNull(close))
   }
  }
 }

 private fun giveUp(player:RosterVisual) {
  skipped+=player;failures++
  if(failures>=3){failures=0;skipped.clear();host.fail("Trzy razy z rzędu nie udało się otworzyć profilu. Zrobione screeny są zapisane. Sprawdź grę i wybierz Kontynuuj.");return}
  host.say("Nie udało się otworzyć profilu. Przechodzę dalej, wrócę do tego gracza na końcu.")
  backToList(0)
 }
 /** Closes whatever is open above the list, then continues with the page in view. */
 private fun backToList(at:Int) {
  look(null) {place ->
   when(place) {
    Place.Members->{
     host.observed(Screen.CLAN_MEMBERS)
     if(configuring&&FIELDS.all {host.saved(it)!=null}){host.configured();return@look}
     view {page(it,false)}
    }
    is Place.Profile->{host.observed(Screen.PROFILE);host.tap("controlProfileClose",place.close){host.later(100){next(at)}}}
    is Place.Window-> {
     val close=place.close?:host.saved("controlWindowClose")
     if(close==null)next(at)else{host.observed(Screen.MEMBER_WINDOW);host.tap("controlWindowClose",close){host.later(100){next(at)}}}
    }
    Place.Unknown->next(at)
   }
  }
 }
 private fun next(at:Int) {
  if(at<20)host.later(120){backToList(at+1)}
  else host.fail("Nie widzę listy członków. Zrobione screeny są zapisane. Wybierz Kontynuuj.")
 }
 /** After a pause or a failure the game may show anything: use the list when it is there, otherwise open it again. */
 private fun recover() {
  if(list.isEmpty){open();return}
  look(null) {place ->if(place==Place.Unknown)open()else backToList(0)}
 }

 private fun look(player:RosterVisual?,next:(Place)->Unit) {
  val configured=host.saved("controlWindowAvatar")
  host.cleanFrame {image ->
   host.analyse({
    try {
     host.profileClose(image)?.let {return@analyse Place.Profile(it)}
     val pixels=IntArray(list.width()*list.height());image.getPixels(pixels,0,list.width(),list.left,list.top,list.width(),list.height())
     if(ClanControlGeometry.cards(list.width(),list.height(),pixels).size>=2)return@analyse Place.Members
     val avatar=reduced(image) {w,h,p,scale ->
      fun small(r:Rect)=RosterBox((r.left*scale).toInt(),(r.top*scale).toInt(),(r.right*scale).toInt(),(r.bottom*scale).toInt())
      val left=(list.left*scale).toInt()
      // Without a player the window is only closed, never tapped inside.
      val box=if(player!=null)ClanControlGeometry.popupAvatar(w,h,p,player,left,configured?.let(::small))
       else ClanControlGeometry.popupFrame(w,h,p,left)?:configured?.let(::small)
      box?.let {Rect((it.left/scale).toInt(),(it.top/scale).toInt(),(it.right/scale).toInt(),(it.bottom/scale).toInt())}
     }?:return@analyse Place.Unknown
     val close=CloseButtonDetector().detect(image)?.takeIf {
      ClanControlGeometry.isPopupClose(RosterBox(avatar.left,avatar.top,avatar.right,avatar.bottom),RosterBox(it.left,it.top,it.right,it.bottom))
     }
     if(player==null&&close==null)Place.Unknown else Place.Window(avatar,close,close?.let {mark(image,it)})
    } finally {image.recycle()}
   },next)
  }
 }
 private fun <T> reduced(image:Bitmap,work:(Int,Int,IntArray,Float)->T):T {
  val scale=minOf(1f,720f/image.width);val w=(image.width*scale).toInt();val h=(image.height*scale).toInt()
  val small=if(scale<1f)Bitmap.createScaledBitmap(image,w,h,true)else image
  val pixels=IntArray(w*h);small.getPixels(pixels,0,w,0,0,w,h)
  if(small!==image)small.recycle()
  return work(w,h,pixels,scale)
 }
 companion object {
  private const val MAX_WIDTH=1440
  /** How long a profile may take to download, and the pause after its content appears. */
  private const val LOADING=8000L
  private const val SETTLE=650L
  private const val SLOW_SETTLE=2500L
  private const val SINGLE_SETTLE=1200L
  private const val AVATAR="avatar";private const val WINDOW_CLOSE="windowClose";private const val PROFILE_CLOSE="profileClose"
  /** Every field the configuration confirms, besides the clan button shared with the war scans. */
  val FIELDS=listOf("membersTab","controlMembers","controlWindowAvatar","controlWindowClose","controlProfileClose")
 }
}
