package app.animix.data.link

import app.animix.core.AppLog
import app.animix.core.AppSettings
import app.animix.core.DiskStore
import app.animix.core.Platform
import app.animix.core.deviceName
import app.animix.core.nowMillis
import app.animix.data.account.HorizonHandoff
import app.animix.data.account.HorizonPlayback
import app.animix.data.account.SyncJson
import app.animix.data.account.SyncPayload
import app.animix.data.account.SyncedPreferenceKeys
import app.animix.data.achievements.Achievements
import app.animix.data.library.Library
import app.animix.data.playback.NativePlayer
import app.animix.model.Anime
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.json.jsonObject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A device this one is linked with: its name, the shared key and where it was last heard from. */
@Serializable data class LinkPeer(
    val id: String,
    val name: String,
    val platform: String,
    internal val key: String,
    val host: String? = null,
    val port: Int = 0,
    val pairedAt: Long = 0,
    val lastSyncAt: Long? = null,
)

/** An unlinked AniMix on the same network that is waiting to be linked right now. */
data class NearbyDevice(val id: String, val name: String, val platform: String, val host: String, val port: Int, val seenAt: Long)

/** This device's open invitation: the code to type on the other device and the link its camera reads. */
data class PairingOffer(val code: String, val link: String, val expiresAt: Long)

/** A QR code read by the system camera: the device it names, waiting for «Связать». */
data class PairRequest(val id: String, val name: String, val hosts: List<String>, val port: Int, val token: String)

data class LinkState(
    val running: Boolean = false,
    val peers: List<LinkPeer> = emptyList(),
    /** When each linked device was last heard from. */
    val seen: Map<String, Long> = emptyMap(),
    /** What a linked device is playing right now, from its last answer. */
    val playing: Map<String, HorizonPlayback> = emptyMap(),
    val nearby: List<NearbyDevice> = emptyList(),
    val offer: PairingOffer? = null,
    val request: PairRequest? = null,
    val pairing: Boolean = false,
    val syncing: Set<String> = emptySet(),
    /** Linked devices that forgot this one (unlinked there). */
    val revoked: Set<String> = emptySet(),
    val incoming: List<HorizonHandoff> = emptyList(),
    val error: String? = null,
    /** No Wi-Fi or Ethernet address at all: nothing can be found. */
    val offline: Boolean = false,
) {
    fun online(id: String, now: Long = nowMillis()): Boolean = seen[id]?.let { now - it in -5_000..OnlineWindow } == true
}

class LinkException(message: String) : Exception(message)

@Serializable private data class LinkPeers(val peers: List<LinkPeer> = emptyList())

@Serializable private data class Beacon(val a: String = Magic, val v: Int = 1, val id: String, val n: String, val pl: String, val p: Int,
    val pair: Boolean = false, val rev: String = "")

@Serializable internal data class Outer(
    val type: String,
    val from: String? = null,
    val to: String? = null,
    val box: String? = null,
    val error: String? = null,
    val ok: Boolean? = null,
    val id: String? = null,
    val name: String? = null,
    val platform: String? = null,
    val port: Int? = null,
    val pub: String? = null,
    val session: String? = null,
    val proof: String? = null,
)

@Serializable internal data class Inner(
    val t: Long,
    val n: String,
    val op: String,
    val ok: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val port: Int? = null,
    val name: String? = null,
    val rev: String? = null,
    val payload: SyncPayload? = null,
    val playback: HorizonPlayback? = null,
    val handoff: HorizonHandoff? = null,
    val id: String? = null,
    val anime: String? = null,
    val episode: String? = null,
    val file: String? = null,
    val data: String? = null,
)

/**
 * Horizon Link without a server (1.5): AniMix on a phone and on a PC find each other on the same Wi-Fi,
 * are linked once with a six-digit code or a QR code, and from then on talk directly. Over the link
 * they keep one collection (lists, positions, watched ranges, awards, watch time, viewing preferences)
 * and hand an episode over from one screen to the other.
 *
 * Finding: a small UDP beacon on the local network every few seconds (no titles, no lists in it).
 * Linking: an ephemeral P-256 key exchange whose result is bound to the code, so the key never crosses
 * the network and a wrong code is noticed before anything is stored. Talking: one AES-GCM sealed
 * request per TCP connection, with a timestamp and a nonce against replays.
 */
class HorizonLink(
    private val library: Library,
    private val achievements: Achievements,
    private val settings: AppSettings,
    private val store: DiskStore,
    private val scope: CoroutineScope,
    private val playerDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    private val mutable = MutableStateFlow(LinkState())
    val state: StateFlow<LinkState> = mutable.asStateFlow()
    private val sync = LinkSync(library, achievements, settings, store)
    private val gate = Mutex()
    private val lifecycle = Mutex()
    private var device = ""
    private var label = ""
    private var loaded = false
    private var server: LinkServer? = null
    private var discovery: LinkDiscovery? = null
    private var session: Job? = null
    private var releaseLock: () -> Unit = {}
    private val attention = MutableStateFlow(0)
    private val runId = LinkCrypto.base64(LinkCrypto.random(4))
    @kotlin.concurrent.Volatile private var changes = 0L
    private val rev get() = "$runId.$changes"
    /** Per peer: its revision and ours when they last agreed. */
    private val agreed = MutableStateFlow(mapOf<String, Pair<String, String>>())
    private val lastAttempt = MutableStateFlow(mapOf<String, Long>())
    private val peerRev = MutableStateFlow(mapOf<String, String>())
    /** Nonces, pairing sessions and the open code are touched by requests on several threads at once. */
    private val serverLock = Mutex()
    private val nonces = ArrayDeque<String>()
    @kotlin.concurrent.Volatile private var secret: ByteArray? = null
    @kotlin.concurrent.Volatile private var code: String? = null
    private var failures = 0
    private val sessions = mutableMapOf<String, PendingPair>()
    @kotlin.concurrent.Volatile private var bound: Pair<NativePlayer, () -> HorizonPlayback>? = null
    @kotlin.concurrent.Volatile private var receiving: HorizonHandoff? = null
    @kotlin.concurrent.Volatile private var outgoing: String? = null
    @kotlin.concurrent.Volatile private var sourcePlayer: NativePlayer? = null

    private class PendingPair(val id: String, val name: String, val platform: String, val port: Int, val host: String,
        val ownPrivate: ByteArray, val ownPublic: ByteArray, val peerPublic: ByteArray, val at: Long)

    val deviceId: String get() = device
    /** The TCP port this device answers on while active; for tests and diagnostics. */
    internal val port: Int? get() = server?.port

    suspend fun start() {
        if (loaded) return
        device = store.readChecked("sync-device.txt")?.trim()?.takeIf { it.isNotEmpty() }
            ?: "device-${nowMillis()}-${Random.nextLong().toULong().toString(16)}".also { store.writeChecked("sync-device.txt", it) }
        sync.device = device
        val peers = store.readChecked(PeersFile)?.let { runCatching { SyncJson.decodeFromString<LinkPeers>(it) }.getOrNull() }?.peers.orEmpty()
        mutable.update { it.copy(peers = peers) }
        loaded = true
        scope.launch {
            label = withContext(Dispatchers.IO) { runCatching { deviceName() }.getOrDefault(Platform.name) }.take(64)
        }
        // Any change to what the link carries moves this device's revision; peers see it in the beacon.
        scope.launch {
            var first = true
            combine(library.state, achievements.syncState, settings.state) { lib, awards, prefs ->
                Triple(lib.copy(savedAt = 0, watchRemainderMs = 0, syncReceipt = null), awards,
                    SyncJson.encodeToJsonElement(app.animix.core.Settings.serializer(), prefs).jsonObject.filterKeys { it in SyncedPreferenceKeys })
            }.distinctUntilChanged().collect {
                if (first) { first = false; return@collect }
                changes++
                scheduleAutoSync()
            }
        }
    }

    /** While AniMix is in front: listen, announce and keep linked devices in step. Off in the background on Android. */
    fun setActive(value: Boolean) {
        desired = value
        scope.launch {
            // Calls may land out of order; each one only moves the link towards the latest wish.
            lifecycle.withLock { if (desired) open() else close() }
        }
    }

    @kotlin.concurrent.Volatile private var desired = false

    /** A screen showing devices: faster beacons and probes while it is open. Call the result on leave. */
    fun watch(): () -> Unit {
        attention.update { it + 1 }
        var released = false
        return { if (!released) { released = true; attention.update { it - 1 } } }
    }

    private suspend fun open() {
        if (session != null || !loaded) return
        val job = SupervisorJob()
        val work = CoroutineScope(scope.coroutineContext + job)
        releaseLock = holdDiscoveryLock()
        server = LinkNet.serve(TcpPort) { request, host -> handle(request, host) }
        discovery = LinkNet.discovery(UdpPort)
        session = job
        mutable.update { it.copy(running = server != null, offline = LinkNet.localAddresses().isEmpty(),
            error = if (server == null) "Не удалось открыть Horizon Link на этом устройстве." else null) }
        work.launch { listen() }
        work.launch { announce() }
        work.launch { probe() }
    }

    private fun close() {
        session?.cancel(); session = null
        discovery?.close(); discovery = null
        server?.close(); server = null
        releaseLock(); releaseLock = {}
        mutable.update { it.copy(running = false, nearby = emptyList()) }
    }

    // ---- Finding each other ----

    private suspend fun announce() {
        while (currentScopeActive()) {
            val offer = mutable.value.offer?.takeIf { it.expiresAt > nowMillis() }
            if (mutable.value.offer != null && offer == null) closePairing()
            val beacon = SyncJson.encodeToString(Beacon(id = device, n = label.ifEmpty { Platform.name }, pl = Platform.name,
                p = server?.port ?: TcpPort, pair = offer != null, rev = rev)).encodeToByteArray()
            val addresses = LinkNet.broadcastAddresses()
            mutable.update { it.copy(offline = LinkNet.localAddresses().isEmpty(),
                nearby = it.nearby.filter { near -> nowMillis() - near.seenAt < 8_000 }) }
            for (address in addresses) discovery?.send(beacon, address, UdpPort)
            delay(if (offer != null || attention.value > 0) 1_500 else 6_000)
        }
    }

    private suspend fun listen() {
        val socket = discovery ?: return
        while (currentScopeActive()) {
            val (bytes, host) = socket.receive() ?: break
            val beacon = runCatching { SyncJson.decodeFromString<Beacon>(bytes.decodeToString()) }.getOrNull() ?: continue
            if (beacon.a != Magic || beacon.id == device || beacon.p !in 1..65535) continue
            val now = nowMillis()
            val peer = mutable.value.peers.firstOrNull { it.id == beacon.id }
            if (peer != null) {
                heard(peer.id, now)
                if (peer.host != host || peer.port != beacon.p) updatePeer(peer.id) { it.copy(host = host, port = beacon.p) }
                peerRev.update { it + (peer.id to beacon.rev) }
                scheduleAutoSync(peer.id)
            } else if (beacon.pair) {
                val near = NearbyDevice(beacon.id, beacon.n.take(64), beacon.pl.take(16), host, beacon.p, now)
                mutable.update { it.copy(nearby = (it.nearby.filterNot { n -> n.id == near.id } + near)) }
            }
        }
    }

    /** Networks that drop broadcasts still let linked devices reach each other by their last address. */
    private suspend fun probe() {
        while (currentScopeActive()) {
            for (peer in mutable.value.peers) {
                if (mutable.value.online(peer.id) && attention.value == 0) continue
                if (peer.host == null || peer.port == 0) continue
                runCatching { hello(peer) }
            }
            delay(if (attention.value > 0) 4_000 else 20_000)
        }
    }

    private suspend fun hello(peer: LinkPeer) {
        val answer = call(peer, Inner(t = 0, n = "", op = "hello", port = server?.port, name = label, rev = rev), timeoutMs = 3_000)
        heard(peer.id, nowMillis())
        answer.rev?.let { value -> peerRev.update { it + (peer.id to value) } }
        answer.name?.takeIf { it.isNotBlank() && it != peer.name }?.let { name -> updatePeer(peer.id) { it.copy(name = name.take(64)) } }
        mutable.update { state -> state.copy(playing = if (answer.playback != null) state.playing + (peer.id to answer.playback) else state.playing - peer.id) }
        scheduleAutoSync(peer.id)
    }

    private fun heard(id: String, at: Long) = mutable.update { it.copy(seen = it.seen + (id to at), revoked = it.revoked - id) }

    private fun currentScopeActive() = session?.isActive == true

    // ---- Linking ----

    /** Opens this device to being linked: a code for typing and a QR link, both valid for five minutes. */
    fun openPairing() {
        val digits = (1..6).map { (LinkCrypto.random(1)[0].toInt() and 0xFF) % 10 }.joinToString("")
        val token = LinkCrypto.random(18)
        secret = token
        code = digits
        failures = 0
        val hosts = LinkNet.localAddresses().joinToString(",")
        val link = "animix-nh://link/pair?v=1&id=${device.encodeURLParameter()}&n=${label.ifEmpty { Platform.name }.encodeURLParameter()}" +
            "&h=$hosts&p=${server?.port ?: TcpPort}&t=${LinkCrypto.base64(token)}"
        mutable.update { it.copy(offer = PairingOffer(digits, link, nowMillis() + 5 * 60_000L), error = null) }
    }

    fun closePairing() {
        secret = null; code = null; sessions.clear()
        mutable.update { it.copy(offer = null) }
    }

    /** The QR link opened by the camera; true when it was a Horizon Link invitation. */
    fun handlesLink(link: String): Boolean {
        if (!link.startsWith("animix-nh://link")) return false
        val url = runCatching { Url(link) }.getOrNull() ?: return true
        val id = url.parameters["id"]?.takeIf { it.isNotBlank() && it != device } ?: return true
        val token = url.parameters["t"]?.takeIf { LinkCrypto.unbase64(it)?.size == 18 } ?: return true
        val port = url.parameters["p"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return true
        val hosts = url.parameters["h"].orEmpty().split(',').map { it.trim() }.filter { it.matches(Regex("[0-9.]{7,15}")) }
        if (hosts.isEmpty()) return true
        mutable.update { it.copy(request = PairRequest(id, url.parameters["n"].orEmpty().take(64).ifBlank { "Устройство" }, hosts, port, token)) }
        return true
    }

    fun dismissRequest() = mutable.update { it.copy(request = null) }

    /** Links with the device whose QR code was read. */
    suspend fun acceptRequest() {
        val request = mutable.value.request ?: return
        val token = LinkCrypto.unbase64(request.token) ?: return
        var last: Exception? = null
        for (host in request.hosts) {
            try {
                pair(host, request.port, token)
                mutable.update { it.copy(request = null) }
                return
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { last = error }
        }
        throw last ?: LinkException("Устройство не ответило.")
    }

    /** Links with a nearby device using the six digits it shows. */
    suspend fun pairWith(near: NearbyDevice, digits: String) {
        require(digits.length == 6 && digits.all { it.isDigit() })
        pair(near.host, near.port, digits.encodeToByteArray())
    }

    private suspend fun pair(host: String, port: Int, secret: ByteArray) {
        mutable.update { it.copy(pairing = true, error = null) }
        try {
            val (ownPrivate, ownPublic) = withContext(Dispatchers.Default) { LinkCrypto.keyPair() }
            val first = exchange(host, port, Outer(type = "pair1", id = device, name = label.ifEmpty { Platform.name }, platform = Platform.name,
                port = server?.port ?: TcpPort, pub = LinkCrypto.base64(ownPublic)))
            if (first.ok != true) throw LinkException(pairError(first.error))
            val peerId = first.id?.takeIf { it.isNotBlank() && it != device } ?: throw LinkException("Устройство ответило неполно.")
            val peerPublic = first.pub?.let(LinkCrypto::unbase64) ?: throw LinkException("Устройство ответило неполно.")
            val sessionId = first.session ?: throw LinkException("Устройство ответило неполно.")
            val shared = withContext(Dispatchers.Default) { LinkCrypto.agree(ownPrivate, peerPublic) }
            val key = deriveKey(shared, secret, peerPublic, ownPublic)
            val second = exchange(host, port, Outer(type = "pair2", id = device, session = sessionId,
                proof = LinkCrypto.base64(LinkCrypto.hmac(key, "B:$sessionId".encodeToByteArray()))))
            if (second.ok != true) throw LinkException(pairError(second.error))
            val proof = second.proof?.let(LinkCrypto::unbase64)
            if (proof == null || !LinkCrypto.equal(proof, LinkCrypto.hmac(key, "A:$sessionId".encodeToByteArray())))
                throw LinkException("Устройство не подтвердило код. Свяжите заново.")
            val peer = LinkPeer(peerId, first.name.orEmpty().take(64).ifBlank { "Устройство" }, first.platform.orEmpty().take(16),
                LinkCrypto.base64(sessionKey(key)), host, first.port?.takeIf { it in 1..65535 } ?: port, nowMillis())
            addPeer(peer)
            heard(peer.id, nowMillis())
            mutable.update { it.copy(nearby = it.nearby.filterNot { n -> n.id == peer.id }) }
            scope.launch { runCatching { synchronize(peer.id, manual = true) } }
        } finally {
            mutable.update { it.copy(pairing = false) }
        }
    }

    private fun pairError(code: String?) = when (code) {
        "code" -> "Неверный код. Посмотрите на другое устройство и введите его ещё раз."
        "closed" -> "На том устройстве окно связи уже закрыто. Откройте «Связать устройство» снова."
        "expired" -> "Код устарел — на том устройстве появился новый."
        else -> "Не удалось связать устройства. Проверьте, что они в одной сети Wi-Fi."
    }

    private fun deriveKey(shared: ByteArray, secret: ByteArray, publicA: ByteArray, publicB: ByteArray) =
        LinkCrypto.sha256("animix-link-v1".encodeToByteArray(), shared, secret, publicA, publicB)

    private fun sessionKey(key: ByteArray) = LinkCrypto.sha256("animix-link-key".encodeToByteArray(), key)

    private suspend fun exchange(host: String, port: Int, message: Outer, timeoutMs: Int = 8_000): Outer {
        val answer = try { LinkNet.request(host, port, SyncJson.encodeToString(message).encodeToByteArray(), timeoutMs) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { throw LinkException("Устройство не отвечает. Проверьте, что AniMix открыт на нём и оба устройства в одной сети.") }
        return runCatching { SyncJson.decodeFromString<Outer>(answer.decodeToString()) }.getOrNull()
            ?: throw LinkException("Устройство ответило неполно.")
    }

    /** Removes the link here and, when the other device is reachable, there too. */
    suspend fun unpair(id: String) {
        val peer = mutable.value.peers.firstOrNull { it.id == id } ?: return
        runCatching { withTimeoutOrNull(3_000) { call(peer, Inner(t = 0, n = "", op = "unpair"), timeoutMs = 2_500) } }
        removePeer(id)
    }

    fun rename(id: String, name: String) {
        scope.launch { updatePeer(id) { it.copy(name = name.trim().take(64).ifBlank { it.name }) } }
    }

    private suspend fun addPeer(peer: LinkPeer) {
        mutable.update { it.copy(peers = it.peers.filterNot { p -> p.id == peer.id } + peer, revoked = it.revoked - peer.id) }
        savePeers()
    }

    private suspend fun removePeer(id: String) {
        mutable.update { it.copy(peers = it.peers.filterNot { p -> p.id == id }, seen = it.seen - id, playing = it.playing - id, revoked = it.revoked - id) }
        agreed.update { it - id }; peerRev.update { it - id }
        savePeers()
        sync.forget(id)
    }

    private suspend fun updatePeer(id: String, change: (LinkPeer) -> LinkPeer) {
        mutable.update { state -> state.copy(peers = state.peers.map { if (it.id == id) change(it) else it }) }
        savePeers()
    }

    private suspend fun savePeers() = store.writeChecked(PeersFile, SyncJson.encodeToString(LinkPeers(mutable.value.peers)))

    // ---- Talking ----

    private suspend fun call(peer: LinkPeer, message: Inner, timeoutMs: Int = 10_000): Inner {
        val key = LinkCrypto.unbase64(peer.key) ?: throw LinkException("Связь повреждена. Свяжите устройства заново.")
        val host = peer.host ?: throw LinkException("Устройство ещё не найдено в сети.")
        val inner = message.copy(t = nowMillis(), n = LinkCrypto.base64(LinkCrypto.random(12)), port = server?.port ?: message.port)
        val box = LinkCrypto.seal(key, SyncJson.encodeToString(inner).encodeToByteArray(), aad("req", device, peer.id))
        val outer = exchange(host, peer.port, Outer(type = "sealed", from = device, to = peer.id, box = LinkCrypto.base64(box)), timeoutMs)
        if (outer.type == "error") {
            if (outer.error == "unknown") mutable.update { it.copy(revoked = it.revoked + peer.id) }
            throw LinkException(if (outer.error == "unknown") "«${peer.name}» больше не связано с этим устройством." else "Устройство отказало.")
        }
        val sealed = outer.box?.let(LinkCrypto::unbase64) ?: throw LinkException("Устройство ответило неполно.")
        val plain = LinkCrypto.open(key, sealed, aad("res", peer.id, device)) ?: throw LinkException("Ответ не прошёл проверку.")
        val answer = SyncJson.decodeFromString<Inner>(plain.decodeToString())
        if (answer.n != inner.n) throw LinkException("Ответ не прошёл проверку.")
        return answer
    }

    private fun aad(direction: String, from: String, to: String) = "animix-link|$direction|$from|$to".encodeToByteArray()

    private suspend fun handle(request: ByteArray, host: String): ByteArray {
        val outer = runCatching { SyncJson.decodeFromString<Outer>(request.decodeToString()) }.getOrNull()
            ?: return reply(Outer(type = "error", error = "format"))
        return try {
            reply(when (outer.type) {
                "pair1" -> pairFirst(outer, host)
                "pair2" -> pairSecond(outer, host)
                "sealed" -> sealed(outer, host)
                else -> Outer(type = "error", error = "format")
            })
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Exception) {
            AppLog.failure("HorizonLink", "request_failed", error)
            reply(Outer(type = "error", error = "failed"))
        }
    }

    private fun reply(outer: Outer) = SyncJson.encodeToString(outer).encodeToByteArray()

    private suspend fun pairFirst(outer: Outer, host: String): Outer = serverLock.withLock {
        if (secret == null || mutable.value.offer == null) return@withLock Outer(type = "pair", ok = false, error = "closed")
        val id = outer.id?.takeIf { it.isNotBlank() && it != device && it.length <= 100 } ?: return@withLock Outer(type = "pair", ok = false, error = "format")
        val peerPublic = outer.pub?.let(LinkCrypto::unbase64) ?: return@withLock Outer(type = "pair", ok = false, error = "format")
        val (ownPrivate, ownPublic) = withContext(Dispatchers.Default) { LinkCrypto.keyPair() }
        val sessionId = LinkCrypto.base64(LinkCrypto.random(12))
        val now = nowMillis()
        sessions.entries.removeAll { now - it.value.at > 60_000 }
        if (sessions.size > 8) return@withLock Outer(type = "pair", ok = false, error = "busy")
        sessions[sessionId] = PendingPair(id, outer.name.orEmpty().take(64).ifBlank { "Устройство" }, outer.platform.orEmpty().take(16),
            outer.port?.takeIf { it in 1..65535 } ?: TcpPort, host, ownPrivate, ownPublic, peerPublic, now)
        Outer(type = "pair", ok = true, id = device, name = label.ifEmpty { Platform.name }, platform = Platform.name,
            port = server?.port ?: TcpPort, pub = LinkCrypto.base64(ownPublic), session = sessionId)
    }

    private suspend fun pairSecond(outer: Outer, host: String): Outer = serverLock.withLock {
        val sessionId = outer.session ?: return@withLock Outer(type = "pair", ok = false, error = "format")
        val pending = sessions.remove(sessionId) ?: return@withLock Outer(type = "pair", ok = false, error = "closed")
        if (pending.id != outer.id || pending.host != host) return@withLock Outer(type = "pair", ok = false, error = "format")
        val token = secret ?: return@withLock Outer(type = "pair", ok = false, error = "closed")
        val digits = code
        val proof = outer.proof?.let(LinkCrypto::unbase64) ?: return@withLock Outer(type = "pair", ok = false, error = "format")
        val shared = withContext(Dispatchers.Default) { LinkCrypto.agree(pending.ownPrivate, pending.peerPublic) }
        val key = listOfNotNull(token, digits?.encodeToByteArray()).map { deriveKey(shared, it, pending.ownPublic, pending.peerPublic) }
            .firstOrNull { LinkCrypto.equal(proof, LinkCrypto.hmac(it, "B:$sessionId".encodeToByteArray())) }
        if (key == null) {
            // Five wrong codes and the code changes: guessing gets nowhere.
            failures++
            if (failures >= 5) { openPairing(); return@withLock Outer(type = "pair", ok = false, error = "expired") }
            return@withLock Outer(type = "pair", ok = false, error = "code")
        }
        addPeer(LinkPeer(pending.id, pending.name, pending.platform, LinkCrypto.base64(sessionKey(key)), host, pending.port, nowMillis()))
        heard(pending.id, nowMillis())
        closePairing()
        Outer(type = "pair", ok = true, proof = LinkCrypto.base64(LinkCrypto.hmac(key, "A:$sessionId".encodeToByteArray())))
    }

    private suspend fun sealed(outer: Outer, host: String): Outer {
        val from = outer.from ?: return Outer(type = "error", error = "format")
        val peer = mutable.value.peers.firstOrNull { it.id == from } ?: return Outer(type = "error", error = "unknown")
        if (outer.to != null && outer.to != device) return Outer(type = "error", error = "unknown")
        val key = LinkCrypto.unbase64(peer.key) ?: return Outer(type = "error", error = "unknown")
        val plain = outer.box?.let(LinkCrypto::unbase64)?.let { LinkCrypto.open(key, it, aad("req", from, device)) }
            ?: return Outer(type = "error", error = "auth")
        val inner = SyncJson.decodeFromString<Inner>(plain.decodeToString())
        if (kotlin.math.abs(nowMillis() - inner.t) > ClockSkew || !fresh(inner.n)) return Outer(type = "error", error = "replay")
        heard(peer.id, nowMillis())
        val port = inner.port?.takeIf { it in 1..65535 } ?: peer.port
        if (peer.host != host || peer.port != port) updatePeer(peer.id) { it.copy(host = host, port = port) }
        inner.rev?.let { value -> peerRev.update { it + (peer.id to value) } }
        val answer = answer(peer, inner).copy(t = nowMillis(), n = inner.n)
        val box = LinkCrypto.seal(key, SyncJson.encodeToString(answer).encodeToByteArray(), aad("res", device, from))
        return Outer(type = "sealed", from = device, box = LinkCrypto.base64(box))
    }

    private suspend fun fresh(nonce: String): Boolean = serverLock.withLock {
        if (nonce.isEmpty() || nonce in nonces) return@withLock false
        nonces.addLast(nonce)
        while (nonces.size > 4096) nonces.removeFirst()
        true
    }

    private suspend fun answer(peer: LinkPeer, inner: Inner): Inner = when (inner.op) {
        "hello" -> {
            scheduleAutoSync(peer.id)
            Inner(t = 0, n = "", op = "hello", name = label, rev = rev, playback = currentPlayback())
        }
        "sync" -> respondSync(peer, inner)
        "media" -> Inner(t = 0, n = "", op = "media", data = inner.file?.let { sync.media(it) }?.let(LinkCrypto::base64), ok = true)
        "handoff" -> {
            val handoff = inner.handoff
            if (handoff == null || handoff.target != device || handoff.source != peer.id) Inner(t = 0, n = "", op = "handoff", ok = false)
            else {
                mutable.update { it.copy(incoming = it.incoming.filterNot { item -> item.source == peer.id } + handoff) }
                Inner(t = 0, n = "", op = "handoff")
            }
        }
        "claimed" -> {
            claimed(inner.id, inner.anime, inner.episode)
            Inner(t = 0, n = "", op = "claimed")
        }
        "unpair" -> {
            scope.launch { removePeer(peer.id) }
            Inner(t = 0, n = "", op = "unpair")
        }
        else -> Inner(t = 0, n = "", op = inner.op, ok = false, error = "unknown")
    }

    // ---- One collection ----

    /** Syncs with every linked device that is reachable now. */
    fun syncAll() {
        scope.launch { mutable.value.peers.filter { mutable.value.online(it.id) }.forEach { runCatching { synchronize(it.id, manual = true) } } }
    }

    private fun scheduleAutoSync(only: String? = null) {
        if (session == null) return
        scope.launch {
            delay(1_500)
            val now = nowMillis()
            for (peer in mutable.value.peers) {
                if (only != null && peer.id != only) continue
                if (!mutable.value.online(peer.id) || peer.id in mutable.value.syncing || peer.id in mutable.value.revoked) continue
                val (theirs, ours) = agreed.value[peer.id] ?: ("" to "")
                val current = peerRev.value[peer.id]
                val stale = theirs != current || ours != rev
                val since = now - (lastAttempt.value[peer.id] ?: 0)
                if (!stale || since < AutoInterval) continue
                // Only one side starts, the other answers: the lower id, or whoever alone has news.
                if (theirs == current || device < peer.id || since > AutoInterval * 3)
                    runCatching { synchronize(peer.id, manual = false) }
            }
        }
    }

    /** One exchange with [id]: both devices end up with the same merged collection. */
    suspend fun synchronize(id: String, manual: Boolean) {
        val peer = mutable.value.peers.firstOrNull { it.id == id } ?: return
        lastAttempt.update { it + (id to nowMillis()) }
        repeat(5) { attempt ->
            val outcome = gate.withLock {
                mutable.update { it.copy(syncing = it.syncing + id, error = null) }
                try {
                    val sent = sync.snapshot()
                    val answer = call(peer, Inner(t = 0, n = "", op = "sync", payload = sent, rev = rev), timeoutMs = 45_000)
                    if (answer.busy) return@withLock false
                    val merged = answer.payload ?: throw LinkException("Устройство не прислало данные.")
                    if (merged.version != 1) throw LinkException("На другом устройстве другая версия AniMix. Обновите оба.")
                    val current = mutable.value.peers.firstOrNull { it.id == id } ?: peer
                    sync.apply(id, sent, merged) { file -> call(current, Inner(t = 0, n = "", op = "media", file = file), 20_000).data?.let(LinkCrypto::unbase64) }
                    answer.rev?.let { value -> peerRev.update { it + (id to value) } }
                    updatePeer(id) { it.copy(lastSyncAt = nowMillis()) }
                    // Our own change counter moves once the merged state lands; that is the agreed revision.
                    delay(50)
                    agreed.update { it + (id to ((peerRev.value[id] ?: "") to rev)) }
                    true
                } catch (cancel: CancellationException) { throw cancel }
                catch (error: Exception) {
                    AppLog.failure("HorizonLink", "sync_failed", error)
                    if (manual) mutable.update { it.copy(error = (error as? LinkException)?.message ?: "Не удалось синхронизировать. Повторим, когда устройство будет рядом.") }
                    true
                } finally {
                    mutable.update { it.copy(syncing = it.syncing - id) }
                }
            }
            if (outcome) return
            delay(1_000L + Random.nextLong(1_500) * (attempt + 1))
        }
        if (manual) mutable.update { it.copy(error = "«${peer.name}» сейчас занято другим обменом. Повторите через минуту.") }
    }

    private suspend fun respondSync(peer: LinkPeer, inner: Inner): Inner {
        val remote = inner.payload ?: return Inner(t = 0, n = "", op = "sync", ok = false, error = "format")
        if (remote.version != 1) return Inner(t = 0, n = "", op = "sync", ok = false, error = "version")
        if (!gate.tryLock()) return Inner(t = 0, n = "", op = "sync", busy = true)
        try {
            mutable.update { it.copy(syncing = it.syncing + peer.id) }
            val local = sync.snapshot()
            val merged = withContext(Dispatchers.Default) { mergeLinkPayload(sync.base(peer.id), local, remote) }
            sync.apply(peer.id, local, merged) { file -> call(peer, Inner(t = 0, n = "", op = "media", file = file), 20_000).data?.let(LinkCrypto::unbase64) }
            updatePeer(peer.id) { it.copy(lastSyncAt = nowMillis()) }
            inner.rev?.let { value -> peerRev.update { it + (peer.id to value) } }
            delay(50)
            agreed.update { it + (peer.id to ((peerRev.value[peer.id] ?: "") to rev)) }
            return Inner(t = 0, n = "", op = "sync", payload = merged, rev = rev)
        } finally {
            mutable.update { it.copy(syncing = it.syncing - peer.id) }
            gate.unlock()
        }
    }

    // ---- Handing an episode over ----

    private fun currentPlayback(): HorizonPlayback? = bound?.let { (player, create) ->
        if (player.state.value.ready && !player.state.value.ended) create() else null
    }

    fun bind(player: NativePlayer, anime: Anime, episode: String, dubbing: String, quality: () -> String): () -> Unit {
        bound = player to { HorizonPlayback(anime, episode, dubbing, quality(), player.state.value.positionMs, player.state.value.playing) }
        val pending = receiving?.takeIf { it.playback.anime.key == anime.key && it.playback.episode == episode && it.playback.dubbingKey == dubbing }
        val job = if (pending != null) scope.launch(playerDispatcher) {
            try {
                withTimeout(45_000) { player.state.first { it.ready } }
                player.seekTo(pending.playback.positionMs)
                if (!pending.playback.playing) player.pause()
                receiving = null
                mutable.value.peers.firstOrNull { it.id == pending.source }?.let { source ->
                    withContext(Dispatchers.IO) {
                        runCatching { call(source, Inner(t = 0, n = "", op = "claimed", id = pending.id, anime = anime.key, episode = episode)) }
                    }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.update { it.copy(error = "Не удалось продолжить с того же места.") } }
        } else null
        return { job?.cancel(); if (bound?.first === player) bound = null; if (sourcePlayer === player) sourcePlayer = null }
    }

    /** Sends the episode playing here to [target]; this player pauses when the other one has taken over. */
    suspend fun send(target: String) {
        val binding = bound ?: throw LinkException("Сначала откройте серию в плеере.")
        val peer = mutable.value.peers.firstOrNull { it.id == target } ?: throw LinkException("Устройство не связано.")
        val handoff = HorizonHandoff(LinkCrypto.base64(LinkCrypto.random(9)), device, target, binding.second())
        val answer = call(peer, Inner(t = 0, n = "", op = "handoff", handoff = handoff))
        if (!answer.ok) throw LinkException("«${peer.name}» не принял серию.")
        outgoing = handoff.id
        sourcePlayer = binding.first
    }

    /** Continues here what a linked device is playing right now, and pauses it there. */
    fun pull(from: String): HorizonHandoff? {
        val playback = mutable.value.playing[from] ?: return null
        return HorizonHandoff(LinkCrypto.base64(LinkCrypto.random(9)), from, device, playback).also { receiving = it }
    }

    fun receive(item: HorizonHandoff) {
        receiving = item
        mutable.update { it.copy(incoming = it.incoming.filterNot { other -> other.id == item.id }) }
    }

    fun decline(item: HorizonHandoff) = mutable.update { it.copy(incoming = it.incoming.filterNot { other -> other.id == item.id }) }

    fun clearError() = mutable.update { it.copy(error = null) }

    private suspend fun claimed(id: String?, anime: String?, episode: String?) = withContext(playerDispatcher) {
        val playing = bound?.second?.invoke()
        val matches = (id != null && id == outgoing) || (playing != null && playing.anime.key == anime && playing.episode == episode)
        if (matches) {
            (sourcePlayer ?: bound?.first)?.pause()
            sourcePlayer = null
            outgoing = null
        }
    }

    private companion object {
        const val PeersFile = "link-peers.json"
        const val TcpPort = 47811
        const val UdpPort = 47810
        const val ClockSkew = 30 * 60_000L
        const val AutoInterval = 60_000L
    }
}

private const val Magic = "animix-link"
private const val OnlineWindow = 30_000L
