@file:Suppress("MissingPermission")
package app.hopnote

import android.media.*
import android.os.SystemClock
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.*
import kotlin.concurrent.thread
import kotlin.math.*

data class Call(val peer: String, val name: String, val uuid: String, val phase: String,
                val started:Long=SystemClock.elapsedRealtime())

class Phone(private val store: Store, private val send: (Packet, Boolean) -> Boolean,
            private val alerts: CallAlerts) {
    private val state = store.call
    private val manager = store.context.getSystemService(AudioManager::class.java)
    private var last = 0L
    private var renewed = 0L
    private var track: AudioTrack? = null
    private var key: SecretKeySpec? = null
    @Volatile private var muted=false
    @Synchronized fun mute(value:Boolean) {
        if(state.value?.phase=="Live") {
            muted=value
            store.muted.value=value
        }
    }
    private val expand = ShortArray(256) {
        val magnitude = ((256.0.pow((it and 127)/127.0)-1)*32767/255).toInt()
        (if (it < 128) magnitude else -magnitude).toShort()
    }
    private fun now() = SystemClock.elapsedRealtime()
    private fun signal(c: Call, action: String, extra: ByteArray = byteArrayOf()) {
        val body = bytes { writeUTF(store.name.value); writeUTF("call:$action"); write(extra) }
        send(Packet(store.id, c.peer, c.uuid, false,
            store.identity.transform(c.peer, c.uuid, false, body, true)), false)
    }
    @Synchronized fun dial(peer: String, name: String) {
        if (state.value != null || peer !in store.paths.value) return
        val c = Call(peer, name, UUID.randomUUID().toString(), "Calling…")
        if(!alerts.prepare(c)) return
        last = now()
        state.value = c
        runCatching { signal(c,"invite") }.onFailure { end(false) }
    }
    @Synchronized fun control(p: Packet, name: String, kind: String, data: ByteArray): Boolean {
        val c = state.value
        if (kind=="call:invite" && c == null) {
            last = now()
            val incoming=Call(p.from, name, p.uuid, "Incoming call")
            state.value = incoming
            alerts.ring(incoming)
            return true
        }
        if (c == null || c.peer != p.from || c.uuid != p.uuid) return false
        if (kind=="call:end") end(false)
        if (kind=="call:accept" && c.phase=="Calling…" && data.size==32) start(c, data)
        return false
    }
    @Synchronized fun answer(uuid:String) {
        val c = state.value ?: return
        if (c.phase != "Incoming call" || c.uuid!=uuid || !alerts.prepare(c)) return
        val secret = ByteArray(32).also { SecureRandom().nextBytes(it) }
        runCatching { signal(c,"accept", secret); start(c, secret) }.onFailure { end(false) }
    }
    @Synchronized fun end(signalPeer: Boolean, missed:Boolean=!signalPeer, uuid:String?=null) {
        val c = state.value ?: return
        if(uuid!=null && c.uuid!=uuid) return
        state.value = null
        muted=false
        store.muted.value=false
        alerts.finish(c,missed)
        key = null
        track?.release()
        track = null
        manager.mode = AudioManager.MODE_NORMAL
        if (signalPeer) runCatching { signal(c,"end") }
    }
    @Synchronized fun tick() {
        val c = state.value ?: return
        if(c.phase=="Live" && now()-renewed>=30000) {
            alerts.renew()
            renewed=now()
        }
        if (now()-last > (if (c.phase=="Live") 12000 else 35000)) {
            end(true,missed=true)
            store.feedback.value = "Call timed out"
        }
    }
    @Synchronized fun audio(p: Packet) {
        val c = state.value ?: return
        if (c.phase!="Live" || p.from!=c.peer || p.uuid!=c.uuid || p.body.size!=348) return
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,p.body,0,12))
        cipher.updateAAD(p.from.toByteArray())
        val raw = cipher.doFinal(p.body,12,p.body.size-12)
        last = now()
        track?.write(ShortArray(raw.size) { expand[raw[it].toInt() and 255] },0,raw.size, AudioTrack.WRITE_NON_BLOCKING)
    }
    private fun start(c: Call, data: ByteArray) {
        val live = c.copy(phase="Live",started=now())
        val session = SecretKeySpec(data,"AES")
        key = session
        last = now()
        state.value = live
        alerts.connected(live)
        thread {
            var mic: AudioRecord? = null
            try {
                val mono = AudioFormat.CHANNEL_IN_MONO
                val pcm = AudioFormat.ENCODING_PCM_16BIT
                mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,8000,mono,pcm,
                    max(4096,AudioRecord.getMinBufferSize(8000,mono,pcm)))
                synchronized(this) {
                    if (state.value != live) return@thread
                    manager.mode = AudioManager.MODE_IN_COMMUNICATION
                    track = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build())
                        .setAudioFormat(AudioFormat.Builder().setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setSampleRate(8000).setEncoding(pcm).build()).build()
                    track!!.play()
                }
                mic.startRecording()
                val samples = ShortArray(320)
                while (state.value == live) {
                    check(mic.read(samples,0,320)==320)
                    val raw = ByteArray(320) {
                        val s = if(muted) 0 else samples[it].toInt()
                        ((ln(1+255.0*abs(s)/32768)*127/ln(256.0)).roundToInt() or
                            (if (s<0) 128 else 0)).toByte()
                    }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE,session)
                    cipher.updateAAD(store.id.toByteArray())
                    send(Packet(store.id,c.peer,c.uuid,false,cipher.iv+cipher.doFinal(raw)),true)
                }
            } catch (_: Exception) {
                synchronized(this) {
                    if (state.value == live) { store.feedback.value="Call audio unavailable"; end(true) }
                }
            } finally { mic?.release() }
        }
    }
}
