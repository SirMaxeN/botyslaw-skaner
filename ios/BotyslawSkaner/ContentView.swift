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
    @State private var resourceScreenCaptured = UIScreen.main.isCaptured
    @State private var showResourceResults = false
    @State private var analyzingInventorySession: UUID?
    @State private var petClipEnabled = false
    @State private var petClipUploading = false
    @State private var uploadedPetClipSession: UUID?
    @State private var petClipUploadError: String?
    @State private var interruptedInventorySession: UUID?
    @AppStorage("last-opened-resource-session") private var lastOpenedResourceSession = ""
    @State private var reviewedFields: Set<String> = []
    @State private var entries: [String: String] = [:]
    @State private var pairedName = SyncClient.shared.pairedName
    @State private var pairingCode = ""
    @State private var message: String?
    @State private var busy = false
    @State private var pendingUpload: Submission?
    @State private var sent = false
    @State private var supporters = Supporters.cached()
    @State private var supportersPresentation: SupportersPresentation?
    @State private var discordCommandCopied = false
    @State private var showedSupportersIntro = false
    @State private var loadingSupporters = false
    @State private var recordedLaunch = false

    private struct SupportersPresentation: Identifiable {
        let id = UUID()
        let timeout: UInt64?
    }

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
                    Label("Połączono: \(pairedName)", systemImage: "checkmark")
                        .font(.headline)
                        .foregroundStyle(ScannerAppearance.accent)
                    ScanNotificationGate(showSettingsShortcut: true) {
                        Text("Wybierz, co chcesz zeskanować.")
                            .foregroundStyle(ScannerAppearance.muted)
                        NavigationLink { resourceScreen } label: {
                            ScannerActionLabel(title: "Skaner zasobów", artwork: "menu_resources")
                        }
                        .buttonStyle(ScannerButtonStyle(.primary))
                        NavigationLink { battleMenu } label: {
                            ScannerActionLabel(title: "Walki", artwork: "menu_battles")
                        }
                        .buttonStyle(ScannerButtonStyle(.primary))
                    }
                    NavigationLink("Opcje") { options }
                        .buttonStyle(ScannerButtonStyle(.quiet))
                } else {
                    discordPairing
                }
                SupportFooter()
            }
            .onAppear { DiagnosticEvents.app.record("screen.home", pairedName == nil ? "unpaired" : "paired") }
            .disabled(busy)
            .toolbar(.hidden, for: .navigationBar)
        }
        .alert("Botysław Skaner", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK") { DiagnosticEvents.app.record("tap.dismiss_message"); message = nil }
        } message: {
            Text(message ?? "")
        }
        .onChange(of: scenePhase) { phase in
            switch phase {
            case .active:
                DiagnosticEvents.app.record("scene.active")
                resourceScreenCaptured = UIScreen.main.isCaptured
                reloadCapture()
            case .inactive: DiagnosticEvents.app.record("scene.inactive")
            case .background: DiagnosticEvents.app.record("scene.background")
            @unknown default: break
            }
        }
        .task(id: scenePhase) {
            guard scenePhase == .active else { return }
            while !Task.isCancelled {
                await SyncClient.shared.uploadEvents()
                do { try await Task.sleep(nanoseconds: 10_000_000_000) }
                catch { return }
            }
        }
        .task {
            if !recordedLaunch {
                recordedLaunch = true
                DiagnosticEvents.app.record("app.launch", pairedName == nil ? "unpaired" : "paired")
            }
            if !ProcessInfo.processInfo.arguments.contains("--store-screenshot"), !showedSupportersIntro {
                await refreshSupporters()
                if !Task.isCancelled { showSupportersIntro() }
            }
        }
        .fullScreenCover(item: $supportersPresentation) { presentation in
            SupportersScreen(supporters: supporters, timeout: presentation.timeout) {
                supportersPresentation = nil
            }
        }
        .task(id: (capture?.active == true || resourceScreenCaptured) && scenePhase == .active) {
            guard scenePhase == .active, capture?.active == true || resourceScreenCaptured else { return }
            var inactiveChecks = 0
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 500_000_000)
                guard !Task.isCancelled else { return }
                guard let latest = RecordingStore.load(), !UIScreen.main.isCaptured else {
                    inactiveChecks = 0
                    continue
                }
                if !latest.active {
                    reloadCapture()
                    return
                }
                inactiveChecks += 1
                if inactiveChecks >= 4, let id = latest.sessionID, interruptedInventorySession != id {
                    interruptedInventorySession = id
                    DiagnosticEvents.app.record("scan.broadcast_interrupted")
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
                Button("Wspierający") {
                    DiagnosticEvents.app.record("tap.open_supporters")
                    Task {
                        await refreshSupporters()
                        if supportersPresentation == nil {
                            supportersPresentation = SupportersPresentation(timeout: nil)
                        }
                    }
                }
                    .buttonStyle(ScannerButtonStyle())
                    .disabled(loadingSupporters)
            }
            SupportFooter()
        }
        .disabled(busy)
        .onAppear { DiagnosticEvents.app.record("screen.options") }
        .navigationTitle("Opcje")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var discordPairing: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Połącz z Discordem")
                .font(.headline)
                .foregroundStyle(ScannerAppearance.accent)
            Text(discordCommandCopied
                 ? "Skopiowano /mobile pair. Wklej komendę na swoim serwerze Discord i wróć z otrzymanym kodem."
                 : "Otwórz Discord i wpisz /mobile pair na swoim serwerze. Wróć tutaj z otrzymanym kodem.")
                .foregroundStyle(ScannerAppearance.muted)
            Button("Otwórz Discord", action: openDiscordForPairing)
                .buttonStyle(ScannerButtonStyle(.primary))
            TextField("Kod z /mobile pair", text: $pairingCode)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .accessibilityLabel("Kod parowania z Discorda")
                .padding(12)
                .background(ScannerAppearance.panel, in: RoundedRectangle(cornerRadius: ScannerAppearance.radius))
            Button("Połącz z Discordem", action: pair)
                .buttonStyle(ScannerButtonStyle())
                .disabled(busy || pairingCode.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            Text("Po sparowaniu Botysław wysyła na serwer tekstową diagnostykę działania aplikacji i skanów.")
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
        .onAppear { DiagnosticEvents.app.record("screen.battle_menu") }
        .navigationTitle("Walki")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var resourceScreen: some View {
        ScannerPage {
            ScannerHeader(title: "Skaner zasobów", artwork: "menu_resources")
            Text("Odczyt ekranu gry").font(.headline)
            Text("Otwórz Forge Master w pionie. Pokaż ekran główny, następnie wierzchowce, umiejętności i zwierzaki. Przewijaj powoli z nakładającymi się rzędami. Drzewo technologii służy do odczytu fiolek.")
                .foregroundStyle(ScannerAppearance.muted)
            BroadcastControls().disabled(analyzingInventorySession != nil || petClipUploading)
            if analyzingInventorySession != nil {
                ProgressView("Przetwarzanie wyników…")
                    .tint(ScannerAppearance.accent)
                    .foregroundStyle(ScannerAppearance.muted)
            } else if let capture {
                if capture.active && !resourceScreenCaptured &&
                    capture.sessionID != nil && capture.sessionID == interruptedInventorySession {
                    Label("Transmisja została przerwana. Rozpocznij ją ponownie.", systemImage: "exclamationmark.triangle")
                        .foregroundStyle(.red)
                } else if !capture.active || resourceScreenCaptured {
                    Text(capture.active ? capture.instruction : "Transmisja zakończona. Sprawdź odczyt w wynikach.")
                        .foregroundStyle(ScannerAppearance.muted)
                }
            }
            Button("Wyniki") { showResourceResults = true }
                .buttonStyle(ScannerButtonStyle())
                .disabled(analyzingInventorySession != nil)
            ScannerBackButton()
            SupportFooter()
        }
        .navigationTitle("Skaner zasobów")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(isPresented: $showResourceResults) { resourceResults }
        .onChange(of: capture?.active == false ? capture?.sessionID : nil) { _ in
            openCompletedResourceResults()
        }
        .onReceive(NotificationCenter.default.publisher(for: UIScreen.capturedDidChangeNotification)) { _ in
            resourceScreenCaptured = UIScreen.main.isCaptured
            reloadCapture()
        }
        .onAppear {
            resourceScreenCaptured = UIScreen.main.isCaptured
            DiagnosticEvents.app.record("screen.resources")
            if !RecordingStore.prepare(.resources) {
                DiagnosticEvents.app.record("scan.prepare_failed", "resources")
                message = "Brak dostępu do danych skanera. Sprawdź konfigurację App Group."
            }
            reloadCapture()
            openCompletedResourceResults()
        }
    }

    private func openCompletedResourceResults() {
        guard let capture, !capture.active, let id = capture.sessionID?.uuidString,
              id != lastOpenedResourceSession else { return }
        lastOpenedResourceSession = id
        showResourceResults = true
        DiagnosticEvents.app.record("scan.results_opened_automatically")
    }

    private var resourceResults: some View {
        List {
            Button("Odśwież odczyt") { DiagnosticEvents.app.record("tap.refresh_resources"); reloadCapture() }
                .buttonStyle(ScannerButtonStyle())
                .listRowBackground(ScannerAppearance.background)
            if petClipEnabled, let session = capture?.sessionID, capture?.diagnosticPetClip != nil,
               uploadedPetClipSession != session,
               let file = try? RecordingStore.inventoryClipURL(session: session, key: "pets"),
               FileManager.default.fileExists(atPath: file.path) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Wysyłasz wycinek listy na prywatny serwer diagnostyczny. Nagranie zastąpi poprzednie i może zawierać powiadomienia widoczne nad listą.")
                        .font(.caption)
                        .foregroundStyle(ScannerAppearance.muted)
                    if petClipUploading {
                        ProgressView("Wysyłanie nagrania…")
                            .tint(ScannerAppearance.accent)
                    } else {
                        Button("Wyślij nagranie listy zwierzaków", action: uploadPetClip)
                            .buttonStyle(ScannerButtonStyle())
                    }
                    if let petClipUploadError {
                        Text(petClipUploadError)
                            .font(.caption)
                            .foregroundStyle(ScannerAppearance.needsReview)
                    }
                }
                .listRowBackground(ScannerAppearance.background)
            } else if let uploadedPetClipSession, uploadedPetClipSession == capture?.sessionID {
                Label("Nagranie testowe zapisane na serwerze.", systemImage: "checkmark.circle")
                    .foregroundStyle(ScannerAppearance.accent)
                    .listRowBackground(ScannerAppearance.background)
            }
            resourceSummary
        }
        .task(id: capture?.diagnosticPetClip != nil ? capture?.sessionID : nil) {
            petClipUploadError = nil
            petClipEnabled = false
            if capture?.diagnosticPetClip != nil {
                petClipEnabled = await SyncClient.shared.canUploadPetClip()
            }
        }
        .scannerListStyle()
        .onAppear { DiagnosticEvents.app.record("screen.resource_results") }
        .navigationTitle("Wyniki")
        .navigationBarTitleDisplayMode(.inline)
        .disabled(busy)
    }

    private var resourceSummary: some View {
        Section("Podsumowanie") {
            Text("Sprawdź każdą wartość, w tym liczebność obu list. Uzupełnij brakujące odczyty ręcznie. Pola dodatkowe mogą pozostać puste.")
                .listRowBackground(ScannerAppearance.panel)
            ForEach(ResourceInput.fields) { field in
                let hasUnconfirmedList = needsListConfirmation(field.id)
                let empty = entries[field.id, default: ""].trimmingCharacters(in: .whitespaces).isEmpty
                let estimatedList = (field.id == "mounts" || field.id == "pets") &&
                    capture?.abbreviated.contains(field.id) == true
                let needsReview = (!field.optional && empty) || (!reviewedFields.contains(field.id) &&
                    (hasUnconfirmedList || capture?.manualFields?.contains(field.id) == true || estimatedList))
                VStack(alignment: .leading) {
                    Text(field.title)
                        .font(.subheadline)
                        .foregroundStyle(needsReview ? ScannerAppearance.needsReview : ScannerAppearance.foreground)
                    if let data = capture?.reviewCrops?[field.id], let crop = UIImage(data: data) {
                        Image(uiImage: crop)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: 320, maxHeight: (field.id == "mounts" || field.id == "pets") ? 220 : 96, alignment: .leading)
                            .accessibilityLabel("Wycinek z gry dla pola \(field.title)")
                    } else if capture?.active == false {
                        Text("Brak wycinka")
                            .font(.caption)
                            .foregroundStyle(ScannerAppearance.muted)
                    }
                    if hasUnconfirmedList && suggestions(for: field.id).isEmpty {
                        Text("Brak danych z listy. 0 to wartość startowa.")
                            .font(.caption)
                            .foregroundStyle(ScannerAppearance.muted)
                        Button("Potwierdź 0") {
                            entries[field.id] = "0"
                            reviewedFields.insert(field.id)
                            pendingUpload = nil
                            sent = false
                        }
                        .buttonStyle(ScannerButtonStyle())
                    }
                    ForEach(suggestions(for: field.id), id: \.self) { suggestion in
                        Button("Użyj sugestii: \(suggestion)") {
                            DiagnosticEvents.app.record("tap.apply_counter_suggestion", field.id)
                            entries[field.id] = String(suggestion)
                            reviewedFields.insert(field.id)
                            pendingUpload = nil
                            sent = false
                        }
                        .buttonStyle(ScannerButtonStyle())
                        .accessibilityHint("Sprawdź liczbę na wycinku przed użyciem sugestii.")
                    }
                    TextField(field.optional ? "Opcjonalnie" : "Wpisz liczbę", text: Binding(
                        get: { entries[field.id, default: ""] },
                        set: {
                            entries[field.id] = $0
                            if Int64($0.trimmingCharacters(in: .whitespaces)) != nil { reviewedFields.insert(field.id) }
                            pendingUpload = nil
                            sent = false
                        }
                    ))
                    .keyboardType(.numberPad)
                    .foregroundStyle(needsReview ? ScannerAppearance.needsReview : ScannerAppearance.foreground)
                    .accessibilityLabel(field.title)
                    .accessibilityHint(needsReview ? "Sprawdź lub uzupełnij pole" : "")
                    if capture?.abbreviated.contains(field.id) == true && !estimatedList {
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
        loadingSupporters = true
        defer { loadingSupporters = false }
        if let fresh = await SyncClient.shared.supporters() {
            supporters = fresh
            RecordingStore.defaults?.set(try? JSONEncoder().encode(fresh), forKey: "supporters-list")
        }
    }

    private func showSupportersIntro() {
        guard !showedSupportersIntro, supportersPresentation == nil, !supporters.names.isEmpty else { return }
        showedSupportersIntro = true
        let defaults = UserDefaults.standard
        let key = "supporters-intro"
        let full = defaults.string(forKey: key) != supporters.introKey
        defaults.set(supporters.introKey, forKey: key)
        // Match Android's static-list timing: 2.6 seconds, tripled for a new list or build.
        supportersPresentation = SupportersPresentation(timeout: full ? 7_800_000_000 : 2_600_000_000)
    }

    private func openDiscordForPairing() {
        guard let discordURL = URL(string: "https://discord.com/channels/@me") else { return }
        DiagnosticEvents.app.record("tap.open_discord")
        UIPasteboard.general.string = "/mobile pair"
        discordCommandCopied = true
        Task { @MainActor in
            if await UIApplication.shared.open(discordURL, options: [.universalLinksOnly: true]) {
                DiagnosticEvents.app.record("discord.opened", "universal_link")
                return
            }
            if let appURL = URL(string: "discord://-/channels/@me"),
               await UIApplication.shared.open(appURL) {
                DiagnosticEvents.app.record("discord.opened", "app_scheme")
                return
            }
            let opened = await UIApplication.shared.open(discordURL)
            DiagnosticEvents.app.record(opened ? "discord.opened" : "discord.open_failed", "web")
        }
    }

    private func needsListConfirmation(_ field: String) -> Bool {
        guard field == "mounts" || field == "pets", let capture, !capture.active else { return false }
        return capture.values[field] == nil
    }

    private func suggestions(for field: String) -> [Int64] {
        if let choices = capture?.counterSuggestions?[field] { return choices }
        return capture?.suggestedValues?[field].map { [$0] } ?? []
    }

    private func readingNote(for field: String, capture: ResourceCapture?) -> String {
        if let source = capture?.abbreviatedSources?[field] {
            return "W grze: \(source)"
        }
        return "Gra pokazała wartość zaokrągloną."
    }

    private func reloadCapture() {
        guard let latest = RecordingStore.load() else { return }
        if !latest.active, let id = latest.sessionID,
           !(latest.inventoryClips ?? [:]).isEmpty ||
           (latest.checkedCounterCrops != true && !(latest.reviewCrops ?? [:]).isEmpty) {
            analyzeInventory(latest, session: id, clips: latest.inventoryClips ?? [:])
            return
        }
        guard latest.updatedAt != capture?.updatedAt || latest.active != capture?.active else { return }
        acceptCapture(latest)
    }

    private func analyzeInventory(_ latest: ResourceCapture, session: UUID, clips: [String: InventoryClip]) {
        guard analyzingInventorySession == nil, !resourceScreenCaptured else { return }
        analyzingInventorySession = session
        DiagnosticEvents.app.record("scan.inventory_replay_started", clips.keys.sorted().joined(separator: ","))
        Task { @MainActor in
            let completed = await Task.detached(priority: .userInitiated) {
                var result = latest
                for (key, clip) in clips {
                    do {
                        let outcome = try clip.replay(session: session, key: key)
                        if let reading = outcome.reading {
                            result.values[key] = reading.value
                            if reading.abbreviated { result.abbreviated.insert(key) }
                            continue
                        }
                        if let suggestion = outcome.suggestion {
                            var choices = result.counterSuggestions ?? [:]
                            choices[key] = [suggestion]
                            result.counterSuggestions = choices
                        }
                    } catch {
                        DiagnosticEvents.app.record("scan.inventory_replay_failed", key)
                    }
                    var fields = result.manualFields ?? []
                    fields.insert(key)
                    result.manualFields = fields
                }
                let digitMemory = CostDigitMemory()
                for key in ["hammers", "mount_keys", "mount_cost", "skill_cost_x5"] where result.values[key] == nil {
                    guard let crop = result.reviewCrops?[key],
                          let image = UIImage(data: crop)?.cgImage,
                          let reading = digitMemory.recognize(image, key: key),
                          let value = Int64(reading.split(separator: "\n").last ?? "") else { continue }
                    var choices = result.counterSuggestions ?? [:]
                    let existing = choices[key] ?? (result.suggestedValues?[key].map { [$0] } ?? [])
                    choices[key] = Array(([value] + existing.filter { $0 != value }).prefix(3))
                    result.counterSuggestions = choices
                }
                result.checkedCounterCrops = true
                result.diagnosticPetClip = clips["pets"] ?? latest.diagnosticPetClip
                result.inventoryClips = nil
                return result
            }.value
            analyzingInventorySession = nil
            guard let current = RecordingStore.load(), current.sessionID == session, !current.active else { return }
            do {
                try RecordingStore.save(completed)
                RecordingStore.removeInventoryClip(session: session, key: "mounts")
            } catch {
                DiagnosticEvents.app.record("scan.inventory_result_save_failed")
            }
            acceptCapture(completed)
        }
    }

    private func uploadPetClip() {
        guard !petClipUploading, let session = capture?.sessionID, let clip = capture?.diagnosticPetClip else { return }
        petClipUploadError = nil
        petClipUploading = true
        DiagnosticEvents.app.record("scan.pet_clip_upload_started")
        Task { @MainActor in
            defer { petClipUploading = false }
            do {
                try await SyncClient.shared.uploadPetClip(session: session, clip: clip)
                RecordingStore.removeInventoryClip(session: session, key: "pets")
                uploadedPetClipSession = session
                DiagnosticEvents.app.record("scan.pet_clip_uploaded")
            } catch {
                DiagnosticEvents.app.record("scan.pet_clip_upload_failed")
                petClipUploadError = error.localizedDescription
            }
        }
    }

    private func acceptCapture(_ latest: ResourceCapture) {
        if !latest.active {
            let diagnostic = ResourceDiagnostic(values: latest.values, uncertain: latest.abbreviated.sorted(),
                                                observedAt: latest.updatedAt)
            Task { await SyncClient.shared.uploadDiagnostic(diagnostic, mode: .resources, observedAt: latest.updatedAt) }
        }
        DiagnosticEvents.app.record("scan.capture_loaded", latest.active ? "active" : "finished")
        capture = latest
        reviewedFields.removeAll()
        entries = latest.values.mapValues { String($0) }
        for field in ["mounts", "pets"] where needsListConfirmation(field) {
            entries[field] = String(suggestions(for: field).first ?? 0)
        }
        pendingUpload = nil
        sent = false
    }

    private struct ResourceDiagnostic: Encodable {
        let values: [String: Int64]
        let uncertain: [String]
        let observedAt: Date
    }

    private func pair() {
        DiagnosticEvents.app.record("tap.pair_discord")
        let code = pairingCode.trimmingCharacters(in: .whitespacesAndNewlines)
        busy = true
        Task { @MainActor in
            defer { busy = false }
            do {
                pairedName = try await SyncClient.shared.pair(code: code)
                pairingCode = ""
                DiagnosticEvents.app.record("pair.succeeded")
                Task { await SyncClient.shared.uploadEvents() }
            } catch {
                DiagnosticEvents.app.record("pair.failed")
                message = error.localizedDescription
            }
        }
    }

    private func send() {
        DiagnosticEvents.app.record("tap.send_resources")
        guard let capture, !capture.active else {
            DiagnosticEvents.app.record("resources.send_blocked", "no_finished_capture")
            return
        }
        guard Date().timeIntervalSince(capture.updatedAt) < 30 * 60 else {
            DiagnosticEvents.app.record("resources.send_blocked", "stale_capture")
            message = "Odczyt ma ponad 30 minut. Zrób świeży skan."
            return
        }
        var values: [String: Int64] = [:]
        for field in ResourceInput.fields {
            if needsListConfirmation(field.id) && !reviewedFields.contains(field.id) {
                message = "Potwierdź sugestię albo wpisz liczbę w polu „\(field.title)”."
                return
            }
            let raw = entries[field.id, default: ""].trimmingCharacters(in: .whitespacesAndNewlines)
            if field.optional && raw.isEmpty { continue }
            guard let number = Int64(raw), (0...9_000_000_000_000).contains(number), !field.isCost || number > 0 else {
                DiagnosticEvents.app.record("resources.invalid_field", field.id)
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
                let costs = ResourceInput.fields.filter { $0.isCost && reviewedFields.contains($0.id) }
                if !costs.isEmpty {
                    let memory = CostDigitMemory()
                    for field in costs {
                        guard let data = capture.reviewCrops?[field.id], let crop = UIImage(data: data)?.cgImage,
                              let value = submission.values[field.id] else { continue }
                        memory.learn(crop, key: field.id, value: value)
                    }
                }
                sent = true
                DiagnosticEvents.app.record("resources.sent")
                message = "Zapisano zasoby na Discordzie."
            } catch {
                DiagnosticEvents.app.record("resources.send_failed")
                message = error.localizedDescription
            }
        }
    }
}

private struct ScanNotificationGate<Content: View>: View {
    @Environment(\.scenePhase) private var scenePhase
    private let content: Content
    private let showSettingsShortcut: Bool
    @AppStorage("screen-sharing-notifications-confirmed") private var screenSharingConfirmed = false
    @State private var requirements: NotificationRequirements?
    @State private var requestingPermission = false
    @State private var settingsOpenFailed = false

    init(showSettingsShortcut: Bool = false, @ViewBuilder content: () -> Content) {
        self.showSettingsShortcut = showSettingsShortcut
        self.content = content()
    }

    private static var screenshotMode: Bool {
        ProcessInfo.processInfo.arguments.contains("--store-screenshot")
    }

    private struct NotificationRequirements {
        let authorization: UNAuthorizationStatus
        let alertStyle: UNAlertStyle
        let temporaryBanners: Bool
        let sound: Bool

        init(_ settings: UNNotificationSettings) {
            authorization = settings.authorizationStatus
            alertStyle = settings.alertStyle
            temporaryBanners = settings.alertSetting == .enabled && settings.alertStyle == .banner
            sound = settings.soundSetting == .enabled
        }

        var authorized: Bool { authorization == .authorized }
        var ready: Bool { authorized && temporaryBanners && sound }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            if Self.screenshotMode || (requirements?.ready == true && (!showSettingsShortcut || screenSharingConfirmed)) {
                content
                if showSettingsShortcut {
                    notificationSettingsButton
                    Button("Sprawdź ustawienie udostępniania ekranu") {
                        DiagnosticEvents.app.record("tap.reset_screen_sharing_confirmation")
                        screenSharingConfirmed = false
                    }
                    .buttonStyle(ScannerButtonStyle(.quiet))
                }
            } else if requirements?.ready == true {
                screenSharingSetup
            } else if let requirements {
                notificationSetup(requirements)
            } else {
                ProgressView("Sprawdzam ustawienia powiadomień…")
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .task(id: scenePhase) {
            guard scenePhase == .active, !Self.screenshotMode else { return }
            await refreshNotificationSettings()
        }
    }

    private func notificationSetup(_ requirements: NotificationRequirements) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Przygotuj powiadomienia do skanowania")
                .font(.headline)
            Text("W ustawieniach Botysława włącz banery i wybierz Styl baneru → Tymczasowy. Gdy baner zasłania pole w grze, poczekaj, aż zniknie.")
                .foregroundStyle(ScannerAppearance.muted)
            requirementRow("Zezwalaj na powiadomienia", enabled: requirements.authorized)
            requirementRow("Banery tymczasowe", enabled: requirements.temporaryBanners)
            requirementRow("Dźwięki", enabled: requirements.sound)
            if requirements.authorization == .notDetermined {
                Button("Zezwól na powiadomienia", action: requestPermission)
                    .buttonStyle(ScannerButtonStyle(.primary))
                    .disabled(requestingPermission)
            } else {
                notificationSettingsButton
            }
        }
    }

    private var screenSharingSetup: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Powiadomienia podczas udostępniania ekranu")
                .font(.headline)
            Text("Otwórz Ustawienia → Powiadomienia → Udostępnianie ekranu i włącz „Zezwalaj na powiadomienia”. Wróć i potwierdź.")
                .foregroundStyle(ScannerAppearance.muted)
            Button("Otwórz ustawienia powiadomień", action: openNotificationSettings)
                .buttonStyle(ScannerButtonStyle())
            Text("Jeśli otworzą się ustawienia Botysława, wróć do głównej listy Powiadomienia.")
                .font(.caption)
                .foregroundStyle(ScannerAppearance.muted)
            Button("Mam włączone powiadomienia podczas udostępniania") {
                DiagnosticEvents.app.record("tap.confirm_screen_sharing_notifications")
                screenSharingConfirmed = true
            }
            .buttonStyle(ScannerButtonStyle(.primary))
        }
    }

    private var notificationSettingsButton: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button("Otwórz ustawienia powiadomień", action: openNotificationSettings)
                .buttonStyle(ScannerButtonStyle(requirements?.ready == true ? .secondary : .primary))
            if settingsOpenFailed {
                Text("Otwórz ręcznie: Ustawienia → Powiadomienia → Botysław.")
                    .font(.caption)
                    .foregroundStyle(ScannerAppearance.muted)
            }
        }
    }

    private func requirementRow(_ title: String, enabled: Bool) -> some View {
        Label(title, systemImage: enabled ? "checkmark.circle.fill" : "circle")
            .foregroundStyle(enabled ? ScannerAppearance.accent : ScannerAppearance.muted)
            .accessibilityValue(enabled ? "Włączone" : "Wyłączone")
    }

    @MainActor
    private func refreshNotificationSettings() async {
        let current = NotificationRequirements(await UNUserNotificationCenter.current().notificationSettings())
        guard !Task.isCancelled else { return }
        requirements = current
        DiagnosticEvents.app.record(
            "notifications.requirements",
            "authorization=\(current.authorization.rawValue), alertStyle=\(current.alertStyle.rawValue), temporaryBanners=\(current.temporaryBanners), sound=\(current.sound)"
        )
    }

    private func requestPermission() {
        guard !requestingPermission else { return }
        requestingPermission = true
        DiagnosticEvents.app.record("tap.request_notifications")
        Task { @MainActor in
            defer { requestingPermission = false }
            let granted = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])
            DiagnosticEvents.app.record(granted == true ? "notifications.granted" : "notifications.not_granted")
            await refreshNotificationSettings()
        }
    }

    private func openNotificationSettings() {
        DiagnosticEvents.app.record("tap.notification_settings")
        Task { @MainActor in
            guard let url = URL(string: UIApplication.openNotificationSettingsURLString) else {
                settingsOpenFailed = true
                return
            }
            settingsOpenFailed = !(await UIApplication.shared.open(url))
            if settingsOpenFailed { DiagnosticEvents.app.record("notifications.settings_open_failed") }
        }
    }
}

struct BroadcastControls: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var screenCaptured = UIScreen.main.isCaptured

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if screenCaptured {
                broadcastPicker
                Text("Przejdź do Forge Master. Gdy Botysław wykryje ekran gry, dostaniesz powiadomienie.")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(ScannerAppearance.accent)
                Text("Aby zakończyć, użyj czerwonego wskaźnika iPadOS lub kontrolki transmisji.")
                    .font(.caption)
                    .foregroundStyle(ScannerAppearance.muted)
            } else {
                ScanNotificationGate {
                    broadcastPicker
                    Text("Stuknij ikonę transmisji i potwierdź w oknie systemowym.")
                        .font(.caption)
                        .foregroundStyle(ScannerAppearance.muted)
                }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIScreen.capturedDidChangeNotification)) { _ in
            let captured = UIScreen.main.isCaptured
            DiagnosticEvents.app.record("capture.system_state", captured ? "on" : "off")
            screenCaptured = captured
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active { screenCaptured = UIScreen.main.isCaptured }
        }
    }

    private var broadcastPicker: some View {
        HStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: ScannerAppearance.radius)
                    .fill(ScannerAppearance.primary)
                    .allowsHitTesting(false)
                BroadcastButton()
                    .frame(width: BroadcastButton.pickerSize, height: BroadcastButton.pickerSize)
                    .opacity(0.02)
                Image(systemName: screenCaptured ? "stop.circle" : "record.circle")
                    .font(.system(size: 32))
                    .foregroundStyle(.white)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
            .frame(width: 56, height: 56)
            Text(screenCaptured ? "Zakończ transmisję" : "Rozpocznij transmisję")
                .font(.headline)
            Spacer(minLength: 0)
        }
    }

}

private struct BroadcastButton: UIViewRepresentable {
    static let pickerSize: CGFloat = 44

    func makeUIView(context: Context) -> RPSystemBroadcastPickerView {
        let picker = RPSystemBroadcastPickerView(frame: CGRect(x: 0, y: 0, width: Self.pickerSize, height: Self.pickerSize))
        picker.preferredExtension = "com.sirmaxen.BotyslawSkaner.broadcast"
        picker.showsMicrophoneButton = false
        picker.tintColor = .white
        picker.overrideUserInterfaceStyle = .dark
        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.tapped))
        tap.cancelsTouchesInView = false
        tap.delaysTouchesBegan = false
        tap.delaysTouchesEnded = false
        tap.delegate = context.coordinator
        picker.addGestureRecognizer(tap)
        return picker
    }

    func updateUIView(_ uiView: RPSystemBroadcastPickerView, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        @objc func tapped() { DiagnosticEvents.app.record("tap.replaykit_picker") }

        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                               shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool { true }
    }
}
