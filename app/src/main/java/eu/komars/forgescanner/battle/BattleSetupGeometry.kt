package eu.komars.forgescanner.battle

import eu.komars.forgescanner.model.PixelRegion
import kotlin.math.abs

/** Structural proposals only. Artwork is not classified and no proposal authorizes a tap. */
class BattleSetupGeometry(private val width:Int, private val height:Int, private val pixels:IntArray) {
    data class Layout(val regions:Map<String,PixelRegion>,val profile:Boolean,val panel:PixelRegion?=null,
        val needsHeaderProof:Boolean=false,val weaponAbsent:Boolean=false)
    private data class Part(val box:PixelRegion,val area:Int)
    private fun r(c:Int)=c ushr 16 and 255
    private fun g(c:Int)=c ushr 8 and 255
    private fun b(c:Int)=c and 255
    fun detect(requireEquipment:Boolean=false):Layout {
        if(width<100 || height<100 || pixels.size.toLong()!=width.toLong()*height || pixels.size>600000) return Layout(emptyMap(),false)
        fun cardOf(panels:List<Part>)=panels.filter { it.box.width>width*.6 && it.box.height>width*.8 && it.area>it.box.width*it.box.height*.15 }.maxByOrNull { it.area }?.box
        // Weapon details are a compact, wide tooltip, not the tall player profile.
        fun tooltipOf(panels:List<Part>)=panels.filter { part ->
            val q=part.box
            q.left>width*.025 && q.right<width*.975 && q.width>width*.55 && q.height>width*.16 && q.height<width*.70 &&
                q.width.toDouble()/q.height in 1.5..5.5 && part.area>q.width*q.height*.50
        }.singleOrNull()?.box
        // Fast path: the dark slate card of every early capture. Other game themes are handled below by icons.
        val panels=components { c -> r(c) in 35..105 && g(c) in 40..115 && b(c) in 65..145 && b(c)-r(c) in 8..55 && abs(r(c)-g(c))<30 }
        var panel=cardOf(panels)
        tooltipOf(panels)?.let { return Layout(emptyMap(),false,it) }
        var info:PixelRegion?=null
        if(panel==null) {
            info=components { c -> r(c)<40 && g(c)<40 && b(c)<40 }.filter { part ->
                val q=part.box
                q.width in 5..(width*.055).toInt() && q.height in 5..(width*.055).toInt() &&
                    q.width.toDouble()/q.height in .7..1.3 && part.area.toDouble()/(q.width*q.height) in .38.. .88 &&
                    q.left<width*.30 && (q.top>height*.45 || height<width*.9) && lightSurround(q) && whiteGlyph(q)
            }.singleOrNull()?.box
            if(info!=null && !requireEquipment) return Layout(mapOf("open" to expand(info,width*.015)),false)
        }
        val colorCards=components { c -> r(c)>115 && g(c) in 60..(if(requireEquipment)245 else 225) && b(c) in (if(requireEquipment)0 else 30)..195 && r(c)>g(c)+12 && r(c)>b(c)+10 }
        val outlines=components { c -> r(c)<45 && g(c)<45 && b(c)<45 }
        val shapes=(colorCards+outlines).filter { it.box.width in (width*.065).toInt()..(width*.21).toInt() &&
            it.box.height in (width*.065).toInt()..(width*.23).toInt() && it.box.width.toDouble()/it.box.height in .50..1.6 &&
            it.area>it.box.width*it.box.height*.025 }.map { it.box }
        fun cardsIn(area:PixelRegion?):List<PixelRegion> {
            val cards=mutableListOf<PixelRegion>()
            for(q in shapes.filter { area==null || contains(area,it) }.sortedByDescending { it.width*it.height }) {
                if(cards.none {
                    val overlap=maxOf(0,minOf(it.right,q.right)-maxOf(it.left,q.left))*maxOf(0,minOf(it.bottom,q.bottom)-maxOf(it.top,q.top))
                    (abs((it.left+it.right)-(q.left+q.right))<width*.08 && abs((it.top+it.bottom)-(q.top+q.bottom))<width*.08) ||
                        (requireEquipment && overlap>minOf(it.width*it.height,q.width*q.height)*.75)
                }) cards+=q
            }
            return cards
        }
        fun topRowOf(cards:List<PixelRegion>,area:PixelRegion?)=cards.map { anchor -> cards.filter { abs(it.top-anchor.top)<width*.03 }.sortedBy { it.left } }
            .filter { row -> row.size==5 && row.zipWithNext().all { (a,b) -> b.left>a.left+width*.08 && b.left-a.left<width*.22 } }
            .sortedBy { it.minOf { q -> q.top } }.firstOrNull { row -> area==null ||
                row.first().top in (area.top+area.width*.43).toInt()..(area.top+area.width*.85).toInt() }
        if(panel==null && info==null) {
            // Any game theme (PiasekHIT 2026-11-20: white cards on a green screen). Windows are found by their icons and
            // shape, never by a fixed background colour: a weapon tooltip is a flat, compact, centred box; a profile card
            // is the flat area around the equipment rows.
            tooltipOf(flatRegions((4..36).map { width/2 to height*it/40 }))?.let { return Layout(emptyMap(),false,it) }
            val loose=cardsIn(null)
            val anchor=topRowOf(loose,null)?.let { weaponBelow(it,loose) }
            panel=anchor?.let(::cardAround)
        }
        val cards=cardsIn(panel)
        val topRow=topRowOf(cards,panel)
        val first=topRow?.let { weaponBelow(it,cards) }
            ?: (if (topRow!=null && panel!=null) emptyWeaponBelow(topRow,panel) else null)
            ?: panel?.let { weaponBelowPreview(it,cards) }
            ?: return Layout(emptyMap(),false,panel)
        if(panel==null) {
            // A home-screen i must be a small isolated black disk on the light equipment panel.
            val candidates=components { c -> r(c)<40 && g(c)<40 && b(c)<40 }.filter { part ->
                val q=part.box
                q.width in 5..(width*.055).toInt() && q.height in 5..(width*.055).toInt() &&
                    q.width.toDouble()/q.height in .7..1.3 && q.left in (first.left-width*.04).toInt()..(first.left+first.width*.5).toInt() &&
                    q.top in first.bottom..(first.bottom+first.height*.65).toInt() && lightSurround(q) && whiteGlyph(q)
            }
            return Layout(candidates.singleOrNull()?.box?.let { mapOf("open" to expand(it,width*.015)) } ?: emptyMap(),false)
        }
        return profileFields(panel,first)
    }

    /** Geometry fallback for a foreground card whose animated preview or equipment is unreadable.
     * Callers must corroborate the close control and the actual stats header before tapping fields.
     */
    fun profileCandidate(panel:PixelRegion):Layout? {
        val pw=panel.width
        if(panel.left<0 || panel.right>width || panel.top<0 || panel.bottom>height ||
            pw<width*.75 || panel.height<pw*1.25 ||
            abs(panel.left+panel.right-width)>width*.11) return null
        val left=panel.left+(pw*.104).toInt()
        val top=panel.top+(pw*.79).toInt()
        val size=(pw*.138).toInt()
        return profileFields(panel,PixelRegion(left,top,left+size,top+size)).copy(needsHeaderProof=true)
    }

    private fun profileFields(panel:PixelRegion,first:PixelRegion):Layout {
        val left=panel.left; val top=panel.top; val pw=panel.width
        val regions=linkedMapOf<String,PixelRegion>()
        regions["weapon"]=first
        regions["name"]=box(left+pw*.20,top+pw*.025,left+pw*.60,top+pw*.095)
        regions["header"]=box(left+pw*.50,top+pw*.055,left+pw*.98,top+pw*.235)
        // Header fallbacks include the label to leave enough height for tiny game text.
        regions["damage"]=box(left+pw*.62,top+pw*.115,left+pw*.97,top+pw*.175)
        regions["health"]=box(left+pw*.60,top+pw*.18,left+pw*.97,top+pw*.225)
        for(i in 0..2) {
            val cx=first.left+first.width*.32+i*pw*.103
            val cy=first.bottom+pw*.09
            regions["skill${i+1}"]=box(cx-pw*.04,cy-pw*.04,cx+pw*.04,cy+pw*.04)
        }
        for(i in 0..2) {
            val cx=first.left+first.width*.32+(i+3)*pw*.103
            val cy=first.bottom+pw*.09
            regions["pet${i+1}"]=box(cx-pw*.04,cy-pw*.04,cx+pw*.04,cy+pw*.04)
        }
        regions["mount"]=box(first.left+pw*.49,first.top+first.height*.10,panel.right-pw*.055,first.bottom-first.height*.12)
        regions["fairy"]=box(left+pw*.80,first.bottom+pw*.045,left+pw*.92,first.bottom+pw*.175)
        val bonusTop=first.bottom+pw*.17
        val buttons=components { c -> (r(c)>180 && g(c)<135 && b(c)<150) || (r(c)<70 && g(c)>100 && b(c)>160) }
            .map { it.box }.filter { it.width>pw*.14 && it.height>pw*.055 && it.top>bonusTop && it.right>left && it.left<panel.right }
        val bottom=minOf(bonusTop+pw*.32,panel.bottom-pw*.075,buttons.minOfOrNull { it.top }?.minus(pw*.018) ?: Double.POSITIVE_INFINITY)
        if(bottom-bonusTop>pw*.09) regions["bonuses"]=box(left+pw*.08,bonusTop,left+pw*.94,bottom)
        return Layout(regions,true,panel,weaponAbsent=isEmptyWeaponSlot(first,panel))
    }
    private fun median(values:List<Int>)=values.sorted()[values.size/2]

    private fun weaponBelow(topRow:List<PixelRegion>,cards:List<PixelRegion>):PixelRegion? {
        val pitch=median(topRow.zipWithNext().map { (a,b) -> b.left-a.left })
        if(pitch<width*.09 || pitch>width*.22) return null
        val size=(pitch*.84).toInt()
        val left=median(topRow.mapIndexed { i,q -> q.left-i*pitch })
        val bottom=median(topRow.map { it.top })+size
        val below=cards.filter { q -> q.top>bottom && q.top-bottom<width*.10 &&
            (0..2).any { col -> abs(q.left-(left+col*pitch))<pitch*.22 } }
        val lower=below.map { anchor -> below.filter { abs(it.top-anchor.top)<width*.03 } }
            .filter { row -> row.size>=2 && row.any { abs(it.left-left)<pitch*.22 } }
            .minByOrNull { it.minOf { q -> q.top } } ?:return null
        val top=median(lower.map { it.top })
        return PixelRegion(left,top,left+size,top+size)
    }

    private fun emptyWeaponBelow(topRow:List<PixelRegion>,panel:PixelRegion):PixelRegion? {
        val pitch=median(topRow.zipWithNext().map { (a,b) -> b.left-a.left })
        val slot=(pitch*.84).toInt()
        val left=median(topRow.mapIndexed { i,q -> q.left-i*pitch })
        val expected=median(topRow.map {it.top})+pitch
        return listOf(0,slot/12,-slot/12,slot/6,-slot/6).firstNotNullOfOrNull {offset ->
            val q=PixelRegion(left,expected+offset,left+slot,expected+offset+slot)
            q.takeIf {isEmptyWeaponSlot(it,panel)}
        }
    }

    private fun isEmptyWeaponSlot(slot:PixelRegion,panel:PixelRegion):Boolean {
        if(!contains(panel,slot) || slot.width<10 || slot.height<10)return false
        val background=pixels[(slot.top+slot.height/2)*width+panel.left+maxOf(2,panel.width/50)]
        var backgroundCount=0;var grayCount=0;var centerGray=0;var inkCount=0
        for(y in slot.top until slot.bottom)for(x in slot.left until slot.right) {
            val c=pixels[y*width+x]
            val low=minOf(r(c),g(c),b(c));val high=maxOf(r(c),g(c),b(c))
            val similar=abs(r(c)-r(background))<=20&&abs(g(c)-g(background))<=20&&abs(b(c)-b(background))<=20
            if(similar)backgroundCount++
            else if(high-low<16&&low in 105..200) {
                grayCount++
                if(x-slot.left in slot.width/4..slot.width*3/4 && y-slot.top in slot.height/4..slot.height*3/4)centerGray++
            } else if(high<38||low>215)inkCount++
        }
        val area=slot.width*slot.height
        return backgroundCount>=area*.63&&grayCount.toDouble() in area*.045..area*.32&&centerGray>=area*.025&&inkCount<area*.025
    }

    /** Skins and badges can obscure the top row. Confirm the battle preview and aligned lower slots. */
    private fun weaponBelowPreview(panel:PixelRegion,cards:List<PixelRegion>):PixelRegion? {
        val pw=panel.width
        val probeX=listOf(.20,.34,.50,.66,.81,.90).map {panel.left+(pw*it).toInt()}
        val start=panel.top+(pw*.20).toInt()
        val end=minOf(panel.bottom,panel.top+(pw*.65).toInt())
        fun bands(matches:(Int)->Boolean)= (start until end).filter { y ->
            probeX.count {x->matches(pixels[y*width+x])}>=2
        }
        val grass=bands {c->g(c)>105&&g(c)>r(c)+32&&g(c)>b(c)+45}
        val road=bands {c->r(c)>140&&g(c)>85&&r(c)>g(c)+20&&g(c)>b(c)+20}
        if(road.size<pw*.06||grass.count {it<road.first()}<pw*.04)return null
        val lowerGrass=grass.filter {it>road.last()}
        if(lowerGrass.size<pw*.04)return null
        val bottom=lowerGrass.last()
        val pitch=pw*.163
        val left=panel.left+pw*.105
        val below=cards.filter { it.top in (bottom+pw*.16).toInt()..(bottom+pw*.32).toInt() &&
            it.width in (pw*.10).toInt()..(pw*.17).toInt() &&
            it.height in (pw*.10).toInt()..(pw*.18).toInt() }
        val first=below.filter {abs(it.left-left)<pitch*.26}.firstOrNull {q->
            below.any {other->abs(other.top-q.top)<pw*.036&&
                (1..2).any {col->abs(other.left-q.left-col*pitch)<pitch*.22}}
        } ?:return null
        val slotSize=(pitch*.84).toInt()
        return PixelRegion(first.left,first.top,first.left+slotSize,first.top+slotSize)
    }

    /** Pixels connected to the seed whose colour stays within [tolerance] of it on every channel, whatever the colour. */
    private fun flat(seed:Int,visited:BooleanArray=BooleanArray(pixels.size),tolerance:Int=18):Part? {
        if(seed !in pixels.indices || visited[seed]) return null
        val c0=pixels[seed]
        fun near(c:Int)=abs(r(c)-r(c0))<=tolerance && abs(g(c)-g(c0))<=tolerance && abs(b(c)-b(c0))<=tolerance
        val queue=IntArray(pixels.size);var head=0;var tail=1;queue[0]=seed;visited[seed]=true
        var l=seed%width;var right=l;var t=seed/width;var bottom=t
        while(head<tail) {
            val at=queue[head++];val x=at%width;val y=at/width
            l=minOf(l,x);right=maxOf(right,x);t=minOf(t,y);bottom=maxOf(bottom,y)
            fun add(next:Int) { if(!visited[next] && near(pixels[next])) { visited[next]=true;queue[tail++]=next } }
            if(x>0) add(at-1);if(x<width-1) add(at+1);if(y>0) add(at-width);if(y<height-1) add(at+width)
        }
        return if(tail>=4) Part(PixelRegion(l,t,right+1,bottom+1),tail) else null
    }
    private fun flatRegions(seeds:List<Pair<Int,Int>>):List<Part> {
        val visited=BooleanArray(pixels.size)
        return seeds.mapNotNull { (x,y) -> flat(y.coerceIn(0,height-1)*width+x.coerceIn(0,width-1),visited) }
    }
    /**
     * The profile card around the equipment, in any colour: the flat area just left of the weapon slot. It must enclose
     * the slot, be centred, taller than wide and keep a margin on every side (a screen-wide panel is not a card).
     */
    private fun cardAround(weapon:PixelRegion):PixelRegion? {
        val y=(weapon.top+weapon.bottom)/2
        val x=weapon.left-maxOf(2,(width*.02).toInt())
        if(x<0) return null
        val card=flat(y*width+x)?.takeIf { it.area>it.box.width*it.box.height*.15 }?.box ?: return null
        return card.takeIf { contains(it,weapon) && abs(it.left+it.right-width)<width*.11 && it.width>width*.6 &&
            it.height>it.width*1.25 && it.left>width*.02 && it.right<width*.98 && it.top>height*.03 && it.bottom<height*.97 }
    }
    private fun whiteGlyph(q:PixelRegion):Boolean {
        var count=0
        for(y in q.top until q.bottom) for(x in q.left until q.right) if(r(pixels[y*width+x])>180 && g(pixels[y*width+x])>180 && b(pixels[y*width+x])>180) count++
        return count>=2 && count<q.width*q.height*.45
    }
    private fun lightSurround(q:PixelRegion):Boolean {
        val padding=maxOf(2,q.width/3); var count=0
        for((x,y) in listOf(q.left-padding to q.top,q.right+padding to q.top,q.left-padding to q.bottom,q.right+padding to q.bottom)) {
            if(x !in 0 until width || y !in 0 until height) return false
            val c=pixels[y*width+x]; if(minOf(r(c),g(c),b(c))>210) count++
        }
        return count==4
    }
    private fun contains(a:PixelRegion,q:PixelRegion)=q.left>=a.left && q.right<=a.right && q.top>=a.top && q.bottom<=a.bottom
    private fun expand(q:PixelRegion,p:Double)=box(q.left-p,q.top-p,q.right+p,q.bottom+p)
    private fun box(l:Double,t:Double,r:Double,b:Double)=PixelRegion(l.toInt().coerceIn(0,width-1),t.toInt().coerceIn(0,height-1),r.toInt().coerceIn(1,width),b.toInt().coerceIn(1,height))
    private fun components(match:(Int)->Boolean):List<Part> {
        val visited=BooleanArray(pixels.size); val queue=IntArray(pixels.size); val parts=mutableListOf<Part>()
        for(start in pixels.indices) {
            if(visited[start] || !match(pixels[start])) continue
            var head=0; var tail=1; queue[0]=start; visited[start]=true
            var l=start%width; var right=l; var t=start/width; var bottom=t
            while(head<tail) {
                val at=queue[head++]; val x=at%width; val y=at/width
                l=minOf(l,x);right=maxOf(right,x);t=minOf(t,y);bottom=maxOf(bottom,y)
                fun add(next:Int) { if(!visited[next] && match(pixels[next])) { visited[next]=true;queue[tail++]=next } }
                if(x>0) add(at-1);if(x<width-1) add(at+1);if(y>0) add(at-width);if(y<height-1) add(at+width)
            }
            if(tail>=4) parts+=Part(PixelRegion(l,t,right+1,bottom+1),tail)
        }
        return parts
    }
}


