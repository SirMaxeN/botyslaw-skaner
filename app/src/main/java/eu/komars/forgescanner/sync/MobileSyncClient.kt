package eu.komars.forgescanner.sync

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import eu.komars.forgescanner.model.ResourceField
import java.net.URL
import java.security.KeyStore
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

/** The bot refused a request; [status] tells whether repeating it can help, [retryAfter] is the wait in seconds the server asked for. */
class MobileHttpException(val status: Int, message: String, val retryAfter: Int = 0) : IllegalStateException(message)

/** Fixed HTTPS origin, no redirects; device credential encrypted with a nonexportable Android key. */
class MobileSyncClient(context: Context, private val testTransport: ((String, JSONObject, String?) -> JSONObject)? = null) {
    private val settings = context.applicationContext.getSharedPreferences("mobile_sync", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "ResourceSync").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val pairingEpoch = java.util.concurrent.atomic.AtomicLong()
    val name: String? get() = settings.getString("name", null)
    val paired: Boolean get() = settings.contains("credential") || demo
    /**
     * Hidden demo for store reviewers (user decision 2026-12-05): the pairing code "demo" connects nothing. The app works
     * as if paired, sending resources is only simulated and every other server call stops with a DEMO message.
     * "Odłącz od Discorda" ends it.
     */
    val demo: Boolean get() = settings.getBoolean("demo", false)
    /** Whether the bot last said this player is in clan management (war status); cleared on disconnect. */
    val manager: Boolean get() = settings.getBoolean("manager", false)
    fun rememberManager(value: Boolean) { synchronized(settings) { if (settings.contains("credential")) settings.edit().putBoolean("manager", value).apply() } }
    /** Why the bot ended this phone's connection (left the clan server, no clan role, revoked); null when it did not. */
    @Volatile var revokedReason: String? = null

    fun pair(code: String, callback: (Result<String>) -> Unit) {
        if (code.trim().removeSurrounding("`").equals(DEMO_CODE, ignoreCase = true)) {
            synchronized(settings) { settings.edit().clear().putBoolean("demo", true).putString("name", "Recenzent (DEMO)").apply() }
            main.post { callback(Result.success("DEMO: połączenie symulowane, nic nie trafia na Discorda.")) }
            return
        }
        val epoch = pairingEpoch.get()
        execute(callback) {
        val response = post("pair", JSONObject().put("code", code.trim().removeSurrounding("`")), null)
        val token = response.getString("token")
        require(Regex("[A-Za-z0-9_-]{43}").matches(token)) { "Nieprawidłowa odpowiedź serwera." }
        val encrypted = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, key())
            Base64.encodeToString(iv + doFinal(token.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        }
        val label = response.getString("name")
        synchronized(settings) {
            check(pairingEpoch.get() == epoch) { "Łączenie anulowane po odłączeniu telefonu." }
            settings.edit().putString("credential", encrypted).putString("name", label).apply()
        }
        "Połączono: $label"
        }
    }

    fun send(values: Map<ResourceField, Long>, callback: (Result<String>) -> Unit) {
        if (demo) { main.post { callback(Result.success("DEMO: zasymulowano wysłanie. Nic nie wysłano do serwera ani na Discorda.")) }; return }
        val credential = settings.getString("credential", null)
        execute(callback) {
        require(values.keys.containsAll(ResourceField.required)) { "Sprawdź wszystkie wartości." }
        val names = mapOf(ResourceField.TICKETS to "skill_tickets", ResourceField.MOUNT_KEYS to "mount_keys",
            ResourceField.HAMMERS to "hammers", ResourceField.PETS to "pets", ResourceField.MOUNTS to "mounts",
            ResourceField.SKILL_COST to "skill_cost_x5", ResourceField.MOUNT_COST to "mount_cost")
        val resources = JSONObject()
        names.forEach { (field, name) -> resources.put(name, values.getValue(field)) }
        // Optional extras (server keys since bot 2026-11-09); sent only when read or typed.
        val extras = mapOf(ResourceField.COINS to "coins", ResourceField.GEMS to "gems", ResourceField.SHELLS to "shells",
            ResourceField.RED_VIALS to "red_vials", ResourceField.GREEN_VIALS to "green_vials")
        extras.forEach { (field, name) -> values[field]?.let { resources.put(name, it) } }
        val payload = JSONObject().put("request_id", UUID.randomUUID().toString())
            .put("observed_at", Instant.now().toString()).put("values", resources)
        val response = post("resources", payload, token(credential))
        "Zapisano w bocie: ${response.getString("name")}"
        }
    }

    fun warStatus(callback:(Result<String>)->Unit) {
        val credential=settings.getString("credential",null)
        execute(callback) { post("war-status",JSONObject(),token(credential)).toString() }
    }
    fun sendWar(payload:JSONObject,brawlOnly:Boolean=false,callback:(Result<String>)->Unit) {
        val credential=settings.getString("credential",null)
        execute(callback) { post(if(brawlOnly)"war-brawl" else if(payload.optBoolean("test_mode"))"war-test" else "war-list",payload,token(credential)).toString() }
    }
    /** Clan research nodes read by "Badania klanu" (POST /mobile/tech). */
    fun sendClanTech(payload:JSONObject,callback:(Result<String>)->Unit) {
        val credential=settings.getString("credential",null)
        execute(callback) { post("tech",payload,token(credential)).toString() }
    }
    fun sendClanRanking(payload:JSONObject,callback:(Result<String>)->Unit) {
        val credential=settings.getString("credential",null)
        execute(callback) { post("clan-ranking",payload,token(credential)).toString() }
    }
    /** Shared reading knowledge (icons, digits) and profile backup; blocking, call from a worker thread. */
    /** Technical report of the last resource scan (POST /mobile/diagnostics); the server keeps the last three. */
    fun sendDiagnostics(payload:JSONObject,callback:(Result<String>)->Unit) {
        if(!settings.contains("credential")) { main.post { callback(Result.success("skipped")) }; return }
        val credential=settings.getString("credential",null)
        execute(callback) { post("diagnostics",payload,token(credential)).optString("status") }
    }
    fun learningBlocking(payload:JSONObject):JSONObject = post("learning",payload,token(settings.getString("credential",null)),6*1024*1024).also { it.optString("error").takeIf { e->e.isNotEmpty() }?.let { e->error(e) } }
    /** App text logs for remote diagnosis (POST /mobile/logs); blocking, call from a worker thread. */
    fun logsBlocking(payload:JSONObject):JSONObject = post("logs",payload,token(settings.getString("credential",null)))
    fun profilesBlocking(payload:JSONObject):JSONObject = post("profiles",payload,token(settings.getString("credential",null)),6*1024*1024)
    /**
     * Asks the bot whether this connection is still valid (POST /mobile/session). The bot disconnects players who left
     * the clan's Discord server or lost their clan role; a 401 then clears the local credential (see [post]).
     */
    fun checkSession(callback: (Result<String>) -> Unit) {
        if (!settings.contains("credential")) { main.post { callback(Result.success("skipped")) }; return }
        val credential = settings.getString("credential", null)
        execute(callback) { post("session", JSONObject(), token(credential)).optString("name") }
    }
    /**
     * Clan check (management only): "control-channel" asks whether the bot is ready, "control-upload" sends one profile
     * screenshot, "control-sort" and "control-status" sort them on Discord. Blocking, call from a worker thread.
     */
    fun controlBlocking(route: String, session: String?, player: Int? = null, image: ByteArray? = null, revision: Int = 0): JSONObject {
        val headers = buildMap {
            session?.let { put("X-Botyslaw-Session", it) }
            player?.let { put("X-Botyslaw-Player", it.toString()); put("X-Botyslaw-Revision", revision.toString()) }
        }
        val credential = token(settings.getString("credential", null))
        testTransport?.let { return it(route, JSONObject(headers), credential) }
        return exchange(route, image ?: "{}".toByteArray(), if (image != null) "image/jpeg" else "application/json", credential, headers = headers, timeout = 30000)
    }
    fun checkControl(callback: (Result<String>) -> Unit) = execute(callback) { controlBlocking("control-channel", null).optString("channel") }
    fun disconnect() { synchronized(settings) { pairingEpoch.incrementAndGet(); settings.edit().clear().apply() } }

    private fun token(credential: String?): String {
        check(!demo) { "Tryb DEMO: ta funkcja wymaga prawdziwego połączenia z Discordem klanu." }
        val bytes = Base64.decode(requireNotNull(credential) { "Najpierw połącz telefon z Discordem." }, Base64.NO_WRAP)
        require(bytes.size > 28)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            String(doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey(KEY, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun post(route: String, payload: JSONObject, credential: String?, maxBytes: Int = 8192): JSONObject {
        testTransport?.let { return it(route, payload, credential) }
        return exchange(route, payload.toString().toByteArray(Charsets.UTF_8), "application/json", credential, maxBytes)
    }

    private fun exchange(route: String, body: ByteArray, type: String, credential: String?, maxBytes: Int = 8192,
        headers: Map<String, String> = emptyMap(), timeout: Int = 10000): JSONObject {
        val connection = URL("https://komars.eu/discord/botyslaw-smith/mobile/$route").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"; connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000; connection.readTimeout = timeout
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", type)
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (credential != null) connection.setRequestProperty("Authorization", "Bearer $credential")
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = java.io.ByteArrayOutputStream()
            stream?.use { input ->
                val buffer = ByteArray(1024)
                while (true) {
                    val length = input.read(buffer)
                    if (length < 0) break
                    require(bytes.size() + length <= maxBytes) { "Odpowiedź serwera jest za duża." }
                    bytes.write(buffer, 0, length)
                }
            }
            val response = runCatching { JSONObject(bytes.toString("UTF-8")) }.getOrElse { JSONObject() }
            if (status == 401 && credential != null) {
                // The bot no longer accepts this phone: forget the credential so the app returns to pairing.
                revokedReason = response.optString("error", "Połączenie z Discordem wygasło.")
                synchronized(settings) { pairingEpoch.incrementAndGet(); settings.edit().clear().apply() }
            }
            if (status !in 200..299) throw MobileHttpException(status,
                if (status == 404 && route.startsWith("control-")) "Bot nie obsługuje jeszcze kontroli. Spróbuj po jego aktualizacji."
                else if(status==404 && route in listOf("war-test","war-list","war-status","clan-ranking"))
                    "Raport ${if(route=="war-test") "testowy " else if(route=="clan-ranking") "rankingu " else "wojenny "}nie jest dostępny na serwerze (HTTP 404). Listy są zachowane w tej sesji. Po aktualizacji bota wybierz Kontynuuj — bez ponownego skanu."
                else response.optString("error", "Nie udało się połączyć z serwerem (HTTP $status)."), connection.getHeaderField("Retry-After")?.toIntOrNull() ?: 0)
            return response
        } finally { connection.disconnect() }
    }

    private fun execute(callback: (Result<String>) -> Unit, operation: () -> String) {
        worker.execute {
            val result = runCatching(operation)
            main.post { callback(result) }
        }
    }
    companion object { private const val KEY = "botyslaw_device_sync_v1"; private const val DEMO_CODE = "demo" }
}
