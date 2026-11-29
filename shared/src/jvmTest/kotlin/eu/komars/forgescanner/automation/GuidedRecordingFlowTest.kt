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
        assertTrue(inventory.instruction().contains("przytrzymaj"))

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

    @Test fun mountCountersReachManualReviewEvenWhenNeitherRegionIsDetected() {
        val width = 360
        val height = 480
        val pixels = IntArray(width * height)
        fun fill(left: Int, top: Int, right: Int, bottom: Int, color: Int) {
            for (y in top until bottom) for (x in left until right) pixels[y * width + x] = color
        }
        fill(20, 105, 340, 389, 0xffffff)
        fill(121, 325, 239, 355, 0x00aaff)
        for (dy in -12..12) for (dx in -12..12) {
            if (dx * dx + dy * dy <= 144) pixels[(384 + dy) * width + 180 + dx] = 0xdd3030
        }
        for (offset in -5..5) {
            pixels[(384 + offset) * width + 180 + offset] = 0xffffff
            pixels[(384 + offset) * width + 180 - offset] = 0xffffff
        }

        val flow = GuidedRecordingFlow()
        flow.deferCounter("hammers")
        repeat(9) {
            assertTrue(flow.regions(width, height, pixels).isEmpty())
            assertEquals("mounts", flow.gameScreenName)
            assertTrue(flow.hasPendingRequiredCounters())
            assertTrue(flow.countersDueForManualReview().isEmpty())
        }
        flow.regions(width, height, IntArray(width * height))
        assertFalse(flow.hasPendingRequiredCounters())
        assertTrue(flow.countersDueForManualReview().isEmpty())

        flow.regions(width, height, pixels)
        val deferred = flow.countersDueForManualReview()
        assertEquals(listOf("mount_keys", "mount_cost"), deferred)
        deferred.forEach { assertEquals(null, flow.deferCounter(it)) }
        assertFalse(flow.hasPendingRequiredCounters())
        assertTrue(flow.instruction().contains("umiejętności"))
        flow.regions(width, height, pixels, 100)
        flow.regions(width, height, pixels, 8100)
        assertEquals(listOf("mounts"), flow.inventoryFieldsForManualReview())
        assertTrue(flow.instruction().contains("Zamknij listę i otwórz umiejętności"))
        assertTrue(flow.takeInventoryResults().isEmpty())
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
        val (width, height, pixels) = loadTabletScreenshot(path)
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

    @Test fun ipadResourceScreensLocateCountersAndAdvanceThroughLists() {
        val directory = System.getenv("BOTYSLAW_IPAD_SCREEN_FIXTURES") ?: return
        val flow = GuidedRecordingFlow()
        flow.deferCounter("hammers")

        var nextFrameMillis = 100L
        fun visit(name: String, screen: String, numbers: Map<String, PixelRegion>, frameInterval: Long = 75) {
            val (width, height, pixels) = loadTabletScreenshot(File(directory, name).path)
            val regions = flow.regions(width, height, pixels, nextFrameMillis).associate { it.key to it.region }
            assertEquals(screen, flow.gameScreenName)
            numbers.forEach { (key, expected) ->
                val actual = regions.getValue(key)
                assertTrue(actual.left <= expected.left && actual.top <= expected.top &&
                    actual.right >= expected.right && actual.bottom >= expected.bottom, "$key: $actual misses $expected")
                assertTrue(actual.width < width / 4, "$key: oversized region $actual")
            }
            repeat(24) {
                nextFrameMillis += frameInterval
                flow.regions(width, height, pixels, nextFrameMillis)
            }
            nextFrameMillis += 75
        }

        visit("IMG_0331.PNG", "mounts", mapOf(
            "mount_keys" to PixelRegion(176, 121, 191, 127),
            "mount_cost" to PixelRegion(179, 337, 194, 346)
        ), frameInterval = 180)
        assertFalse(flow.isCounterReadingUsable("mount_cost", "Przyzwij x10\n490"))
        val mountText = mapOf("mount_keys" to "283", "mount_cost" to "Przyzwij x1\n49")
        assertTrue(flow.observe(mountText).isEmpty())
        assertEquals(mapOf("mount_keys" to 283L, "mount_cost" to 49L), flow.observe(mountText).associate { it.key to it.value })
        assertTrue(flow.instruction().contains("przytrzymaj"))
        val (mountWidth, mountHeight, mountPixels) = loadTabletScreenshot(File(directory, "IMG_0331.PNG").path)
        flow.regions(mountWidth, mountHeight, mountPixels, nextFrameMillis)
        nextFrameMillis += 75
        assertEquals(listOf(RecordingValue("mounts", 0, false)), flow.takeInventoryResults())
        assertTrue(flow.instruction().contains("Zamknij ją i otwórz umiejętności"))

        visit("IMG_0332.PNG", "skills", mapOf(
            "skill_tickets" to PixelRegion(28, 14, 50, 21),
            "skill_cost_x5" to PixelRegion(177, 372, 197, 382)
        ))
        assertTrue(flow.takeInventoryResults().isEmpty())
        assertFalse(flow.isCounterReadingUsable("skill_cost_x5", "Przyzwij x1\n38"))
        val (skillWidth, skillHeight, skillPixels) = loadTabletScreenshot(File(directory, "IMG_0332.PNG").path)
        val obscured = skillPixels.copyOf()
        for (y in 0 until 32) for (x in 0 until 64) obscured[y * skillWidth + x] = 0xffffff
        val reviewFlow = GuidedRecordingFlow()
        assertTrue(reviewFlow.regions(skillWidth, skillHeight, obscured).none { it.key == "skill_tickets" })
        assertTrue(reviewFlow.reviewRegions.any { it.key == "skill_tickets" && it.region.right >= 50 })

        val skillText = mapOf("skill_tickets" to "5.07k", "skill_cost_x5" to "Przyzwij x5\n188")
        assertTrue(flow.observe(skillText).isEmpty())
        assertEquals(mapOf("skill_cost_x5" to 188L), flow.observe(skillText).associate { it.key to it.value })
        assertEquals(mapOf("skill_tickets" to 5070L), flow.observe(skillText).associate { it.key to it.value })

        visit("IMG_0333.PNG", "pets", mapOf("shells" to PixelRegion(27, 14, 50, 21)))
        assertTrue(flow.instruction().contains("przytrzymaj"))

        visit("IMG_0334.PNG", "technology", mapOf(
            "red_vials" to PixelRegion(28, 14, 50, 21),
            "green_vials" to PixelRegion(28, 36, 50, 43)
        ))
        assertEquals(listOf(RecordingValue("pets", 17, true)), flow.takeInventoryResults())
        assertEquals("Otwórz Drzewo technologii.", flow.instruction())
        val vialText = mapOf("red_vials" to "35.6k", "green_vials" to "2.61k")
        assertTrue(flow.observe(vialText).isEmpty())
        assertEquals(2, flow.observe(vialText).size)
        assertTrue(flow.instruction().contains("zakończ transmisję"))
    }

    @Test fun incompleteMountListDoesNotSendPlayerBackAfterSkills() {
        val directory = System.getenv("BOTYSLAW_IPAD_SCREEN_FIXTURES") ?: return
        val flow = GuidedRecordingFlow()
        listOf("hammers", "mount_keys", "mount_cost").forEach { flow.deferCounter(it) }
        val (width, height, pixels) = loadTabletScreenshot(File(directory, "IMG_0332.PNG").path)
        flow.regions(width, height, pixels, 100)
        flow.deferCounter("skill_tickets")
        flow.deferCounter("skill_cost_x5")
        assertEquals(listOf("mounts"), flow.inventoryFieldsForManualReview())
        assertTrue(flow.instruction().contains("zwierzaków"))
    }

    @Test fun petScreenWithoutAReadableGridGoesToManualReviewOnExit() {
        val directory = System.getenv("BOTYSLAW_IPAD_SCREEN_FIXTURES") ?: return
        val (width, height, pixels) = loadTabletScreenshot(File(directory, "IMG_0333.PNG").path)
        val flow = GuidedRecordingFlow()
        // Leave the screen chrome and wallet visible while removing the grid.
        for (row in 35 until 228) for (column in 75 until 285) {
            pixels[row * width + column] = 0xffffff
        }
        flow.regions(width, height, pixels, 100)
        flow.regions(width, height, pixels, 180)
        assertEquals("pets:locating_list", flow.inventoryStatus)
        assertTrue(flow.reviewRegions.any { it.key == "pets" })
        val next = loadTabletScreenshot(File(directory, "IMG_0334.PNG").path).third
        flow.regions(width, height, next, 260)
        flow.regions(width, height, next, 340)
        assertEquals(listOf("pets"), flow.inventoryFieldsForManualReview())
        assertTrue(flow.takeInventoryResults().isEmpty())
    }

    private fun loadTabletScreenshot(path: String): Triple<Int, Int, IntArray> {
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
        return Triple(width, height, scaled.getRGB(0, 0, width, height, null, 0, width))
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
        assertTrue(frame("coins" to "2.12m", "gems" to "7").isEmpty())
        assertEquals(listOf(RecordingValue("coins", 2_120_000, true, "2.12m"), RecordingValue("gems", 7, false)),
            frame("coins" to "2.12m", "gems" to "7"))
        assertTrue(frame("coins" to "2.12m", "gems" to "7").isEmpty())
    }
}
