package eu.komars.forgescanner.battle
import eu.komars.forgescanner.model.PixelRegion
object WarTabTextProposal {
 fun find(width:Int,height:Int,words:List<BattleOcrLine>):PixelRegion? = tab(width,height,words,listOf("wojna","war")) {it.left>width*.5}
 /** The first tab of the clan screen; "Członkowie: 50/50" in the header is far above the tab bar. */
 fun members(width:Int,height:Int,words:List<BattleOcrLine>):PixelRegion? {
  // White outlined letters on the blue selected tab are often misread by a letter or two.
  val read=words.filter {it.top>height*.6&&it.bottom<=height&&it.right<width*.5}.map {it to membersError(it.text)}.filter {it.second<=3}.minByOrNull {it.second}?.first
  if(read!=null)return padded(width,height,read.left,read.top,read.right,read.bottom)
  // The tabs are evenly spread, so the first one mirrors the last one, which is easier to read.
  val war=find(width,height,words)?:return null
  return PixelRegion(width-war.right,war.top,width-war.left,war.bottom)
 }
 private fun membersError(text:String):Int {
  val value=BattleText.normalize(text).filter(Char::isLetter)
  return if(value=="members")0 else if(value.length !in 7..13)Int.MAX_VALUE else distance(value,"czlonkowie")
 }
 private fun distance(a:String,b:String):Int {
  var row=IntArray(b.length+1) {it}
  for(i in a.indices) {
   val next=IntArray(b.length+1);next[0]=i+1
   for(j in b.indices)next[j+1]=minOf(next[j]+1,row[j+1]+1,row[j]+if(a[i]==b[j])0 else 1)
   row=next
  }
  return row[b.length]
 }
 private fun tab(width:Int,height:Int,words:List<BattleOcrLine>,names:List<String>,side:(BattleOcrLine)->Boolean):PixelRegion? {
  val matches=words.filter {BattleText.normalize(it.text).trim() in names && it.top>height*.6 && side(it) && it.bottom<=height}
  val line=matches.singleOrNull()?:return null
  return padded(width,height,line.left,line.top,line.right,line.bottom)
 }
 private fun padded(width:Int,height:Int,left:Int,top:Int,right:Int,bottom:Int):PixelRegion {
  val pad=maxOf(8,width/80)
  return PixelRegion((left-pad).coerceAtLeast(0),(top-pad).coerceAtLeast(0),(right+pad).coerceAtMost(width),(bottom+pad).coerceAtMost(height))
 }
}
