package app.hopnote

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import kotlinx.coroutines.delay

@Composable fun CallPermission() {
    val ctx=LocalContext.current as MainActivity
    val nm=ctx.getSystemService(NotificationManager::class.java)
    fun blocked() = !nm.areNotificationsEnabled() ||
        (nm.getNotificationChannel(RING_CHANNEL)?.importance ?: NotificationManager.IMPORTANCE_HIGH) <
            NotificationManager.IMPORTANCE_HIGH
    var show by remember { mutableStateOf(blocked()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val permission=rememberLauncherForActivityResult(RequestPermission()) { show=blocked() }
    DisposableEffect(ctx) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_RESUME) show=blocked() }
        ctx.lifecycle.addObserver(observer)
        onDispose { ctx.lifecycle.removeObserver(observer) }
    }
    if(show) Box(Modifier.fillMaxWidth().padding(16.dp,5.dp).sticker(Yellow).clickable {
        if(Build.VERSION.SDK_INT>=33 && !nm.areNotificationsEnabled() && !requested) {
            requested=true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val screen=if(nm.areNotificationsEnabled()) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID,RING_CHANNEL) else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            ctx.startActivity(screen.putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName))
        }
    }.padding(12.dp)) { Label("Turn on incoming call alerts  →",15,bold=true) }
}

@Composable private fun CallButton(title:String,background:Color,hangUp:Boolean,click:()->Unit) {
    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable(onClick=click).padding(5.dp)) {
        Box(Modifier.size(80.dp).sticker(background,CircleShape),contentAlignment=Alignment.Center) {
            Icon(Icons.Default.Call,null,Modifier.size(40.dp).rotate(if(hangUp) 135f else 0f),Ink)
        }
        Gap(9)
        Label(title,19,bold=true)
    }
}

@Composable fun CallPage(store:Store,c:Call,route:Route?) {
    val mic=microphone()
    val incoming=c.phase=="Incoming call"
    val live=c.phase=="Live"
    val muted by store.muted.collectAsState()
    var elapsed by remember(c.started) { mutableLongStateOf(0L) }
    val ctx=LocalContext.current as MainActivity
    BackHandler { ctx.moveTaskToBack(true) }
    LaunchedEffect(c) {
        while(live) {
            elapsed=(SystemClock.elapsedRealtime()-c.started)/1000
            delay(1000)
        }
    }
    val animation=rememberInfiniteTransition(label="ring")
    val scale by animation.animateFloat(1f,1.09f,infiniteRepeatable(tween(720),RepeatMode.Reverse),label="pulse")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Logo()
        Gap(29)
        Label(if(live) "On a voice call" else c.phase,36,Blue,true,hand=true,center=true)
        Gap(27)
        Box(Modifier.widthIn(max=345.dp).fillMaxWidth().rotate(-3f)) {
            Column(Modifier.shadow(6.dp).background(Color.White).padding(11.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.6f),contentAlignment=Alignment.Center) {
                    Image(painterResource(R.drawable.postcard),null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                    Box(Modifier.size(112.dp).scale(if(live) 1f else scale).background(Color.White,CircleShape)
                        .padding(6.dp).rotate(8f).sticker(if(live)Mint else Yellow,CircleShape),
                        contentAlignment=Alignment.Center) {
                        Label(c.name.take(1).uppercase(),65,bold=true,hand=true)
                    }
                }
                Gap(9)
                Label(c.name,34,bold=true,hand=true,center=true,lines=2)
                Label("${distance(route)}  ·  ${tag(c.peer).take(9)}",14,Quiet,true)
                Gap(6)
            }
            Box(Modifier.align(Alignment.TopCenter).offset(y=(-12).dp).rotate(7f).size(104.dp,27.dp)
                .background(Color(0xe6ffdc86)).paper())
            Label("✦",38,Blue,true,Modifier.align(Alignment.BottomEnd).offset(4.dp,9.dp).rotate(12f))
        }
        Gap(30)
        Label(if(live) "%02d:%02d".format(elapsed/60,elapsed%60) else "Bluetooth voice  •  Offline",
            if(live)24 else 15,Ink,true,Modifier.rotate(2f).sticker(if(live)Mint else Paper,CircleShape)
                .padding(18.dp,7.dp))
        Gap(26)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,
            verticalAlignment=Alignment.CenterVertically) {
            CallButton(if(incoming)"Decline" else "End call",Coral,true) { MeshService.current?.hangup() }
            if(incoming) CallButton("Answer",Mint,false) { mic { MeshService.current?.answer(c.uuid) } }
            if(live) Action(if(muted)"Unmute" else "Mute",if(muted)Yellow else Color.White) {
                MeshService.current?.mute(!muted)
            }
        }
        Gap(10)
        if(muted) Label("Your microphone is muted",15,Blue,true)
    }
}
