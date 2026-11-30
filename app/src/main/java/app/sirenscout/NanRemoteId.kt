package app.sirenscout

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.aware.AttachCallback
import android.net.wifi.aware.DiscoverySessionCallback
import android.net.wifi.aware.PeerHandle
import android.net.wifi.aware.SubscribeConfig
import android.net.wifi.aware.SubscribeDiscoverySession
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.aware.WifiAwareSession
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Drone Remote ID over Wi-Fi Aware (NAN), which many EU drones and newer DJI models use and which
 * ordinary Wi-Fi scanning can't hear (after RF Sentinel's NanRemoteId and OpenDroneID's receiver).
 * A passive subscription to the "org.opendroneid.remoteid" service: listen only, nothing is sent.
 * Each discovery's service info is [counter][message pack] - the bytes that follow the OUI and
 * type in a Remote ID Wi-Fi beacon - so it goes through the same decoder ([RemoteId.fromWifiElement]).
 */
class NanRemoteId(private val context: Context, private val onDrone: (transmitter: String, element: ByteArray) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var session: WifiAwareSession? = null
    private var subscription: SubscribeDiscoverySession? = null
    private var running = false
    private var receiverOn = false
    private var retryMs = RETRY_MS

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (running) { close(); attach() } }
    }
    private val reattach = Runnable { if (running) { close(); attach() } }

    fun start() {
        if (running || !supported(context)) return
        running = true
        runCatching {
            ContextCompat.registerReceiver(context, stateReceiver, IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverOn = true
        }
        attach()
    }

    fun stop() {
        running = false
        handler.removeCallbacks(reattach)
        if (receiverOn) { runCatching { context.unregisterReceiver(stateReceiver) }; receiverOn = false }
        close()
    }

    private fun close() {
        runCatching { subscription?.close() }; subscription = null
        runCatching { session?.close() }; session = null
    }

    @SuppressLint("MissingPermission")
    private fun attach() {
        val mgr = context.getSystemService(WifiAwareManager::class.java) ?: return
        if (!mgr.isAvailable) { status("waiting for Wi-Fi"); return } // the state broadcast tries again
        try {
            mgr.attach(object : AttachCallback() {
                override fun onAttached(s: WifiAwareSession) {
                    if (!running) { s.close(); return }
                    close()
                    session = s
                    subscribe(s)
                }
                override fun onAttachFailed() = retry("attach failed")
            }, handler)
        } catch (e: SecurityException) {
            status("not allowed - turn on Nearby devices for Siren")
        }
    }

    @SuppressLint("MissingPermission")
    private fun subscribe(s: WifiAwareSession) {
        val config = SubscribeConfig.Builder().setServiceName(SERVICE).setSubscribeType(SubscribeConfig.SUBSCRIBE_TYPE_PASSIVE).build()
        try {
            s.subscribe(config, object : DiscoverySessionCallback() {
                override fun onSubscribeStarted(sub: SubscribeDiscoverySession) {
                    subscription = sub; retryMs = RETRY_MS
                    status("listening")
                    AppLog.i("Wi-Fi Aware: listening for drone Remote ID")
                }
                override fun onSessionConfigFailed() = retry("subscription refused")
                override fun onServiceDiscovered(peer: PeerHandle, info: ByteArray?, filter: MutableList<ByteArray>?) {
                    info?.let { onDrone(madeUpAddress(peer.hashCode()), element(it)) }
                }
                override fun onSessionTerminated() { subscription = null; retry("session ended") }
            }, handler)
        } catch (e: SecurityException) {
            status("not allowed - turn on Nearby devices for Siren")
        }
    }

    private fun retry(why: String) {
        if (!running) return
        AppLog.w("Wi-Fi Aware: $why, trying again")
        status("$why, trying again")
        handler.removeCallbacks(reattach)
        handler.postDelayed(reattach, retryMs)
        retryMs = (retryMs * 2).coerceAtMost(MAX_RETRY_MS)
    }

    private fun status(s: String) { lastStatus = s }

    companion object {
        const val SERVICE = "org.opendroneid.remoteid"
        private const val RETRY_MS = 5_000L
        private const val MAX_RETRY_MS = 60_000L

        /** What it's doing, for the settings page. */
        @Volatile var lastStatus: String = "off"

        fun supported(context: Context) = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)

        /** Service info as a Remote ID Wi-Fi vendor element: OUI FA:0B:BC, type 0x0D, then the info. */
        fun element(info: ByteArray) = byteArrayOf(0xFA.toByte(), 0x0B, 0xBC.toByte(), 0x0D) + info

        /** Wi-Fi Aware gives no address: a stable made-up (locally administered) one per peer. */
        fun madeUpAddress(id: Int) = "0E:4E:" + (0 until 4).joinToString(":") { "%02X".format((id ushr (24 - 8 * it)) and 0xFF) }
    }
}
