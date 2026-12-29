@file:Suppress("MissingPermission")
package app.hopnote

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo.*
import android.media.AudioAttributes
import android.os.*
import android.provider.Settings
import java.util.UUID

const val RING_CHANNEL="voice_calls"
const val ANSWER="app.hopnote.ANSWER"
const val END="app.hopnote.END"

class CallAlerts(private val service:MeshService,private val store:Store) {
    private val nm=service.getSystemService(NotificationManager::class.java)
    private val wake=service.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VOZO:voice").apply { setReferenceCounted(false) }
    @Volatile private var answerToken:String?=null
    private val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    init {
        nm.createNotificationChannel(NotificationChannel(RING_CHANNEL,"Incoming voice calls",
            NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            vibrationPattern=longArrayOf(0,500,250,500,1000)
            setSound(Settings.System.DEFAULT_RINGTONE_URI,AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
        })
    }
    fun accepts(token:String?)=token!=null && token==answerToken
    private fun open()=PendingIntent.getActivity(service,0,Intent(service,MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),flags)
    private fun end(c:Call)=PendingIntent.getService(service,c.uuid.hashCode(),
        Intent(service,MeshService::class.java).setAction(END).putExtra("uuid",c.uuid),flags)
    private fun builder(c:Call,channel:String)=Notification.Builder(service,channel)
        .setSmallIcon(R.drawable.handset).setContentTitle(c.name).setCategory(Notification.CATEGORY_CALL)
        .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open()).setOngoing(true)
    fun ring(c:Call) {
        val token=UUID.randomUUID().toString()
        answerToken=token
        wake.acquire(45000)
        val accept=PendingIntent.getActivity(service,33,Intent(service,MainActivity::class.java)
            .setAction(ANSWER).putExtra("ticket",token)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),flags)
        val decline=end(c)
        val n=builder(c,RING_CHANNEL).setContentText("Incoming VOZO call").setTimeoutAfter(36000)
        if(Build.VERSION.SDK_INT>=31) {
            n.setStyle(Notification.CallStyle.forIncomingCall(
                Person.Builder().setName(c.name).setImportant(true).build(),decline,accept))
        } else {
            n.addAction(Notification.Action.Builder(null,"Decline",decline).build())
            n.addAction(Notification.Action.Builder(null,"Answer",accept).build())
        }
        runCatching {
            nm.notify(3,n.build().apply { this.flags=this.flags or Notification.FLAG_INSISTENT })
        }.onFailure { store.feedback.value="Check VOZO call notifications in Settings" }
    }
    private fun ongoing(c:Call,live:Boolean):Notification {
        val n=builder(c,"mesh").setOnlyAlertOnce(true)
            .setContentText(if(live) "Voice call in progress" else "Connecting voice call…")
            .addAction(Notification.Action.Builder(null,"End call",end(c)).build())
        if(live) n.setUsesChronometer(true).setWhen(System.currentTimeMillis())
        if(Build.VERSION.SDK_INT>=31) n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return n.build()
    }
    // Called synchronously from a visible dial/answer action, before recording.
    fun prepare(c:Call):Boolean = runCatching {
        val types=FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
            (if(Build.VERSION.SDK_INT>=30) FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        service.startForeground(1,ongoing(c,false),types)
        answerToken=null
        nm.cancel(3)
        wake.acquire(60000)
        true
    }.getOrElse {
        store.feedback.value="Open VOZO and allow microphone access to call"
        false
    }
    fun connected(c:Call) {
        runCatching { nm.notify(1,ongoing(c,true)) }
    }
    fun renew() { wake.acquire(60000) }
    fun finish(c:Call,missed:Boolean) {
        answerToken=null
        if(wake.isHeld) wake.release()
        nm.cancel(3)
        if(MeshService.current===service) runCatching { service.showMesh() }
        if(missed && c.phase=="Incoming call") runCatching {
            nm.notify(4,Notification.Builder(service,"inbox").setSmallIcon(R.drawable.handset)
                .setContentTitle("Missed voice call").setContentText(c.name)
                .setAutoCancel(true).setContentIntent(open()).build())
        }
    }
}
