package eu.komars.forgescanner.model

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** User screenshots stay local (.local, not committed); each test is skipped when its files are absent. */
class StartupScreenDetectorTest {
    private val root = File(System.getProperty("user.dir")).resolve("../.local")

    private fun pixels(image: BufferedImage, width: Int = image.width): Triple<Int, Int, IntArray> {
        val scaled = if (width == image.width) image else BufferedImage(width, image.height * width / image.width, BufferedImage.TYPE_INT_RGB).also {
            it.createGraphics().apply { drawImage(image, 0, 0, it.width, it.height, null); dispose() }
        }
        return Triple(scaled.width, scaled.height, scaled.getRGB(0, 0, scaled.width, scaled.height, null, 0, scaled.width))
    }

    private fun load(name: String) = root.resolve("startup/$name").takeIf { it.exists() }?.let { ImageIO.read(it) }

    @Test fun connectingScreenIsRecognisedAtFullAndAnalysisSize() {
        val image = load("connecting.jpg") ?: return
        for (width in listOf(image.width, 360)) {
            val (w, h, p) = pixels(image, width)
            assertEquals(StartupScreenDetector.Result.Connecting, StartupScreenDetector.detect(w, h, p), "width $width")
        }
    }

    @Test fun offlineRewardPopupIsClosedWithTheRedX() {
        val image = load("offline.jpg") ?: return
        for (width in listOf(image.width, 360)) {
            val (w, h, p) = pixels(image, width)
            val result = StartupScreenDetector.detect(w, h, p)
            assertTrue(result is StartupScreenDetector.Result.Popup, "width $width: $result")
            // The X in the screenshot is centred at (540, 1857) of 1080 x 2340.
            assertTrue(abs(result.closeX - w / 2) < w / 30 && abs(result.closeY - h * 1857 / 2340) < h / 60, "width $width: $result")
        }
    }

    /**
     * Any popup with the standard red X counts: another offline reward (under the battle overlay), a fairy's details
     * from a war profile, clan research details. Callers close popups only where none is expected (start of a scan).
     */
    @Test fun otherRedXPopupsAreRecognisedToo() {
        listOf("war-preparation/test29-game-idle.png" to 1849, "scan-captures/2026-11-08/f00016-1794103272726.png" to 1527,
            "war-preparation/research-fail-latest.jpg" to 1658).forEach { (name, y) ->
            val file = root.resolve(name).takeIf { it.exists() } ?: return@forEach
            val (w, h, p) = pixels(ImageIO.read(file))
            val result = StartupScreenDetector.detect(w, h, p)
            assertTrue(result is StartupScreenDetector.Result.Popup && abs(result.closeY - y) < 30, "$name: $result")
        }
    }

    /** No other saved game screen (homes, lists, profiles, war screens…) may look like one of these two. */
    @Test fun otherGameScreensAreNotStartupScreens() {
        val files = root.walkTopDown().filter { it.isFile && it.extension.lowercase() in setOf("png", "jpg") }
            .filter { "release-android" !in it.path && "startup" !in it.path && "video-tools" !in it.path }
            // War-list and clan research recordings open red-X popups on purpose, see the test above.
            .filter { "2026-11-08" !in it.path && "war-preparation" !in it.path }
            .sortedBy { it.path }.take(220).toList()
        val wrong = files.mapNotNull { file ->
            val image = runCatching { ImageIO.read(file) }.getOrNull() ?: return@mapNotNull null
            if (image.height < image.width * 3 / 2) return@mapNotNull null // only portrait phone screens
            val (w, h, p) = pixels(image)
            StartupScreenDetector.detect(w, h, p).takeIf { it != StartupScreenDetector.Result.None }?.let { "${file.name}: $it" }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }
}
