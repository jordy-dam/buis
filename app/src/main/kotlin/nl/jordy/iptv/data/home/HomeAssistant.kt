package nl.jordy.iptv.data.home

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import nl.jordy.iptv.data.auth.CredentialStore
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Where Home Assistant runs on the home network and the long-lived token made for BUIS in HA's profile page. */
@Serializable
data class HomeAssistantLogin(val url: String, val token: String) {
    override fun toString() = "HomeAssistantLogin(url=$url, token=***)"
}

/**
 * A light or speaker as Home Assistant names it, for the pick lists in Instellingen. [group] is an HA
 * light group (it holds other lights), [deviceClass] says "speaker", "tv", "receiver"… when HA knows.
 */
data class HomeDevice(
    val id: String,
    val name: String,
    val area: String,
    val state: String = "",
    val group: Boolean = false,
    val deviceClass: String = "",
) {
    val available get() = state != "unavailable" && state != "unknown"

    /** "Kast lamp · Woonkamer": the room tells two "Lamp"s apart. */
    val label get() = if (area.isBlank()) name else "$name · $area"
}

/** Says in Dutch what went wrong, for the settings dialog. */
class HomeAssistantException(message: String) : IOException(message)

/** What the Bioscoopmodus asks of the house; [HomeAssistant] does it, tests fake it. */
interface HomeActions {
    /** Entity id → state ("on", "off", "playing"…) for [ids]; ids HA doesn't know are left out. */
    suspend fun states(ids: Collection<String>): Map<String, String>

    /** Entity id → brightness in percent, for the lamps in [ids] that are on and can be dimmed. */
    suspend fun levels(ids: Collection<String>): Map<String, Int>

    /** Remembers how [lights] are now (brightness, colour), so [restore] can put them back exactly. */
    suspend fun snapshot(lights: List<String>)

    /** Puts the lights of the last [snapshot] back. */
    suspend fun restore()

    /** [percent] 0 switches them off; otherwise dims (or brightens) to that brightness. */
    suspend fun lights(ids: List<String>, percent: Int)

    suspend fun pause(players: List<String>)

    suspend fun play(players: List<String>)
}

/**
 * Home Assistant's REST API on the local network: which lights and speakers to switch, and what this tv
 * plays ([NowOnTv]). No login set = every action does nothing.
 */
@Singleton
class HomeAssistant @Inject constructor(credentials: CredentialStore, http: OkHttpClient) : HomeActions, StateSink {
    private val store = credentials.store("homeassistant.bin", HomeAssistantLogin.serializer(), "homeassistant-login")
    private val json = Json { ignoreUnknownKeys = true }

    // Short timeouts: HA is in the house; when it doesn't answer quickly, the film just plays.
    private val http = http.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).build()

    val login: Flow<HomeAssistantLogin?> = store.data

    /** Checks the address and token before saving, so a typo shows in the dialog. Returns HA's version. */
    suspend fun save(login: HomeAssistantLogin): String {
        val clean = login.copy(url = normalize(login.url) ?: throw HomeAssistantException("Dat is geen adres, bijvoorbeeld http://homeassistant.local:8123."), token = login.token.trim())
        val version = version(clean)
        store.updateData { clean }
        return version
    }

    suspend fun clear() {
        store.updateData { null }
    }

    /** The lights to pick from, by room and name: see [pickableLights]. */
    suspend fun lights(): List<HomeDevice> = pickableLights(devices("light"))

    /** The speakers to pick from, by room and name: see [pickableSpeakers]. */
    suspend fun speakers(): List<HomeDevice> = pickableSpeakers(devices("media_player"))

    override suspend fun states(ids: Collection<String>): Map<String, String> {
        return entities(ids).mapNotNull { (id, o) ->
            o["state"]?.jsonPrimitive?.contentOrNull?.let { id to it }
        }.toMap()
    }

    override suspend fun levels(ids: Collection<String>): Map<String, Int> = entities(ids).mapNotNull { (id, o) ->
        val raw = (o["attributes"] as? JsonObject)?.get("brightness")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        raw?.let { id to (it * 100 / 255).roundToInt().coerceIn(1, 100) }
    }.toMap()

    private suspend fun entities(ids: Collection<String>): Map<String, JsonObject> {
        if (ids.isEmpty()) return emptyMap()
        val login = login.first() ?: return emptyMap()
        val body = call(login, Request.Builder().url(api(login, "states")).get())
        val all = json.parseToJsonElement(body) as? JsonArray ?: return emptyMap()
        val wanted = ids.toSet()
        return all.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["entity_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            (id to o).takeIf { id in wanted }
        }.toMap()
    }

    override suspend fun snapshot(lights: List<String>) = service("scene", "create") {
        put("scene_id", SCENE_ID)
        putJsonArray("snapshot_entities") { lights.forEach { add(JsonPrimitive(it)) } }
    }

    override suspend fun restore() = service("scene", "turn_on") {
        put("entity_id", "scene.$SCENE_ID")
        put("transition", TRANSITION_S)
    }

    override suspend fun lights(ids: List<String>, percent: Int) {
        if (ids.isEmpty()) return
        service("light", if (percent <= 0) "turn_off" else "turn_on") {
            putJsonArray("entity_id") { ids.forEach { add(JsonPrimitive(it)) } }
            put("transition", TRANSITION_S)
            if (percent > 0) put("brightness_pct", percent)
        }
    }

    override suspend fun pause(players: List<String>) = players(players, "media_pause")

    override suspend fun play(players: List<String>) = players(players, "media_play")

    private suspend fun players(ids: List<String>, service: String) {
        if (ids.isEmpty()) return
        service("media_player", service) { putJsonArray("entity_id") { ids.forEach { add(JsonPrimitive(it)) } } }
    }

    private suspend fun service(domain: String, service: String, data: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        val login = login.first() ?: return
        val body = buildJsonObject(data).toString().toRequestBody(JSON)
        call(login, Request.Builder().url(api(login, "services/$domain/$service")).post(body))
        Log.i(TAG, "$domain.$service")
    }

    /** Creates or overwrites a state in HA (it needs an admin's token); HA forgets it when it restarts. */
    override suspend fun setState(entity: String, state: String, attributes: Map<String, String>) {
        val login = login.first() ?: return
        val body = buildJsonObject {
            put("state", state)
            put("attributes", JsonObject(attributes.mapValues { JsonPrimitive(it.value) }))
        }.toString().toRequestBody(JSON)
        call(login, Request.Builder().url(api(login, "states/$entity")).post(body))
    }

    private suspend fun version(login: HomeAssistantLogin): String {
        val body = call(login, Request.Builder().url(api(login, "config")).get())
        val o = json.parseToJsonElement(body) as? JsonObject
        return o?.get("version")?.jsonPrimitive?.contentOrNull ?: "?"
    }

    /**
     * One template call lists the domain with each entity's room: the REST API has no areas otherwise.
     * Tab-separated lines, since names may hold almost anything else.
     */
    private suspend fun devices(domain: String): List<HomeDevice> {
        val login = login.first() ?: return emptyList()
        val template = "{% for s in states.$domain %}{{ s.entity_id }}\t{{ s.name | replace('\\t', ' ') | replace('\\n', ' ') }}\t" +
            "{{ area_name(s.entity_id) or '' }}\t{{ s.state }}\t{{ s.attributes.get('entity_id') is not none }}\t{{ s.attributes.get('device_class') or '' }}\n{% endfor %}"
        val body = buildJsonObject { put("template", template) }.toString().toRequestBody(JSON)
        val text = call(login, Request.Builder().url(api(login, "template")).post(body))
        return parseDevices(text)
    }

    private suspend fun call(login: HomeAssistantLogin, request: Request.Builder): String = withContext(Dispatchers.IO) {
        val r = try {
            http.newCall(request.header("Authorization", "Bearer ${login.token}").build()).execute()
        } catch (e: IOException) {
            throw HomeAssistantException("Home Assistant is niet bereikbaar op ${login.url}.")
        }
        r.use {
            when {
                it.code == 401 -> throw HomeAssistantException("Home Assistant weigert de token. Maak een nieuwe in je HA-profiel, onder Beveiliging.")
                !it.isSuccessful -> throw HomeAssistantException("Home Assistant gaf een fout (${it.code}).")
                else -> it.body?.string().orEmpty()
            }
        }
    }

    private fun api(login: HomeAssistantLogin, path: String): HttpUrl =
        "${login.url.trimEnd('/')}/api/$path".toHttpUrlOrNull() ?: throw HomeAssistantException("Ongeldig adres: ${login.url}")

    companion object {
        private const val TAG = "BUIS-ha"
        /** The snapshot scene BUIS keeps in HA; it lives until HA restarts and is overwritten each start. */
        const val SCENE_ID = "buis_voor_het_kijken"
        private const val TRANSITION_S = 2
        private val JSON = "application/json".toMediaType()

        /** "homeassistant.local:8123" → "http://homeassistant.local:8123"; null when it isn't an address. */
        fun normalize(input: String): String? {
            val t = input.trim().trimEnd('/')
            if (t.isEmpty()) return null
            val withScheme = if (t.startsWith("http://") || t.startsWith("https://")) t else "http://$t"
            val url = withScheme.toHttpUrlOrNull() ?: return null
            return withScheme.takeIf { url.host.isNotEmpty() }
        }

        /** Lines of "id<TAB>name<TAB>area<TAB>state<TAB>group<TAB>device class" → devices sorted by room, then name. */
        fun parseDevices(text: String): List<HomeDevice> = text.lineSequence()
            .mapNotNull { line ->
                val p = line.split('\t').map { it.trim() }
                if (p.size < 2 || p[0].isBlank()) null
                else HomeDevice(
                    id = p[0], name = p[1].ifEmpty { p[0] }, area = p.getOrNull(2).orEmpty(), state = p.getOrNull(3).orEmpty(),
                    group = p.getOrNull(4) == "True", deviceClass = p.getOrNull(5).orEmpty(),
                )
            }
            .sortedWith(compareBy({ it.area.isEmpty() }, { it.area.lowercase() }, { it.name.lowercase() }))
            .toList()

        /**
         * Real lights only: HA's light groups ("Woonkamer", "Beneden") hold the same lamps again, which a
         * snapshot would then restore twice; picking by room replaces them. Lights that are gone stay out.
         */
        fun pickableLights(all: List<HomeDevice>) = all.filter { !it.group && it.available }

        /**
         * Speakers, not every media player: tvs, a PlayStation, a Cast target or an integration's own player
         * ("F1 - System Replayspeler") aren't music in the room. When HA marks none as a speaker, everything
         * that isn't a tv or receiver.
         */
        fun pickableSpeakers(all: List<HomeDevice>): List<HomeDevice> {
            val present = all.filter { it.available }
            return present.filter { it.deviceClass == "speaker" }.ifEmpty { present.filter { it.deviceClass !in setOf("tv", "receiver") } }
        }
    }
}
