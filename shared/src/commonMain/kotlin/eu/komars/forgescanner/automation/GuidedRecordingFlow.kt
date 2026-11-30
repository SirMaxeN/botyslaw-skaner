package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GameNumberParser
import eu.komars.forgescanner.model.GameScreenKind
import eu.komars.forgescanner.model.GameUiGeometryDetector
import eu.komars.forgescanner.model.PixelRegion
import eu.komars.forgescanner.model.ScanSession

data class RecordingCounter(val key: String, val region: PixelRegion)
data class RecordingValue(val key: String, val value: Long, val abbreviated: Boolean, val abbreviatedSource: String? = null)

/** Read-only resource capture. The player controls game navigation; the UI reviews values before sync. */
class GuidedRecordingFlow(private val deferInventoryCounting: Boolean = false) {
    private data class Field(val key: String, val step: AutoScanStep)

    private val fields = mapOf(
        GameScreenKind.HOME to listOf(
            Field("hammers", AutoScanStep.HAMMERS), Field("coins", AutoScanStep.COINS), Field("gems", AutoScanStep.GEMS)
        ),
        GameScreenKind.MOUNTS to listOf(Field("mount_keys", AutoScanStep.MOUNT_KEYS), Field("mount_cost", AutoScanStep.MOUNT_COST)),
        GameScreenKind.SKILLS to listOf(Field("skill_tickets", AutoScanStep.SKILL_TICKETS), Field("skill_cost_x5", AutoScanStep.SKILL_COST)),
        GameScreenKind.PETS to listOf(Field("shells", AutoScanStep.SHELLS)),
        GameScreenKind.TECHNOLOGY to listOf(Field("red_vials", AutoScanStep.RED_VIALS), Field("green_vials", AutoScanStep.GREEN_VIALS))
    )
    private var previousScreen = GameScreenKind.UNKNOWN
    private var lastKnownScreen = GameScreenKind.UNKNOWN
    private var compactTabletLayout = false
    val gameScreenDetected: Boolean get() = previousScreen != GameScreenKind.UNKNOWN
    val gameScreenName: String get() = previousScreen.name.lowercase()
    private var visible = emptyList<RecordingCounter>()
    var reviewRegions = emptyList<RecordingCounter>()
        private set
    private var previous = emptyMap<String, RecordingValue>()
    private val consecutiveMatches = mutableMapOf<String, Int>()
    private val deferredOnScreen = mutableSetOf<String>()
    private val accepted = linkedMapOf<String, RecordingValue>()
    private val manualReview = mutableSetOf<String>()
    private val suggestions = mutableMapOf<String, MutableMap<RecordingValue, Int>>()
    private val counterAttempts = mutableMapOf<String, Int>()
    private val reviewedHomeWallet = mutableSetOf<String>()

    fun canDeferCounter(key: String): Boolean =
        (key in REQUIRED_COUNTERS || key in TECHNOLOGY_COUNTERS || (deferInventoryCounting && key in HOME_WALLET)) && key !in accepted && key !in deferredOnScreen

    private fun pendingRequiredCounters(): List<String> =
        fields[previousScreen].orEmpty().map { it.key }.filter(::canDeferCounter)

    fun hasPendingRequiredCounters(): Boolean = pendingRequiredCounters().isNotEmpty()

    fun countersDueForManualReview(): List<String> = pendingRequiredCounters().filter { key ->
        val attempts = (counterAttempts[key] ?: 0) + 1
        counterAttempts[key] = attempts
        attempts >= MAX_COUNTER_ATTEMPTS
    }

    fun deferCounter(key: String): RecordingValue? {
        if (!canDeferCounter(key)) return null
        deferredOnScreen.add(key)
        if (key in HOME_WALLET) reviewedHomeWallet.add(key)
        if (key in REQUIRED_COUNTERS) manualReview.add(key)
        reviewSkippedMountList()
        return counterSuggestions(key).firstOrNull()
    }

    fun counterSuggestions(key: String): List<RecordingValue> =
        suggestions[key].orEmpty().entries.sortedByDescending { it.value }
            .map { it.key }.distinctBy { it.value }.take(3)

    fun isWaitingForHomeWallet(): Boolean =
        deferInventoryCounting && previousScreen == GameScreenKind.HOME && resolved("hammers") &&
            HOME_WALLET.any { it !in accepted && it !in reviewedHomeWallet }

    private fun resolved(key: String): Boolean = key in accepted || key in manualReview

    private var inventory: RecordingInventory? = null
    private var inventoryScreen: GameScreenKind? = null
    private var inventoryScreenFrames = 0
    private var inventoryScreenSince = 0L
    private var inventoryReviewThisVisit = false
    private var outsideInventory = 0
    private val inventories = mutableListOf<RecordingValue>()
    private val inventoryDiagnostics = mutableListOf<String>()
    private var technologyFinished = false
    private val recordedInventories = mutableSetOf<String>()
    private val inventoryReview = mutableSetOf<String>()
    val inventoryStatus: String? get() = inventoryKey(previousScreen)?.let { key ->
        val current = inventory?.takeIf { it.kind == previousScreen }
        when {
            key in accepted -> "$key:count_saved"
            key in recordedInventories -> "$key:clip_recorded"
            current != null -> "$key:${current.status}"
            key in inventoryReview -> "$key:manual_review"
            else -> "$key:locating_list"
        }
    }

    private fun inventoryKey(kind: GameScreenKind?): String? = when (kind) {
        GameScreenKind.MOUNTS -> "mounts"
        GameScreenKind.PETS -> "pets"
        else -> null
    }
    private val guidedInventory: RecordingInventory?
        get() = inventory?.takeIf { it.kind == GameScreenKind.PETS || mountCountersResolved() }

    private fun mountCountersResolved(): Boolean = resolved("mount_keys") && resolved("mount_cost")

    fun inventorySamplingRegion(): PixelRegion? =
        inventory?.takeIf { it.kind == previousScreen && !it.endVisible }?.region

    fun inventoryClip(): RecordingInventoryClip? = inventory?.takeIf { it.kind == previousScreen }?.let {
        RecordingInventoryClip(it.key, it.region.width, it.region.height, it.pitch)
    }

    fun needsInventoryEndCheck(nowMillis: Long): Boolean =
        inventory?.needsEndCheck(nowMillis) == true

    fun offerInventoryPixels(pixels: ByteArray, nowMillis: Long) {
        val current = inventory ?: return
        if (pixels.size != current.region.width * current.region.height) return
        current.offerCrop(pixels, nowMillis)
    }

    fun takeInventoryResults(): List<RecordingValue> = inventories.toList().also { inventories.clear() }

    fun inventoryFieldsForManualReview(): List<String> = inventoryReview.toList()

    fun takeInventoryDiagnostics(): List<String> =
        inventoryDiagnostics.toList().also { inventoryDiagnostics.clear() }

    fun requiresManualEntry(key: String): Boolean = key in REQUIRED_COUNTERS

    private fun finishCurrentInventory(): RecordingValue? {
        val current = inventory ?: return null
        if (deferInventoryCounting) {
            recordedInventories.add(current.key)
            return null
        }
        val value = current.finish()
        current.diagnostic?.let(inventoryDiagnostics::add)
        return value
    }

    fun finishInventory() {
        val value = finishCurrentInventory()
        if (value != null) {
            saveInventoryValue(value)
        } else if (inventoryScreenFrames >= 2) {
            inventoryKey(inventoryScreen)?.takeIf { it !in accepted && it !in recordedInventories }?.let(inventoryReview::add)
        }
        inventory = null
        inventoryScreen = null
        inventoryScreenFrames = 0
        inventoryScreenSince = 0
        inventoryReviewThisVisit = false
        outsideInventory = 0
    }

    fun regions(width: Int, height: Int, pixels: IntArray, nowMillis: Long = 0): List<RecordingCounter> {
        val detector = GameUiGeometryDetector(width, height, pixels, allowTabletAspect = true)
        val kind = detector.screenKind()
        compactTabletLayout = detector.compactTabletLayout
        if (kind != GameScreenKind.UNKNOWN && lastKnownScreen != kind) {
            previous = emptyMap()
            consecutiveMatches.clear()
            counterAttempts.clear()
            deferredOnScreen.clear()
            lastKnownScreen = kind
        }
        previousScreen = kind
        if (nowMillis > 0) {
            if (inventoryScreen != null && inventoryScreen != kind && kind != GameScreenKind.UNKNOWN) {
                outsideInventory++
                if (outsideInventory >= 2) finishInventory()
            } else {
                outsideInventory = 0
            }
            val key = inventoryKey(kind)
            if (key != null && key !in accepted && key !in recordedInventories && (inventoryScreen == null || inventoryScreen == kind)) {
                if (inventoryScreen == null) inventoryScreenSince = nowMillis
                inventoryScreen = kind
                inventoryScreenFrames++
                if (inventory == null && !inventoryReviewThisVisit) {
                    inventory = RecordingInventory.begin(kind, detector, width, height, pixels, !deferInventoryCounting)
                }
            }
            if (!deferInventoryCounting) inventory?.takeIf { it.kind == kind }?.offer(width, height, pixels, nowMillis)
            if (key != null && inventoryScreen == kind && !inventoryReviewThisVisit &&
                (kind != GameScreenKind.MOUNTS || mountCountersResolved())) {
                finishListIfReady(key, nowMillis)
            }
        }
        reviewSkippedMountList()
        visible = fields[kind].orEmpty().mapNotNull { field ->
            if (field.key in accepted || field.key in deferredOnScreen) null
            else {
                val region = detector.detect(field.step)?.region
                region?.let { RecordingCounter(field.key, it) }
            }
        }
        reviewRegions = buildList {
            for (field in fields[kind].orEmpty()) {
                if (field.key !in accepted && visible.none { it.key == field.key }) {
                    detector.reviewRegion(field.step)?.let { add(RecordingCounter(field.key, it)) }
                }
            }
            val step = when (kind) {
                GameScreenKind.MOUNTS -> AutoScanStep.MOUNT_LIST
                GameScreenKind.PETS -> AutoScanStep.PET_LIST
                else -> null
            }
            val listKey = inventoryKey(kind)
            if (step != null && listKey != null) {
                detector.reviewRegion(step)?.let { add(RecordingCounter(listKey, it)) }
            }
        }
        return visible
    }

    fun isCounterReadingUsable(key: String, text: String): Boolean = parseCounter(key, text) != null

    private fun parseCounter(key: String, raw: String): RecordingValue? {
        val multiplier = when (key) {
            "mount_cost" -> MOUNT_MULTIPLIER
            "skill_cost_x5" -> SKILL_MULTIPLIER
            else -> null
        }
        if (compactTabletLayout && multiplier != null && !multiplier.containsMatchIn(raw)) return null
        val cleaned = GameNumberParser.cleanSuffixes(multiplier?.replace(raw, "") ?: raw)
        val direct = GameNumberParser.parse(cleaned)
        val parsed = direct ?: if (key in STRICT_COUNTERS) {
            return null
        } else {
            GameNumberParser.tokenPattern.findAll(cleaned).toList().singleOrNull()?.value?.let(GameNumberParser::parse)
                ?: return null
        }
        val amount = parsed.wholeValueOrNull()?.takeIf { it <= ScanSession.MAX_VALUE } ?: return null
        if (key.endsWith("_cost") || key == "skill_cost_x5") {
            if (amount == 0L || parsed.abbreviated) return null
        }
        return RecordingValue(key, amount, parsed.abbreviated, parsed.source.takeIf { parsed.abbreviated })
    }

    fun observe(textByCounter: Map<String, String>): List<RecordingValue> {
        val values = visible.mapNotNull { counter ->
            textByCounter[counter.key]?.let { parseCounter(counter.key, it) }
        }.associateBy { it.key }
        values.values.filter { canDeferCounter(it.key) }.forEach { reading ->
            val votes = suggestions.getOrPut(reading.key) { linkedMapOf() }
            votes[reading] = (votes[reading] ?: 0) + 1
        }
        consecutiveMatches.keys.retainAll(values.keys)
        val confirmed = values.values.filter { reading ->
            val prior = previous[reading.key]
            val matches = if (prior?.value == reading.value && prior.abbreviated == reading.abbreviated) {
                (consecutiveMatches[reading.key] ?: 1) + 1
            } else 1
            consecutiveMatches[reading.key] = matches
            val requiredMatches = if (reading.key in STRICT_COUNTERS) 3 else 2
            matches >= requiredMatches && reading.key !in accepted
        }
        confirmed.forEach {
            accepted[it.key] = it
            manualReview.remove(it.key)
            suggestions.remove(it.key)
        }
        previous = values
        reviewSkippedMountList()
        return confirmed
    }

    private fun saveInventoryValue(value: RecordingValue) {
        inventoryReview.remove(value.key)
        accepted[value.key] = value
        inventories += value
    }

    private fun finishListIfReady(key: String, nowMillis: Long) {
        if (inventory?.endVisible == true) {
            val value = finishCurrentInventory()
            if (value != null) {
                saveInventoryValue(value)
            } else if (key !in recordedInventories) {
                inventoryReview.add(key)
                inventoryReviewThisVisit = true
            }
            inventory = null
        } else if (inventory == null && key !in accepted && key !in recordedInventories && nowMillis - inventoryScreenSince >= INVENTORY_LAYOUT_TIMEOUT_MILLIS) {
            inventoryReview.add(key)
            inventoryReviewThisVisit = true
        }
    }

    private fun reviewSkippedMountList() {
        if (previousScreen == GameScreenKind.SKILLS && mountCountersResolved() &&
            resolved("skill_tickets") && resolved("skill_cost_x5") && "mounts" !in accepted && "mounts" !in recordedInventories &&
            inventory?.kind != GameScreenKind.MOUNTS) {
            inventoryReview.add("mounts")
        }
    }

    fun instruction(): String {
        val listsResolved = listOf("mounts", "pets").all { it in accepted || it in inventoryReview || it in recordedInventories }
        if (listsResolved && REQUIRED_COUNTERS.all(::resolved) &&
            previousScreen == GameScreenKind.TECHNOLOGY &&
            TECHNOLOGY_COUNTERS.all { it in accepted || it in deferredOnScreen }) {
            technologyFinished = true
        }
        return guidedInventory?.instruction() ?: when {
            !resolved("hammers") -> "Otwórz ekran główny gry i pokaż licznik młotków."
            isWaitingForHomeWallet() -> "Zostań na ekranie głównym. Sprawdzam monety i diamenty."
            !mountCountersResolved() -> "Otwórz przyzywanie wierzchowców i pokaż klucze oraz koszt x1."
            previousScreen == GameScreenKind.MOUNTS && ("mounts" in accepted || "mounts" in recordedInventories) ->
                "Koniec listy wierzchowców. Zamknij ją i otwórz umiejętności."
            previousScreen == GameScreenKind.MOUNTS && inventoryReviewThisVisit ->
                "Zamknij listę i otwórz umiejętności."
            !resolved("skill_tickets") || !resolved("skill_cost_x5") -> "Otwórz umiejętności i pokaż bilety oraz koszt x5."
            "mounts" !in accepted && "mounts" !in inventoryReview && "mounts" !in recordedInventories -> "Otwórz górę listy wierzchowców i powoli przewiń do końca."
            "pets" !in accepted && "pets" !in inventoryReview && "pets" !in recordedInventories -> "Otwórz górę listy zwierzaków lub jajek."
            technologyFinished -> "To już wszystko. Stuknij to powiadomienie, żeby wrócić do Botysława, i zakończ transmisję."
            else -> "Otwórz Drzewo technologii."
        }
    }

    private companion object {
        const val MAX_COUNTER_ATTEMPTS = 10
        val STRICT_COUNTERS = setOf("coins", "gems", "skill_tickets", "mount_keys")
        val HOME_WALLET = setOf("coins", "gems")
        val TECHNOLOGY_COUNTERS = setOf("red_vials", "green_vials")
        const val INVENTORY_LAYOUT_TIMEOUT_MILLIS = 8_000L
        val MOUNT_MULTIPLIER = Regex("[x×]\\s*1(?![0-9])", RegexOption.IGNORE_CASE)
        val SKILL_MULTIPLIER = Regex("[x×]\\s*5(?![0-9])", RegexOption.IGNORE_CASE)
        val REQUIRED_COUNTERS = setOf("hammers", "mount_keys", "mount_cost", "skill_tickets", "skill_cost_x5")
    }
}
