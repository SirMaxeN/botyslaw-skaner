package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GameScreenKind
import eu.komars.forgescanner.model.PixelRegion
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
