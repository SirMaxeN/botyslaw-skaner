package eu.komars.forgescanner.battle

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One artwork in its whole square cell: the cell is the round slot shown in the game, transparent around the artwork. */
data class SkillIconTemplate(val id:String,val width:Int,val height:Int,val pixels:IntArray) {
    /** SIDE x SIDE averages: premultiplied red, green, blue and the coverage (0..1). */
    internal val grid:FloatArray by lazy {
        val sum=FloatArray(SIDE*SIDE*4);val count=IntArray(SIDE*SIDE)
        for(y in 0 until height)for(x in 0 until width) {
            val at=y*SIDE/height*SIDE+x*SIDE/width;val c=pixels[y*width+x];val a=(c ushr 24)/255f
            sum[at*4]+=(c ushr 16 and 255)*a;sum[at*4+1]+=(c ushr 8 and 255)*a;sum[at*4+2]+=(c and 255)*a;sum[at*4+3]+=a;count[at]++
        }
        for(i in sum.indices)sum[i]/=maxOf(1,count[i/4])
        sum
    }
    internal companion object { const val SIDE=32 }
}
data class SkillIconMatch(val id:String,val error:Double,val margin:Double)
/**
 * Compares the upper part of a round skill slot with the game's artwork, independent of translated text and of the
 * rarity colour, which is taken from the slot itself. The lower part is ignored: "Lv. N" and the ascension star cover
 * it. The slot is found first by its black rim, so no artwork can win by being stretched over its surroundings.
 * A skill may have several templates with the same id (its artwork changes with stars); they never compete.
 */
object SkillIconMatcher {
    /**
     * Measured on 36 real slots (2026-12-27): the right skill leads by at least 17% of its error, while a skill whose
     * artwork is missing from the templates never gives a lead above 14%.
     */
    fun accepted(match:SkillIconMatch)=match.error<=46.0 && match.margin>=match.error*.16
    private const val POINTS=20
    private val sampleX:FloatArray;private val sampleY:FloatArray
    init {
        val at=(0 until POINTS*POINTS).map { (it%POINTS+.5f)/POINTS*2-1 to (it/POINTS+.5f)/POINTS*2-1 }.filter { (x,y) -> x*x+y*y<.72f && y<.25f }
        sampleX=FloatArray(at.size) { at[it].first };sampleY=FloatArray(at.size) { at[it].second }
    }
    private val arcX=FloatArray(21) { cos((190+it*8)*PI/180).toFloat() };private val arcY=FloatArray(21) { sin((190+it*8)*PI/180).toFloat() }
    private class Slot(val x:Float,val y:Float,val radius:Float)
    /** The upper arc of the slot: a black rim between the artwork's background and the even card around it. */
    private fun slot(width:Int,height:Int,pixels:IntArray,cx:Float,cy:Float,half:Float):Slot {
        fun at(x:Float,y:Float)=pixels[y.toInt().coerceIn(0,height-1)*width+x.toInt().coerceIn(0,width-1)]
        fun light(c:Int)=((c ushr 16 and 255)+(c ushr 8 and 255)+(c and 255))/3f
        val n=arcX.size;var best=Float.NEGATIVE_INFINITY;var found=Slot(cx,cy,half)
        fun probe(x:Float,y:Float,r:Float) {
            var rim=0f;var inner=0f;var outer=0f
            val sum=FloatArray(3);val squares=FloatArray(3)
            for(i in 0 until n) {
                rim+=light(at(x+arcX[i]*r,y+arcY[i]*r))
                inner+=minOf(90f,light(at(x+arcX[i]*r*.86f,y+arcY[i]*r*.86f)))
                val c=at(x+arcX[i]*(r*1.14f+1),y+arcY[i]*(r*1.14f+1));outer+=minOf(90f,light(c))
                for(k in 0..2) { val v=(c ushr (k*8) and 255).toFloat();sum[k]+=v;squares[k]+=v*v }
            }
            var uneven=0f
            for(k in 0..2)uneven+=sqrt(maxOf(0f,squares[k]/n-sum[k]/n*(sum[k]/n)))/3
            val value=(outer-rim)/n+.3f*(inner-rim)/n-uneven
            if(value>best) { best=value;found=Slot(x,y,r) }
        }
        for(ri in 0..12)for(xi in -5..5)for(yi in -5..5)probe(cx+xi*.06f*half,cy+yi*.06f*half,half*(.9f+ri*.05f))
        val near=found
        for(ri in -2..2)for(xi in -2..2)for(yi in -2..2)probe(near.x+xi*.02f*half,near.y+yi*.02f*half,near.radius+ri*.015f*half)
        return found
    }
    /** [left]..[bottom] is a box around the slot's centre; the slot may be up to 1.5 times larger than the box. */
    fun match(width:Int,height:Int,pixels:IntArray,left:Int,top:Int,right:Int,bottom:Int,templates:List<SkillIconTemplate>):SkillIconMatch? =
        nearest(width,height,pixels,left,top,right,bottom,templates)?.takeIf(::accepted)
    /** The closest skill without the acceptance limits (diagnostics and tests). */
    fun nearest(width:Int,height:Int,pixels:IntArray,left:Int,top:Int,right:Int,bottom:Int,templates:List<SkillIconTemplate>):SkillIconMatch? {
        if(width*height!=pixels.size || right<=left || bottom<=top) return null
        val low=IntArray(3) { 255 };val high=IntArray(3)
        for(y in top.coerceAtLeast(0) until bottom.coerceAtMost(height)) for(x in left.coerceAtLeast(0) until right.coerceAtMost(width)) {
            val q=pixels[y*width+x]
            for(c in 0..2) { val v=q ushr (c*8) and 255;low[c]=minOf(low[c],v);high[c]=maxOf(high[c],v) }
        }
        if((0..2).maxOf { high[it]-low[it] }<60) return null
        val slot=slot(width,height,pixels,(left+right)/2f,(top+bottom)/2f,(right-left+bottom-top)/4f)
        val n=sampleX.size;val seen=IntArray(n);val art=IntArray(n)
        fun error(grid:FloatArray,dx:Float,dy:Float,scale:Float):Double {
            val side=SkillIconTemplate.SIDE
            var red=0f;var green=0f;var blue=0f;var free=0;var allRed=0f;var allGreen=0f;var allBlue=0f
            for(i in 0 until n) {
                val px=(slot.x+(sampleX[i]+dx)*slot.radius).toInt().coerceIn(0,width-1);val py=(slot.y+(sampleY[i]+dy)*slot.radius).toInt().coerceIn(0,height-1)
                val c=pixels[py*width+px];seen[i]=c
                val at=(((sampleY[i]/scale+1)*side/2).toInt().coerceIn(0,side-1)*side+((sampleX[i]/scale+1)*side/2).toInt().coerceIn(0,side-1))*4;art[i]=at
                val r=(c ushr 16 and 255).toFloat();val g=(c ushr 8 and 255).toFloat();val b=(c and 255).toFloat()
                allRed+=r;allGreen+=g;allBlue+=b
                if(grid[at+3]<.1f) { red+=r;green+=g;blue+=b;free++ }
            }
            if(free>3) { red/=free;green/=free;blue/=free } else { red=allRed/n;green=allGreen/n;blue=allBlue/n }
            var sum=0f
            for(i in 0 until n) {
                val c=seen[i];val at=art[i];val rest=1-grid[at+3]
                val d=(abs(grid[at]+rest*red-(c ushr 16 and 255))+abs(grid[at+1]+rest*green-(c ushr 8 and 255))+abs(grid[at+2]+rest*blue-(c and 255)))/3
                sum+=minOf(d,110f)
            }
            return sum.toDouble()/n
        }
        val scores=templates.map { ref ->
            val grid=ref.grid;var best=Double.POSITIVE_INFINITY
            for(s in 0..4)for(y in -2..2)for(x in -2..2)best=minOf(best,error(grid,x*.04f,y*.04f,.86f+s*.04f))
            ref.id to best
        }.groupBy({ it.first }, { it.second }).map { (id,errors) -> id to errors.min() }.sortedBy { it.second }
        val best=scores.firstOrNull() ?: return null
        return SkillIconMatch(best.first,best.second,(scores.getOrNull(1)?.second ?: 255.0)-best.second)
    }
}
