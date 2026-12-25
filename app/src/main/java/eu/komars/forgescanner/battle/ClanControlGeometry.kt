package eu.komars.forgescanner.battle

import eu.komars.forgescanner.model.PixelRegion

/** The clan's "Członkowie" tab and the small member window. That window also holds the promote and remove buttons. */
internal object ClanControlGeometry {
 /** Avatars are smaller here than on the war member lists, relative to the width that is searched. */
 const val SMALLEST_AVATAR=.07
 /** Highest mean colour difference between the avatar on the list and the same avatar in the member window. */
 private const val SAME_AVATAR=34.0

 fun cards(w:Int,h:Int,p:IntArray)=RosterCardLayout.fullCards(w,h,p,SMALLEST_AVATAR)

 /**
  * Rows whose avatar is partly under the game's red arrow. It stays at the same place, so the last players of the list
  * never come out from under it. Rank headings make the distance between rows uneven, so every height is tried.
  */
 fun coveredCards(w:Int,h:Int,p:IntArray,found:List<RosterCard>):List<RosterCard> {
  val pitch=found.zipWithNext {a,b->b.avatar.top-a.avatar.top}.filter {it<found.first().avatar.width*1.7}.minOrNull()?:return emptyList()
  val result=mutableListOf<RosterCard>()
  fun near(top:Int)=(found+result).any {kotlin.math.abs(it.avatar.top-top)<pitch*.6}
  val box=found.first().avatar
  for(top in box.bottom until h-box.width step 6) {
   if(near(top))continue
   val located=RosterAvatarGeometry.covered(w,h,p,RosterBox(box.left,top,box.right,top+box.width))?:continue
   RosterCardLayout.card(w,h,p,located)?.let(result::add)
  }
  return result
 }
 /** Where to tap a row: the upper right part of the avatar is never under the arrow. */
 fun coveredTarget(avatar:RosterBox)=RosterBox((avatar.left+avatar.width*.55).toInt(),avatar.top+avatar.width/10,avatar.right-avatar.width/10,avatar.top+avatar.width/2)

 /** Only the upper half of the avatar is compared, because the lower one can be covered; the nickname decides. */
 private fun upperError(a:RosterVisual,b:RosterVisual):Double {
  if(a.avatar.size!=1024||b.avatar.size!=1024)return 255.0
  var best=255.0
  for(dy in -1..1)for(dx in -1..1) {
   var total=0.0;var count=0
   for(y in 2 until 15)for(x in 2 until 30) {
    val p=a.avatar[y*32+x];val q=b.avatar[(y+dy)*32+x+dx]
    for(shift in intArrayOf(0,8,16))total+=kotlin.math.abs((p ushr shift and 255)-(q ushr shift and 255))
    count+=3
   }
   best=minOf(best,total/count)
  }
  return best
 }
 /**
  * After scrolling the game can draw the same avatar a part of a pixel lower, which changes a detailed one a lot. With a
  * nearly identical nickname (.02 measured; different players start at .4) such an avatar still counts.
  */
 fun samePlayer(a:RosterVisual,b:RosterVisual):Boolean {
  if(a.name.size!=4096||b.name.size!=4096||kotlin.math.abs(a.nameAspect-b.nameAspect)>maxOf(.10,a.nameAspect*.04))return false
  val avatar=upperError(a,b)
  if(avatar>SAME_AVATAR)return false
  return a.nameError(b)<=if(avatar<=20).14 else .08
 }

 /** The scrolled part of the tab: from above the first card to above the tab bar. */
 fun list(w:Int,h:Int,p:IntArray,tab:PixelRegion):PixelRegion? {
  val avatars=RosterAvatarGeometry.find(w,h,p,SMALLEST_AVATAR).map {it.avatar}.filter {it.bottom<tab.top}
  val first=avatars.firstOrNull()?:return null
  if(avatars.size<2)return null
  val size=first.width
  // The page colour in the left margin ends where the list ends. A partly scrolled first row must not shorten the list.
  val x=(first.left*.2).toInt();val page=p[first.top*w+x]
  fun margin(y:Int)=(0..2).all {kotlin.math.abs((p[y*w+x] ushr 8*it and 255)-(page ushr 8*it and 255))<=18}
  var top=first.top;while(top>0&&margin(top-1))top--
  var bottom=first.top;while(bottom<h-1&&margin(bottom+1))bottom++
  val region=PixelRegion((first.left-size*.32).toInt().coerceAtLeast(0),minOf(top+1,(first.top-size*.25).toInt()).coerceAtLeast(0),
   (w-first.left+size*.32).toInt().coerceAtMost(w),minOf((tab.top-size*.35).toInt(),bottom))
  return region.takeIf {it.bottom-it.top>size*4}
 }

 private fun portrait(w:Int,h:Int,p:IntArray,box:RosterBox):IntArray {
  fun channel(c:Int,shift:Int)=c ushr shift and 255
  return IntArray(32*32) {i ->
   val x=(box.left+box.width*(.08+(i%32+.5)*.84/32)).coerceIn(0.0,w-1.001);val y=(box.top+box.width*(.08+(i/32+.5)*.84/32)).coerceIn(0.0,h-1.001)
   val x0=x.toInt();val y0=y.toInt();val dx=x-x0;val dy=y-y0
   var out=0xff000000.toInt()
   for(shift in intArrayOf(0,8,16)) {
    val a=channel(p[y0*w+x0],shift)*(1-dx)+channel(p[y0*w+x0+1],shift)*dx
    val b=channel(p[(y0+1)*w+x0],shift)*(1-dx)+channel(p[(y0+1)*w+x0+1],shift)*dx
    out=out or ((a*(1-dy)+b*dy).toInt() shl shift)
   }
   out
  }
 }
 /**
  * The avatar inside the member window, only when it shows the player chosen on the list. [listLeft] is where avatars
  * start on the list: the window is narrower, so its avatar is always further right. Tapping anything else there could
  * change a player's rank, so without a match there is no target. [configured] is used when a theme hides the frame.
  */
 fun popupAvatar(w:Int,h:Int,p:IntArray,player:RosterVisual,listLeft:Int,configured:RosterBox?):RosterBox? {
  fun same(box:RosterBox)=upperError(RosterVisual(portrait(w,h,p,box),player.name,0),player)<=SAME_AVATAR
  return popupFrame(w,h,p,listLeft)?.takeIf(::same)?:configured?.takeIf {it.left>=0&&it.top>=0&&it.right<=w&&it.bottom<=h&&it.width>=8&&same(it)}
 }
 fun popupFrame(w:Int,h:Int,p:IntArray,listLeft:Int):RosterBox? =
  RosterAvatarGeometry.find(w,h,p,SMALLEST_AVATAR).map {it.avatar}.singleOrNull()?.takeIf {it.left>listLeft+it.width*.4}

 /**
  * The profile opens empty, with a small spinner, until the game has downloaded the player. [p] is the inside of the
  * window above its X; the background is what its left edge shows.
  */
 fun profileLoaded(w:Int,h:Int,p:IntArray):Boolean {
  val page=p[(h*.97).toInt()*w+(w*.04).toInt()]
  val filled=(0 until 40*60).count {i ->
   val c=p[((i/40+.5)*h/60).toInt()*w+((i%40+.5)*w/40).toInt()]
   intArrayOf(0,8,16).any {kotlin.math.abs((c ushr it and 255)-(page ushr it and 255))>24}
  }
  return filled>=40*60*.12
 }
 /** Where the profile shows the avatar and nickname, as shares of the screen. */
 val HEADER=doubleArrayOf(.11,.186,.62,.243)
 /** Brightness of the avatar and nickname on a profile screenshot; the same player looks the same on every one. */
 fun header(w:Int,h:Int,p:IntArray)=IntArray(120*24) {i->
  val c=p[((HEADER[1]+(i/120+.5)/24*(HEADER[3]-HEADER[1]))*h).toInt()*w+((HEADER[0]+(i%120+.5)/120*(HEADER[2]-HEADER[0]))*w).toInt()]
  ((c ushr 16 and 255)*299+(c ushr 8 and 255)*587+(c and 255)*114)/1000
 }
 /** The upper part only: below it is the power, which can change between two screenshots. */
 fun sameHeader(a:IntArray,b:IntArray)=a.size==b.size&&(0 until 120*10).count {kotlin.math.abs(a[it]-b[it])>60}<=24
 /** Small picture of a fixed button, to recognise it again at the same place without searching the screen. */
 fun mark(w:Int,h:Int,p:IntArray)=IntArray(12*12) {p[((it/12+.5)*h/12).toInt()*w+((it%12+.5)*w/12).toInt()]}
 fun sameMark(a:IntArray,b:IntArray):Boolean {
  var total=0L
  for(i in a.indices)for(shift in intArrayOf(0,8,16))total+=kotlin.math.abs((a[i] ushr shift and 255)-(b[i] ushr shift and 255))
  return a.size==b.size&&total<=a.size*3L*16
 }
 /** [p] holds only the avatar's own place: is this player shown there, bright and not dimmed by a window above it? */
 fun showsPlayer(w:Int,h:Int,p:IntArray,player:RosterVisual,window:Boolean)=
  upperError(RosterVisual(portrait(w,h,p,RosterBox(0,0,w,h)),player.name,0),player)<=if(window)SAME_AVATAR else 20.0

 /** The window's X is below the avatar and right of it; the clan screen's own X at the bottom is much further. */
 fun isPopupClose(avatar:RosterBox,close:RosterBox):Boolean {
  val down=((close.top+close.bottom)-(avatar.top+avatar.bottom))/2.0/avatar.width
  val right=((close.left+close.right)-(avatar.left+avatar.right))/2.0/avatar.width
  return down in 1.0..5.0&&right in 1.5..5.0
 }
}
