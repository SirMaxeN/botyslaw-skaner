import SwiftUI

enum ScannerAppearance {
    static let radius: CGFloat = 12
    static let foreground = color(237, 242, 251)
    static let muted = color(158, 176, 200)
    static let border = color(43, 58, 80)
    static let primary = color(26, 107, 92)
    static let needsReview = color(255, 122, 133)
    static let supporterBorders = [
        color(255, 207, 102), color(103, 216, 244), color(132, 175, 255), color(189, 160, 255),
        color(92, 225, 189), color(255, 145, 166), color(255, 170, 103), color(150, 157, 255),
        color(155, 225, 113), color(230, 209, 106), color(255, 173, 189)
    ]

    private static func color(_ red: Double, _ green: Double, _ blue: Double) -> Color {
        Color(red: red / 255, green: green / 255, blue: blue / 255)
    }

    static let background = Color(red: 11 / 255, green: 17 / 255, blue: 29 / 255)
    static let panel = Color(red: 18 / 255, green: 28 / 255, blue: 45 / 255)
    static let accent = Color(red: 114 / 255, green: 216 / 255, blue: 181 / 255)
}

extension View {
    func scannerListStyle() -> some View {
        scrollContentBackground(.hidden)
            .background(ScannerAppearance.background)
            .tint(ScannerAppearance.accent)
            .preferredColorScheme(.dark)
    }
}

struct ScannerPage<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                content
            }
            .frame(maxWidth: 600, alignment: .leading)
            .padding(.horizontal, 24)
            .padding(.vertical, 24)
            .frame(maxWidth: .infinity)
        }
        .foregroundStyle(ScannerAppearance.foreground)
        .background(ScannerAppearance.background.ignoresSafeArea())
        .tint(ScannerAppearance.accent)
        .preferredColorScheme(.dark)
    }
}

struct ScannerHeader: View {
    let title: String
    var artwork: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            if let artwork {
                Image(artwork)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 76, height: 76)
                    .accessibilityHidden(true)
            }
            Text(title)
                .font(.largeTitle.bold())
                .accessibilityAddTraits(.isHeader)
        }
    }
}

struct ScannerActionLabel: View {
    let title: LocalizedStringKey
    let artwork: String

    var body: some View {
        HStack(spacing: 12) {
            Image(artwork)
                .resizable()
                .scaledToFit()
                .frame(width: 48, height: 48)
                .accessibilityHidden(true)
            Text(title)
                .frame(maxWidth: .infinity)
        }
    }
}

struct ScannerButtonStyle: ButtonStyle {
    enum Kind { case primary, secondary, quiet }

    @Environment(\.isEnabled) private var isEnabled
    private let kind: Kind

    init(_ kind: Kind = .secondary) { self.kind = kind }

    func makeBody(configuration: Configuration) -> some View {
        let shape = RoundedRectangle(cornerRadius: ScannerAppearance.radius)
        configuration.label
            .font(.body)
            .multilineTextAlignment(.center)
            .foregroundStyle(kind == .primary ? Color.white : kind == .quiet ? ScannerAppearance.muted : ScannerAppearance.foreground)
            .frame(maxWidth: .infinity, minHeight: 48)
            .padding(.horizontal, 14)
            .padding(.vertical, kind == .primary ? 10 : 0)
            .background(kind == .primary ? ScannerAppearance.primary : kind == .secondary ? ScannerAppearance.panel : .clear, in: shape)
            .overlay { if kind == .secondary { shape.strokeBorder(ScannerAppearance.border) } }
            .contentShape(shape)
            .opacity(!isEnabled ? 0.45 : configuration.isPressed ? 0.75 : 1)
    }
}

struct ScannerBackButton: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        Button("Menu główne") { DiagnosticEvents.app.record("tap.main_menu"); dismiss() }
            .buttonStyle(ScannerButtonStyle())
    }
}
