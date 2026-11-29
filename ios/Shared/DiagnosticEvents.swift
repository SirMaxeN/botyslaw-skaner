import Foundation
import os

/// Keeps a bounded timeline in App Group storage. Each process owns its own file.
final class DiagnosticEvents {
    enum Source: String, CaseIterable {
        case app, broadcast

        var filename: String { "ios-events-\(rawValue).jsonl" }
    }

    private struct Entry: Encodable {
        let timestamp: Date
        let session: UUID
        let build: String
        let event: String
        let detail: String?
    }

    static let app = DiagnosticEvents(source: .app)
    static let broadcast = DiagnosticEvents(source: .broadcast)

    private static let capacity = 128 * 1024
    private static let disabled = ProcessInfo.processInfo.arguments.contains("--store-screenshot")
    private let queue = DispatchQueue(label: "com.sirmaxen.botyslaw.events")
    private let logger = Logger(subsystem: "com.sirmaxen.BotyslawSkaner", category: "events")
    private let session = UUID()
    private let source: Source
    private let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "unknown"
    private var history: Data?

    private init(source: Source) { self.source = source }

    /// Details must be fixed labels, internal field IDs or counts, never input text or capture data.
    func record(_ event: String, _ detail: String? = nil) {
        guard !Self.disabled else { return }
        let entry = Entry(timestamp: Date(), session: session, build: build, event: event, detail: detail)
        queue.sync {
            guard let url = Self.location(source) else {
                logger.error("Diagnostic App Group unavailable.")
                return
            }
            let encoder = JSONEncoder()
            encoder.dateEncodingStrategy = .iso8601
            guard let line = try? encoder.encode(entry) else { return }
            var data = history ?? (try? Data(contentsOf: url)) ?? Data()
            data.append(line)
            data.append(10)
            if data.count > Self.capacity {
                let tail = data.suffix(Self.capacity / 2)
                if let newline = tail.firstIndex(of: 10) {
                    data = Data(tail.suffix(from: tail.index(after: newline)))
                }
            }
            history = data
            do { try data.write(to: url, options: .atomic) }
            catch { logger.error("Could not persist the diagnostic timeline.") }
        }
    }

    static func snapshot(_ source: Source) -> Data? {
        guard let url = location(source) else { return nil }
        return try? Data(contentsOf: url)
    }

    private static func location(_ source: Source) -> URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: RecordingStore.group)?
            .appendingPathComponent(source.filename)
    }
}
