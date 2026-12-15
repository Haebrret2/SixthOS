package com.sixthos.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.time.NetworkClock
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Minute-granularity internet-synced clock for AppRoot and screen layouts.
 * Updates ONLY when NetworkClock's minute changes, on sync completion, and on ON_RESUME.
 */
@Composable
fun rememberMinuteClock(onResume: () -> Unit = {}): State<LocalDateTime> {
    val syncStatus by NetworkClock.status.collectAsStateWithLifecycle()
    val clockState = remember {
        mutableStateOf(NetworkClock.nowDateTime().truncatedTo(ChronoUnit.MINUTES))
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                NetworkClock.syncAsync(force = false)
                clockState.value = NetworkClock.nowDateTime().truncatedTo(ChronoUnit.MINUTES)
                onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The receiver owns background transitions. A network adjustment must also
    // realign the next minute tick instead of reusing an old wall-clock delay.
    LaunchedEffect(lifecycleOwner, syncStatus.lastSyncWallMs) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val nowMs = NetworkClock.nowMillis()
                clockState.value = TimeFormat.fromEpochMs(nowMs).truncatedTo(ChronoUnit.MINUTES)
                delay(60_000L - (nowMs % 60_000L) + 60L)
            }
        }
    }
    return clockState
}

/**
 * Isolated sub-second ticker scoped strictly inside leaf countdown composables.
 * Reads monotonic internet-synced NetworkClock.nowMillis() for zero drift.
 */
@Composable
fun rememberTickerMs(
    enabled: Boolean = true,
    periodMs: Long = 250L,
): State<Long> {
    val nowMs = remember { mutableLongStateOf(NetworkClock.nowMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, enabled, periodMs) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            nowMs.longValue = NetworkClock.nowMillis()
            while (enabled) {
                delay(periodMs)
                nowMs.longValue = NetworkClock.nowMillis()
            }
        }
    }
    return nowMs
}

/**
 * Isolated 1-second live internet-synced clock pill for the top bar.
 * Tap to force an immediate NTP/HTTPS time sync.
 */
@Composable
fun LiveSyncedClockPill(
    modifier: Modifier = Modifier,
    onSyncedTap: () -> Unit = {},
) {
    val haptics = rememberHaptics()
    val syncStatus by NetworkClock.status.collectAsStateWithLifecycle()
    val nowMs by rememberTickerMs(enabled = true, periodMs = 1000L)

    val dotColor = when {
        syncStatus.syncing -> SixthPalette.Cyan
        syncStatus.synced -> SixthPalette.Emerald
        else -> SixthPalette.Amber
    }
    val statusText = when {
        syncStatus.syncing -> "مزامنة..."
        syncStatus.synced -> "متزامن"
        else -> "محلي"
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(SixthPalette.Level1Card)
            .border(0.8.dp, SixthPalette.HairlineBorder, CircleShape)
            .tactileClickable {
                haptics.tick()
                NetworkClock.syncAsync(force = true)
                onSyncedTap()
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = TimeFormat.formatLiveClockSec(nowMs),
            style = SixthType.Body,
            color = SixthPalette.TextPrimary,
        )
        Text(
            text = statusText,
            style = SixthType.Micro,
            color = dotColor,
        )
    }
}
