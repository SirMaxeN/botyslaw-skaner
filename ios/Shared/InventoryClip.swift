import BotyslawShared
import Foundation

struct InventoryClip: Codable {
    let width: Int
    let height: Int
    let pitch: Double
    var incomplete: Bool? = nil

    var pixelCount: Int { width * height }

    func replay(session: UUID, key: String) throws -> (reading: RecordingValue?, suggestion: Int64?) {
        guard (1...360).contains(width), (1...640).contains(height), pitch.isFinite,
              (1...640).contains(pitch) else { throw CocoaError(.fileReadCorruptFile) }
        let file = try FileHandle(forReadingFrom: RecordingStore.inventoryClipURL(session: session, key: key))
        defer { try? file.close() }
        let clip = RecordingInventoryClip(key: key, width: Int32(width), height: Int32(height), pitch: pitch)
        let reader = RecordingInventoryReplay(clip: clip)
        let recordSize = MemoryLayout<Int64>.size + pixelCount
        while let record = try file.read(upToCount: recordSize), record.count == recordSize {
            autoreleasepool {
                let pixels = KotlinByteArray(size: Int32(pixelCount))
                let millis = record.withUnsafeBytes { $0.loadUnaligned(as: Int64.self).littleEndian }
                for offset in 0..<pixelCount {
                    let value = record[offset + MemoryLayout<Int64>.size]
                    pixels.set(index: Int32(offset), value: Int8(bitPattern: value))
                }
                reader.offer(pixels: pixels, nowMillis: millis)
            }
        }
        let result = reader.finish()
        DiagnosticEvents.app.record("scan.inventory_replayed", reader.diagnostic ?? key)
        let suggestion = reader.suggestion?.int64Value
        if incomplete == true { return (nil, result?.value ?? suggestion) }
        return (result, suggestion)
    }
}

final class InventoryClipWriter {
    private let file: FileHandle
    private let key: String
    private let pixelCount: Int
    private let maxBytes = 768 * 1024 * 1024
    private(set) var incomplete = false
    private var lastMillis: Int64?
    private var closed = false
    private(set) var frames = 0
    private(set) var largestGap: Int64 = 0

    init(session: UUID, key: String, clip: InventoryClip) throws {
        let url = try RecordingStore.inventoryClipURL(session: session, key: key)
        try Data().write(to: url, options: .atomic)
        file = try FileHandle(forWritingTo: url)
        self.key = key
        pixelCount = clip.pixelCount
    }

    func append(_ pixels: Data, millis: Int64) {
        guard !closed, pixels.count == pixelCount, lastMillis.map({ millis > $0 }) ?? true else { return }
        let recordSize = MemoryLayout<Int64>.size + pixelCount
        guard frames < maxBytes / recordSize else {
            incomplete = true
            DiagnosticEvents.broadcast.record("scan.inventory_clip_limit", key)
            close()
            return
        }
        var timestamp = millis.littleEndian
        var record = withUnsafeBytes(of: &timestamp) { Data($0) }
        record.append(pixels)
        do {
            try file.write(contentsOf: record)
            if let lastMillis { largestGap = max(largestGap, millis - lastMillis) }
            lastMillis = millis
            frames += 1
        } catch {
            incomplete = true
            DiagnosticEvents.broadcast.record("scan.inventory_clip_write_failed", key)
            close()
        }
    }

    func close() {
        guard !closed else { return }
        closed = true
        try? file.close()
    }

    deinit { close() }
}
