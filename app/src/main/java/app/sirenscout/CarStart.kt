package app.sirenscout

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.IntentCompat

/**
 * Starts scanning when the phone connects to your car's Bluetooth, and stops when it disconnects -
 * but only a scan the car started, so one you started yourself is never cut off. Optionally records
 * the drive. (After RF Sentinel's CarAutoStart.) Nothing leaves the phone: the car is remembered
 * by its Bluetooth address, on this phone only.
 */
object CarStart {
    const val EXTRA_BY_CAR = "app.sirenscout.BY_CAR"

    private fun sp(context: Context) = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)

    fun enabled(context: Context) = sp(context).getBoolean("car_start", false)
    fun setEnabled(context: Context, on: Boolean) = sp(context).edit().putBoolean("car_start", on).apply()
    fun record(context: Context) = sp(context).getBoolean("car_record", true)
    fun setRecord(context: Context, on: Boolean) = sp(context).edit().putBoolean("car_record", on).apply()
    fun cars(context: Context): Set<String> = sp(context).getStringSet("car_devices", emptySet()).orEmpty()
    fun setCars(context: Context, addresses: Set<String>) = sp(context).edit().putStringSet("car_devices", addresses).apply()
    private fun startedByCar(context: Context) = sp(context).getBoolean("started_by_car", false)
    private fun setStartedByCar(context: Context, v: Boolean) = sp(context).edit().putBoolean("started_by_car", v).apply()

    /** What to do when a Bluetooth device connects or disconnects. */
    enum class Action { START, STOP, NOTHING }

    fun decide(enabled: Boolean, cars: Set<String>, address: String, connected: Boolean, running: Boolean, startedByCar: Boolean): Action = when {
        !enabled || address.uppercase() !in cars.map { it.uppercase() } -> Action.NOTHING
        connected && !running -> Action.START
        !connected && running && startedByCar -> Action.STOP
        else -> Action.NOTHING
    }

    fun onBluetooth(context: Context, address: String, connected: Boolean) {
        val running = ScanControl.running()
        when (decide(enabled(context), cars(context), address, connected, running, startedByCar(context))) {
            Action.START -> {
                if (!ScanControl.ready(context)) { AppLog.w("Car connected, but Siren needs a permission or Bluetooth first: open it once"); return }
                val ok = runCatching {
                    androidx.core.content.ContextCompat.startForegroundService(
                        context, Intent(context, ScanService::class.java).putExtra(EXTRA_BY_CAR, true),
                    )
                }.onFailure { AppLog.w("Car connected, but Android didn't let Siren start: ${it.javaClass.simpleName}") }.isSuccess
                if (ok) { setStartedByCar(context, true); AppLog.i("Car connected: scanning started") }
            }
            Action.STOP -> { ScanControl.stop(context); AppLog.i("Car disconnected: scanning stopped") }
            Action.NOTHING -> {}
        }
        if (!connected && address.uppercase() in cars(context).map { it.uppercase() }) setStartedByCar(context, false)
    }

    /** A scan started by hand clears the "started by the car" mark, so leaving the car won't stop it. */
    fun startedByHand(context: Context) = setStartedByCar(context, false)

    /** Paired devices to choose the car from: (address, name). */
    @SuppressLint("MissingPermission")
    fun paired(context: Context): List<Pair<String, String>> = runCatching {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
            .map { it.address to (it.name ?: it.address) }.sortedBy { it.second.lowercase() }
    }.getOrDefault(emptyList())
}

/** Bluetooth connects and disconnects, for [CarStart]. */
class CarBluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> CarStart.onBluetooth(context, device.address, true)
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> CarStart.onBluetooth(context, device.address, false)
        }
    }
}
