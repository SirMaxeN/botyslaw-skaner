package eu.komars.forgescanner.battle

/** Closed avatar frames identify rows; text/rank holes in card backgrounds cannot split players. */
internal object RosterAvatarGeometry {

 /** Narrowest avatar on the war member lists, as a share of the searched width. */
 const val SMALLEST=.095
 data class Located(val avatar:RosterBox,val row:RosterRowGeometry.Row)
 /**
  * The card colour of one row, whatever the game theme: the most common colour right of the avatar on its centre line
  * (gray and the blue own-row card in the default theme). Null when no colour covers half of that line.
  */
 private fun cardColour(w:Int,p:IntArray,y:Int,start:Int,end:Int):Int? {
  fun bucket(c:Int)=((c ushr 20 and 15) shl 8) or ((c ushr 12 and 15) shl 4) or (c ushr 4 and 15)
  val line=(start until end).map {p[y*w+it]}
  val common=line.groupingBy(::bucket).eachCount().maxByOrNull {it.value}?.key?:return null
  val card=line.first {bucket(it)==common}
  return card.takeIf {line.count {near(it,card)}>=line.size*.5}
 }
 /**
  * A row whose avatar corner is covered by one of the game's floating buttons: its frame must still be there on the top
  * and right side, with the row's own card colour next to it.
  */
 fun covered(w:Int,h:Int,p:IntArray,box:RosterBox):Located? {
  val size=box.width
  if(box.left<3||box.top<3||box.bottom>h-2||box.right+size>w)return null
  fun dark(x:Int,y:Int):Boolean {val c=p[y*w+x];return maxOf(c ushr 16 and 255,c ushr 8 and 255,c and 255)<=150}
  var best:RosterBox?=null;var score=0
  for(dy in -3..3) {
   val top=box.top+dy;var edges=0
   // A frame is a line: outside it is the card again, not more of the same dark area.
   val gap=maxOf(4,(size*.06).toInt())
   fun outside(x:Int,y:Int)=x in 0 until w&&y in 0 until h&&!dark(x,y)
   for(k in 0 until 16) {
    val x=(box.left+size*(.2+(k+.5)*.6/16)).toInt();val y=(top+size*(.15+(k+.5)*.4/16)).toInt()
    if((-1..1).any {top+it in 0 until h&&dark(x,top+it)}&&outside(x,top-gap))edges++
    if((-1..1).any {dark(box.right-1+it,y)}&&outside(box.right+gap,y))edges++
   }
   if(edges>score){score=edges;best=RosterBox(box.left,top,box.right,top+size)}
  }
  val found=best?.takeIf {score>=28&&it.top>0&&it.bottom<h}?:return null
  val cy=(found.top+found.bottom)/2;val card=cardColour(w,p,cy,(found.right+size*.1).toInt(),(w*.97).toInt())?:return null
  val right=(found.right until w).lastOrNull {near(p[cy*w+it],card)}?.plus(1)?:return null
  return Located(found,RosterRowGeometry.Row(maxOf(0,(found.left-size*.18).toInt()),maxOf(0,(found.top-size*.17).toInt()),right,minOf(h,(found.bottom+size*.17).toInt())))
 }
 private fun near(c:Int,card:Int)=(0..2).all {shift->kotlin.math.abs((c ushr (8*shift) and 255)-(card ushr (8*shift) and 255))<=18}
 fun find(w:Int,h:Int,p:IntArray,smallest:Double=SMALLEST):List<Located> {
  if(w<40||h<40||p.size!=w*h)return emptyList()
  val sw=(w*.30).toInt();val seen=BooleanArray(sw*h);val queue=IntArray(seen.size);val found=mutableListOf<Located>()
  fun dark(x:Int,y:Int):Boolean {val c=p[y*w+x];return maxOf(c ushr 16 and 255,c ushr 8 and 255,c and 255)<=150}
  for(i in seen.indices) {
   if(seen[i]||!dark(i%sw,i/sw))continue
   var head=0;var tail=0;queue[tail++]=i;seen[i]=true;var l=i%sw;var r=l;var t=i/sw;var b=t
   while(head<tail) {
    val n=queue[head++];val x=n%sw;val y=n/sw;l=minOf(l,x);r=maxOf(r,x);t=minOf(t,y);b=maxOf(b,y)
    for(dy in -1..1)for(dx in -1..1) {
     val nx=x+dx;val ny=y+dy;if(nx !in 0 until sw||ny !in 0 until h)continue
     val next=ny*sw+nx;if(!seen[next]&&dark(nx,ny)){seen[next]=true;queue[tail++]=next}
    }
   }
   r++;b++;val width=r-l;val height=b-t
   if(width<w*smallest||height<w*smallest||width>w*.24||height>w*.24||width.toDouble()/height !in .85..1.15)continue
   val sides=IntArray(4)
   for(k in 0 until 16) {
    val x=(l+width*(.2+(k+.5)*.6/16)).toInt();val y=(t+height*(.2+(k+.5)*.6/16)).toInt()
    if((0..2).any {dark(l+it,y)})sides[0]++
    if((0..2).any {dark(r-1-it,y)})sides[1]++
    if((0..2).any {dark(x,t+it)})sides[2]++
    if((0..2).any {dark(x,b-1-it)})sides[3]++
   }
   if(sides.any {it<13})continue
   val cy=(t+b)/2;val start=minOf(w-1,(r+width*.1).toInt());val end=(w*.97).toInt()
   if(end<=start)continue
   val card=cardColour(w,p,cy,start,end)?:continue
   val right=(r until w).lastOrNull {near(p[cy*w+it],card)}?.plus(1)?:continue
   found+=Located(RosterBox(l,t,r,b),RosterRowGeometry.Row(maxOf(0,(l-width*.18).toInt()),maxOf(0,(t-width*.17).toInt()),right,minOf(h,(b+width*.17).toInt())))
  }
  val unique=mutableListOf<Located>()
  for(item in found.sortedByDescending {it.avatar.width*it.avatar.height}) {
   val a=item.avatar
   if(unique.any {val b=it.avatar;kotlin.math.abs((a.top+a.bottom)-(b.top+b.bottom))/2.0<maxOf(a.height,b.height)*.7})continue
   unique+=item
  }
  return unique.sortedBy {it.avatar.top}
 }
}
