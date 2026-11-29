import BotyslawShared
import CoreImage
import ImageIO
import ReplayKit
import UniformTypeIdentifiers
import os

final class SampleHandler: RPBroadcastSampleHandler {
    private let queue = DispatchQueue(label: "botyslaw.analysis")
    private let ocrQueue = DispatchQueue(label: "botyslaw.resource-ocr", qos: .userInitiated)
    private var ocrToken: UUID?
    private var screenRevision = 0
    private var ocrPass = 0
    private var currentScreen: String?
    private var nextScreenCheck: TimeInterval = 0
    private var costDigits: CostDigitMemory?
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
    private var inventoryWriters: [String: InventoryClipWriter] = [:]
    private var nextListCrop: TimeInterval = 0
    private let videoCadence = BroadcastVideoCadence()

    override func broadcastStarted(withSetupInfo setupInfo: [String: NSObject]?) {
        queue.sync {
            mode = RecordingStore.mode()
            nextFrame = 0
            nextOcr = 0
            ocrToken = nil
            screenRevision = 0
            ocrPass = 0
            currentScreen = nil
            nextScreenCheck = 0
            costDigits = mode == .resources ? CostDigitMemory() : nil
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
            videoCadence.begin()
            inventoryWriters.removeAll()
            if mode != .resources {
                Notifier.shared.prompt("Przejdź do Forge Master i otwórz profil wybranej postaci.")
                return
            }
            capture = ResourceCapture(sessionID: UUID(), instruction: "Przejdź do Forge Master i otwórz ekran główny gry.")
            if let id = capture.sessionID { RecordingStore.removePreviousInventoryClips(keeping: id) }
            persist()
            promptResource(capture.instruction)
        }
    }

    override func processSampleBuffer(_ sampleBuffer: CMSampleBuffer, with sampleBufferType: RPSampleBufferType) {
        guard sampleBufferType == .video, let pixels = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        let presentationTime = CMSampleBufferGetPresentationTimeStamp(sampleBuffer).seconds
        let acquired = frameSlot.wait(timeout: .now()) == .success
        videoCadence.observe(presentationTime, acquired: acquired)
        guard acquired else { return }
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
            let recordingInventory = flow?.inventorySamplingRegion() != nil
            if ocrToken != nil && !recordingInventory { return }
            let analysisInterval = mode == .resources ? 0.35 : 0.7
            nextFrame = now + (recordingInventory ? 0.015 : analysisInterval)
            autoreleasepool { analyze(pixels, orientation: orientation, now: now,
                                        frameMillis: Int64((presentationTime.isFinite ? presentationTime : now) * 1000)) }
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
            DiagnosticEvents.broadcast.record("scan.inventory_source_cadence", videoCadence.summary())
            if let flow {
                flow.finishInventory()
                logInventoryDiagnostics(flow)
                apply(flow.takeInventoryResults(), flow: flow, notify: false)
            }
            ocrToken = nil
            for (key, writer) in inventoryWriters {
                writer.close()
                DiagnosticEvents.broadcast.record("scan.inventory_clip_saved", "\(key):frames=\(writer.frames),largestGap=\(writer.largestGap)")
                if writer.frames == 0 { capture.inventoryClips?.removeValue(forKey: key) }
            }
            inventoryWriters.removeAll()
            capture.active = false
            capture.reviewCrops = reviewCrops
            persist()
        }
    }

    private func analyze(_ pixels: CVPixelBuffer, orientation: Int32, now: TimeInterval, frameMillis: Int64) {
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
        let bounds = small.extent.integral
        if let flow, now < nextScreenCheck, let region = flow.inventorySamplingRegion(),
           sampleInventory(small, bounds: bounds, region: region, flow: flow, now: now, frameMillis: frameMillis) {
            return
        }
        nextScreenCheck = now + (flow?.inventorySamplingRegion() != nil ? 0.60 : 0.25)
        guard let bitmap = imageContext.createCGImage(small, from: bounds) else { return }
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
        let flow = self.flow ?? GuidedRecordingFlow(deferInventoryCounting: true)
        self.flow = flow
        let proposals = flow.regions(width: Int32(width), height: Int32(height), pixels: argb, nowMillis: Int64(now * 1000))
        if let region = flow.inventorySamplingRegion() {
            _ = sampleInventory(small, bounds: bounds, region: region, flow: flow, now: now, frameMillis: frameMillis)
        }
        videoCadence.track(key: flow.inventorySamplingRegion() != nil ? flow.inventoryClip()?.key : nil)
        logInventoryDiagnostics(flow)
        let inventories = flow.takeInventoryResults()
        if currentScreen != flow.gameScreenName {
            currentScreen = flow.gameScreenName
            screenRevision += 1
        }
        if flow.gameScreenDetected && lastLoggedScreen != flow.gameScreenName {
            lastLoggedScreen = flow.gameScreenName
            nextOcrSummary = 0
            DiagnosticEvents.broadcast.record("scan.game_screen", flow.gameScreenName)
        }
        let inventoryStatus = flow.inventoryStatus
        let listJustRecorded = inventoryStatus != lastInventoryStatus &&
            inventoryStatus?.hasSuffix(":clip_recorded") == true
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
                    (listJustRecorded && inventoryStatus?.hasPrefix(review.key + ":") == true) ||
                    inventories.contains(where: { $0.key == review.key })
                else { continue }
            } else {
                guard review.key != "coins", review.key != "gems",
                      now >= nextOcr, reviewCrops[review.key] == nil else { continue }
            }
            let region = normalizedRegion(review.region, width: width, height: height)
            if let crop = counterImage(from: image, region: region, enlarge: false),
               let data = Self.reviewCrop(from: crop) {
                reviewCrops[review.key] = data
                if isList { nextListCrop = now + 2 }
            }
        }
        apply(inventories, flow: flow)
        guard ocrToken == nil, now >= nextOcr, !proposals.isEmpty || flow.hasPendingRequiredCounters() else { return }

        nextOcr = now + 0.5
        ocrPass += 1
        let enlarge = ocrPass.isMultiple(of: 2)
        let traceOcr = now >= nextOcrSummary
        if traceOcr { nextOcrSummary = now + 4 }
        let work = proposals.compactMap { proposal -> (key: String, crop: CGImage)? in
            let region = normalizedRegion(proposal.region, width: width, height: height)
            guard let crop = counterImage(from: image, region: region, enlarge: enlarge) else { return nil }
            return (proposal.key, crop)
        }
        if traceOcr {
            DiagnosticEvents.broadcast.record("scan.ocr_begin", work.map { $0.key }.sorted().joined(separator: ","))
        }
        let token = UUID()
        let revision = screenRevision
        ocrToken = token
        let digitMemory = costDigits
        ocrQueue.async { [self] in
            let readings = work.map { item -> (key: String, text: String?) in
                autoreleasepool {
                    if traceOcr { DiagnosticEvents.broadcast.record("scan.ocr_request_begin", item.key) }
                    do {
                        let usesTemplates = item.key == "hammers" || item.key == "mount_keys" || item.key == "mount_cost" || item.key == "skill_cost_x5"
                        let shape = usesTemplates ? digitMemory?.recognize(item.crop, key: item.key) : nil
                        let text: String?
                        if item.key == "hammers" {
                            // Keep Apple's recognizer out of the hammer step; the normal retry path preserves the crop.
                            text = shape
                        } else {
                            let digits = item.key == "mount_keys" ? Self.mountKeyDigits(item.crop) : item.crop
                            text = try shape ?? digits.flatMap { try VisionOcr.recognizeCounterInBroadcast($0) }
                        }
                        if traceOcr {
                            DiagnosticEvents.broadcast.record("scan.ocr_request_finished", item.key)
                            DiagnosticEvents.broadcast.record(text == nil ? "scan.ocr_empty" : "scan.ocr_text_found", item.key)
                        }
                        return (item.key, text)
                    } catch {
                        DiagnosticEvents.broadcast.record("scan.ocr_request_failed", item.key)
                        return (item.key, nil)
                    }
                }
            }
            queue.async { [self] in
                guard ocrToken == token else { return }
                ocrToken = nil
                guard screenRevision == revision, let flow = self.flow else { return }
                var textByCounter: [String: String] = [:]
                for (item, reading) in zip(work, readings) {
                    let useful = reading.text.map { flow.isCounterReadingUsable(key: item.key, text: $0) } ?? false
                    if let text = reading.text {
                        if useful { textByCounter[item.key] = text }
                        else if traceOcr { DiagnosticEvents.broadcast.record("scan.ocr_text_unusable", item.key) }
                    }
                    if reviewCrops[item.key] == nil || useful {
                        if let crop = Self.reviewCrop(from: item.crop) { reviewCrops[item.key] = crop }
                    }
                }
                let confirmed = flow.observe(textByCounter: textByCounter)
                let deferred = deferUnreadCounters(flow: flow, detectedRegions: Set(work.map { $0.key }))
                apply(confirmed, flow: flow)
                if deferred {
                    capture.updatedAt = Date()
                    persist()
                }
            }
        }
    }

    private func sampleInventory(_ image: CIImage, bounds: CGRect, region: PixelRegion,
                                 flow: GuidedRecordingFlow, now: TimeInterval, frameMillis: Int64) -> Bool {
        let width = Int(region.right - region.left)
        let height = Int(region.bottom - region.top)
        guard width > 0, height > 0, width <= Int(bounds.width), height <= Int(bounds.height) else { return false }
        let rect = CGRect(x: bounds.minX + CGFloat(region.left), y: bounds.maxY - CGFloat(region.bottom),
                          width: CGFloat(width), height: CGFloat(height))
        guard bounds.contains(rect), let bitmap = imageContext.createCGImage(image, from: rect) else { return false }
        var grayscale = Data(count: width * height)
        let rendered = grayscale.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                                          bytesPerRow: width, space: CGColorSpaceCreateDeviceGray(),
                                          bitmapInfo: CGImageAlphaInfo.none.rawValue)
            else { return false }
            context.draw(bitmap, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
            return true
        }
        guard rendered else { return false }
        if let clip = flow.inventoryClip(), let id = capture.sessionID {
            if inventoryWriters[clip.key] == nil, capture.inventoryClips?[clip.key] == nil {
                do {
                    let metadata = InventoryClip(width: width, height: height, pitch: clip.pitch)
                    inventoryWriters[clip.key] = try InventoryClipWriter(session: id, key: clip.key, clip: metadata)
                    var clips = capture.inventoryClips ?? [:]
                    clips[clip.key] = metadata
                    capture.inventoryClips = clips
                } catch {
                    DiagnosticEvents.broadcast.record("scan.inventory_clip_open_failed", clip.key)
                }
            }
            inventoryWriters[clip.key]?.append(grayscale, millis: frameMillis)
        }
        let millis = Int64(now * 1000)
        if flow.needsInventoryEndCheck(nowMillis: millis) {
            let pixels = KotlinByteArray(size: Int32(grayscale.count))
            for (index, intensity) in grayscale.enumerated() {
                pixels.set(index: Int32(index), value: Int8(bitPattern: intensity))
            }
            flow.offerInventoryPixels(pixels: pixels, nowMillis: millis)
        }
        return true
    }

    private func logInventoryDiagnostics(_ flow: GuidedRecordingFlow) {
        for detail in flow.takeInventoryDiagnostics() {
            DiagnosticEvents.broadcast.record("scan.inventory_summary", detail)
        }
    }

    private func deferUnreadCounters(flow: GuidedRecordingFlow, detectedRegions: Set<String>) -> Bool {
        var deferred = false
        for key in flow.countersDueForManualReview() {
            if flow.requiresManualEntry(key: key) {
                var fields = capture.manualFields ?? []
                fields.insert(key)
                capture.manualFields = fields
            }
            _ = flow.deferCounter(key: key)
            if flow.requiresManualEntry(key: key) || key == "coins" || key == "gems" {
                var suggestions = capture.counterSuggestions ?? [:]
                suggestions[key] = flow.counterSuggestions(key: key).map(\.value)
                capture.counterSuggestions = suggestions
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

    private static func mountKeyDigits(_ image: CGImage) -> CGImage? {
        let width = CGFloat(image.width), height = CGFloat(image.height)
        let digits = CGRect(x: width * 0.34, y: height * 0.27, width: width * 0.57, height: height * 0.51)
        return image.cropping(to: digits.integral)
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
            capture.manualFields?.remove(reading.key)
            capture.suggestedValues?.removeValue(forKey: reading.key)
            capture.counterSuggestions?.removeValue(forKey: reading.key)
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
        if notify && changed && !flow.isWaitingForHomeWallet() { promptResource(instruction) }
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
