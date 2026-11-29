package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GameScreenKind
import eu.komars.forgescanner.model.PixelRegion
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuidedRecordingFlowTest {
    @Test fun inventoryWaitsForAStableViewAfterEveryMove() {
        val inventory = RecordingInventory(GameScreenKind.PETS, "pets", 3, 40, 48, PixelRegion(0, 0, 40, 48), 8)
        val before = IntArray(40 * 48) { 0x404040 }
        val after = IntArray(40 * 48) { 0x707070 }

        for (time in 100L..940L step 70) inventory.offer(40, 48, before, time)
        assertTrue(inventory.isSettling)
        inventory.offer(40, 48, before, 1010)
        assertFalse(inventory.isSettling)
        assertTrue(inventory.instruction().contains("wspólny rząd"))

        inventory.offer(40, 48, after, 1080)
        assertTrue(inventory.isSettling)
        for (time in 1150L..1990L step 70) inventory.offer(40, 48, after, time)
        assertFalse(inventory.isSettling)
    }

    @Test fun ignoresUnrecognizedScreens() {
        val flow = GuidedRecordingFlow()
        assertFalse(flow.gameScreenDetected)
        assertTrue(flow.regions(360, 480, IntArray(360 * 480)).isEmpty())
        assertFalse(flow.gameScreenDetected)
        repeat(3) { assertTrue(flow.observe(mapOf("hammers" to "123")).isEmpty()) }
        assertTrue(flow.instruction().contains("młotków"))
    }

    @Test fun deferringHammersMovesToMountsWithoutConfirmingAValue() {
        val flow = GuidedRecordingFlow()
        assertTrue(flow.instruction().contains("młotków"))
        assertTrue(flow.canDeferCounter("hammers"))
        assertEquals(null, flow.deferCounter("hammers"))
        assertFalse(flow.canDeferCounter("hammers"))
        assertFalse(flow.canDeferCounter("coins"))
        assertTrue(flow.instruction().contains("wierzchowców"))
    }

    @Test fun locatesHammerDigitsOnTheIPadHomeScreen() {
        val path = System.getenv("BOTYSLAW_IPAD_HOME_FIXTURE") ?: return
        val source = requireNotNull(ImageIO.read(File(path)))
        val width = 360
        val height = source.height * width / source.width
        val scaled = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = scaled.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
        }
        val pixels = scaled.getRGB(0, 0, width, height, null, 0, width)
        val flow = GuidedRecordingFlow()
        val hammer = flow.regions(width, height, pixels).single { it.key == "hammers" }.region
        assertEquals("home", flow.gameScreenName)
        assertTrue(hammer.left <= 176 && hammer.right >= 194, "Hammer digits lie outside $hammer")
        assertTrue(hammer.top <= 398 && hammer.bottom >= 402, "Hammer digits lie outside $hammer")
        assertTrue(flow.observe(mapOf("hammers" to "8233")).isEmpty())
        flow.regions(width, height, pixels)
        assertEquals(listOf(RecordingValue("hammers", 8233, false)), flow.observe(mapOf("hammers" to "8233")))

        val unconfirmed = GuidedRecordingFlow()
        unconfirmed.regions(width, height, pixels)
        assertTrue(unconfirmed.observe(mapOf("hammers" to "8233")).isEmpty())
        assertEquals(RecordingValue("hammers", 8233, false), unconfirmed.deferCounter("hammers"))
        assertTrue(unconfirmed.regions(width, height, pixels).none { it.key == "hammers" })
        assertTrue(unconfirmed.instruction().contains("wierzchowców"))

        // Translate the anvil and Forge controls while leaving the rest of the UI intact.
        val panel = PixelRegion(150, 362, 286, 409)
        val dx = -8
        val dy = -4
        val shifted = pixels.copyOf()
        val panelBackground = pixels[panel.top * width + panel.left - 1]
        for (y in panel.top until panel.bottom) {
            for (x in panel.left until panel.right) shifted[y * width + x] = panelBackground
        }
        for (y in panel.top until panel.bottom) {
            for (x in panel.left until panel.right) shifted[(y + dy) * width + x + dx] = pixels[y * width + x]
        }
        val moved = GuidedRecordingFlow().regions(width, height, shifted).single { it.key == "hammers" }.region
        assertEquals(PixelRegion(hammer.left + dx, hammer.top + dy, hammer.right + dx, hammer.bottom + dy), moved)
    }

    @Test fun confirmsCountersFromTwoConsecutiveFramesOnTheGameScreen() {
        val file = File("../.local/clan-tech/home-wallet-94.png")
        if (!file.isFile) return
        val image = ImageIO.read(file)
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        val flow = GuidedRecordingFlow()
        fun frame(vararg values: Pair<String, String>): List<RecordingValue> {
            flow.regions(image.width, image.height, pixels)
            assertTrue(flow.gameScreenDetected)
            return flow.observe(mapOf(*values))
        }
        assertTrue(frame("coins" to "2.12m", "gems" to "7 8").isEmpty())
        assertTrue(frame("coins" to "2.13m").isEmpty())
        assertTrue(frame("coins" to "2.12m", "gems" to "7").isEmpty())
        assertEquals(listOf(RecordingValue("coins", 2_120_000, true, "2.12m"), RecordingValue("gems", 7, false)),
            frame("coins" to "2.12m", "gems" to "7"))
        assertTrue(frame("coins" to "2.12m", "gems" to "7").isEmpty())
    }
}
