@file:Suppress("MissingPermission")
package app.hopnote

import android.Manifest.permission.*
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val store by lazy { Store.get(this) }
    private val adapter by lazy { getSystemService(BluetoothManager::class.java).adapter }
    private val permissions = if (Build.VERSION.SDK_INT>=31)
        arrayOf(BLUETOOTH_CONNECT,BLUETOOTH_ADVERTISE,BLUETOOTH_SCAN) else arrayOf(ACCESS_FINE_LOCATION)
    private var gate by mutableStateOf("Checking Bluetooth…")
    private var asked by mutableStateOf(false)
    private var prompted = false
    private val enable = registerForActivityResult(StartActivityForResult()) { checkRadio() }
    private val request = registerForActivityResult(RequestMultiplePermissions()) { asked=true; checkRadio() }
    private var answering:String?=null
    private val requestMic=registerForActivityResult(RequestPermission()) { granted ->
        if(!granted) { answering=null; store.feedback.value="Allow microphone access to answer" }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = checkRadio()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ContextCompat.registerReceiver(this, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED)
        setContent {
            MaterialTheme(colorScheme=lightColorScheme(primary=Blue, surface=Paper, onSurface=Ink)) {
                Box(Modifier.fillMaxSize().background(Paper).paper().safeDrawingPadding().imePadding(),
                    contentAlignment=Alignment.TopCenter) {
                    Box(Modifier.widthIn(max=620.dp).fillMaxSize()) {
                        val name by store.name.collectAsState()
                        when {
                            name.isEmpty() -> NamePage { selected ->
                                store.rename(selected).also { saved -> if(saved) checkRadio() }
                            }
                            gate.isNotEmpty() -> Welcome(gate, asked, ::openGate)
                            else -> Home(store, ::checkRadio)
                        }
                    }
                }
            }
        }
    }
    override fun onResume() { super.onResume(); checkRadio() }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
    override fun onPostResume() {
        super.onPostResume()
        val service=MeshService.current ?: return
        if(intent.action==ANSWER) {
            val token=intent.getStringExtra("ticket")
            intent.action=null
            if(service.accepts(token)) {
                answering=store.call.value?.uuid
                if(checkSelfPermission(RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
                    requestMic.launch(RECORD_AUDIO)
                    return
                }
            }
        }
        if(checkSelfPermission(RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) {
            answering?.let { service.answer(it) }
            answering=null
        }
    }
    override fun onDestroy() { unregisterReceiver(receiver); super.onDestroy() }
    private fun checkRadio() {
        if(store.name.value.isEmpty()) return
        gate = when {
            adapter == null -> "Bluetooth unavailable"
            permissions.any { checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED } -> "Allow nearby devices"
            !adapter.isEnabled -> "Turn on Bluetooth"
            Build.VERSION.SDK_INT<31 && !getSystemService(LocationManager::class.java).isLocationEnabled -> "Enable location"
            else -> ""
        }
        val service = Intent(this, MeshService::class.java)
        if (gate.isEmpty()) {
            prompted=false
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
                runCatching { startForegroundService(service) }.onFailure { store.status.value="Couldn’t start. Retry" }
        } else {
            stopService(service)
            if (gate=="Turn on Bluetooth" && !prompted && adapter.state==BluetoothAdapter.STATE_OFF &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) openGate()
        }
    }
    private fun openGate() {
        when (gate) {
            "Turn on Bluetooth" -> { prompted=true; enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            "Enable location" -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            "Allow nearby devices" -> if (asked && permissions.none { shouldShowRequestPermissionRationale(it) })
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                else request.launch(if (Build.VERSION.SDK_INT>=33) permissions+POST_NOTIFICATIONS else permissions)
            else -> checkRadio()
        }
    }
}

@Composable fun microphone(): (()->Unit)->Unit {
    val context = LocalContext.current
    var action by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) action?.invoke() else Toast.makeText(context,"Enable microphone access in app settings",Toast.LENGTH_LONG).show()
        action=null
    }
    return { run ->
        if (context.checkSelfPermission(RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) run()
        else { action=run; launcher.launch(RECORD_AUDIO) }
    }
}
