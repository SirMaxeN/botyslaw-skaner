import BotyslawShared
import CoreImage
import ImageIO
import ReplayKit
import UniformTypeIdentifiers
import os

final class SampleHandler: RPBroadcastSampleHandler {
    private let queue = DispatchQueue(label: "botyslaw.analysis")
    private let frameSlot = DispatchSemaphore(value: 1)
    private lazy var imageContext = CIContext(options: [.cacheIntermediates: false])
    private let logger = Logger(subsystem: "com.sirmaxen.BotyslawSkaner", category: "broadcast")
    private var flow: GuidedRecordingFlow?
    private var gameDetectionAnnounced = false
    private var receivedVideo = false
    private var lastLoggedScreen: String?
    private var lastInventoryStatus: String?
    private var nextOcrSummary: TimeInterval = 0
    private var capture = ResourceCapture(instruction: "")
    private var nextFrame: TimeInterval = 0
    private var nextOcr: TimeInterval = 0
    private var mode = RecordingMode.resources
    private var battleReader: RecordingBattleReader?
    private var battleResult: BattleCapture?
    private var reviewCrops: [String: Data] = [:]
    private var nextListCrop: TimeInterval = 0

    override func broadcastStarted(withSetupInfo setupInfo: [String: NSObject]?) {
        queue.sync {
            mode = RecordingStore.mode()
            nextFrame = 0
            nextOcr = 0
            flow = nil
            battleReader = nil
            gameDetectionAnnounced = false
            receivedVideo = false
            lastLoggedScreen = nil
            lastInventoryStatus = nil
            nextOcrSummary = 0
            battleResult = nil
            DiagnosticEvents.broadcast.record("broadcast.started", mode.rawValue)
            logger.info("ReplayKit broadcast started.")
            reviewCrops.removeAll()
            nextListCrop = 0
            if mode != .resources {
                Notifier.shared.prompt("Przejdź do Forge Master i otwórz profil wybranej postaci.")
                return
            }
            capture = ResourceCapture(sessionID: UUID(), instruction: "Przejdź do Forge Master i otwórz ekran główny gry.")
            persist()
            promptResource(capture.instruction)
        }
    }

    override func processSampleBuffer(_ sampleBuffer: CMSampleBuffer, with sampleBufferType: RPSampleBufferType) {
        guard sampleBufferType == .video, let pixels = CMSampleBufferGetImageBuffer(sampleBuffer),
              frameSlot.wait(timeout: .now()) == .success else { return }
        let orientation = (CMGetAttachment(sampleBuffer, key: RPVideoSampleOrientationKey as CFString, attachmentModeOut: nil) as? NSNumber)?.int32Value ?? 1
        queue.async { [self] in
            defer { frameSlot.signal() }
            if !receivedVideo {
                receivedVideo = true
                logger.info("ReplayKit delivered the first video frame.")
                DiagnosticEvents.broadcast.record("broadcast.first_video")
            }
            let now = ProcessInfo.processInfo.systemUptime
            guard now >= nextFrame else { return }
            nextFrame = now + (mode == .resources ? 0.07 : 0.7)
            autoreleasepool { analyze(pixels, orientation: orientation, now: now) }
        }
    }

    override func broadcastPaused() {
        DiagnosticEvents.broadcast.record("broadcast.paused")
    }

    override func broadcastResumed() {
        DiagnosticEvents.broadcast.record("broadcast.resumed")
    }

    override func broadcastFinished() {
        queue.sync {
            logger.info("ReplayKit broadcast finished.")
            DiagnosticEvents.broadcast.record("broadcast.finished", receivedVideo ? "video_received" : "no_video")
            guard mode == .resources else { return }
            if let flow {
                flow.finishInventory()
                apply(flow.takeInventoryResults(), flow: flow, notify: false)
            }
            capture.active = false
            capture.reviewCrops = reviewCrops
            persist()
        }
    }

    private func analyze(_ pixels: CVPixelBuffer, orientation: Int32, now: TimeInterval) {
        let image = CIImage(cvPixelBuffer: pixels).oriented(forExifOrientation: orientation)
        let extent = image.extent
        guard extent.width > 0, extent.height >= extent.width else { return }
        if mode != .resources {
            analyzeBattle(image)
            return
        }
        let scale = 360 / extent.width
        let small = image.transformed(by: CGAffineTransform(translationX: -extent.minX, y: -extent.minY))
            .transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        guard let bitmap = imageContext.createCGImage(small, from: small.extent.integral) else { return }
        let width = bitmap.width
        let height = bitmap.height
        let argb = KotlinIntArray(size: Int32(width * height))
        var bytes = [UInt8](repeating: 0, count: width * height * 4)
        let rendered = bytes.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                                          bytesPerRow: width * 4, space: CGColorSpaceCreateDeviceRGB(),
                                          bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue) else { return false }
            context.draw(bitmap, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
            return true
        }
        guard rendered else { return }
        for index in 0..<(width * height) {
            let offset = index * 4
            let rgb = Int32(bytes[offset]) << 16 | Int32(bytes[offset + 1]) << 8 | Int32(bytes[offset + 2])
            argb.set(index: Int32(index), value: rgb | Int32(bitPattern: 0xff000000))
        }
        let flow = self.flow ?? GuidedRecordingFlow()
        self.flow = flow
        let proposals = flow.regions(width: Int32(width), height: Int32(height), pixels: argb, nowMillis: Int64(now * 1000))
        let inventories = flow.takeInventoryResults()
        if flow.gameScreenDetected && lastLoggedScreen != flow.gameScreenName {
            lastLoggedScreen = flow.gameScreenName
            nextOcrSummary = 0
            DiagnosticEvents.broadcast.record("scan.game_screen", flow.gameScreenName)
        }
        let inventoryStatus = flow.inventoryStatus
        if inventoryStatus != lastInventoryStatus {
            lastInventoryStatus = inventoryStatus
            if let inventoryStatus { DiagnosticEvents.broadcast.record("scan.inventory_status", inventoryStatus) }
        }
        if !gameDetectionAnnounced {
            guard flow.gameScreenDetected else { return }
            gameDetectionAnnounced = true
            DiagnosticEvents.broadcast.record("scan.game_detected")
            capture.instruction = "Wykryto Forge Master. Zaczekaj, sprawdzam ekran."
            capture.updatedAt = Date()
            persist()
            promptResource(capture.instruction)
            return
        }
        for review in flow.reviewRegions {
            let isList = review.key == "mounts" || review.key == "pets"
            if isList {
                guard reviewCrops[review.key] == nil ||
                    (capture.values[review.key] == nil && now >= nextListCrop) ||
                    inventories.contains(where: { $0.key == review.key })
                else { continue }
            } else {
                guard now >= nextOcr, reviewCrops[review.key] == nil else { continue }
            }
            let region = normalizedRegion(review.region, width: width, height: height)
            if let crop = counterImage(from: image, region: region, enlarge: false),
               let data = Self.reviewCrop(from: crop) {
                reviewCrops[review.key] = data
                if isList { nextListCrop = now + 0.75 }
            }
        }
        guard now >= nextOcr, !proposals.isEmpty || flow.hasPendingRequiredCounters() else {
            apply(inventories, flow: flow)
            return
        }
        nextOcr = now + 0.5
        let regions = Dictionary(uniqueKeysWithValues: proposals.map { counter in
            (counter.key, normalizedRegion(counter.region, width: width, height: height))
        }.filter { $0.1.width > 0 && $0.1.height > 0 && CGRect(x: 0, y: 0, width: 1, height: 1).contains($0.1) })
        let traceOcr = now >= nextOcrSummary
        if traceOcr {
            nextOcrSummary = now + 4
            DiagnosticEvents.broadcast.record("scan.ocr_begin", regions.keys.sorted().joined(separator: ","))
        }
        var readings: [String: String] = [:]
        for key in regions.keys.sorted() {
            guard let region = regions[key] else { continue }
            autoreleasepool {
                if traceOcr { DiagnosticEvents.broadcast.record("scan.ocr_crop_begin", key) }
                let required = flow.canDeferCounter(key: key)
                guard let crop = counterImage(from: image, region: region, enlarge: required) else {
                    if traceOcr { DiagnosticEvents.broadcast.record("scan.ocr_crop_failed", key) }
                    return
                }
                if traceOcr { DiagnosticEvents.broadcast.record("scan.ocr_request_begin", key) }
                let text: String?
                do {
                    text = try VisionOcr.recognizeCounterInBroadcast(crop)
                    if traceOcr {
                        DiagnosticEvents.broadcast.record("scan.ocr_request_finished", key)
                        DiagnosticEvents.broadcast.record(text == nil ? "scan.ocr_empty" : "scan.ocr_text_found", key)
                    }
                } catch {
                    DiagnosticEvents.broadcast.record("scan.ocr_request_failed", key)
                    text = nil
                }
                if let text { readings[key] = text }
                let usefulReading = text.map { flow.isCounterReadingUsable(key: key, text: $0) } ?? false
                if traceOcr && text != nil && !usefulReading {
                    DiagnosticEvents.broadcast.record("scan.ocr_text_unusable", key)
                }
                if reviewCrops[key] == nil || usefulReading {
                    if let data = Self.reviewCrop(from: crop) { reviewCrops[key] = data }
                }
            }
        }
        if traceOcr {
            DiagnosticEvents.broadcast.record("scan.ocr", "regions=\(regions.count), readings=\(readings.count)")
        }
        let confirmed = inventories + flow.observe(textByCounter: readings)
        let deferred = deferUnreadCounters(flow: flow, detectedRegions: Set(regions.keys))
        apply(confirmed, flow: flow)
        if deferred {
            capture.updatedAt = Date()
            persist()
        }
    }

    private func deferUnreadCounters(flow: GuidedRecordingFlow, detectedRegions: Set<String>) -> Bool {
        var deferred = false
        for key in flow.countersDueForManualReview() {
            var fields = capture.manualFields ?? []
            fields.insert(key)
            capture.manualFields = fields
            if let suggestion = flow.deferCounter(key: key) {
                var suggestions = capture.suggestedValues ?? [:]
                suggestions[key] = suggestion.value
                capture.suggestedValues = suggestions
            }
            if !detectedRegions.contains(key) {
                DiagnosticEvents.broadcast.record("scan.counter_region_missing", key)
            }
            DiagnosticEvents.broadcast.record("scan.counter_manual_review", key)
            deferred = true
        }
        return deferred
    }

    private func normalizedRegion(_ box: PixelRegion, width: Int, height: Int) -> CGRect {
        CGRect(x: CGFloat(box.left) / CGFloat(width), y: 1 - CGFloat(box.bottom) / CGFloat(height),
               width: CGFloat(box.right - box.left) / CGFloat(width),
               height: CGFloat(box.bottom - box.top) / CGFloat(height))
    }

    private func counterImage(from image: CIImage, region: CGRect, enlarge: Bool) -> CGImage? {
        let extent = image.extent
        let rect = CGRect(x: extent.minX + region.minX * extent.width,
                          y: extent.minY + region.minY * extent.height,
                          width: region.width * extent.width,
                          height: region.height * extent.height).integral.intersection(extent)
        guard !rect.isNull, !rect.isEmpty else { return nil }
        let scale = min(enlarge ? 3 : 1, 400 / rect.width, 192 / rect.height)
        let crop = image.cropped(to: rect)
            .transformed(by: CGAffineTransform(translationX: -rect.minX, y: -rect.minY))
            .transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        return imageContext.createCGImage(crop, from: crop.extent.integral)
    }

    private static func reviewCrop(from crop: CGImage) -> Data? {
        let data = NSMutableData()
        guard let output = CGImageDestinationCreateWithData(data as CFMutableData, UTType.jpeg.identifier as CFString, 1, nil) else { return nil }
        CGImageDestinationAddImage(output, crop, [kCGImageDestinationLossyCompressionQuality: 0.8] as CFDictionary)
        return CGImageDestinationFinalize(output) ? data as Data : nil
    }

    private func analyzeBattle(_ image: CIImage) {
        let reader = battleReader ?? RecordingBattleReader()
        battleReader = reader
        let scale = min(1, 960 / image.extent.width)
        let scaled = image.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        guard let bitmap = imageContext.createCGImage(scaled, from: scaled.extent.integral),
              let text = try? VisionOcr.recognize(bitmap, regions: ["profile": CGRect(x: 0, y: 0, width: 1, height: 1)])["profile"],
              let stats = reader.observe(text: text) else { return }
        let bonuses = stats.bonuses.mapValues { $0.doubleValue }
        let caps = stats.caps.mapValues { $0.doubleValue }
        guard battleResult?.damage != stats.damage || battleResult?.health != stats.health ||
              battleResult?.bonuses != bonuses || battleResult?.caps != caps else { return }
        let next = BattleCapture(damage: stats.damage, health: stats.health, bonuses: bonuses, caps: caps, updatedAt: Date())
        do {
            try RecordingStore.saveBattle(next, mode: mode)
            if battleResult == nil {
                DiagnosticEvents.broadcast.record("battle.profile_detected", mode.rawValue)
                Notifier.shared.prompt("Wykryto profil w Forge Master. Przewiń bonusy do końca i zatrzymaj transmisję.")
            }
            DiagnosticEvents.broadcast.record("battle.profile_updated", mode.rawValue)
            battleResult = next
        } catch {
            logger.error("Nie udało się zapisać odczytu profilu w App Group.")
            DiagnosticEvents.broadcast.record("battle.persist_failed", mode.rawValue)
        }
    }

    private func apply(_ confirmed: [RecordingValue], flow: GuidedRecordingFlow, notify: Bool = true) {
        let instruction = flow.instruction()
        let fields = capture.manualFields ?? []
        var updatedFields = fields
        for key in ["mounts", "pets"] { updatedFields.remove(key) }
        updatedFields.formUnion(flow.inventoryFieldsForManualReview())
        guard !confirmed.isEmpty || capture.instruction != instruction || updatedFields != fields else { return }
        if updatedFields != fields {
            capture.manualFields = updatedFields
            for key in updatedFields.subtracting(fields).sorted() {
                DiagnosticEvents.broadcast.record("scan.inventory_manual_review", key)
            }
        }
        if !confirmed.isEmpty {
            DiagnosticEvents.broadcast.record("scan.fields_confirmed", confirmed.map(\.key).sorted().joined(separator: ","))
        }
        for reading in confirmed {
            capture.values[reading.key] = reading.value
            if reading.abbreviated {
                capture.abbreviated.insert(reading.key)
            } else {
                capture.abbreviated.remove(reading.key)
            }
            if let source = reading.abbreviatedSource {
                var sources = capture.abbreviatedSources ?? [:]
                sources[reading.key] = source
                capture.abbreviatedSources = sources
            } else {
                capture.abbreviatedSources?.removeValue(forKey: reading.key)
            }
        }
        let changed = capture.instruction != instruction
        capture.instruction = instruction
        capture.updatedAt = Date()
        persist()
        if changed { DiagnosticEvents.broadcast.record("scan.instruction_changed", flow.gameScreenName) }
        if notify && changed { promptResource(instruction) }
    }

    private func promptResource(_ instruction: String) {
        // ReplayKit can include transient banners in the next frames.
        nextOcr = max(nextOcr, ProcessInfo.processInfo.systemUptime + 5)
        Notifier.shared.prompt(instruction)
    }

    private func persist() {
        capture.reviewCrops = reviewCrops
        do { try RecordingStore.save(capture) }
        catch {
            logger.error("Nie udało się zapisać wyniku w App Group.")
            DiagnosticEvents.broadcast.record("scan.persist_failed", mode.rawValue)
        }
    }
}
