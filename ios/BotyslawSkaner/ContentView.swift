import SwiftUI
import ReplayKit
import UserNotifications

private struct ResourceInput: Identifiable {
    let id: String
    let title: String
    var optional = false
    var isCost = false

    static let fields = [
        ResourceInput(id: "hammers", title: "Młotki"),
        ResourceInput(id: "mount_keys", title: "Klucze wierzchowców"),
        ResourceInput(id: "mount_cost", title: "Koszt jednego przyzwania wierzchowca", isCost: true),
        ResourceInput(id: "mounts", title: "Wierzchowce do łączenia, bez 1 bazowego"),
        ResourceInput(id: "skill_tickets", title: "Bilety umiejętności"),
        ResourceInput(id: "skill_cost_x5", title: "Koszt przyzwania umiejętności x5", isCost: true),
        ResourceInput(id: "pets", title: "Zwierzaki lub jajka do łączenia, bez 3 bazowych"),
        ResourceInput(id: "coins", title: "Monety", optional: true),
        ResourceInput(id: "gems", title: "Diamenty", optional: true),
        ResourceInput(id: "shells", title: "Skorupki", optional: true),
        ResourceInput(id: "red_vials", title: "Czerwone fiolki", optional: true),
        ResourceInput(id: "green_vials", title: "Zielone fiolki", optional: true),
    ]
}

struct ContentView: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var capture: ResourceCapture?
    @State private var entries: [String: String] = [:]
    @State private var pairedName = SyncClient.shared.pairedName
    @State private var pairingCode = ""
    @State private var message: String?
    @State private var busy = false
    @State private var pendingUpload: Submission?
    @State private var sent = false
    @State private var supporters = Supporters.cached()
    @State private var showSupporters = false

    private struct Submission {
        let values: [String: Int64]
        let id = UUID()
        let observedAt: Date
    }

    var body: some View {
        NavigationStack {
            ScannerPage {
                ScannerHeader(title: "Botysław Skaner", artwork: "app_mark")
                if let pairedName {
                    Text("Wybierz, co chcesz zeskanować.")
                        .foregroundStyle(ScannerAppearance.muted)
                    Label("Połączono: \(pairedName)", systemImage: "checkmark")
                        .font(.headline)
                        .foregroundStyle(ScannerAppearance.accent)
                    NavigationLink { resourceScreen } label: {
                        ScannerActionLabel(title: "Skaner zasobów", artwork: "menu_resources")
                    }
                    .buttonStyle(ScannerButtonStyle(.primary))
                    NavigationLink { battleMenu } label: {
                        ScannerActionLabel(title: "Walki", artwork: "menu_battles")
                    }
                    .buttonStyle(ScannerButtonStyle(.primary))
                    NavigationLink("Opcje") { options }
                        .buttonStyle(ScannerButtonStyle(.quiet))
                } else {
                    discordPairing
                }
                SupportFooter()
            }
            .disabled(busy)
            .toolbar(.hidden, for: .navigationBar)
        }
        .alert("Botysław Skaner", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK") { message = nil }
        } message: {
            Text(message ?? "")
        }
        .onChange(of: scenePhase) { phase in if phase == .active { reloadCapture() } }
        .task { await refreshSupporters() }
        .onChange(of: pairedName) { _ in showSupportersIntroIfNeeded() }
        .fullScreenCover(isPresented: $showSupporters) {
            SupportersScreen(supporters: supporters) { showSupporters = false }
        }
        .task(id: capture?.active == true && scenePhase == .active) {
            guard capture?.active == true, scenePhase == .active else { return }
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 500_000_000)
                guard !Task.isCancelled else { return }
                if let latest = RecordingStore.load(), !latest.active {
                    reloadCapture()
                    return
                }
            }
        }
    }

    private var options: some View {
        ScannerPage {
            ScannerHeader(title: "Opcje")
            if let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String,
               let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String {
                Text("Wersja aplikacji: \(version) (\(build))")
                    .foregroundStyle(ScannerAppearance.muted)
            }
            discordPairing
            if !supporters.names.isEmpty {
                Button("Wspierający") { showSupporters = true }
                    .buttonStyle(ScannerButtonStyle())
            }
            SupportFooter()
        }
        .disabled(busy)
        .navigationTitle("Opcje")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var discordPairing: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Połącz z Discordem")
                .font(.headline)
                .foregroundStyle(ScannerAppearance.accent)
            Text("Na swoim serwerze Discord wpisz /mobile pair. Skopiuj otrzymany kod i wklej go poniżej.")
                .foregroundStyle(ScannerAppearance.muted)
            TextField("Kod z /mobile pair", text: $pairingCode)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .accessibilityLabel("Kod parowania z Discorda")
                .padding(12)
                .background(ScannerAppearance.panel, in: RoundedRectangle(cornerRadius: ScannerAppearance.radius))
            Button("Połącz z Discordem", action: pair)
                .buttonStyle(ScannerButtonStyle(.primary))
                .disabled(busy || pairingCode.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            Text("Po sparowaniu Botysław wysyła na serwer tekstową diagnostykę skanów.")
                .font(.footnote)
                .foregroundStyle(ScannerAppearance.muted)
        }
    }

    private var battleMenu: some View {
        ScannerPage {
            ScannerHeader(title: "Walki", artwork: "menu_battles")
            Text("Przygotuj postać i sprawdź szanse w starciu")
            Text("Odczyt ekranu gry")
                .font(.headline)
            Text("Otwórz profil w grze podczas transmisji. Obrazy są analizowane na urządzeniu.")
                .foregroundStyle(ScannerAppearance.muted)
            NavigationLink("Symulator walki") { BattleView() }
                .buttonStyle(ScannerButtonStyle(.primary))
            ScannerBackButton()
            SupportFooter()
        }
        .navigationTitle("Walki")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var resourceScreen: some View {
        ScannerPage {
            ScannerHeader(title: "Skaner zasobów", artwork: "menu_resources")
            Text("Odczyt ekranu gry").font(.headline)
            Text("Otwórz Forge Master w pionie. Pokaż ekran główny, następnie wierzchowce, umiejętności i zwierzaki. Przewijaj powoli z nakładającymi się rzędami. Drzewo technologii służy do odczytu fiolek.")
                .foregroundStyle(ScannerAppearance.muted)
            BroadcastControls()
            if let capture {
                Text(capture.active ? capture.instruction : "Transmisja zakończona. Sprawdź odczyt w wynikach.")
                    .foregroundStyle(ScannerAppearance.muted)
            }
            NavigationLink("Wyniki") { resourceResults }
                .buttonStyle(ScannerButtonStyle())
            ScannerBackButton()
            SupportFooter()
        }
        .navigationTitle("Skaner zasobów")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if !RecordingStore.prepare(.resources) {
                message = "Brak dostępu do danych skanera. Sprawdź konfigurację App Group."
            }
            reloadCapture()
        }
    }

    private var resourceResults: some View {
        List {
            Button("Odśwież odczyt") { reloadCapture() }
                .buttonStyle(ScannerButtonStyle())
                .listRowBackground(ScannerAppearance.background)
            resourceSummary
        }
        .scannerListStyle()
        .navigationTitle("Wyniki")
        .navigationBarTitleDisplayMode(.inline)
        .disabled(busy)
    }

    private var resourceSummary: some View {
        Section("Podsumowanie") {
            Text("Sprawdź każdą wartość, w tym liczebność obu list. Uzupełnij brakujące odczyty ręcznie. Pola dodatkowe mogą pozostać puste.")
                .listRowBackground(ScannerAppearance.panel)
            ForEach(ResourceInput.fields) { field in
                VStack(alignment: .leading) {
                    Text(field.title).font(.subheadline)
                    if let data = capture?.reviewCrops?[field.id], let crop = UIImage(data: data) {
                        Image(uiImage: crop)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: 320, maxHeight: 96, alignment: .leading)
                            .accessibilityLabel("Wycinek z gry dla pola \(field.title)")
                    }
                    TextField(field.optional ? "Opcjonalnie" : "Wpisz liczbę", text: Binding(
                        get: { entries[field.id, default: ""] },
                        set: { entries[field.id] = $0; pendingUpload = nil; sent = false }
                    ))
                    .keyboardType(.numberPad)
                    .accessibilityLabel(field.title)
                    if capture?.abbreviated.contains(field.id) == true {
                        Text(readingNote(for: field.id, capture: capture))
                            .font(.caption).foregroundStyle(.secondary)
                    }
                }
                .listRowBackground(ScannerAppearance.panel)
            }
            Button(sent ? "Wysłano do Discorda" : "Zatwierdź i wyślij do Discorda", action: send)
                .buttonStyle(ScannerButtonStyle(.primary))
                .disabled(busy || sent || capture == nil || capture?.active == true || pairedName == nil)
                .listRowBackground(ScannerAppearance.panel)
        }
    }

    private func refreshSupporters() async {
        if let fresh = await SyncClient.shared.supporters() {
            supporters = fresh
            RecordingStore.defaults?.set(try? JSONEncoder().encode(fresh), forKey: "supporters-list")
        }
        showSupportersIntroIfNeeded()
    }

    private func showSupportersIntroIfNeeded() {
        guard pairedName != nil,
              !ProcessInfo.processInfo.arguments.contains("--store-screenshot"),
              !supporters.names.isEmpty,
              let defaults = RecordingStore.defaults,
              defaults.string(forKey: "supporters-intro") != supporters.introKey else { return }
        defaults.set(supporters.introKey, forKey: "supporters-intro")
        showSupporters = true
    }

    private func readingNote(for field: String, capture: ResourceCapture?) -> String {
        if field == "mounts" || field == "pets" {
            return "Koniec listy nie został potwierdzony. Sprawdź wynik."
        }
        if let source = capture?.abbreviatedSources?[field] {
            return "W grze: \(source)"
        }
        return "Gra pokazała wartość zaokrągloną."
    }

    private func reloadCapture() {
        guard let latest = RecordingStore.load() else { return }
        if !latest.active {
            let diagnostic = ResourceDiagnostic(values: latest.values, uncertain: latest.abbreviated.sorted(),
                                                observedAt: latest.updatedAt)
            Task { await SyncClient.shared.uploadDiagnostic(diagnostic, mode: .resources, observedAt: latest.updatedAt) }
        }
        guard latest.updatedAt != capture?.updatedAt || latest.active != capture?.active else { return }
        capture = latest
        entries = latest.values.mapValues { String($0) }
        pendingUpload = nil
        sent = false
    }

    private struct ResourceDiagnostic: Encodable {
        let values: [String: Int64]
        let uncertain: [String]
        let observedAt: Date
    }

    private func pair() {
        let code = pairingCode.trimmingCharacters(in: .whitespacesAndNewlines)
        busy = true
        Task { @MainActor in
            defer { busy = false }
            do { pairedName = try await SyncClient.shared.pair(code: code); pairingCode = "" }
            catch { message = error.localizedDescription }
        }
    }

    private func send() {
        guard let capture, !capture.active else { return }
        guard Date().timeIntervalSince(capture.updatedAt) < 30 * 60 else {
            message = "Odczyt ma ponad 30 minut. Zrób świeży skan."
            return
        }
        var values: [String: Int64] = [:]
        for field in ResourceInput.fields {
            let raw = entries[field.id, default: ""].trimmingCharacters(in: .whitespacesAndNewlines)
            if field.optional && raw.isEmpty { continue }
            guard let number = Int64(raw), (0...9_000_000_000_000).contains(number), !field.isCost || number > 0 else {
                message = "Sprawdź pole „\(field.title)”."
                return
            }
            values[field.id] = number
        }
        let submission = pendingUpload ?? Submission(values: values, observedAt: capture.updatedAt)
        pendingUpload = submission
        busy = true
        Task { @MainActor in
            defer { busy = false }
            do {
                try await SyncClient.shared.sendResources(submission.values, requestID: submission.id, observedAt: submission.observedAt)
                sent = true
                message = "Zapisano zasoby na Discordzie."
            } catch { message = error.localizedDescription }
        }
    }
}

struct BroadcastControls: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var screenCaptured = UIScreen.main.isCaptured

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 12) {
                BroadcastButton()
                    .frame(width: 52, height: 52)
                    .background(ScannerAppearance.primary, in: RoundedRectangle(cornerRadius: ScannerAppearance.radius))
                Text(screenCaptured ? "Zakończ transmisję" : "Rozpocznij transmisję")
                    .font(.headline)
                Spacer(minLength: 0)
            }
            if screenCaptured {
                Text("Stuknij ikonę transmisji i wybierz „Zatrzymaj transmisję”. Możesz też użyć czerwonego wskaźnika iPadOS.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            } else {
                Text("Stuknij zieloną ikonę transmisji i potwierdź w oknie systemowym.")
                    .font(.caption)
                    .foregroundStyle(ScannerAppearance.muted)
            }
        }
        .task {
            guard !ProcessInfo.processInfo.arguments.contains("--store-screenshot") else { return }
            let notifications = UNUserNotificationCenter.current()
            guard (await notifications.notificationSettings()).authorizationStatus == .notDetermined else { return }
            _ = try? await notifications.requestAuthorization(options: [.alert, .sound])
        }
        .onReceive(NotificationCenter.default.publisher(for: UIScreen.capturedDidChangeNotification)) { _ in
            screenCaptured = UIScreen.main.isCaptured
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active { screenCaptured = UIScreen.main.isCaptured }
        }
    }
}

private struct BroadcastButton: UIViewRepresentable {
    func makeUIView(context: Context) -> RPSystemBroadcastPickerView {
        let picker = RPSystemBroadcastPickerView(frame: CGRect(x: 0, y: 0, width: 52, height: 52))
        picker.preferredExtension = "com.sirmaxen.BotyslawSkaner.broadcast"
        picker.showsMicrophoneButton = false
        picker.tintColor = .white
        picker.overrideUserInterfaceStyle = .dark
        return picker
    }

    func updateUIView(_ uiView: RPSystemBroadcastPickerView, context: Context) {}
}
