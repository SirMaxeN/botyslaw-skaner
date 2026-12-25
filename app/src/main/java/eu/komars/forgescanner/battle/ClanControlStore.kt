package eu.komars.forgescanner.battle

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.Properties
import java.util.UUID

/**
 * Screenshots of one clan check, kept in private app storage until the bot has sorted them. A check left for hours is
 * outdated and is removed instead of being continued. Screenshots are added while earlier ones are already being sent, so
 * every change is made under one lock.
 */
internal class ClanControlStore(private val directory:File,private val now:()->Long=System::currentTimeMillis) {
 /** [revision] grows with every corrected screenshot of the same player. */
 class Shot(val number:Int,val visual:RosterVisual,val revision:Int=0) {
  /** Taken from a profile the user opened, so the player's look on the list is not known. */
  val manual get()=visual.avatar.isEmpty()
 }
 private val state=File(directory,"check.properties")
 @Volatile var shots=emptyList<Shot>();private set
 var session="";private set
 var startedAt=0L;private set
 /** Set once the bot was asked to sort; more screenshots cannot join this check. */
 var sorting=false;private set
 private val sent=mutableMapOf<Int,Int>()
 var expected=0
  set(value) {synchronized(this){field=value;save()}}

 init {if(!load())clear()}

 fun image(number:Int)=File(directory,"$number.jpg")
 /** The player's avatar and nickname cut out of the list, to choose from later. */
 fun label(number:Int)=File(directory,"$number.name.jpg")
 @Synchronized fun unsent()=shots.filter {(sent[it.number]?:-1)<it.revision}
 /** Null when a newer screenshot of the player has replaced this one. */
 @Synchronized fun read(shot:Shot):ByteArray? =if(shots.any {it===shot})image(shot.number).readBytes()else null
 fun knows(visual:RosterVisual)=shots.any {ClanControlGeometry.samePlayer(it.visual,visual)}

 @Synchronized fun clear() {
  directory.deleteRecursively();shots=emptyList();sent.clear()
  session=UUID.randomUUID().toString();startedAt=now();sorting=false;expected=0
 }
 /** The number is the player's identity on the server too, so repeated uploads never post one screenshot twice. */
 @Synchronized fun add(visual:RosterVisual,jpeg:ByteArray,label:ByteArray?=null) {
  directory.mkdirs()
  val number=(shots.maxOfOrNull {it.number}?:0)+1
  image(number).writeBytes(jpeg);label?.let(label(number)::writeBytes)
  writeCard(number,visual)
  shots+=Shot(number,visual);save()
 }
 private fun writeCard(number:Int,visual:RosterVisual) {
  DataOutputStream(File(directory,"$number.card").outputStream().buffered()).use {out ->
   out.writeInt(visual.background);out.writeDouble(visual.nameAspect)
   for(values in listOf(visual.avatar,visual.name)){out.writeInt(values.size);values.forEach(out::writeInt)}
  }
 }
 /** [visual] is given when a player added from an open profile was now met on the list. */
 @Synchronized fun replace(number:Int,jpeg:ByteArray,visual:RosterVisual?=null) {
  image(number).writeBytes(jpeg);visual?.let {writeCard(number,it)}
  shots=shots.map {if(it.number==number)Shot(number,visual?:it.visual,it.revision+1)else it};save()
 }
 /** A reply that comes after a new check was started must not count for it. */
 @Synchronized fun markSent(number:Int,revision:Int=0,check:String=session) {if(check==session){sent[number]=revision;save()}}
 @Synchronized fun markSorting() {sorting=true;save()}

 private fun save() {
  directory.mkdirs()
  val temporary=File(directory,"check.tmp")
  val values=Properties().apply {
   setProperty("session",session);setProperty("started",startedAt.toString());setProperty("expected",expected.toString());setProperty("sorting",sorting.toString())
   setProperty("shots",shots.joinToString(",") {it.number.toString()});setProperty("sent",sent.entries.joinToString(",") {"${it.key}:${it.value}"})
   setProperty("revisions",shots.joinToString(",") {"${it.number}:${it.revision}"})
  }
  temporary.outputStream().use {values.store(it,null)}
  if(!temporary.renameTo(state)){state.delete();temporary.renameTo(state)}
 }
 private fun numbers(value:String)=value.split(",").mapNotNull(String::toIntOrNull)
 private fun pairs(value:String?)=value.orEmpty().split(",").mapNotNull {it.split(":").let {(it[0].toIntOrNull()?:return@mapNotNull null) to (it.getOrNull(1)?.toIntOrNull()?:0)}}.toMap()
 private fun load():Boolean = runCatching {
  val saved=Properties().apply {state.inputStream().use(::load)}
  fun value(key:String)=requireNotNull(saved.getProperty(key))
  startedAt=value("started").toLong();session=UUID.fromString(value("session")).toString();sorting=value("sorting").toBoolean()
  if(now()-startedAt !in 0..LIFETIME)return false
  val revisions=pairs(saved.getProperty("revisions"))
  val loaded=numbers(value("shots")).filter {image(it).isFile}.map {number ->
   DataInputStream(File(directory,"$number.card").inputStream().buffered()).use {input ->
    val background=input.readInt();val aspect=input.readDouble()
    fun values()=IntArray(input.readInt().also {size->require(size in 0..100_000)}) {input.readInt()}
    Shot(number,RosterVisual(values(),values(),background,aspect),revisions[number]?:0)
   }
  }
  val count=value("expected").toInt()
  shots+=loaded;sent+=pairs(value("sent"));expected=count
  true
 }.getOrDefault(false)

 companion object {const val LIFETIME=6*60*60*1000L}
}
