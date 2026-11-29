package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GameNumberParser
import eu.komars.forgescanner.model.GameScreenKind
import eu.komars.forgescanner.model.GameUiGeometryDetector
import eu.komars.forgescanner.model.PixelRegion
import eu.komars.forgescanner.model.ScanSession

data class RecordingCounter(val key: String, val region: PixelRegion)
data class RecordingValue(val key: String, val value: Long, val abbreviated: Boolean, val abbreviatedSource: String? = null)

/** Read-only resource capture. The player controls game navigation; the UI reviews values before sync. */
class GuidedRecordingFlow {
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
    private var compactTabletLayout = false
    val gameScreenDetected: Boolean get() = previousScreen != GameScreenKind.UNKNOWN
    val gameScreenName: String get() = previousScreen.name.lowercase()
    private var visible = emptyList<RecordingCounter>()
    private var previous = emptyMap<String, RecordingValue>()
    private val accepted = linkedMapOf<String, RecordingValue>()
    private val manualReview = mutableSetOf<String>()
    private val suggestions = mutableMapOf<String, RecordingValue>()
    private val counterAttempts = mutableMapOf<String, Int>()

    fun canDeferCounter(key: String): Boolean =
        key in REQUIRED_COUNTERS && key !in accepted && key !in manualReview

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
        manualReview.add(key)
        reviewSkippedMountList()
        return suggestions.remove(key)
    }

    private fun resolved(key: String): Boolean = key in accepted || key in manualReview

    private var inventory: RecordingInventory? = null
    private var inventoryScreen: GameScreenKind? = null
    private var inventoryScreenFrames = 0
    private var outsideInventory = 0
    private val inventories = mutableListOf<RecordingValue>()
    private val inventoryReview = mutableSetOf<String>()
    val inventoryStatus: String? get() = inventoryKey(previousScreen)?.let { key ->
        val current = inventory?.takeIf { it.kind == previousScreen }
        when {
            key in accepted -> "$key:count_saved"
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
        get() = inventory?.takeIf { it.kind == GameScreenKind.PETS || (resolved("mount_keys") && resolved("mount_cost")) }
    val isInventorySettling: Boolean get() = guidedInventory?.isSettling == true

    fun takeInventoryResults(): List<RecordingValue> = inventories.toList().also { inventories.clear() }

    fun inventoryFieldsForManualReview(): List<String> = inventoryReview.toList()

    fun finishInventory() {
        val value = inventory?.finish()
        if (value != null) {
            inventoryReview.remove(value.key)
            accepted[value.key] = value
            inventories += value
        } else if (inventoryScreenFrames >= 2) {
            inventoryKey(inventoryScreen)?.takeIf { it !in accepted }?.let(inventoryReview::add)
        }
        inventory = null
        inventoryScreen = null
        inventoryScreenFrames = 0
        outsideInventory = 0
    }

    fun regions(width: Int, height: Int, pixels: IntArray, nowMillis: Long = 0): List<RecordingCounter> {
        val detector = GameUiGeometryDetector(width, height, pixels, allowTabletAspect = true)
        val kind = detector.screenKind()
        compactTabletLayout = detector.compactTabletLayout
        if (previousScreen != kind) previous = emptyMap()
        previousScreen = kind
        if (nowMillis > 0) {
            if (inventoryScreen != null && inventoryScreen != kind) {
                outsideInventory++
                if (outsideInventory >= 2) finishInventory()
            } else {
                outsideInventory = 0
            }
            val key = inventoryKey(kind)
            if (key != null && key !in accepted && (inventoryScreen == null || inventoryScreen == kind)) {
                inventoryScreen = kind
                inventoryScreenFrames++
                if (inventory == null) inventory = RecordingInventory.begin(kind, detector, width, height, pixels)
            }
            inventory?.takeIf { it.kind == kind }?.offer(width, height, pixels, nowMillis)
        }
        reviewSkippedMountList()
        visible = fields[kind].orEmpty().mapNotNull { field ->
            if (resolved(field.key)) null
            else {
                val region = detector.detect(field.step)?.region
                region?.let { RecordingCounter(field.key, it) }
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
        val parsed = GameNumberParser.parse(cleaned)
            ?: GameNumberParser.tokenPattern.findAll(cleaned).toList().singleOrNull()?.value?.let(GameNumberParser::parse)
            ?: return null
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
        values.values.filter { canDeferCounter(it.key) }.forEach { suggestions[it.key] = it }
        val confirmed = values.values.filter { reading ->
            val prior = previous[reading.key]
            prior != null && prior.value == reading.value && prior.abbreviated == reading.abbreviated && !resolved(reading.key)
        }
        confirmed.forEach {
            accepted[it.key] = it
            suggestions.remove(it.key)
        }
        previous = values
        reviewSkippedMountList()
        return confirmed
    }

    private fun reviewSkippedMountList() {
        if (previousScreen == GameScreenKind.SKILLS && resolved("mount_keys") && resolved("mount_cost") &&
            resolved("skill_tickets") && resolved("skill_cost_x5") && "mounts" !in accepted &&
            inventory?.kind != GameScreenKind.MOUNTS) {
            inventoryReview.add("mounts")
        }
    }

    fun instruction(): String = guidedInventory?.instruction() ?: when {
        !resolved("hammers") -> "Otwórz ekran główny gry i pokaż licznik młotków."
        !resolved("mount_keys") || !resolved("mount_cost") -> "Otwórz przyzywanie wierzchowców i pokaż klucze oraz koszt x1."
        !resolved("skill_tickets") || !resolved("skill_cost_x5") -> "Otwórz umiejętności i pokaż bilety oraz koszt x5."
        "mounts" !in accepted && "mounts" !in inventoryReview -> "Otwórz górę listy wierzchowców i powoli przewiń do końca."
        "pets" !in accepted && "pets" !in inventoryReview -> if (previousScreen == GameScreenKind.PETS) {
            "Szukam listy zwierzaków. Pokaż początek listy i zatrzymaj ekran na chwilę."
        } else {
            "Otwórz górę listy zwierzaków lub jajek i powoli przewiń do końca."
        }
        manualReview.isNotEmpty() || inventoryReview.isNotEmpty() -> "Skan zakończony. Możesz otworzyć Drzewo technologii. Zatrzymaj transmisję i uzupełnij brakujące pola w Wynikach."
        else -> "Zasoby odczytane. Opcjonalnie otwórz Drzewo technologii, następnie zatrzymaj transmisję i sprawdź wynik."
    }

    private companion object {
        const val MAX_COUNTER_ATTEMPTS = 6
        val MOUNT_MULTIPLIER = Regex("[x×]\\s*1(?![0-9])", RegexOption.IGNORE_CASE)
        val SKILL_MULTIPLIER = Regex("[x×]\\s*5(?![0-9])", RegexOption.IGNORE_CASE)
        val REQUIRED_COUNTERS = setOf("hammers", "mount_keys", "mount_cost", "skill_tickets", "skill_cost_x5")
    }
}
