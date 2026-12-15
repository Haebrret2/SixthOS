package com.sixthos.app.time

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class ClockSyncStatus(
    val synced: Boolean = false,
    val offsetMs: Long = 0L,
    val lastSyncWallMs: Long = 0L,
    val syncing: Boolean = false,
    val source: String = "",
)

/**
 * Monotonic internet-synced internal clock anchored to SystemClock.elapsedRealtime()
 * and locked to Asia/Baghdad (UTC+3) so phone clock drift or timezone glitches
 * never scramble the student's daily schedule or task countdowns.
 */
object NetworkClock {
    val BAGHDAD_ZONE: ZoneId = ZoneId.of("Asia/Baghdad")

    private const val PREFS_NAME = "sixth_network_clock"
    private const val KEY_SYNCED_EPOCH = "synced_epoch_ms"
    private const val KEY_SYNCED_ELAPSED = "synced_elapsed_ms"
    private const val KEY_BOOT = "boot_count"
    private var bootCount = -1
    private const val KEY_OFFSET_MS = "offset_ms"
    private const val KEY_SOURCE = "source"
    private const val NTP_EPOCH_DELTA_SEC = 2_208_988_800L
    private const val MIN_RESYNC_INTERVAL_MS = 3L * 60_000L

    private val NTP_SERVERS = listOf(
        "time.google.com",
        "time.cloudflare.com",
        "pool.ntp.org",
    )
    private val HTTP_TIME_URLS = listOf(
        "https://www.google.com/generate_204",
        "https://1.1.1.1/cdn-cgi/trace",
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)
    private val syncInFlight = AtomicBoolean(false)

    @Volatile
    private var prefs: SharedPreferences? = null

    // Readers must never combine the epoch of one sample with the elapsed time of another.
    @Volatile
    private var anchor: SyncSample? = null

    private val _status = MutableStateFlow(ClockSyncStatus())
    val status: StateFlow<ClockSyncStatus> = _status.asStateFlow()

    @Volatile
    private var onDriftAdjusted: (() -> Unit)? = null

    /** Called when an internet sync shifts the clock enough that OS alarms must be re-anchored. */
    fun setOnDriftAdjustedListener(listener: () -> Unit) {
        onDriftAdjusted = listener
    }

    /**
     * Translates an internet-synced epoch timestamp into the device's wall-clock domain
     * (System.currentTimeMillis()) so AlarmManager and notification chronometers fire at the
     * right moment even when the phone's own clock has drifted.
     */
    fun toDeviceWallMillis(networkEpochMs: Long): Long =
        System.currentTimeMillis() + (networkEpochMs - nowMillis())

    @Synchronized
    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (prefs == null) {
            prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            bootCount = Settings.Global.getInt(appCtx.contentResolver, Settings.Global.BOOT_COUNT, -1)
            restoreFromPrefs()
        }
        if (initialized.compareAndSet(false, true)) {
            registerNetworkCallback(appCtx)
            syncAsync(force = true)
        }
    }

    private fun restoreFromPrefs() {
        val p = prefs ?: return
        // elapsedRealtime can exceed a previous boot's sample again after a restart.
        if (bootCount < 0 || p.getInt(KEY_BOOT, -1) != bootCount) return
        val savedEpoch = p.getLong(KEY_SYNCED_EPOCH, 0L)
        val savedElapsed = p.getLong(KEY_SYNCED_ELAPSED, 0L)
        val savedOffset = p.getLong(KEY_OFFSET_MS, 0L)
        val savedSource = p.getString(KEY_SOURCE, "").orEmpty()
        val nowElapsed = SystemClock.elapsedRealtime()
        // Valid only within the same device boot session and within 48 hours
        if (savedEpoch > 1_700_000_000_000L && savedElapsed > 0L && nowElapsed >= savedElapsed) {
            val ageMs = nowElapsed - savedElapsed
            if (ageMs < 48L * 3_600_000L) {
                anchor = SyncSample(savedEpoch, savedElapsed, savedSource)
                _status.value = ClockSyncStatus(
                    synced = true,
                    offsetMs = savedOffset,
                    lastSyncWallMs = savedEpoch,
                    syncing = false,
                    source = savedSource,
                )
            }
        }
    }

    private fun registerNetworkCallback(context: Context) {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(
                req,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        syncAsync(force = false)
                    }
                },
            )
        }
    }

    fun nowMillis(): Long {
        val sample = anchor ?: return System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        return if (elapsed >= sample.elapsedMs) sample.epochMs + (elapsed - sample.elapsedMs)
        else System.currentTimeMillis()
    }

    fun nowDateTime(): LocalDateTime =
        Instant.ofEpochMilli(nowMillis()).atZone(BAGHDAD_ZONE).toLocalDateTime()

    fun today(): LocalDate = nowDateTime().toLocalDate()

    fun syncAsync(force: Boolean = false) {
        val current = _status.value
        val nowElapsed = SystemClock.elapsedRealtime()
        val sample = anchor
        if (!force && sample != null && (nowElapsed - sample.elapsedMs) in 0 until MIN_RESYNC_INTERVAL_MS) {
            return
        }
        if (!syncInFlight.compareAndSet(false, true)) return

        _status.value = current.copy(syncing = true)
        scope.launch {
            try {
                val result = querySntp() ?: queryHttpsDate()
                if (result != null) {
                    val (serverEpochMs, elapsedAtSample, source) = result
                    val wallNow = System.currentTimeMillis()
                    val offsetMs = serverEpochMs - wallNow
                    val prevStatus = _status.value
                    val driftChanged = if (prevStatus.synced) {
                        kotlin.math.abs(offsetMs - prevStatus.offsetMs) >= 1_500L
                    } else {
                        kotlin.math.abs(offsetMs) >= 1_500L
                    }
                    anchor = result
                    prefs?.edit()
                        ?.putInt(KEY_BOOT, bootCount)
                        ?.putLong(KEY_SYNCED_EPOCH, serverEpochMs)
                        ?.putLong(KEY_SYNCED_ELAPSED, elapsedAtSample)
                        ?.putLong(KEY_OFFSET_MS, offsetMs)
                        ?.putString(KEY_SOURCE, source)
                        ?.apply()
                    _status.value = ClockSyncStatus(
                        synced = true,
                        offsetMs = offsetMs,
                        lastSyncWallMs = serverEpochMs,
                        syncing = false,
                        source = source,
                    )
                    if (driftChanged) {
                        runCatching { onDriftAdjusted?.invoke() }
                    }
                } else {
                    _status.value = _status.value.copy(syncing = false)
                }
            } finally {
                syncInFlight.set(false)
            }
        }
    }

    private data class SyncSample(
        val epochMs: Long,
        val elapsedMs: Long,
        val source: String,
    )

    private fun querySntp(): SyncSample? {
        for (host in NTP_SERVERS) {
            val sample = runCatching { querySingleNtp(host) }.getOrNull()
            if (sample != null) return sample
        }
        return null
    }

    private fun querySingleNtp(host: String): SyncSample? {
        val socket = DatagramSocket()
        return try {
            socket.soTimeout = 2500
            val address = InetAddress.getByName(host)
            socket.connect(address, 123)
            val buffer = ByteArray(48)
            buffer[0] = 0x1B // LI = 0, VN = 3, Mode = 3 (client)

            val reqElapsed = SystemClock.elapsedRealtime()
            val packet = DatagramPacket(buffer, buffer.size, address, 123)
            socket.send(packet)

            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            val respElapsed = SystemClock.elapsedRealtime()

            val transmitMs = serverTransmitTime(buffer, response.length) ?: return null

            val rttHalf = ((respElapsed - reqElapsed).coerceAtLeast(0L)) / 2L
            SyncSample(
                epochMs = transmitMs + rttHalf,
                elapsedMs = respElapsed,
                source = "NTP",
            )
        } finally {
            runCatching { socket.close() }
        }
    }

    internal fun serverTransmitTime(packet: ByteArray, length: Int): Long? {
        if (length !in 48..packet.size) return null
        val flags = packet[0].toInt() and 0xff
        // Ignore unsynchronised replies, non-server packets and invalid strata.
        if ((flags ushr 6) == 3 || (flags and 7) != 4 || packet[1].toInt() !in 1..15) return null
        return readNtpTimestampMs(packet, 40).takeIf { it >= 1_700_000_000_000L }
    }

    private fun readNtpTimestampMs(buf: ByteArray, offset: Int): Long {
        val seconds = readUnsigned32(buf, offset)
        val fraction = readUnsigned32(buf, offset + 4)
        val unixSeconds = seconds - NTP_EPOCH_DELTA_SEC
        val fracMs = (fraction * 1000L) / 0x1_0000_0000L
        return unixSeconds * 1000L + fracMs
    }

    private fun readUnsigned32(buf: ByteArray, offset: Int): Long {
        val b0 = (buf[offset].toInt() and 0xFF).toLong()
        val b1 = (buf[offset + 1].toInt() and 0xFF).toLong()
        val b2 = (buf[offset + 2].toInt() and 0xFF).toLong()
        val b3 = (buf[offset + 3].toInt() and 0xFF).toLong()
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    private fun queryHttpsDate(): SyncSample? {
        for (urlStr in HTTP_TIME_URLS) {
            val sample = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 3000
                    readTimeout = 3000
                    instanceFollowRedirects = false
                    useCaches = false
                }
                try {
                    val t0 = SystemClock.elapsedRealtime()
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val dateHeader = conn.getHeaderField("Date")
                    val t1 = SystemClock.elapsedRealtime()
                    val serverMs = if (!dateHeader.isNullOrBlank()) {
                        ZonedDateTime.parse(dateHeader, DateTimeFormatter.RFC_1123_DATE_TIME)
                            .toInstant()
                            .toEpochMilli()
                    } else {
                        conn.date
                    }
                    if (serverMs < 1_700_000_000_000L) return@runCatching null
                    val rttHalf = ((t1 - t0).coerceAtLeast(0L)) / 2L
                    SyncSample(
                        epochMs = serverMs + rttHalf,
                        elapsedMs = t1,
                        source = "HTTPS",
                    )
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (sample != null) return sample
        }
        return null
    }
}
