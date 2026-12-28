package com.colabdeck.spike

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import androidx.compose.runtime.*
import androidx.core.app.ServiceCompat
import org.json.JSONObject
import org.mozilla.geckoview.*
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class SpikeSessionService : Service() {
    companion object {
        private var engine: GeckoRuntime? = null
        private const val CHANNEL = "spike_session"
        private const val STOP = "com.colabdeck.spike.STOP"
    }
    inner class Local : Binder() { val instance get() = this@SpikeSessionService }
    override fun onBind(intent: Intent): IBinder {
        if (!::colabSession.isInitialized) initBrowser()
        return Local()
    }
    var running by mutableStateOf(false)
        private set
    var ext by mutableStateOf("...")
        private set
    var count by mutableIntStateOf(0)
        private set
    val lines = mutableStateListOf<String>()
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
    fun log(text: String) {
        if (lines.size >= 150) lines.removeAt(0)
        if (::probe.isInitialized && !text.contains("TUNNEL") && !text.contains("PING")) probe.event(text.take(150))
        lines.add("${LocalTime.now().format(clock)} $text")
    }
    lateinit var colabSession: GeckoSession
        private set
    private lateinit var lock: PowerManager.WakeLock
    private var extension: WebExtension? = null
    private var disposed = false
    lateinit var probe: Probe
        private set
    var page by mutableStateOf("?")
    var focusMode by mutableStateOf(false)
    var compact by mutableStateOf(true)
    var draft by mutableStateOf("")
    fun held() = lock.isHeld
    private var channel: WebExtension.Port? = null
    fun sync() {
        runCatching { channel?.postMessage(JSONObject().put("focus",focusMode).put("compact",compact)) }
            .onFailure { log("Patch port unavailable") }
    }
    private val delegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            channel=port
            port.setDelegate(object: WebExtension.PortDelegate {
                override fun onDisconnect(port: WebExtension.Port) {
                    if (channel===port) channel=null
                }
            })
            sync()
        }
        override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
            val data = message as? JSONObject ?: return null
            val type = data.optString("type")
            val url = data.optString("url")
            if (nativeApp != "colabdeck_native" || type !in listOf("PING_TEST","PING_ACK","TUNNEL","UI_LOST","UI_BACK","HIDDEN","VISIBLE","INPUT_CODE","INPUT_END","TUNNEL_OUTPUT")) return null
            if (type.startsWith("TUNNEL") && !Regex("https://[a-z0-9-]+[.](trycloudflare[.]com|gradio[.]live)",RegexOption.IGNORE_CASE).matches(url)) return null
            val frame = if (data.optBoolean("nested")) "IFRAME" else "TOP"
            if (type=="UI_LOST") page="LOST"
            if (type=="UI_BACK") page="BACK"
            if (type=="VISIBLE" && page=="LOST") page="CHECK"
            count++
            if (type == "PING_ACK") ext = "OK"
            log("#$count $type $frame/${data.optInt("frame")} ${data.optString("host").take(90)} $url")
            return GeckoResult.fromValue<Any>("ACK")
        }
    }
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL,"Spike session",NotificationManager.IMPORTANCE_LOW))
        lock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ColabDeck::Spike")
        lock.setReferenceCounted(false)
        probe=Probe(this)
        probe.register()
    }
    private fun initBrowser() {
        val runtime = engine ?: GeckoRuntime.create(applicationContext).also { engine = it }
        colabSession = GeckoSession()
        colabSession.contentDelegate=object: GeckoSession.ContentDelegate {
            override fun onCrash(session: GeckoSession) { page="CRASH"; log("Content crash") }
            override fun onKill(session: GeckoSession) { page="KILL"; log("Content killed") }
        }
        colabSession.progressDelegate=object: GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                page="?"; ext="WAIT"; log("Page start")
            }
            override fun onPageStop(session: GeckoSession, success:Boolean) { log("Page stop ok=$success") }
        }
        colabSession.open(runtime)
        colabSession.setActive(true)
        val path = "resource://android/assets/extensions/colabdeck_spike/"
        fun load(addon: WebExtension?) {
            if (disposed) return
            extension = addon
            addon?.setMessageDelegate(delegate,"colabdeck_native")
            ext = if (addon == null) "ERR" else "WAIT"
            log(if (addon == null) "Extension failed" else "Delegate ready, waiting for PING")
            colabSession.loadUri("https://colab.research.google.com")
        }
        runtime.webExtensionController.installBuiltIn(path).accept({ load(it) }, { error ->
            log("Install: ${error?.message}. Checking existing registration")
            runtime.webExtensionController.ensureBuiltIn(path,"spike@colabdeck.app")
                .accept({ load(it) }, { log("Extension: ${it?.message}"); load(null) })
        })
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopGuard()
            return START_NOT_STICKY
        }
        if (!running) {
            val opts = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val focus = PendingIntent.getActivity(this,1,Intent(this,MainActivity::class.java),opts)
            val stop = PendingIntent.getService(this,2,Intent(this,javaClass).setAction(STOP),opts)
            val note = Notification.Builder(this,CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("ColabDeck · Mobile").setContentText("Session uptime")
                .setWhen(System.currentTimeMillis()).setUsesChronometer(true).setShowWhen(true)
                .setContentIntent(focus).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"FOCUS",focus).build())
                .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"STOP",stop).build())
                .build()
            ServiceCompat.startForeground(this,42,note,if (Build.VERSION.SDK_INT >= 34)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
            lock.acquire()
            running = true
            log("FGS ON · wake=${lock.isHeld} PID=${android.os.Process.myPid()}")
        }
        if (!::colabSession.isInitialized) initBrowser()
        colabSession.setActive(true)
        return START_NOT_STICKY
    }
    fun stopGuard() {
        if (lock.isHeld) lock.release()
        probe.finish("FGS STOPPED")
        if (!probe.front) sessionOrNull()?.setActive(false)
        running = false
        log("FGS OFF · wake=${lock.isHeld}")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() {
        disposed = true
        probe.close()
        channel?.disconnect()
        if (lock.isHeld) lock.release()
        extension?.setMessageDelegate(null,"colabdeck_native")
        if (::colabSession.isInitialized) colabSession.close()
        super.onDestroy()
    }
    fun sessionOrNull() = if (::colabSession.isInitialized) colabSession else null
}
