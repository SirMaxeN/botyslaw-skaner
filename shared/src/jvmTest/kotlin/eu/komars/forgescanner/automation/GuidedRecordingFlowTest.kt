package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GameScreenKind
import eu.komars.forgescanner.model.PixelRegion
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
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
        assertEquals(mapOf("mount_cost" to 49L), flow.observe(mountText).associate { it.key to it.value })
        assertEquals(mapOf("mount_keys" to 283L), flow.observe(mountText).associate { it.key to it.value })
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
        assertTrue(flow.instruction().contains("Stuknij to powiadomienie"))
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

    @Test fun readsTheIPadHammerCounterWithoutVision() {
        val path = System.getenv("BOTYSLAW_IPAD_HOME_FIXTURE") ?: return
        val original = ImageIO.read(File(path))
        val (width, height, pixels) = loadTabletScreenshot(path)
        val detector = eu.komars.forgescanner.model.GameUiGeometryDetector(width, height, pixels, allowTabletAspect = true)
        val region = requireNotNull(detector.detect(AutoScanStep.HAMMERS)).region
        val left = region.left * original.width / width
        val top = region.top * original.height / height
        val cropWidth = region.right * original.width / width - left
        val cropHeight = region.bottom * original.height / height - top
        val crop = original.getRGB(left, top, cropWidth, cropHeight, null, 0, cropWidth)
        val font = File("../app/src/main/assets/game_digits_v1.txt").readText()
        assertEquals("8233", RecordingCostReader(font, "").readHammerCounter(cropWidth, cropHeight, crop))
    }

    @Test fun recoversSuggestionsFromTheIPadResultCrops() {
        val path = System.getenv("BOTYSLAW_IPAD_RESULTS_FIXTURES") ?: return
        val first = ImageIO.read(File(path, "IMG_0344.PNG"))
        val second = ImageIO.read(File(path, "IMG_0345.PNG"))
        val reader = RecordingCostReader(File("../app/src/main/assets/game_digits_v1.txt").readText(), "")
        val hammers = first.getRGB(64, 669, 309, 192, null, 0, 309)
        val keys = first.getRGB(64, 1020, 422, 192, null, 0, 422)
        val cost = second.getRGB(64, 708, 442, 192, null, 0, 442)
        assertEquals("9628", reader.readHammerCounter(309, 192, hammers))
        assertEquals("283", reader.readMountKeys(422, 192, keys))
        assertEquals("x5\n188", reader.read("skill_cost_x5", 442, 192, cost))
    }

    @Test fun ranksUnconfirmedMountKeysByVotes() {
        val path = System.getenv("BOTYSLAW_IPAD_SCREEN_FIXTURES") ?: return
        val (width, height, pixels) = loadTabletScreenshot(File(path, "IMG_0331.PNG").path)
        val flow = GuidedRecordingFlow()
        flow.regions(width, height, pixels, 100)
        for (reading in listOf("283", "2831", "283", "263")) {
            assertTrue(flow.observe(mapOf("mount_keys" to reading)).isEmpty())
        }
        assertEquals(283L, flow.deferCounter("mount_keys")?.value)
        assertEquals(listOf(283L, 2831L, 263L), flow.counterSuggestions("mount_keys").map { it.value })
    }

    @Test fun readsAndLearnsSummonCostsWithTheActualMultiplier() {
        val directory = System.getenv("BOTYSLAW_IPAD_SCREEN_FIXTURES") ?: return
        val font = File("../app/src/main/assets/game_digits_v1.txt").readText()
        val reader = RecordingCostReader(font, "")
        fun verify(filename: String, step: AutoScanStep, key: String, otherCost: String, expected: Long) {
            val file = File(directory, filename)
            val original = ImageIO.read(file)
            val (width, height, pixels) = loadTabletScreenshot(file.path)
            val detector = eu.komars.forgescanner.model.GameUiGeometryDetector(width, height, pixels, allowTabletAspect = true)
            val box = requireNotNull(detector.detect(step)).region
            val x = box.left * original.width / width
            val y = box.top * original.height / height
            val w = box.right * original.width / width - x
            val h = box.bottom * original.height / height - y
            val crop = original.getRGB(x, y, w, h, null, 0, w)
            assertEquals(expected.toString(), reader.read(key, w, h, crop)?.substringAfterLast('\n'))
            assertEquals(null, reader.read(otherCost, w, h, crop))
            val stored = requireNotNull(reader.learn(key, w, h, crop, expected))
            val reloaded = RecordingCostReader(font, stored)
            assertEquals(reader.read(key, w, h, crop), reloaded.read(key, w, h, crop))
        }
        verify("IMG_0331.PNG", AutoScanStep.MOUNT_COST, "mount_cost", "skill_cost_x5", 49)
        verify("IMG_0332.PNG", AutoScanStep.SKILL_COST, "skill_cost_x5", "mount_cost", 188)
    }

    @Test fun tracksTheRecordedPetListAcrossTheControlCenterAtNormalAndFasterSpeeds() {
        val file = System.getenv("BOTYSLAW_IPAD_PETS_RGB")?.let(::File) ?: return
        for (speed in listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)) {
            val result = requireNotNull(replayRecordedPetList(file, speed))
            println("Pet replay speed=$speed count=${result.value}")
            assertTrue(result.abbreviated)
            if (speed in 1.0..1.5) {
                assertTrue(result.value in 552..572, "$speed×: expected ±10 of the Android reference, got $result")
            }
        }
    }

    @Test fun recordsAShortMountListAndReplaysItAsZeroMergeableMounts() {
        val directory = System.getenv("BOTYSLAW_IPAD_SCREEN_FIXTURES") ?: return
        val (width, height, pixels) = loadTabletScreenshot(File(directory, "IMG_0331.PNG").path)
        val flow = GuidedRecordingFlow(deferInventoryCounting = true)
        listOf("hammers", "mount_keys", "mount_cost").forEach { flow.deferCounter(it) }
        flow.regions(width, height, pixels, 100)
        val region = requireNotNull(flow.inventorySamplingRegion())
        val clip = requireNotNull(flow.inventoryClip())
        val gray = ByteArray(region.width * region.height) { i ->
            val color = pixels[(region.top + i / region.width) * width + region.left + i % region.width]
            (((color shr 16 and 255) * 299 + (color shr 8 and 255) * 587 + (color and 255) * 114) / 1000).toByte()
        }
        val times = listOf(100L, 400L, 700L, 1000L, 1300L)
        times.forEach { flow.offerInventoryPixels(gray, it) }
        flow.regions(width, height, pixels, 1400)
        assertEquals("mounts:clip_recorded", flow.inventoryStatus)
        assertTrue(flow.instruction().contains("otwórz umiejętności"))
        assertTrue(flow.takeInventoryResults().isEmpty())

        val replay = RecordingInventoryReplay(clip)
        times.forEach { replay.offer(gray, it) }
        assertEquals(RecordingValue("mounts", 0, false), replay.finish())
    }

    @Test fun replaysTheUploadedIPadPetClipWithItsSourceTimestamps() {
        val path = System.getenv("BOTYSLAW_IPAD_PETS_DEVICE_CAPTURE") ?: return
        val replay = replayUploadedClip(path)
        assertEquals(null, replay.finish())
        assertTrue(requireNotNull(replay.suggestion) > 0)
    }

    @Test fun countsTheSamePetListWithDenseAndThinnedCapture() {
        val path = System.getenv("BOTYSLAW_IPAD_PETS_DENSE_CAPTURE") ?: return
        for ((stride, phase) in listOf(1 to 0, 2 to 0, 2 to 1, 3 to 0)) {
            val replay = replayUploadedClip(path, stride, phase)
            val count = requireNotNull(replay.finish()).value
            println("Dense uploaded clip: stride=$stride phase=$phase count=$count")
            assertTrue(count in 552L..572L, "Android reference 562, stride=$stride phase=$phase, got $count")
        }
    }

    @Test fun replaysEnglishPhoneScreensAndBothLongLists() {
        val fixtures = System.getenv("BOTYSLAW_ENGLISH_PHONE_FIXTURES")?.let(::File) ?: return
        val screens = mapOf(
            "t0017.png" to ("home" to setOf("hammers", "coins", "gems")),
            "t0019.png" to ("mounts" to setOf("mount_keys", "mount_cost")),
            "t0150.png" to ("home" to setOf("hammers", "coins", "gems")),
            "t0153.png" to ("skills" to setOf("skill_tickets", "skill_cost_x5")),
            "t0161.png" to ("pets" to setOf("shells")),
            "t0234.png" to ("technology" to setOf("red_vials", "green_vials")),
        )
        for ((file, expected) in screens) {
            val (width, height, pixels) = loadTabletScreenshot(File(fixtures, file).path)
            val flow = GuidedRecordingFlow(deferInventoryCounting = true)
            val counters = flow.regions(width, height, pixels, 1_000)
            assertEquals(expected.first, flow.gameScreenName, file)
            assertEquals(expected.second, counters.map { it.key }.toSet(), file)
        }

        for ((key, expectedReplayValue) in mapOf("mounts" to 1068L, "pets" to 692L)) {
            val replay = replayUploadedClip(File(fixtures, "$key.clip").path, key = key)
            val reading = requireNotNull(replay.finish())
            // Locks the existing result for this fixture. Independent inventory totals are unavailable.
            assertEquals(expectedReplayValue, reading.value, key)
            assertTrue(replay.diagnostic.orEmpty().contains("end=true"))
            val fastReplay = replayUploadedClip(File(fixtures, "$key.clip").path, stride = 2, key = key, speed = 2)
            assertEquals(expectedReplayValue, fastReplay.finish()?.value, "$key at double scroll speed")
        }
    }

    private fun replayUploadedClip(path: String, stride: Int = 1, phase: Int = 0, key: String = "pets", speed: Int = 1): RecordingInventoryReplay =
        File(path).inputStream().buffered().use { stream ->
            val header = buildString {
                while (true) {
                    val byte = stream.read()
                    check(byte >= 0 && length < 1024)
                    if (byte == 10) break
                    append(byte.toChar())
                }
            }
            fun number(key: String): String =
                requireNotNull(Regex(""""$key"\s*:\s*([0-9.]+)""").find(header)).groupValues[1]
            val width = number("width").toInt()
            val height = number("height").toInt()
            val replay = RecordingInventoryReplay(RecordingInventoryClip(key, width, height, number("pitch").toDouble()))
            val clock = java.nio.ByteBuffer.allocate(Long.SIZE_BYTES).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            var index = 0
            while (true) {
                val timestampBytes = stream.readNBytes(clock.array(), 0, Long.SIZE_BYTES)
                if (timestampBytes == 0) break
                check(timestampBytes == Long.SIZE_BYTES)
                val pixels = stream.readNBytes(width * height)
                check(pixels.size == width * height)
                if (index++ % stride == phase) replay.offer(pixels, if (speed == 1) clock.getLong(0) else (clock.getLong(0) + speed / 2) / speed + 1)
            }
            if (header.contains("\"frames\"")) assertEquals(number("frames").toInt(), index)
            replay
        }

    @Test fun sparsePetClipDoesNotPublishALargeUndercount() {
        val file = System.getenv("BOTYSLAW_IPAD_PETS_RGB")?.let(::File) ?: return
        val reading = replayRecordedPetList(file, speed = 1.0, sampleStep = 3.8, missingFrames = 900..923)
        assertTrue(reading == null || reading.value in 552..572, "Sparse replay returned $reading")
    }

    private fun replayRecordedPetList(
        file: File, speed: Double, sampleStep: Double = 2.0, missingFrames: IntRange = IntRange.EMPTY
    ): RecordingValue? {
        val width = 360
        val height = 480
        val input = ByteArray(width * height * 3)
        val pixels = IntArray(width * height)
        val flow = GuidedRecordingFlow(deferInventoryCounting = true)
        val frameRate = 57.05023290948
        var frame = 0
        var nextFrame = 0.0
        var nextScreenCheck = 0L
        var nextEndCheck = 0L
        var metadata: RecordingInventoryClip? = null
        val records = mutableListOf<Pair<Long, ByteArray>>()
        var savedBeforeControlCenter = false
        file.inputStream().buffered().use { stream ->
            while (stream.readNBytes(input, 0, input.size) == input.size) {
                val index = frame++
                if (index < nextFrame.roundToInt()) continue
                nextFrame += sampleStep * speed
                if (index in missingFrames) continue
                val time = (index * 1000 / frameRate / speed).roundToInt().toLong() + 1
                if (flow.inventorySamplingRegion() == null || time >= nextScreenCheck) {
                    for (i in pixels.indices) {
                        val offset = i * 3
                        val red = input[offset].toInt() and 255
                        val green = input[offset + 1].toInt() and 255
                        val blue = input[offset + 2].toInt() and 255
                        pixels[i] = (red shl 16) or (green shl 8) or blue
                    }
                    flow.regions(width, height, pixels, time)
                    nextScreenCheck = time + 3000
                }
                val region = flow.inventorySamplingRegion()
                val clip = flow.inventoryClip()
                if (region != null && clip != null) {
                    val gray = ByteArray(region.width * region.height) { i ->
                        val offset = ((region.top + i / region.width) * width + region.left + i % region.width) * 3
                        val red = input[offset].toInt() and 255
                        val green = input[offset + 1].toInt() and 255
                        val blue = input[offset + 2].toInt() and 255
                        ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
                    }
                    metadata = metadata ?: clip
                    records.add(time to gray)
                    if (time >= nextEndCheck) {
                        flow.offerInventoryPixels(gray, time)
                        nextEndCheck = time + 250
                    }
                }
                if (index < 170 && flow.inventoryStatus == "pets:clip_recorded") savedBeforeControlCenter = true
                assertTrue(flow.takeInventoryResults().isEmpty())
            }
        }
        flow.finishInventory()
        assertTrue(!savedBeforeControlCenter)
        val replay = RecordingInventoryReplay(requireNotNull(metadata))
        records.forEach { (millis, pixels) -> replay.offer(pixels, millis) }
        val reading = replay.finish()
        println("Pet diagnostics: ${replay.diagnostic}")
        return reading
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

    @Test fun waitsForTopCountersAfterTheHammersOnIPad() {
        val path = System.getenv("BOTYSLAW_IPAD_HOME_FIXTURE") ?: return
        val (width, height, clear) = loadTabletScreenshot(path)
        val blocked = clear.copyOf()
        for (y in 0 until 28) for (x in 245 until width) blocked[y * width + x] = 0xffdddddd.toInt()
        val flow = GuidedRecordingFlow(deferInventoryCounting = true)
        val first = flow.regions(width, height, blocked)
        assertTrue(first.any { it.key == "hammers" })
        assertTrue(first.none { it.key == "coins" || it.key == "gems" })
        repeat(2) { flow.observe(mapOf("hammers" to "8233")) }
        assertTrue(flow.isWaitingForHomeWallet())
        assertTrue(flow.instruction().contains("monety i diamenty"))
        repeat(3) { assertTrue(flow.countersDueForManualReview().isEmpty()) }

        val visible = flow.regions(width, height, clear)
        assertTrue(visible.any { it.key == "coins" })
        assertTrue(visible.any { it.key == "gems" })
        val wallet = mapOf("coins" to "2.83m", "gems" to "40")
        repeat(2) { assertTrue(flow.observe(wallet).isEmpty()) }
        assertEquals(mapOf("coins" to 2_830_000L, "gems" to 40L), flow.observe(wallet).associate { it.key to it.value })
        assertFalse(flow.isWaitingForHomeWallet())
        assertTrue(flow.instruction().contains("wierzchowców"))
    }

    @Test fun walletTimeoutAllowsTheScanToContinue() {
        val path = System.getenv("BOTYSLAW_IPAD_HOME_FIXTURE") ?: return
        val (width, height, pixels) = loadTabletScreenshot(path)
        val flow = GuidedRecordingFlow(deferInventoryCounting = true)
        flow.regions(width, height, pixels)
        repeat(2) { flow.observe(mapOf("hammers" to "8233")) }
        repeat(9) { assertTrue(flow.countersDueForManualReview().isEmpty()) }
        assertEquals(setOf("coins", "gems"), flow.countersDueForManualReview().toSet())
        flow.deferCounter("coins")
        flow.deferCounter("gems")
        assertFalse(flow.isWaitingForHomeWallet())
        assertFalse(flow.requiresManualEntry("coins"))
        assertFalse(flow.requiresManualEntry("gems"))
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
