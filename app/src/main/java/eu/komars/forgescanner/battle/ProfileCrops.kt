package eu.komars.forgescanner.battle

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import android.graphics.Bitmap
import android.graphics.Rect

/**
 * Small crops of the last scanned profile, per editor side ("self", "opponent", "external" for clan scans), shown next
 * to the fields the player fills in by hand. Confirmed clan previews are also kept in private, non-backed-up storage.
 * Old crops are dropped, not recycled, because an open editor may still show them.
 */
object ProfileCrops {
    private const val MAX_WIDTH=480
    private val sides=HashMap<String,HashMap<String,Bitmap>>()

    private const val PREVIEW_LIFETIME = 7 * 24 * 60 * 60 * 1000L
    private const val MAX_PREVIEWS = 128
    private const val MAX_CROP_BYTES = 256 * 1024

    private fun directory(context: Context) = File(context.noBackupFilesDir, "clan-profile-previews")
    private fun file(context: Context, key: String) = File(directory(context), FullWarStore.hash(key) + ".zip")

    private fun encodedCrops(file: File): Map<String, ByteArray> {
        if (!file.isFile || System.currentTimeMillis() - file.lastModified() !in 0..PREVIEW_LIFETIME) return emptyMap()
        return AtomicFile(file).openRead().use { input ->
            ZipInputStream(input).use { zip ->
                buildMap {
                    repeat(24) {
                        val entry = zip.nextEntry ?: return@buildMap
                        val output = ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        while (output.size() <= MAX_CROP_BYTES) {
                            val count = zip.read(chunk)
                            if (count < 0) break
                            output.write(chunk, 0, count)
                        }
                        val bytes = output.toByteArray()
                        if (bytes.size > MAX_CROP_BYTES) return@buildMap
                        put(entry.name, bytes)
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    @Synchronized fun rememberExternal(context: Context, key: String) {
        val crops = sides["external"]?.takeIf { it.isNotEmpty() } ?: return
        runCatching {
            directory(context).mkdirs()
            val path = file(context, key)
            val encoded = runCatching { encodedCrops(path) }.getOrDefault(emptyMap()).toMutableMap()
            for ((field, bitmap) in crops) {
                if (bitmap.isRecycled) continue
                val bytes = ByteArrayOutputStream()
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, 92, bytes) && bytes.size() <= MAX_CROP_BYTES) {
                    encoded[field] = bytes.toByteArray()
                }
            }
            val atomic = AtomicFile(path)
            val stream = atomic.startWrite()
            try {
                val buffer = ByteArrayOutputStream()
                ZipOutputStream(buffer).use { zip ->
                    for ((field, bytes) in encoded) {
                        zip.putNextEntry(ZipEntry(field))
                        zip.write(bytes)
                        zip.closeEntry()
                    }
                }
                buffer.writeTo(stream)
                atomic.finishWrite(stream)
            } catch (error: Exception) {
                atomic.failWrite(stream)
                throw error
            }
            directory(context).listFiles { candidate -> candidate.extension == "zip" }?.toList()
                ?.sortedByDescending { it.lastModified() }?.forEachIndexed { index, candidate ->
                    if (index >= MAX_PREVIEWS || System.currentTimeMillis() - candidate.lastModified() > PREVIEW_LIFETIME)
                        AtomicFile(candidate).delete()
                }
        }
    }

    @Synchronized fun openExternal(context: Context, key: String) {
        clear("external")
        runCatching {
            for ((field, bytes) in encodedCrops(file(context, key))) {
                val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                sides.getOrPut("external") { HashMap() }[field] = image
            }
        }
    }

    @Synchronized fun clearExternalArchive(context: Context) {
        clear("external")
        directory(context).listFiles()?.forEach { AtomicFile(it).delete() }
    }

    @Synchronized fun hasCrops(side: String) = sides[side]?.values?.any { !it.isRecycled } == true

    @Synchronized fun clear(side:String) { sides.remove(side) }

    @Synchronized fun put(side:String,key:String,image:Bitmap,region:Rect?,pad:Int=0) {
        if(region==null||image.isRecycled)return
        val q=Rect(region.left-pad,region.top-pad,region.right+pad,region.bottom+pad)
        if(!q.intersect(0,0,image.width,image.height)||q.width()<4||q.height()<4)return
        // createBitmap returns the source itself for a full-size region; the caller may recycle that one.
        val crop=runCatching {Bitmap.createBitmap(image,q.left,q.top,q.width(),q.height()).let {if(it===image)image.copy(Bitmap.Config.ARGB_8888,false) else it}}.getOrNull()?:return
        val small=if(q.width()>MAX_WIDTH)
            Bitmap.createScaledBitmap(crop,MAX_WIDTH,maxOf(1,q.height()*MAX_WIDTH/q.width()),true).also {if(it!==crop)crop.recycle()}
        else crop
        sides.getOrPut(side) {HashMap()}[key]=small
    }

    @Synchronized fun addBonusPage(side:String,image:Bitmap,region:Rect) {
        val pages=(0 until 8).mapNotNull {get(side,"bonusPage$it")}
        if(pages.size>=8)return
        val key="bonusPage${pages.size}"
        put(side,key,image,region)
        val latest=get(side,key)?:return
        if(pages.lastOrNull()?.sameAs(latest)==true) {
            sides[side]?.remove(key)
            latest.recycle()
        }
    }

    @Synchronized fun bonusPages(side:String):List<Bitmap> =
        (0 until 8).mapNotNull {get(side,"bonusPage$it")}.ifEmpty {listOfNotNull(get(side,"bonuses"))}

    @Synchronized fun get(side:String,key:String):Bitmap?=sides[side]?.get(key)?.takeIf {!it.isRecycled}
}
