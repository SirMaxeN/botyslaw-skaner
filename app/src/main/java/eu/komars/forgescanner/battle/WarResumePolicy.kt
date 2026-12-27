package eu.komars.forgescanner.battle
internal object WarResumePolicy {
 fun validCount(candidate:Int?,previous:Int):Int?=candidate?.takeIf {it in 1..50}?:previous.takeIf {it in 1..50}
 /** The clan emblem's edge is sometimes read as a lone leading "I" or "|" ("I Black_EYE[SEE]", 2026-12-27). */
 fun clanKey(s:String)=WarRosterProof.key(s.replace(Regex("(?i)(?<=_)j$"),"").replace(Regex("^\\s*[Il|1]\\s+(?=\\S{2})"),""))
 /** Nickname for comparing with a saved profile of the same power: OCR swaps I/l/1 and O/0 between scans. */
 fun playerKey(s:String)=BattleText.normalize(s).filterNot(Char::isWhitespace).map {when(it){'l','1','|','!'->'i';'0'->'o';else->it}}.joinToString("")
 fun sameClan(a:String,b:String)=clanKey(a).isNotEmpty()&&clanKey(a)==clanKey(b)
 fun centerDistance(viewport:Int)=minOf(viewport*.25f,maxOf(viewport*.12f,viewport/6f*1.3f))
 fun safe(box:RosterBox,viewport:Int):Boolean=box.top>=box.height*.20&&box.bottom<=viewport-box.height*.20
}
