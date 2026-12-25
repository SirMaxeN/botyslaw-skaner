package eu.komars.forgescanner.battle

import eu.komars.forgescanner.model.GameNavigationGraph as Graph
import eu.komars.forgescanner.sync.MobileHttpException
import java.io.*
import java.nio.file.Files
import java.util.concurrent.CancellationException
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class ClanControlTest {
 private val directory=Files.createTempDirectory("clan-control").toFile()
 @After fun clean() {directory.deleteRecursively()}
 private fun visual(seed:Int):RosterVisual {
  val random=java.util.Random(seed.toLong())
  return RosterVisual(IntArray(1024){0xff000000.toInt() or random.nextInt(0x1000000)},IntArray(4096){random.nextInt(256)},230,2.0)
 }
 private fun reply(state:String="")=ClanControlUpload.Reply(state,result=ClanControlUpload.Result(2,1,0,2,1))
 private fun filled(count:Int)=ClanControlStore(directory).apply {expected=50;for(i in 1..count)add(visual(i),byteArrayOf(i.toByte()))}

 @Test fun interruptedCheckContinuesWithTheSamePlayersAndSession() {
  val first=filled(3);first.markSent(2)
  val again=ClanControlStore(directory)
  assertEquals(first.session,again.session);assertEquals(50,again.expected)
  assertEquals(listOf(1,3),again.unsent().map {it.number})
  assertTrue(again.knows(visual(2)));assertFalse(again.knows(visual(9)))
  again.add(visual(4),byteArrayOf(4));assertEquals(4,again.shots.last().number)
 }
 @Test fun outdatedOrDamagedCheckStartsAgainWithoutOldScreenshots() {
  val session=filled(2).session
  val late=ClanControlStore(directory) {System.currentTimeMillis()+ClanControlStore.LIFETIME+1}
  assertNotEquals(session,late.session);assertTrue(late.shots.isEmpty());assertFalse(late.image(1).exists())
  File(directory,"check.properties").writeText("{broken")
  assertTrue(ClanControlStore(directory).shots.isEmpty())
 }
 @Test fun coveredLowerHalfOfTheAvatarIsStillTheSamePlayerButAnotherNicknameIsNot() {
  val a=visual(1);val covered=a.copy(avatar=IntArray(1024){if(it/32>=17)0xffff0000.toInt() else a.avatar[it]})
  assertTrue(ClanControlGeometry.samePlayer(a,covered));assertNull(a.distance(covered))
  assertFalse(ClanControlGeometry.samePlayer(a,a.copy(name=visual(2).name)))
 }
 @Test fun clanScreenCloseIsNeverTakenForTheMemberWindowClose() {
  val avatar=RosterBox(97,410,148,461)
  assertTrue(ClanControlGeometry.isPopupClose(avatar,RosterBox(255,561,312,617)))
  assertFalse(ClanControlGeometry.isPopupClose(avatar,RosterBox(365,905,425,965)))
 }
 @Test fun uploadResumesRepeatsTemporaryErrorsAndReportsTheResult() {
  val store=filled(3);store.markSent(1)
  val calls=mutableListOf<String>();var busy=true;var polls=0
  val result=ClanControlUpload(store,{route,session,player,_,image->
   assertEquals(store.session,session);calls+=route+(player?:"")
   when(route) {
    "control-upload"->{assertNotNull(image);if(player==2&&busy){busy=false;throw MobileHttpException(429,"busy")};reply()}
    "control-sort"->reply("running")
    else->if(++polls<2)reply("running")else reply("done")
   }
  },sleep={}).run()
  assertEquals(listOf("control-upload2","control-upload2","control-upload3","control-sort","control-status","control-status"),calls)
  assertEquals(listOf(2,1,0,2,1),listOf(result.filed,result.questions,result.failed,result.compared,result.changed))
  assertTrue(store.sorting);assertTrue(store.unsent().isEmpty())
 }
 @Test fun correctedScreenshotIsSentAgainAndAStaleReplyDoesNotCount() {
  val store=filled(2);store.markSent(1);val old=store.shots[1]
  store.replace(1,byteArrayOf(9));store.replace(2,byteArrayOf(8));store.markSent(2,old.revision)
  assertNull(store.read(old))
  val again=ClanControlStore(directory)
  assertEquals(listOf(1 to 1,2 to 1),again.unsent().map {it.number to it.revision})
  val sent=mutableListOf<List<Int>>()
  ClanControlUpload(again,{route,_,player,revision,image->if(image!=null)sent+=listOf(player!!,revision,image[0].toInt());reply(if(route=="control-sort")"done" else "")},sleep={}).run()
  assertEquals(listOf(listOf(1,1,9),listOf(2,1,8)),sent);assertTrue(ClanControlStore(directory).unsent().isEmpty())
  val previous=again.session;again.clear();again.add(visual(1),byteArrayOf(1));again.markSent(1,0,previous)
  assertEquals("a reply for an earlier check",1,again.unsent().size)
 }
 @Test fun screenshotsAreSentWhileOthersAreStillTaken() {
  val store=filled(1);val sent=mutableListOf<Int>();var taken=1
  try {ClanControlUpload(store,{route,_,player,_,_->assertEquals("control-upload",route);sent+=player!!;reply()},
   sleep={if(taken<4&&store.unsent().isEmpty())store.add(visual(++taken),byteArrayOf(1))},cancelled={taken==4&&store.unsent().isEmpty()}).follow();fail()}
  catch(_:CancellationException) {assertEquals(listOf(1,2,3,4),sent)}
  assertFalse("sorting waits for the user",store.sorting)
 }
 @Test fun playerAddedFromAnOpenProfileIsKeptAndLaterMatchedWithTheList() {
  val store=filled(1);store.add(RosterVisual(IntArray(0),IntArray(0),0),byteArrayOf(5),byteArrayOf(6))
  val again=ClanControlStore(directory)
  assertEquals(listOf(false,true),again.shots.map {it.manual});assertFalse(again.knows(visual(2)))
  again.replace(2,byteArrayOf(7),visual(2))
  val last=ClanControlStore(directory)
  assertTrue(last.shots.none {it.manual});assertTrue(last.knows(visual(2)));assertEquals(1,last.shots[1].revision)
 }
 @Test fun avatarDrawnDifferentlyAfterScrollingIsTheSamePlayerOnlyWithTheSameNickname() {
  val a=visual(1);val other=visual(2)
  fun shifted(by:Int,name:IntArray)=RosterVisual(a.avatar.map {c->0xff000000.toInt() or listOf(16,8,0).fold(0) {n,s->n or ((((c ushr s and 255)+if((c ushr s and 255)<128)by else -by) and 255) shl s)}}.toIntArray(),name,a.background,a.nameAspect)
  assertTrue(ClanControlGeometry.samePlayer(a,shifted(25,a.name)))
  assertFalse(ClanControlGeometry.samePlayer(a,shifted(40,a.name)))
  assertFalse(ClanControlGeometry.samePlayer(a,shifted(25,other.name)))
 }
 @Test fun profileHeaderTellsPlayersApart() {
  fun picture(name:Int)=IntArray(400*800) {val x=it%400;val y=it/400;if(y in 150..170&&x in 60..180&&(x/6*name+y/5)%3==0)-1 else 0xff40485a.toInt()}
  val a=ClanControlGeometry.header(400,800,picture(1))
  assertTrue(ClanControlGeometry.sameHeader(a,ClanControlGeometry.header(400,800,picture(1))))
  assertFalse(ClanControlGeometry.sameHeader(a,ClanControlGeometry.header(400,800,picture(2))))
 }
 @Test fun refusedUploadIsNotRepeatedAndKeepsTheScreenshots() {
  val store=filled(2);var calls=0
  try {ClanControlUpload(store,{_,_,_,_,_->calls++;throw MobileHttpException(403,"Tylko zarząd")},sleep={}).run();fail()}
  catch(error:MobileHttpException) {assertEquals("Tylko zarząd",error.message)}
  assertEquals(1,calls);assertEquals(2,store.unsent().size);assertTrue(store.image(1).exists())
 }
 @Test fun cancelledUploadStops() {
  val store=filled(2);var cancelled=false
  try {ClanControlUpload(store,{_,_,_,_,_->cancelled=true;throw IOException()},sleep={},cancelled={cancelled}).run();fail()}
  catch(_:CancellationException) {assertEquals(2,store.unsent().size)}
 }
 @Test fun serverPauseIsRespectedAndStopWorksDuringIt() {
  val store=filled(1);var slept=0L;var busy=true;val said=mutableListOf<String>()
  val request={route:String,_:String,_:Int?,_:Int,_:ByteArray?->if(busy){busy=false;throw MobileHttpException(429,"limit",300)};reply(if(route=="control-sort")"done" else "")}
  ClanControlUpload(store,request,sleep={slept+=it},progress={said+=it}).run()
  assertEquals(300_000L,slept);assertTrue(said.any {"5 min" in it})
  val again=ClanControlStore(File(directory,"second")).apply {add(visual(1),byteArrayOf(1))};busy=true;slept=0
  try {ClanControlUpload(again,request,sleep={slept+=it},cancelled={slept>=3000}).run();fail()}
  catch(_:CancellationException) {assertEquals(3000L,slept)}
 }
 @Test fun lostConnectionEndsWithAClearMessage() {
  val store=filled(1);var calls=0
  try {ClanControlUpload(store,{_,_,_,_,_->calls++;throw IOException()},sleep={}).run();fail()}
  catch(error:IllegalStateException) {assertTrue(error.message!!.contains("Screeny są zapisane"))}
  assertEquals(5,calls)
 }
 @Test fun onlyTheAvatarAndTheCloseLeadOutOfTheMemberWindow() {
  val c=Graph.Cursor();c.observe(Graph.Screen.HOME)
  for(key in listOf("clan","membersTab","controlMember","controlWindowAvatar","controlProfileClose","controlMember","controlWindowClose")) {
   val action=requireNotNull(Graph.warAction(key));assertTrue(key,c.allows(action));c.completed(action)
  }
  assertEquals(Graph.Screen.CLAN_MEMBERS,c.screen)
  assertEquals(setOf(Graph.Action.OPEN_CLAN_PROFILE,Graph.Action.CLOSE_MEMBER_WINDOW),Graph.routes.filter {Graph.Screen.MEMBER_WINDOW in it.value.from}.keys)
 }
 @Test fun membersTabIsNotConfusedWithTheHeaderCounter() {
  val header=BattleOcrLine("Członkowie:",90,80,170,95);val tab=BattleOcrLine("Członkowie",40,850,130,870);val war=BattleOcrLine("Wojna",430,850,480,870)
  val found=requireNotNull(WarTabTextProposal.members(556,992,listOf(header,tab,war)))
  assertTrue(40 in found.left..found.right&&860 in found.top..found.bottom&&found.right<430)
  for(text in listOf("Cztonkowie","Czionkowie","CzŁonkowie","Czlonkowle"))assertEquals(text,found,WarTabTextProposal.members(556,992,listOf(header,tab.copy(text=text))))
  assertNull(WarTabTextProposal.members(556,992,listOf(header)))
  assertNull(WarTabTextProposal.members(556,992,listOf(tab.copy(text="Misje"))))
  val mirrored=requireNotNull(WarTabTextProposal.members(556,992,listOf(header,war)))
  assertTrue((mirrored.left+mirrored.right)/2 in 40..130&&860 in mirrored.top..mirrored.bottom)
 }

 /** Private game screenshots stay outside the repository: CLAN_CONTROL_FIXTURES points at list/popup/profile .argb. */
 private fun frame(name:String):Triple<Int,Int,IntArray> {
  val dir=System.getenv("CLAN_CONTROL_FIXTURES");assumeTrue(dir!=null)
  return DataInputStream(BufferedInputStream(File(dir,"$name.argb").inputStream())).use {f->val w=f.readInt();val h=f.readInt();Triple(w,h,IntArray(w*h){f.readInt()})}
 }
 @Test fun realListFindsEveryPlayerIncludingTheOneUnderTheArrow() {
  val (w,h,p)=frame("list");val cards=ClanControlGeometry.cards(w,h,p);val covered=ClanControlGeometry.coveredCards(w,h,p,cards)
  assertEquals(5,cards.size);assertEquals(2,covered.size)
  val all=(cards+covered).map {it.visual}
  for(a in all)assertEquals(1,all.count {ClanControlGeometry.samePlayer(a,it)})
 }
 @Test fun theLastPlayerUnderTheArrowIsFoundBelowARankHeading() {
  val (w,h,p)=frame("list-end");val cards=ClanControlGeometry.cards(w,h,p);val covered=ClanControlGeometry.coveredCards(w,h,p,cards)
  assertEquals(4,cards.size);assertEquals("${covered.map {it.avatar}}",1,covered.size)
  assertTrue("${covered[0].avatar}",covered[0].avatar.top in 1508..1522)
  assertTrue(covered[0].visual.nameAspect>2)
  // The same reduction the app uses to recognise a screen: the open clan screen must be known by its own X.
  val sw=360;val sh=h*sw/w
  val small=IntArray(sw*sh) {i->
   val x0=i%sw*w/sw;val x1=maxOf(x0+1,(i%sw+1)*w/sw);val y0=i/sw*h/sh;val y1=maxOf(y0+1,(i/sw+1)*h/sh);val sum=IntArray(3);var n=0
   for(y in y0 until y1)for(x in x0 until x1){val c=p[y*w+x];sum[0]+=c ushr 16 and 255;sum[1]+=c ushr 8 and 255;sum[2]+=c and 255;n++}
   0xff000000.toInt() or (sum[0]/n shl 16) or (sum[1]/n shl 8) or sum[2]/n
  }
  val close=requireNotNull(eu.komars.forgescanner.model.WarScreenGeometry.observe(sw,sh,small).footerClose)
  assertTrue("$close",(close.left+close.right)/2 in 246..258&&(close.top+close.bottom)/2 in 725..747)
 }
 @Test fun realPhoneFrameGivesTheWholeListAlsoWhenTheFirstRowIsPartlyScrolled() {
  val (w,h,p)=frame("phone-list")
  val list=requireNotNull(ClanControlGeometry.list(w,h,p,eu.komars.forgescanner.model.PixelRegion(70,1995,310,2075)))
  assertTrue("$list",list.top in 645..670&&list.bottom in 1880..1950)
  val lw=list.right-list.left;val lh=list.bottom-list.top
  val cropped=IntArray(lw*lh) {p[(list.top+it/lw)*w+list.left+it%lw]}
  val cards=ClanControlGeometry.cards(lw,lh,cropped)
  assertEquals("six whole rows; the first is cut and the last is under the arrow",6,cards.size)
  // The quick path recognises a player from the avatar's own place alone.
  fun place(c:RosterCard)=IntArray(c.avatar.width*c.avatar.height) {cropped[(c.avatar.top+it/c.avatar.width)*lw+c.avatar.left+it%c.avatar.width]}
  for(a in cards)for(b in cards)for(window in listOf(true,false))
   assertEquals(a===b,ClanControlGeometry.showsPlayer(b.avatar.width,b.avatar.height,place(b),a.visual,window))
  // A dimmed list behind an open window is not the list.
  val a=cards.first();val dim=place(a).map {c->0xff000000.toInt() or ((c ushr 16 and 255)/4 shl 16) or ((c ushr 8 and 255)/4 shl 8) or (c and 255)/4}.toIntArray()
  assertFalse(ClanControlGeometry.showsPlayer(a.avatar.width,a.avatar.height,dim,a.visual,false))
 }
 @Test fun emptyProfileWithASpinnerIsNotLoaded() {
  fun loaded(name:String,closeTop:Double):Boolean {
   val (w,h,p)=frame(name);val l=(w*.08).toInt();val t=(h*.2).toInt();val r=(w*.92).toInt();val b=(h*closeTop).toInt()
   return ClanControlGeometry.profileLoaded(r-l,b-t,IntArray((r-l)*(b-t)) {p[(t+it/(r-l))*w+l+it%(r-l)]})
  }
  assertFalse(loaded("profile-loading",.83));assertTrue(loaded("profile",.83))
 }
 @Test fun memberCountIsReadAlsoNextToAMisreadLabel() {
  assertEquals(50,WarPreparationModel.memberCountWithoutLabel("PolskaMOC [_PL_]\nPoziom-S++\nCztonkowle: 50/50"))
  assertEquals(47,WarPreparationModel.memberCountWithoutLabel("Clonkowie 47 / 50"))
  for(text in listOf("","urlop 24/12","24/12/2026","1/2","60/50","30/50 40/50"))assertNull(text,WarPreparationModel.memberCountWithoutLabel(text))
 }
 @Test fun closeMarkIsRecognisedOnlyAtItsOwnPlace() {
  val (w,h,p)=frame("popup")
  fun mark(l:Int,t:Int,r:Int,b:Int)=ClanControlGeometry.mark(r-l,b-t,IntArray((r-l)*(b-t)) {p[(t+it/(r-l))*w+l+it%(r-l)]})
  val close=mark(255,561,312,617)
  assertTrue(ClanControlGeometry.sameMark(close,close))
  assertFalse(ClanControlGeometry.sameMark(close,mark(255,500,312,556)));assertFalse(ClanControlGeometry.sameMark(close,mark(255,620,312,676)))
 }
 @Test fun realMemberWindowOffersOnlyTheChosenPlayersAvatar() {
  val (w,h,p)=frame("list");val cards=ClanControlGeometry.cards(w,h,p)
  val (pw,ph,pp)=frame("popup");val left=pw/20
  val target=requireNotNull(ClanControlGeometry.popupAvatar(pw,ph,pp,cards.first().visual,left,null))
  assertTrue(target.right<pw*.3)
  for(other in cards.drop(1))assertNull(ClanControlGeometry.popupAvatar(pw,ph,pp,other.visual,left,target))
  val (qw,qh,qp)=frame("profile");assertNull(ClanControlGeometry.popupFrame(qw,qh,qp,qw/20))
 }
}
