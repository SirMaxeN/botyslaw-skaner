import Foundation
import Security

final class SyncClient {
    static let shared = SyncClient()
    private let base = URL(string: "https://komars.eu/discord/botyslaw-smith/mobile/")!
    private let key: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: "com.sirmaxen.BotyslawSkaner.discord",
        kSecAttrAccount as String: "paired-device",
    ]

    var pairedName: String? {
        guard let data = try? credentialData() else { return nil }
        return (try? JSONDecoder().decode(Credential.self, from: data))?.name
    }

    private struct Credential: Codable {
        let token: String
        let name: String
    }

    private var pendingDiagnostics = Set<RecordingMode>()
    @MainActor private var pendingEventUpload = false
    @MainActor private var eventUploadToken: String?
    @MainActor private var uploadedEvents: [DiagnosticEvents.Source: Data] = [:]

    @MainActor
    func uploadEvents() async {
        guard !pendingEventUpload,
              !ProcessInfo.processInfo.arguments.contains("--store-screenshot"),
              let credential = try? JSONDecoder().decode(Credential.self, from: credentialData()) else { return }
        if eventUploadToken != credential.token {
            eventUploadToken = credential.token
            uploadedEvents.removeAll()
        }
        var snapshots: [DiagnosticEvents.Source: Data] = [:]
        var files: [[String: Any]] = []
        for source in DiagnosticEvents.Source.allCases {
            guard let data = DiagnosticEvents.snapshot(source), !data.isEmpty, uploadedEvents[source] != data,
                  let text = String(data: data, encoding: .utf8) else { continue }
            snapshots[source] = data
            files.append(["path": "ext/logs/\(source.filename)", "append": false, "content": text])
        }
        guard !files.isEmpty else { return }
        pendingEventUpload = true
        defer { pendingEventUpload = false }
        do {
            let reply = try await post("logs", body: ["files": files], token: credential.token)
            let response = try JSONDecoder().decode(LogUploadResponse.self, from: reply)
            if response.status == "saved" {
                uploadedEvents.merge(snapshots) { _, new in new }
            }
        } catch {
            // The next foreground check retries the same bounded snapshot without duplicating events.
        }
    }

    private struct LogUploadResponse: Decodable {
        let status: String
    }

    @MainActor
    func uploadDiagnostic<T: Encodable>(_ snapshot: T, mode: RecordingMode, observedAt: Date) async {
        let stampKey = "diagnostic-upload-\(mode.rawValue)"
        guard let defaults = RecordingStore.defaults,
              observedAt.timeIntervalSince1970 > defaults.double(forKey: stampKey),
              let credential = try? JSONDecoder().decode(Credential.self, from: credentialData()),
              let data = try? JSONEncoder().encode(snapshot),
              let text = String(data: data, encoding: .utf8),
              pendingDiagnostics.insert(mode).inserted else { return }
        defer { pendingDiagnostics.remove(mode) }
        do {
            _ = try await post("logs", body: ["files": [[
                "path": "ext/logs/ios-\(mode.rawValue).json",
                "append": false,
                "content": text,
            ]]], token: credential.token)
            defaults.set(observedAt.timeIntervalSince1970, forKey: stampKey)
        } catch {
            // The next foreground refresh can retry this idempotent snapshot.
        }
    }

    func canUploadPetClip() async -> Bool {
        guard let credential = try? JSONDecoder().decode(Credential.self, from: credentialData()) else { return false }
        var request = URLRequest(url: base.appendingPathComponent("pets-clip"), timeoutInterval: 8)
        request.setValue("Bearer \(credential.token)", forHTTPHeaderField: "Authorization")
        guard let (_, response) = try? await URLSession.shared.data(for: request) else { return false }
        return (response as? HTTPURLResponse)?.statusCode == 200
    }

    func uploadPetClip(session: UUID, clip: InventoryClip) async throws {
        let credential = try JSONDecoder().decode(Credential.self, from: credentialData())
        let file = try RecordingStore.inventoryClipURL(session: session, key: "pets")
        let size = try file.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
        guard size > 0 else { throw CocoaError(.fileReadNoSuchFile) }
        var request = URLRequest(url: base.appendingPathComponent("pets-clip"), timeoutInterval: 120)
        request.httpMethod = "POST"
        request.setValue("Bearer \(credential.token)", forHTTPHeaderField: "Authorization")
        request.setValue("application/octet-stream", forHTTPHeaderField: "Content-Type")
        request.setValue(String(size), forHTTPHeaderField: "Content-Length")
        request.setValue(session.uuidString, forHTTPHeaderField: "X-Botyslaw-Session")
        request.setValue(Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "0", forHTTPHeaderField: "X-Botyslaw-Build")
        request.setValue(String(clip.width), forHTTPHeaderField: "X-Botyslaw-Width")
        request.setValue(String(clip.height), forHTTPHeaderField: "X-Botyslaw-Height")
        request.setValue(String(clip.pitch), forHTTPHeaderField: "X-Botyslaw-Pitch")
        let (data, response) = try await URLSession.shared.upload(for: request, fromFile: file)
        let status = (response as? HTTPURLResponse)?.statusCode
        guard status == 200,
              (try? JSONDecoder().decode(LogUploadResponse.self, from: data))?.status == "saved" else {
            if let status {
                DiagnosticEvents.app.record("scan.pet_clip_upload_http_error", "http_\(status)")
                throw SyncError.server("Serwer odrzucił nagranie (HTTP \(status)).")
            }
            throw SyncError.server("Serwer nie potwierdził zapisu nagrania.")
        }
    }

    func supporters() async -> Supporters? {
        var request = URLRequest(url: base.appendingPathComponent("supporters"), timeoutInterval: 6)
        request.cachePolicy = .reloadIgnoringLocalCacheData
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode == 200,
              data.count <= 256 * 1024,
              let supporters = try? JSONDecoder().decode(Supporters.self, from: data) else { return nil }
        return supporters
    }

    func pair(code: String) async throws -> String {
        let reply = try await post("pair", body: ["code": code], token: nil)
        let credential = try JSONDecoder().decode(Credential.self, from: reply)
        let data = try JSONEncoder().encode(credential)
        let status = SecItemUpdate(key as CFDictionary, [kSecValueData as String: data] as CFDictionary)
        if status == errSecItemNotFound {
            var entry = key
            entry[kSecValueData as String] = data
            entry[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
            guard SecItemAdd(entry as CFDictionary, nil) == errSecSuccess else { throw SyncError.keychain }
        } else if status != errSecSuccess { throw SyncError.keychain }
        return credential.name
    }

    func sendResources(_ values: [String: Int64], requestID: UUID, observedAt: Date) async throws {
        let credential = try JSONDecoder().decode(Credential.self, from: credentialData())
        let body: [String: Any] = [
            "request_id": requestID.uuidString.lowercased(),
            "observed_at": ISO8601DateFormatter().string(from: observedAt),
            "values": values,
        ]
        _ = try await post("resources", body: body, token: credential.token)
    }

    private func credentialData() throws -> Data {
        var query = key
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecItemNotFound { throw SyncError.unpaired }
        guard status == errSecSuccess, let data = result as? Data else { throw SyncError.keychain }
        return data
    }

    private func post(_ route: String, body: [String: Any], token: String?) async throws -> Data {
        var request = URLRequest(url: base.appendingPathComponent(route), timeoutInterval: 20)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        request.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, response) = try await URLSession.shared.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else {
            let error = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
            throw SyncError.server(error?["error"] as? String ?? "Serwer odrzucił dane. Sprawdź połączenie i spróbuj ponownie.")
        }
        return data
    }

    private enum SyncError: LocalizedError {
        case unpaired, keychain, server(String)
        var errorDescription: String? {
            switch self {
            case .unpaired: return "Najpierw połącz aplikację z Discordem."
            case .keychain: return "Nie można uzyskać dostępu do klucza połączenia w systemowym pęku kluczy."
            case .server(let message): return message
            }
        }
    }
}
