package eu.komars.forgescanner.battle

/** Closed avatar frames identify rows; text/rank holes in card backgrounds cannot split players. */
internal object RosterAvatarGeometry {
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
 private fun near(c:Int,card:Int)=(0..2).all {shift->kotlin.math.abs((c ushr (8*shift) and 255)-(card ushr (8*shift) and 255))<=18}
 fun find(w:Int,h:Int,p:IntArray):List<Located> {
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
   if(width<w*.095||height<w*.095||width>w*.24||height>w*.24||width.toDouble()/height !in .85..1.15)continue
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
