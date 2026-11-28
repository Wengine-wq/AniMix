package app.animix.data.link

/**
 * What Horizon Link needs from the system, written once for both JVM targets (src/jvmShared):
 * TCP and UDP on the local network, and the cryptography that keeps a paired link private.
 */
internal expect object LinkNet {
    /** This device's IPv4 addresses on local networks (Wi-Fi, Ethernet), without loopback. */
    fun localAddresses(): List<String>

    /** Where a discovery beacon goes: each local network's broadcast address, and 255.255.255.255. */
    fun broadcastAddresses(): List<String>

    /**
     * Listens on [port] (or any free port when it is taken) and answers one framed request per
     * connection with [handler]. Null when nothing can listen.
     */
    fun serve(port: Int, handler: suspend (request: ByteArray, from: String) -> ByteArray): LinkServer?

    /** One framed request to host:port and its framed answer, within [timeoutMs]. */
    suspend fun request(host: String, port: Int, body: ByteArray, timeoutMs: Int = 8_000): ByteArray

    /** Binds the discovery port; null when another program holds it. */
    fun discovery(port: Int): LinkDiscovery?
}

internal interface LinkServer { val port: Int; fun close() }

internal interface LinkDiscovery {
    /** The next datagram and the address it came from; null once closed. */
    suspend fun receive(): Pair<ByteArray, String>?
    suspend fun send(body: ByteArray, host: String, port: Int)
    fun close()
}

internal expect object LinkCrypto {
    fun random(size: Int): ByteArray
    /** An ephemeral P-256 key pair for pairing: (private key in PKCS#8, public key in X.509). */
    fun keyPair(): Pair<ByteArray, ByteArray>
    fun agree(privateKey: ByteArray, peerPublic: ByteArray): ByteArray
    /** SHA-256 over length-prefixed parts, so no two different lists of parts hash alike. */
    fun sha256(vararg parts: ByteArray): ByteArray
    fun hmac(key: ByteArray, data: ByteArray): ByteArray
    /** AES-256-GCM: a fresh 12-byte nonce is prepended to the sealed text. */
    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray
    /** Null when the text was not sealed with [key] and [aad], or was changed on the way. */
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray?
    fun base64(bytes: ByteArray): String
    fun unbase64(text: String): ByteArray?
    fun equal(a: ByteArray, b: ByteArray): Boolean
}

/** A QR code of [text] as rows of dark modules, or null where it cannot be drawn. */
internal expect fun qrModules(text: String): List<BooleanArray>?

/** Android filters broadcast datagrams unless a multicast lock is held; returns its release. */
internal expect fun holdDiscoveryLock(): () -> Unit

/** Asks for local network access where the system wants it asked (Android 17); a no-op elsewhere. */
@androidx.compose.runtime.Composable
internal expect fun rememberLocalNetworkRequest(): () -> Unit
