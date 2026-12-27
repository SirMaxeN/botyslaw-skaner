package eu.komars.forgescanner.battle

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** The bundled artwork: every skill without stars and the versions the game shows at 1-3 ascension stars. */
class SkillIconVariantsTest {
    private val dir=listOf(File("src/main/assets/battle_skills"),File("app/src/main/assets/battle_skills")).first { it.isDirectory }
    private fun file(skill:BattleSkill)=when(skill) { BattleSkill.SHURIKENS->"Shuriken";BattleSkill.ARROW_RAIN->"RainOfArrows"
        else->skill.name.lowercase().split('_').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) } }
    /** ImageIO is not on the Android compile classpath, but the unit tests run on a desktop JVM that has it. */
    private fun png(file:File):Triple<Int,Int,IntArray> {
        val image=Class.forName("javax.imageio.ImageIO").getMethod("read",File::class.java).invoke(null,file)!!;val type=image.javaClass
        val w=type.getMethod("getWidth").invoke(image) as Int;val h=type.getMethod("getHeight").invoke(image) as Int;val i=Int::class.javaPrimitiveType
        return Triple(w,h,type.getMethod("getRGB",i,i,i,i,IntArray::class.java,i,i).invoke(image,0,0,w,h,null,0,w) as IntArray)
    }
    private val templates:Map<String,SkillIconTemplate> by lazy {
        BattleSkill.entries.flatMap { skill -> listOf("","_1","_2","_3").map { file(skill)+it }.filter { File(dir,"$it.png").exists() }.map { name ->
            val (width,height,pixels)=png(File(dir,"$name.png"))
            name to SkillIconTemplate(skill.name,width,height,pixels)
        } }.toMap()
    }
    /** The artwork as in a profile: on a round rarity-coloured disc, [size] px wide, with the black rim, over the dark card. */
    private fun slot(ref:SkillIconTemplate,size:Int,color:Int):IntArray=IntArray(size*size) { i ->
        val x=i%size;val y=i/size;val c=size/2.0;val far=kotlin.math.hypot(x+.5-c,y+.5-c)/c;val inside=far<=.91
        val scale=ref.width/size.toDouble()
        val u=((x+.5-c)*scale+ref.width/2.0).toInt();val v=((y+.5-c)*scale+ref.height/2.0).toInt()
        val art=if(inside&&u in 0 until ref.width&&v in 0 until ref.height)ref.pixels[v*ref.width+u] else 0
        if(art ushr 24>=128)art or (255 shl 24) else if(inside)color else if(far<=1)0xff000000.toInt() else 0xff44495c.toInt()
    }
    @Test fun everySkillHasArtworkAndNoFileIsUnused() {
        BattleSkill.entries.forEach { assertTrue(it.name,file(it) in templates) }
        assertEquals(dir.listFiles()!!.map { it.nameWithoutExtension }.toSet(),templates.keys)
    }
    @Test fun everyArtworkIsRecognizedAsItsSkillOnAnyRarityColour() {
        val wrong=mutableListOf<String>()
        for((name,ref) in templates)for(size in listOf(40,72))for(color in listOf(0xffe8e8e8,0xffff5158,0xffb04df0,0xffffa033,0xff30c8d8).map { it.toInt() }) {
            val match=SkillIconMatcher.nearest(size,size,slot(ref,size,color),0,0,size,size,templates.values.toList())
            if(match?.id!=ref.id)wrong+="$name $size ${Integer.toHexString(color)} -> $match"
        }
        assertEquals(emptyList<String>(),wrong)
    }
    @Test fun aBlankSlotNeverBecomesASkill() {
        assertNull(SkillIconMatcher.match(40,40,IntArray(1600) { 0xff44495c.toInt() },4,4,36,36,templates.values.toList()))
    }
    /** Private captures: SKILL_ROW_FIXTURES="file=SKILL,SKILL,SKILL;file=SKILL@centreX:centreY:radius,..." (see docs/BATTLE-TEST.md). */
    @Test fun realProfilesKeepTheirSkills() {
        val spec=System.getenv("SKILL_ROW_FIXTURES");org.junit.Assume.assumeTrue(spec!=null)
        val mistaken=mutableListOf<String>()
        val report=spec!!.split(';').map { entry -> val (path,names)=entry.split('=')
            java.io.DataInputStream(java.io.BufferedInputStream(File(path).inputStream())).use { input ->
                val w=input.readInt();val h=input.readInt();val p=IntArray(w*h) { input.readInt() }
                val layout by lazy { BattleSetupGeometry(w,h,p).detect() }
                names.split(',').mapIndexed { i,item -> val at=item.substringAfter('@',"").split(':').mapNotNull(String::toIntOrNull)
                    val q=if(at.size==3)listOf(at[0]-at[2],at[1]-at[2],at[0]+at[2],at[1]+at[2]) else layout.regions.getValue("skill${i+1}").let { listOf(it.left,it.top,it.right,it.bottom) }
                    val m=SkillIconMatcher.nearest(w,h,p,q[0],q[1],q[2],q[3],templates.values.toList())
                    // Without its own artwork the icon must stay unknown instead of becoming the closest other skill.
                    val other=templates.values.filter { it.id!=item.substringBefore('@') }
                    SkillIconMatcher.match(w,h,p,q[0],q[1],q[2],q[3],other)?.let { mistaken+="${File(path).name} ${i+1} $it" }
                    Triple("${File(path).name} ${i+1}",item.substringBefore('@'),m) }
            } }.flatten()
        report.forEach { println(it) }
        assertEquals(emptyList<String>(),mistaken)
        assertEquals(emptyList<Any>(),report.filter { (_,expected,m) -> m?.id!=expected||!SkillIconMatcher.accepted(m) })
    }
}
