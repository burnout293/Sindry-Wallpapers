package io.github.burnout293.wallpapers.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The battery at this very moment: Android keeps the last level announced. */
fun batteryNow(context: Context): Battery {
    val level = ContextCompat.registerReceiver(
        context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    return read(level, Battery(), context.getSystemService())
}

private fun read(level: Intent?, latest: Battery, power: PowerManager?): Battery {
    val saver = power?.isPowerSaveMode == true
    val now = level ?: return latest.copy(saver = saver)
    val scale = now.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    return Battery(
        percent = now.getIntExtra(BatteryManager.EXTRA_LEVEL, scale) * 100 / scale,
        charging = now.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
        saver = saver,
    )
}

/** Listens to the battery for as long as the flow is collected. */
fun batteryFlow(context: Context): Flow<Battery> = callbackFlow {
    val power = context.getSystemService<PowerManager>()
    var latest = Battery()

    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            latest = read(intent.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }, latest, power)
            trySend(latest)
        }
    }
    // ACTION_BATTERY_CHANGED is sticky: registering returns the current level at once.
    val current = ContextCompat.registerReceiver(
        context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    ContextCompat.registerReceiver(
        context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    latest = read(current, latest, power)
    trySend(latest)
    awaitClose { context.unregisterReceiver(receiver) }
}.distinctUntilChanged()
