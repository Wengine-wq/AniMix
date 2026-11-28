package app.animix.data.link

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The longest message a peer may send: a large library with every watched range fits many times over. */
private const val MAX_FRAME = 48 * 1024 * 1024

private fun DataInputStream.readFrame(): ByteArray {
    val size = readInt()
    if (size !in 0..MAX_FRAME) throw SocketException("Frame too large")
    return ByteArray(size).also { readFully(it) }
}

private fun DataOutputStream.writeFrame(body: ByteArray) { writeInt(body.size); write(body); flush() }

private fun usableInterfaces(): List<NetworkInterface> = runCatching {
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter {
        runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false)
    }
}.getOrDefault(emptyList())

internal actual object LinkNet {
    actual fun localAddresses(): List<String> = usableInterfaces().flatMap { network ->
        network.interfaceAddresses.mapNotNull { (it.address as? Inet4Address)?.takeIf { address -> address.isSiteLocalAddress }?.hostAddress }
    }.distinct()

    actual fun broadcastAddresses(): List<String> = (usableInterfaces().flatMap { network ->
        network.interfaceAddresses.mapNotNull { address -> address.broadcast?.hostAddress?.takeIf { (address.address as? Inet4Address)?.isSiteLocalAddress == true } }
    } + "255.255.255.255").distinct()

    actual fun serve(port: Int, handler: suspend (request: ByteArray, from: String) -> ByteArray): LinkServer? {
        val socket = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(port)) } }
            .recoverCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) } }
            .getOrNull() ?: return null
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: Exception) { if (socket.isClosed) break else continue }
                launch {
                    client.use { connection ->
                        runCatching {
                            connection.soTimeout = 20_000
                            val input = DataInputStream(connection.getInputStream().buffered())
                            val output = DataOutputStream(connection.getOutputStream().buffered())
                            val request = input.readFrame()
                            val answer = handler(request, connection.inetAddress.hostAddress ?: "")
                            output.writeFrame(answer)
                        }
                    }
                }
            }
        }
        return object : LinkServer {
            override val port: Int = socket.localPort
            override fun close() { runCatching { socket.close() }; scope.cancel() }
        }
    }

    actual suspend fun request(host: String, port: Int, body: ByteArray, timeoutMs: Int): ByteArray = withContext(Dispatchers.IO) {
        runInterruptible {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), minOf(timeoutMs, 4_000))
                socket.soTimeout = timeoutMs
                val output = DataOutputStream(socket.getOutputStream().buffered())
                output.writeFrame(body)
                DataInputStream(socket.getInputStream().buffered()).readFrame()
            }
        }
    }

    actual fun discovery(port: Int): LinkDiscovery? {
        val socket = runCatching {
            DatagramSocket(null as java.net.SocketAddress?).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(port)) }
        }.getOrNull() ?: return null
        return object : LinkDiscovery {
            override suspend fun receive(): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
                runInterruptible {
                    val buffer = ByteArray(2048)
                    val packet = DatagramPacket(buffer, buffer.size)
                    try { socket.receive(packet) } catch (_: SocketException) { return@runInterruptible null }
                    buffer.copyOf(packet.length) to (packet.address.hostAddress ?: "")
                }
            }
            override suspend fun send(body: ByteArray, host: String, port: Int) {
                withContext(Dispatchers.IO) {
                    runCatching { socket.send(DatagramPacket(body, body.size, InetAddress.getByName(host), port)) }
                }
            }
            override fun close() { runCatching { socket.close() } }
        }
    }
}

internal actual object LinkCrypto {
    private val secure = SecureRandom()
    actual fun random(size: Int): ByteArray = ByteArray(size).also(secure::nextBytes)

    actual fun keyPair(): Pair<ByteArray, ByteArray> {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), secure)
        val pair = generator.generateKeyPair()
        return pair.private.encoded to pair.public.encoded
    }

    actual fun agree(privateKey: ByteArray, peerPublic: ByteArray): ByteArray {
        val factory = KeyFactory.getInstance("EC")
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(factory.generatePrivate(PKCS8EncodedKeySpec(privateKey)))
        agreement.doPhase(factory.generatePublic(X509EncodedKeySpec(peerPublic)), true)
        return agreement.generateSecret()
    }

    actual fun sha256(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run {
        parts.forEach { part -> update(part.size.toString().toByteArray()); update(':'.code.toByte()); update(part) }
        digest()
    }

    actual fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    actual fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        val nonce = random(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        return nonce + cipher.doFinal(plain)
    }

    actual fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? = runCatching {
        require(sealed.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, 12))
        cipher.updateAAD(aad)
        cipher.doFinal(sealed, 12, sealed.size - 12)
    }.getOrNull()

    actual fun base64(bytes: ByteArray): String = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    actual fun unbase64(text: String): ByteArray? = runCatching { java.util.Base64.getUrlDecoder().decode(text) }.getOrNull()
    actual fun equal(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)
}

internal actual fun qrModules(text: String): List<BooleanArray>? = runCatching {
    val code = com.google.zxing.qrcode.encoder.Encoder.encode(text, com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
        mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
    val matrix = code.matrix
    List(matrix.height) { y -> BooleanArray(matrix.width) { x -> matrix.get(x, y).toInt() == 1 } }
}.getOrNull()
