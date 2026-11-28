package app.animix.data.link

import app.animix.core.AppSettings
import app.animix.core.DiskStore
import app.animix.data.achievements.Achievements
import app.animix.data.library.*
import app.animix.model.Anime
import java.nio.file.Files
import kotlinx.coroutines.*
import org.junit.Test
import kotlin.test.*

class HorizonLinkTest {
    private val anime = Anime.placeholder(21).copy(title = "One Piece", episodes = 12)

    private inner class Device(val root: java.io.File = Files.createTempDirectory("animix-link-").toFile()) {
        val disk = DiskStore(root.absolutePath)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val library = Library(disk, scope)
        val settings = AppSettings(disk, scope)
        val awards = Achievements(disk, scope, library, settings)
        val link = HorizonLink(library, awards, settings, disk, scope, playerDispatcher = Dispatchers.Default)
        suspend fun init() {
            settings.load(); library.load(); awards.load(); link.start(); link.setActive(true)
            withTimeout(10_000) { while (link.port == null) delay(20) }
        }
        fun near(other: Device) = NearbyDevice(other.link.deviceId, "Other", "Windows", "127.0.0.1", other.link.port!!, 0)
        suspend fun idle() = withTimeout(30_000) { while (link.state.value.syncing.isNotEmpty()) delay(20) }
        fun watch(start: Long, end: Long) {
            library.recordPlayback(anime, "1", PlaybackCredit(listOf(ViewedRange(start, end)), end - start), 60_000, null, null, end >= 60_000)
        }
        suspend fun close() { link.setActive(false); delay(100); scope.coroutineContext[Job]!!.cancelAndJoin(); root.deleteRecursively() }
    }

    @Test fun cryptoRoundTrip() {
        val (privateA, publicA) = LinkCrypto.keyPair()
        val (privateB, publicB) = LinkCrypto.keyPair()
        assertContentEquals(LinkCrypto.agree(privateA, publicB), LinkCrypto.agree(privateB, publicA))
        val key = LinkCrypto.sha256("k".encodeToByteArray())
        val sealed = LinkCrypto.seal(key, "hello".encodeToByteArray(), "aad".encodeToByteArray())
        assertEquals("hello", LinkCrypto.open(key, sealed, "aad".encodeToByteArray())?.decodeToString())
        assertNull(LinkCrypto.open(key, sealed, "other".encodeToByteArray()), "Another direction or peer must not open it")
        sealed[sealed.size - 1] = (sealed.last() + 1).toByte()
        assertNull(LinkCrypto.open(key, sealed, "aad".encodeToByteArray()), "A changed message is refused")
        assertNotNull(qrModules("animix-nh://link/pair?v=1&id=device-1&h=192.168.1.5&p=47811&t=abc"))
    }

    @Test fun wrongCodeIsRefusedAndRightCodeLinksBothSides() = runBlocking<Unit> {
        val a = Device(); val b = Device()
        try {
            a.init(); b.init()
            a.link.openPairing()
            val code = a.link.state.value.offer!!.code
            val wrong = if (code == "000000") "111111" else "000000"
            assertFailsWith<LinkException> { b.link.pairWith(b.near(a), wrong) }
            assertTrue(a.link.state.value.peers.isEmpty() && b.link.state.value.peers.isEmpty())
            b.link.pairWith(b.near(a), code)
            assertEquals(a.link.deviceId, b.link.state.value.peers.single().id)
            withTimeout(5_000) { while (a.link.state.value.peers.isEmpty()) delay(20) }
            assertEquals(b.link.deviceId, a.link.state.value.peers.single().id)
            assertNull(a.link.state.value.offer, "The code closes once used")
        } finally { a.close(); b.close() }
    }

    @Test fun linkedDevicesConvergeWithoutCountingTimeTwice() = runBlocking<Unit> {
        val a = Device(); val b = Device()
        try {
            a.init(); b.init()
            a.link.openPairing()
            b.link.pairWith(b.near(a), a.link.state.value.offer!!.code)
            b.idle(); a.idle()
            a.library.setStatus(anime, ListStatus.Watching); a.library.saveEpisodePosition(anime, "1", 20_000)
            a.watch(0, 30_000); b.watch(0, 10_000)
            b.library.setScore(anime, 9)
            b.link.synchronize(a.link.deviceId, manual = true); a.idle(); b.idle()
            for (device in listOf(a, b)) {
                val data = device.library.state.value
                assertEquals(ListStatus.Watching, data.entry(anime)?.status)
                assertEquals(9, data.entry(anime)?.score)
                assertEquals(40, data.watchDays.values.sum(), "Each device's own time counts once")
            }
            // Repeated exchanges agree and add nothing.
            a.link.synchronize(b.link.deviceId, manual = true); b.link.synchronize(a.link.deviceId, manual = true)
            assertEquals(40, a.library.state.value.watchDays.values.sum())
            assertEquals(40, b.library.state.value.watchDays.values.sum())
            a.watch(30_000, 45_000)
            b.link.synchronize(a.link.deviceId, manual = true)
            assertEquals(55, b.library.state.value.watchDays.values.sum())
            assertEquals(55, a.library.state.value.watchDays.values.sum())
            assertNull(a.link.state.value.error); assertNull(b.link.state.value.error)
        } finally { a.close(); b.close() }
    }

    @Test fun unlinkingRemovesTheLinkOnBothSides() = runBlocking<Unit> {
        val a = Device(); val b = Device()
        try {
            a.init(); b.init()
            a.link.openPairing()
            b.link.pairWith(b.near(a), a.link.state.value.offer!!.code)
            b.idle(); a.idle()
            b.link.unpair(a.link.deviceId)
            assertTrue(b.link.state.value.peers.isEmpty())
            withTimeout(5_000) { while (a.link.state.value.peers.isNotEmpty()) delay(20) }
        } finally { a.close(); b.close() }
    }
}
