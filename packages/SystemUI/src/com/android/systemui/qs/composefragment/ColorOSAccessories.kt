// SPDX-License-Identifier: Apache-2.0
package com.android.systemui.qs.composefragment

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.android.systemui.res.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal val LocalAccessoriesVisible = compositionLocalOf { false }

internal data class Accessory(val icon: Int, val name: String, val level: String?)

@Composable
internal fun currentAccessories(): List<Accessory> {
    val context = LocalContext.current
    if (!LocalAccessoriesVisible.current) return emptyList()
    // The QS scenes stay composed even while collapsed. Only query hardware while visible.
    return produceState(emptyList<Accessory>(), context) {
        while (true) {
            value = withContext(Dispatchers.IO) { readAccessories(context) }
            delay(4000)
        }
    }.value
}

private fun readAccessories(context: Context): List<Accessory> {
    val devices = mutableListOf<Accessory>()
    runCatching {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter?.isEnabled == true) {
            for (device in adapter.bondedDevices) {
                runCatching {
                    if (device.isConnected) devices.add(device.accessory())
                }
            }
        }
    }
    runCatching {
        val input = context.getSystemService(InputManager::class.java) ?: return@runCatching
        for (id in input.inputDeviceIds) {
            val pen = input.getInputDevice(id) ?: continue
            if (!pen.supportsSource(InputDevice.SOURCE_STYLUS) &&
                !(pen.vendorId == 6421 && pen.productId == 19841)) continue
            val battery = pen.batteryState
            if (!battery.isPresent || battery.capacity !in 0f..1f) continue
            val index = devices.indexOfFirst { it.icon == R.drawable.ic_edit }
            val entry = Accessory(R.drawable.ic_edit, pen.name,
                "${(battery.capacity * 100).roundToInt()}%")
            if (index < 0) devices.add(entry)
            else if (devices[index].level == null) devices[index] = entry
            break
        }
    }
    return devices.sortedBy { it.level == null }
}

private fun BluetoothDevice.accessory(): Accessory {
    fun metadata(key: Int) = getMetadata(key)?.toString(Charsets.UTF_8)
    fun percent(key: Int) = metadata(key)?.toIntOrNull()?.takeIf { it in 0..100 }
    val left = percent(BluetoothDevice.METADATA_UNTETHERED_LEFT_BATTERY)
    val right = percent(BluetoothDevice.METADATA_UNTETHERED_RIGHT_BATTERY)
    val type = metadata(BluetoothDevice.METADATA_DEVICE_TYPE)
    val title = alias ?: name.orEmpty()
    val icon = when {
        type == BluetoothDevice.DEVICE_TYPE_STYLUS ||
            Regex("(?i)\\b(pen|stylus)\\b").containsMatchIn(title) -> R.drawable.ic_edit
        left != null || right != null || type == BluetoothDevice.DEVICE_TYPE_UNTETHERED_HEADSET ||
            title.contains("buds", ignoreCase = true) -> R.drawable.vd_bluetooth_buds
        type == BluetoothDevice.DEVICE_TYPE_HEADSET ||
            bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO ->
                R.drawable.ic_coloros_volume_headphones
        else -> R.drawable.ic_bluetooth_connected
    }
    val sides = listOfNotNull(left?.let { "L $it%" }, right?.let { "R $it%" })
    val level = if (sides.isNotEmpty()) sides.joinToString("  ")
        else batteryLevel.takeIf { it in 0..100 }?.let { "$it%" }
    return Accessory(icon, title, level)
}
