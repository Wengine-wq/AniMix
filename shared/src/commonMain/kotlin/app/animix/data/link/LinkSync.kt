package app.animix.data.link

import app.animix.core.AppSettings
import app.animix.core.DiskStore
import app.animix.core.Platform
import app.animix.core.Settings
import app.animix.data.account.SyncJournal
import app.animix.data.account.SyncJson
import app.animix.data.account.SyncPayload
import app.animix.data.account.SyncUsage
import app.animix.data.account.SyncedPreferenceKeys
import app.animix.data.account.aggregateUsage
import app.animix.data.account.mergeAwards
import app.animix.data.account.mergeJson
import app.animix.data.account.mergeLibrary
import app.animix.data.account.usageDelta
import app.animix.data.account.usageUnion
import app.animix.data.achievements.Achievements
import app.animix.data.library.Library
import app.animix.data.library.LibraryData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Watch time without a server, never counted twice: every installation owns a grow-only counter of the
 * time it measured itself ([own]); counters of other devices only ever take the larger value
 * ([others]); the library's totals are always their sum. [sampled] is what the totals were when this
 * device last folded its own new time into [own].
 */
@Serializable internal data class LinkLedger(
    val own: SyncUsage = SyncUsage(),
    val sampled: SyncUsage = SyncUsage(),
    val others: Map<String, SyncUsage> = emptyMap(),
)

/** A three-way merge of two devices' collections over the last state they agreed on. */
internal fun mergeLinkPayload(base: SyncPayload, local: SyncPayload, remote: SyncPayload): SyncPayload {
    val counters = (local.usage.keys + remote.usage.keys).associateWith { key ->
        usageUnion(local.usage[key] ?: SyncUsage(), remote.usage[key] ?: SyncUsage())
    }
    val usage = aggregateUsage(counters.values)
    val library = mergeLibrary(base.library, local.library, remote.library)
        .copy(watchDays = usage.days, usage = usage.years, watchRemainderMs = 0, syncReceipt = null)
    val preferences = mergeJson(base.preferences, local.preferences, remote.preferences) as? JsonObject ?: local.preferences
    return SyncPayload(library = library, achievements = mergeAwards(local.achievements, remote.achievements),
        preferences = preferences, usage = counters)
}

/**
 * The collection side of Horizon Link: what this device sends to a paired one, how an agreed result is
 * applied here, and the last agreed state per peer for the next three-way merge. Profile pictures follow
 * by file name and are fetched from the peer when this device does not have them.
 */
internal class LinkSync(
    private val library: Library,
    private val achievements: Achievements,
    private val settings: AppSettings,
    private val store: DiskStore,
) {
    private var ledger: LinkLedger? = null
    lateinit var device: String

    private suspend fun ledger(): LinkLedger = ledger ?: run {
        val saved = store.readChecked(LEDGER)?.let { runCatching { SyncJson.decodeFromString<LinkLedger>(it) }.getOrNull() }
        saved ?: seed().also { save(it) }
    }.also { ledger = it }

    /**
     * The first link on this device. When it was signed in to the AniMix account, the account's last
     * saved counters already say how much each device watched: they are kept as they were, so two
     * devices that synced through the server do not both claim the same hours now.
     */
    private suspend fun seed(): LinkLedger {
        val current = library.state.value.let { SyncUsage(it.watchDays, it.usage) }
        val owner = store.readChecked("sync-owner.txt")?.trim()?.takeIf { it.isNotEmpty() }
        val journal = owner?.let { id -> store.readChecked("sync-journal-$id.json")?.let { runCatching { SyncJson.decodeFromString<SyncJournal>(it) }.getOrNull() } }
        val cloud = journal?.base ?: return LinkLedger(own = current, sampled = current)
        return LinkLedger(own = usageDelta(current, journal.sampledUsage, journal.ownedUsage), sampled = current,
            others = cloud.usage - device)
    }

    private suspend fun save(value: LinkLedger) { store.writeChecked(LEDGER, SyncJson.encodeToString(value)); ledger = value }

    /** What this device holds now, with its newest own watch time folded into its counter. */
    suspend fun snapshot(): SyncPayload {
        achievements.flush()
        val data = library.state.value
        val totals = SyncUsage(data.watchDays, data.usage)
        val before = ledger()
        val folded = before.copy(own = usageDelta(totals, before.sampled, before.own), sampled = totals)
        if (folded != before) save(folded)
        return SyncPayload(
            library = data.copy(watchRemainderMs = 0, syncReceipt = null),
            achievements = achievements.syncState.value,
            preferences = preferences(settings.state.value),
            usage = folded.others + (device to folded.own),
        )
    }

    suspend fun base(peer: String): SyncPayload = store.readChecked(baseFile(peer))?.let {
        runCatching { SyncJson.decodeFromString<SyncPayload>(it) }.getOrNull()
    } ?: seedBase()

    /** Before a first link: the account's last saved copy, when there is one, is what both devices last agreed on. */
    private suspend fun seedBase(): SyncPayload {
        val owner = store.readChecked("sync-owner.txt")?.trim()?.takeIf { it.isNotEmpty() } ?: return SyncPayload()
        return store.readChecked("sync-journal-$owner.json")?.let { runCatching { SyncJson.decodeFromString<SyncJournal>(it) }.getOrNull() }
            ?.base?.copy(summary = null) ?: SyncPayload()
    }

    suspend fun forget(peer: String) { store.delete(baseFile(peer)) }

    /**
     * Applies [agreed] here. [sent] is the snapshot it was merged from: whatever changed on this device
     * while the devices talked is merged over it, and time watched meanwhile stays this device's own.
     */
    suspend fun apply(peer: String, sent: SyncPayload, agreed: SyncPayload, fetchMedia: suspend (String) -> ByteArray?) {
        val before = ledger()
        var next = before
        library.applySynced { live ->
            val merged = mergeLibrary(sent.library, live, agreed.library)
            val liveTotals = SyncUsage(live.watchDays, live.usage)
            val own = usageUnion(usageDelta(liveTotals, before.sampled, before.own), agreed.usage[device] ?: SyncUsage())
            val counters = agreed.usage - device + (device to own)
            val totals = aggregateUsage(counters.values)
            next = LinkLedger(own = own, sampled = totals, others = counters - device)
            merged.copy(watchDays = totals.days, usage = totals.years, watchRemainderMs = live.watchRemainderMs, syncReceipt = live.syncReceipt)
        }
        save(next)
        library.flush()
        achievements.applySynced(agreed.achievements)
        settings.update { current ->
            val snapshot = SyncJson.encodeToJsonElement(Settings.serializer(), current).jsonObject
            val live = preferences(current)
            val merged = mergeJson(sent.preferences, live, agreed.preferences) as? JsonObject ?: live
            SyncJson.decodeFromJsonElement(Settings.serializer(), JsonObject(snapshot + merged))
        }
        settings.flush()
        store.writeChecked(baseFile(peer), SyncJson.encodeToString(agreed))
        fetchMissingMedia(fetchMedia)
    }

    private suspend fun fetchMissingMedia(fetch: suspend (String) -> ByteArray?) {
        val profile = library.state.value.profile
        for (name in listOfNotNull(profile.avatar?.localFileName, profile.banner?.localFileName)) {
            if (!name.matches(MediaName)) continue
            val path = Path(Platform.dataDir, "profile-media", name)
            if (SystemFileSystem.exists(path)) continue
            val bytes = runCatching { fetch(name) }.getOrNull()?.takeIf { it.size in 1..MaxMedia } ?: continue
            withContext(Dispatchers.IO) {
                SystemFileSystem.createDirectories(Path(Platform.dataDir, "profile-media"))
                SystemFileSystem.sink(path).buffered().use { it.write(bytes) }
            }
        }
    }

    /** A profile picture this device holds, for a peer that lacks it. */
    suspend fun media(name: String): ByteArray? {
        if (!name.matches(MediaName)) return null
        val profile = library.state.value.profile
        if (name != profile.avatar?.localFileName && name != profile.banner?.localFileName) return null
        val path = Path(Platform.dataDir, "profile-media", name)
        return withContext(Dispatchers.IO) {
            runCatching {
                if ((SystemFileSystem.metadataOrNull(path)?.size ?: 0) !in 1..MaxMedia.toLong()) null
                else SystemFileSystem.source(path).buffered().use { it.readByteArray() }
            }.getOrNull()
        }
    }

    private fun preferences(value: Settings): JsonObject =
        JsonObject(SyncJson.encodeToJsonElement(Settings.serializer(), value).jsonObject.filterKeys { it in SyncedPreferenceKeys })

    private fun baseFile(peer: String) = "link-base-${peer.filter { it.isLetterOrDigit() || it == '-' }.take(80)}.json"

    private companion object {
        const val LEDGER = "link-ledger.json"
        const val MaxMedia = 4_194_304
        val MediaName = Regex("[A-Za-z0-9_-]+\\.png")
    }
}

/** Whether two snapshots hold the same collection, so an unchanged link costs no merge. */
internal fun LibraryData.sameAs(other: LibraryData): Boolean = copy(savedAt = 0, watchRemainderMs = 0, syncReceipt = null) ==
    other.copy(savedAt = 0, watchRemainderMs = 0, syncReceipt = null)
