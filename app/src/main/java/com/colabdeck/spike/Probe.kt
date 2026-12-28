package com.colabdeck.spike

import android.app.ActivityManager
import android.content.*
import android.net.*
import android.os.*
import androidx.compose.runtime.*
import java.util.concurrent.Executors

class Probe(private val s: SpikeSessionService) {
    private val main = Handler(Looper.getMainLooper())
    private val timer = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val file = s.filesDir.resolve("last-test.txt")
    private val cm = s.getSystemService(ConnectivityManager::class.java)
    private val power = s.getSystemService(PowerManager::class.java)
    private val battery = s.getSystemService(BatteryManager::class.java)
    private val ram = s.getSystemService(ActivityManager::class.java)
    private var start = 0L
    private var baseline = 0
    private var target = 0
    var stage by mutableStateOf("READY")
        private set
    var net by mutableStateOf("?")
        private set
    var report by mutableStateOf("")
        private set
    var front = false
    val active get() = target > 0
    private fun percent() = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    fun event(msg:String) {
        if (!active) return
        val elapsed = if (start==0L) 0 else (SystemClock.elapsedRealtime()-start)/1000
        report += "+${elapsed}s $msg\n"
        val snapshot = report
        io.execute { runCatching { file.writeText(snapshot) } }
    }
    private val callback = object: ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network:Network) { s.log("Network available $network") }
        override fun onLost(network:Network) { net="LOST"; s.log("Network lost $network") }
        override fun onCapabilitiesChanged(network:Network, caps:NetworkCapabilities) {
            val next = when {
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "CHECK"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELL"
                else -> "UP"
            }
            if (next!=net) { net=next; s.log("Network $net") }
        }
    }
    private val receiver = object: BroadcastReceiver() {
        override fun onReceive(c:Context,i:Intent) {
            if (i.action==Intent.ACTION_SCREEN_OFF) {
                s.log("SCREEN OFF")
                if (active && start==0L) begin()
            } else {
                s.log("SCREEN ON")
                if (active && start!=0L) finish("INTERRUPTED")
            }
        }
    }
    fun register() {
        cm.registerDefaultNetworkCallback(callback,main)
        androidx.core.content.ContextCompat.registerReceiver(s,receiver,IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
        },androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        io.execute {
            val old = runCatching { file.readText() }.getOrDefault("")
            main.post { if (report.isEmpty()) report=old }
        }
    }
    fun arm(minutes:Int) {
        if (active || !s.running) return
        target=minutes
        report=""
        stage="ARMED $minutes"
        event("ARM $minutes min · PID ${android.os.Process.myPid()} · network=$net")
    }
    private fun begin() {
        start=SystemClock.elapsedRealtime()
        baseline=percent()
        stage="TEST $target"
        sample(0)
        val plan=ScreenSchedule(target)
        for (m in plan.samples) {
            timer.postDelayed({
                sample(m)
                plan.status(m,SystemClock.elapsedRealtime()-start,power.isInteractive,s.held())?.let { finish(it) }
            },plan.delayMs(m,SystemClock.elapsedRealtime()-start))
        }
    }
    private fun sample(m:Int) {
        val info=ActivityManager.MemoryInfo()
        ram.getMemoryInfo(info)
        val pct=percent()
        event("M$m PID=${android.os.Process.myPid()} BAT=$pct% drop=${baseline-pct}pp charging=${battery.isCharging} PSS=${Debug.getPss()/1024}MiB available=${info.availMem/1048576}MiB screen=${power.isInteractive} front=$front lock=${s.held()} net=$net UI=${s.page} WS=UNKNOWN")
    }
    fun finish(reason:String) {
        if (!active) return
        timer.removeCallbacksAndMessages(null)
        event(reason)
        stage=reason
        start=0L
        target=0
    }
    fun close() {
        finish("SERVICE DESTROYED")
        cm.unregisterNetworkCallback(callback)
        s.unregisterReceiver(receiver)
        io.shutdown()
    }
}
