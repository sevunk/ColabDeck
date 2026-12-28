package com.colabdeck.spike

import android.app.ActivityManager
import android.content.*
import android.net.Uri
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.TextRange
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextStyle
import android.os.*
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import org.mozilla.geckoview.GeckoView

class MainActivity : ComponentActivity() {
    private var service by mutableStateOf<SpikeSessionService?>(null)
    private var view: GeckoView? = null
    private var visible = false
    private var unrestricted by mutableStateOf(false)
    private var logs by mutableStateOf(false)
    private var stats by mutableStateOf("")
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) service?.log("Notifications denied · use FGS button to stop")
    }
    private fun startGuard() {
        androidx.core.content.ContextCompat.startForegroundService(this,Intent(this,SpikeSessionService::class.java))
    }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service = (binder as SpikeSessionService.Local).instance
            service?.probe?.front=visible
            attach()
        }
        override fun onServiceDisconnected(name: ComponentName) {
            detach()
            service = null
        }
    }
    private fun attach() {
        if (!visible) return
        val host = view ?: return
        val session = service?.sessionOrNull() ?: return
        if (host.session !== session) {
            if (host.session != null) host.releaseSession()
            host.setSession(session)
            service?.log("View attached")
            session.setActive(true)
        }
    }
    private fun detach() {
        if (view?.session != null) view?.releaseSession()
        service?.let { it.sessionOrNull()?.setActive(it.running) }
    }
    private fun sample() {
        val info = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        val battery = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        stats = "PID ${android.os.Process.myPid()} · BAT $battery%\nFree ${info.availMem/1048576}/${info.totalMem/1048576} MiB · Main PSS ${Debug.getPss()/1024} MiB"
        service?.log(stats)
    }
    private fun batteryFix() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:$packageName")))
        } catch (_: RuntimeException) {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                .onFailure { service?.log("Battery settings unavailable") }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (savedInstanceState == null) startGuard()
        bindService(Intent(this,SpikeSessionService::class.java),connection,BIND_AUTO_CREATE)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val s = service
            val on = s?.running == true
            var editor by rememberSaveable { mutableStateOf(false) }
            var test by rememberSaveable { mutableStateOf(false) }
            BackHandler { moveTaskToBack(true) }
            Column(Modifier.fillMaxSize().background(Color(0xFF14161B)).systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().height(44.dp).horizontalScroll(rememberScrollState()),
                    verticalAlignment=Alignment.CenterVertically) {
                    Badge("CODE",true) { editor=true }
                    Badge(if(s?.focusMode==true) "EXIT" else "FOCUS",true) {
                        s?.let { it.focusMode=!it.focusMode; it.sync() }
                    }
                    Badge("TEST",true) { test=true }
                    Badge("LOGS",true) { sample(); logs=true }
                    Badge("NET:${s?.probe?.net ?: "?"}",s?.probe?.net in listOf("CELL","WIFI","UP"))
                    Badge("UI:${s?.page ?: "?"}",s?.page=="BACK")
                    Badge(if(on) "FGS:ON" else "FGS:OFF",on) {
                        if(on) s?.stopGuard() else startGuard()
                    }
                    Badge(if(unrestricted) "BAT:UNR" else "BAT:OPT",unrestricted)
                    Badge("EXT:${s?.ext ?: "..."}",s?.ext=="OK")
                    Badge("MSG:${s?.count ?: 0}",true)
                    Badge("BAT FIX",true) { batteryFix() }
                    Badge(if(s?.compact==true) "COMPACT" else "NORMAL",true) {
                        s?.let { it.compact=!it.compact; it.sync() }
                    }
                }
                AndroidView(factory={ ctx -> GeckoView(ctx).also { view=it; attach() } },
                    modifier=Modifier.fillMaxSize(), update={ if (s != null) attach() })
            }
            if (editor && s!=null) Draft(s) { editor=false }
            if (test && s!=null) Panel({test=false}) {
                val probe=s.probe
                Text("SCREEN OFF   /   ${probe.stage}",color=Color.White)
                Text("Choose duration, then lock the phone. Wake after the target time. WS is unverified.",color=Color.LightGray,fontSize=13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    if(probe.active) Badge("CANCEL",true) { probe.finish("CANCELLED") }
                    else if(s.running) for (m in listOf(3,15,30)) Badge("${m}m",true) { probe.arm(m) }
                    else Badge("START FGS",true) { startGuard() }
                    Badge("COPY",true) { copy(probe.report) }
                    Badge("CLOSE",true) { test=false }
                }
                Text(probe.report,Modifier.verticalScroll(rememberScrollState()),Color.White,12.sp,fontFamily=FontFamily.Monospace)
            }
            if (logs) Dialog(onDismissRequest={ logs=false }) {
                Column(Modifier.background(Color(0xFF14161B)).padding(12.dp).fillMaxWidth().fillMaxHeight(.75f)) {
                    Text(stats, color=Color.White,fontSize=12.sp)
                    Row {
                        Badge("SAMPLE",true) { sample() }
                        Badge("CLOSE",true) { logs=false }
                    }
                    LazyColumn {
                        items(s?.lines?.reversed().orEmpty()) {
                            Text(it,Modifier.padding(vertical=4.dp),Color(0xFFB5D8EB),12.sp,fontFamily=FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
    private fun copy(text:String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ColabDeck",text))
    }
    @Composable private fun Panel(close:()->Unit,content:@Composable ColumnScope.()->Unit) {
        Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
            Column(Modifier.fillMaxSize().background(Color(0xFF14161B)).systemBarsPadding().imePadding().padding(10.dp),content=content)
        }
    }
    @Composable private fun Draft(s:SpikeSessionService,close:()->Unit) {
        var value by remember { mutableStateOf(TextFieldValue(s.draft,TextRange(s.draft.length))) }
        fun update(v:TextFieldValue) { value=v; s.draft=v.text }
        Panel(close) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Badge("COPY + CLOSE",true) { copy(value.text); close() }
                Badge("CLOSE",true,close)
                Badge("CLEAR",false) { update(TextFieldValue("")) }
            }
            OutlinedTextField(value=value,onValueChange={update(it)},modifier=Modifier.fillMaxWidth().weight(1f),
                textStyle=TextStyle(color=Color.White,fontFamily=FontFamily.Monospace,fontSize=15.sp),
                colors=OutlinedTextFieldDefaults.colors(cursorColor=Color(0xFFA3E635)),
                keyboardOptions=KeyboardOptions(autoCorrectEnabled=false,keyboardType=KeyboardType.Ascii),
                placeholder={Text("Python draft · copy and paste into a cell",color=Color.LightGray)})
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (key in listOf("TAB","←","→","(",")","[","]",":","=","/","'","_","+","-")) {
                    Badge(key,true) {
                        val a=value.selection.min
                        val b=value.selection.max
                        if(key=="←" || key=="→") {
                            val pos=if(key=="←") (a-1).coerceAtLeast(0) else (b+1).coerceAtMost(value.text.length)
                            update(TextFieldValue(value.text,TextRange(pos)))
                        } else {
                            val insert=if(key=="TAB") "    " else key
                            update(TextFieldValue(value.text.replaceRange(a,b,insert),TextRange(a+insert.length)))
                        }
                    }
                }
            }
        }
    }
    @Composable private fun Badge(label:String,ok:Boolean,action:(()->Unit)?=null) {
        val click = if(action==null) Modifier else Modifier.clickable(onClick=action)
        Box(click.height(44.dp).widthIn(min=40.dp).padding(horizontal=7.dp),contentAlignment=Alignment.Center) {
            Text(label,color=if(!ok) Color(0xFFF59E0B) else if(action!=null) Color(0xFF38BDF8) else Color(0xFFA3E635),
                fontFamily=FontFamily.Monospace,fontSize=11.sp,maxLines=1)
        }
    }
    override fun onResume() {
        super.onResume()
        unrestricted = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    }
    override fun onStart() {
        super.onStart()
        visible = true
        service?.probe?.front=true
        service?.log("Activity START")
        attach()
    }
    override fun onStop() {
        visible = false
        service?.probe?.front=false
        service?.log("Activity STOP · release view")
        detach()
        super.onStop()
    }
    override fun onDestroy() {
        detach()
        unbindService(connection)
        service=null
        view=null
        super.onDestroy()
    }
}
