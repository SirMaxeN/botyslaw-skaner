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

struct SupportersScreen: View {
    let supporters: Supporters
    let timeout: UInt64?
    let close: () -> Void
    @Environment(\.dynamicTypeSize) private var textSize
    @State private var dismissed = false

    var body: some View {
        ScannerPage {
            VStack(spacing: 12) {
                Text("❤️")
                    .font(.system(size: 48))
                    .accessibilityHidden(true)
                Text(supporters.title.trimmingCharacters(in: CharacterSet(charactersIn: " ❤♥️")))
                    .font(.title.bold())
                    .accessibilityAddTraits(.isHeader)
                Text("Dzięki Wam Botysław może dalej działać")
                    .foregroundStyle(ScannerAppearance.muted)
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.bottom, 16)
            let columns = Array(repeating: GridItem(.flexible(), spacing: 8),
                                count: textSize.isAccessibilitySize ? 1 : 2)
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(Array(supporters.names.enumerated()), id: \.element) { index, name in
                    let colors = ScannerAppearance.supporterBorders
                    let shape = RoundedRectangle(cornerRadius: ScannerAppearance.radius)
                    Text(name)
                        .font(.headline)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(ScannerAppearance.panel, in: shape)
                        .overlay { shape.strokeBorder(colors[index % colors.count]) }
                }
            }
            Button("Tapnij, żeby kontynuować") { dismiss(event: "tap.close_supporters") }
                .buttonStyle(ScannerButtonStyle(.quiet))
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .contentShape(Rectangle())
        .simultaneousGesture(TapGesture().onEnded { dismiss(event: "tap.close_supporters") })
        .accessibilityAction(.escape) { dismiss(event: "accessibility.close_supporters") }
        .task {
            DiagnosticEvents.app.record("screen.supporters", timeout == nil ? "manual" : "intro")
            guard let timeout else { return }
            do {
                try await Task.sleep(nanoseconds: timeout)
                dismiss(event: "supporters.timeout")
            } catch {
                // Dismissal cancels the timer.
            }
        }
    }
    private func dismiss(event: String) {
        guard !dismissed else { return }
        dismissed = true
        DiagnosticEvents.app.record(event)
        close()
    }
}

struct SupportFooter: View {
    @Environment(\.openURL) private var openURL

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Tworzone przez SirMaxeN").font(.caption)
            Text("Tworzę aplikacje z pasji i udostępniam je całkowicie za darmo. Jeśli doceniasz moją pracę i chcesz wesprzeć utrzymanie serwerów i rozwój Botysława, możesz postawić mi kawę. Dzięki za każde wsparcie!")
                .font(.footnote)
            Button("☕ Postaw mi kawę") {
                DiagnosticEvents.app.record("tap.support_link")
                openURL(URL(string: "https://buymeacoffee.com/sirmaxen")!)
            }
                .buttonStyle(ScannerButtonStyle(.quiet))
        }
        .foregroundStyle(ScannerAppearance.muted)
        .padding(.top, 12)
        .listRowBackground(ScannerAppearance.background)
    }
}
