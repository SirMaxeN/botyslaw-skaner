import Foundation

struct ResourceCapture: Codable {
    var sessionID: UUID? = nil
    var values: [String: Int64] = [:]
    var abbreviated: Set<String> = []
    var abbreviatedSources: [String: String]? = nil
    var reviewCrops: [String: Data]? = nil
    var manualFields: Set<String>? = nil
    var suggestedValues: [String: Int64]? = nil
    var counterSuggestions: [String: [Int64]]? = nil
    var inventoryClips: [String: InventoryClip]? = nil
    var diagnosticPetClip: InventoryClip? = nil
    var checkedCounterCrops: Bool? = nil
    var instruction: String
    var active = true
    var updatedAt = Date()
}

enum RecordingMode: String, Hashable { case resources, mine, rival }

struct BattleCapture: Codable, Equatable {
    let damage: String
    let health: String
    let bonuses: [String: Double]
    let caps: [String: Double]
    let updatedAt: Date
}

enum RecordingStore {
    static let group = "group.com.sirmaxen.BotyslawSkaner"

    private static func location(_ filename: String = "resource-capture.json") throws -> URL {
        guard let container = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group) else {
            throw CocoaError(.fileNoSuchFile)
        }
        return container.appendingPathComponent(filename)
    }

    static func inventoryClipURL(session: UUID, key: String) throws -> URL {
        guard key == "mounts" || key == "pets" else { throw CocoaError(.fileWriteInvalidFileName) }
        return try location("inventory-\(session.uuidString)-\(key).frames")
    }

    static func removePreviousInventoryClips(keeping session: UUID) {
        guard let folder = try? location().deletingLastPathComponent(),
              let files = try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
        else { return }
        for file in files where file.lastPathComponent.hasPrefix("inventory-") &&
            file.pathExtension == "frames" && !file.lastPathComponent.contains(session.uuidString) {
            try? FileManager.default.removeItem(at: file)
        }
    }

    static func removeInventoryClip(session: UUID, key: String) {
        if let url = try? inventoryClipURL(session: session, key: key) {
            try? FileManager.default.removeItem(at: url)
        }
    }

    static var defaults: UserDefaults? { UserDefaults(suiteName: group) }

    @discardableResult
    static func prepare(_ mode: RecordingMode) -> Bool {
        guard (try? location()) != nil, let defaults else { return false }
        defaults.set(mode.rawValue, forKey: "recording-mode")
        return true
    }

    static func mode() -> RecordingMode {
        defaults?.string(forKey: "recording-mode").flatMap(RecordingMode.init(rawValue:)) ?? .resources
    }

    static func saveBattle(_ capture: BattleCapture, mode: RecordingMode) throws {
        try JSONEncoder().encode(capture).write(to: location("battle-\(mode.rawValue).json"), options: .atomic)
    }

    static func loadBattle(_ mode: RecordingMode) -> BattleCapture? {
        guard let url = try? location("battle-\(mode.rawValue).json"), let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(BattleCapture.self, from: data)
    }

    static func loadCostDigits() -> String {
        guard let url = try? location("cost-digits.txt") else { return "" }
        return (try? String(contentsOf: url, encoding: .utf8)) ?? ""
    }

    static func saveCostDigits(_ samples: String) throws {
        try samples.write(to: location("cost-digits.txt"), atomically: true, encoding: .utf8)
    }

    static func save(_ capture: ResourceCapture) throws {
        try JSONEncoder().encode(capture).write(to: location(), options: .atomic)
    }

    static func load() -> ResourceCapture? {
        guard let url = try? location(), let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(ResourceCapture.self, from: data)
    }
}
