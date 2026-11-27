import SwiftUI

struct Supporters: Codable {
    let title: String
    let names: [String]

    private enum CodingKeys: String, CodingKey { case title; case names = "supporters" }

    private init(title: String, names: [String]) {
        self.title = title
        self.names = names
    }

    static let fallback = Supporters(title: "Dziękuję za wsparcie ❤", names: [
        "PolskiWariat", "EvilMosquito", "MarianoItaliano", "XlawoK", "KrecikPulpecik", "UltraLegion", "Skubi1990",
    ])

    static func cached() -> Supporters {
        guard let data = RecordingStore.defaults?.data(forKey: "supporters-list"),
              let cached = try? JSONDecoder().decode(Supporters.self, from: data) else { return fallback }
        return cached
    }

    init(from decoder: Decoder) throws {
        let fields = try decoder.container(keyedBy: CodingKeys.self)
        let heading = try fields.decodeIfPresent(String.self, forKey: .title)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        title = heading.isEmpty ? "Dziękuję za wsparcie ❤" : String(heading.prefix(60))
        let values = try fields.decode([String].self, forKey: .names)
        var seen = Set<String>()
        names = values.map { String($0.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40)) }
            .filter { !$0.isEmpty && seen.insert($0).inserted }
    }

    var introKey: String {
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? ""
        return ([version] + names.map { $0.lowercased() }.sorted()).joined(separator: "\u{0}")
    }
}

struct SupportFooter: View {
    var body: some View {
        Section {
            VStack(alignment: .leading, spacing: 8) {
                Text("Tworzone przez SirMaxeN").font(.caption)
                Text("Botysław jest darmowy. Jeśli chcesz wesprzeć rozwój aplikacji i utrzymanie serwera, możesz postawić mi kawę.")
                    .font(.footnote)
                Link("☕ Postaw mi kawę", destination: URL(string: "https://buymeacoffee.com/sirmaxen")!)
            }
            .listRowBackground(ScannerAppearance.panel)
        }
    }
}
