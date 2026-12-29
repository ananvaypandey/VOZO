@file:Suppress("MissingPermission")
package app.hopnote

import android.app.*
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Intent
import android.os.*
import java.io.*
import java.util.*
import java.util.concurrent.*
import kotlin.concurrent.thread

class MeshService : Service() {
    private val store by lazy { Store.get(this) }
    private val radio by lazy { getSystemService(BluetoothManager::class.java).adapter }
    // The low 48 bits carry the random connection tie-breaker and dynamic LE port.
    private val uuid = ParcelUuid.fromString("8d445366-5c27-4190-b1ce-000000000000")
    private val mask = ParcelUuid.fromString("ffffffff-ffff-ffff-ffff-000000000000")
    private val token = Random().nextInt()
    private val links = ConcurrentHashMap<String, Link>()
    private val dialing = ConcurrentHashMap.newKeySet<Int>()
    private val sockets = ConcurrentHashMap.newKeySet<BluetoothSocket>()
    private val clock = ScheduledThreadPoolExecutor(2)
    private val retries = mutableMapOf<String, Long>()
    private val courier by lazy { Courier(File(filesDir,"carriers")) }
    private var server: BluetoothServerSocket? = null
    @Volatile private var active = true
    private val alerts by lazy { CallAlerts(this,store) }
    private val phone by lazy { Phone(store, ::send,alerts) }
    private fun now() = SystemClock.elapsedRealtime()
    private val advert = object : AdvertiseCallback() {
        override fun onStartFailure(code: Int) { fail("Can't advertise ($code). Restart Bluetooth.") }
    }
    private val scan = object : ScanCallback() {
        override fun onScanFailed(code: Int) { fail("Can't scan ($code). Retry in a minute.") }
        override fun onScanResult(type: Int, result: ScanResult) {
            if (!active || sockets.size >= 8) return
            val bits = result.scanRecord?.serviceUuids?.firstOrNull {
                it.uuid.mostSignificantBits==uuid.uuid.mostSignificantBits &&
                    (it.uuid.leastSignificantBits and mask.uuid.leastSignificantBits)==uuid.uuid.leastSignificantBits
            }?.uuid?.leastSignificantBits ?: return
            val other = (bits ushr 16).toInt()
            val port = bits.toInt() and 0xffff
            // One initiator per pair, independent of rotating Bluetooth addresses.
            if (other >= token || port !in 128..255 || !dialing.add(other)) return
            thread {
                try {
                    attach(result.device.createInsecureL2capChannel(port), true)
                } catch (_: Exception) {
                } finally { dialing.remove(other) }
            }
        }
    }
    private fun fail(s: String) {
        if (active) {
            store.status.value = s
            stopSelf()
        }
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        if(store.name.value.isEmpty()) { stopSelf(); return }
        current = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("mesh", "Mesh connection", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("inbox", "Messages", NotificationManager.IMPORTANCE_HIGH))
        nm.cancel(3)
        runCatching { showMesh() }.onFailure { fail("Open VOZO and check Bluetooth permissions"); return }
        store.status.value = "Starting…"
        thread {
            try {
                val listener = radio.listenUsingInsecureL2capChannel()
                server = listener
                if (!active) { listener.close(); return@thread }
                val data = ParcelUuid(UUID(uuid.uuid.mostSignificantBits, uuid.uuid.leastSignificantBits or
                    ((token.toLong() and 0xffffffffL) shl 16) or listener.psm.toLong()))
                checkNotNull(radio.bluetoothLeAdvertiser).startAdvertising(
                    AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                        .setConnectable(true).build(),
                    AdvertiseData.Builder().addServiceUuid(data).build(), advert)
                radio.bluetoothLeScanner.startScan(listOf(ScanFilter.Builder().setServiceUuid(uuid,mask).build()),
                    ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build(), scan)
                store.status.value = "Scanning"
                clock.scheduleWithFixedDelay({ runCatching { tick() } }, 0, 1, TimeUnit.SECONDS)
                while (active) {
                    val socket = listener.accept()
                    if (sockets.size >= 8) socket.close() else thread { attach(socket, false) }
                }
            } catch (_: Exception) { fail("Bluetooth link unavailable. Check BLE support and retry.") }
        }
    }
    fun showMesh() {
        startForeground(1, notification("mesh","VOZO is nearby", "Listening for calls and notes over Bluetooth"),
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int):Int {
        if(intent?.action==END) intent.getStringExtra("uuid")?.let { phone.end(true,uuid=it) }
        return START_STICKY
    }
    private fun notification(channel: String, title: String, text: String) =
        Notification.Builder(this, channel).setSmallIcon(R.drawable.plane).setContentTitle(title)
            .setContentText(text).setAutoCancel(channel=="inbox").setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).build()
    private fun notifyUser(title: String) {
        runCatching { getSystemService(NotificationManager::class.java).notify(2,
            notification("inbox", title, "Tap to open VOZO")) }
    }
    override fun onDestroy() {
        active = false
        current = null
        phone.end(true)
        clock.shutdownNow()
        runCatching { radio.bluetoothLeScanner?.stopScan(scan) }
        runCatching { radio.bluetoothLeAdvertiser?.stopAdvertising(advert) }
        runCatching { server?.close() }
        sockets.forEach { runCatching { it.close() } }
        store.paths.value = emptyMap()
        if (store.status.value=="Scanning") store.status.value="Paused"
        super.onDestroy()
    }
    private inner class Link(val id: String, val socket: BluetoothSocket) {
        val known = ConcurrentHashMap.newKeySet<String>()
        val offered = ConcurrentHashMap<String,Long>()
        val waiting = ConcurrentHashMap<String,String>()
        fun offer(item:ParcelInfo,frame:()->ByteArray):Boolean {
            if(item.key in known || (offered[item.key] ?: 0)>now()) return false
            if(item.from==store.id && !item.ack) waiting[item.key]=item.uuid
            if(!enqueue(frame())) return false
            offered[item.key]=now()+180000
            return true
        }
        @Volatile var last = now()
        @Volatile var entries = emptyList<Route>()
        private val quick = LinkedBlockingQueue<ByteArray>(20)
        private val bulk = LinkedBlockingQueue<ByteArray>(3)
        private val available = Semaphore(0)
        fun enqueue(frame: ByteArray): Boolean {
            val ok = (if(frame.size>SLICE) bulk else quick).offer(frame)
            if(ok) available.release()
            return ok
        }
        fun write(out: DataOutputStream) {
            try {
                while (active && links[id] === this) {
                    if (!available.tryAcquire(2,TimeUnit.SECONDS)) continue
                    val frame = quick.poll() ?: bulk.remove()
                    for (offset in frame.indices step SLICE) {
                        if (offset>0) {
                            while (quick.isNotEmpty() && available.tryAcquire()) out.slice(quick.remove(),0)
                        }
                        out.slice(frame,offset)
                    }
                }
            } catch (_: Exception) { runCatching { socket.close() } }
        }
    }
    private fun attach(socket: BluetoothSocket, outgoing: Boolean) {
        sockets.add(socket)
        var link: Link? = null
        try {
            if (!active) return
            val timeout = clock.schedule({ runCatching { socket.close() } }, 18, TimeUnit.SECONDS)
            if (outgoing) socket.connect()
            val input = DataInputStream(BufferedInputStream(socket.inputStream, 65536))
            val out = DataOutputStream(BufferedOutputStream(socket.outputStream, 8192))
            out.writeUTF("VOZO2")
            out.writeUTF(store.id)
            out.flush()
            require(input.readUTF()=="VOZO2")
            val peer = input.key()
            require(peer != store.id)
            val l = Link(peer, socket)
            if (links.putIfAbsent(peer, l) != null) return
            link = l
            timeout.cancel(false)
            l.enqueue(table(store.name.value, store.paths.value.values))
            thread { l.write(out) }
            val reader=FrameReader(input)
            while (active) {
                val frame = reader.next { l.last=now() }
                val stream = frame.reader()
                when (val type = stream.readUnsignedByte()) {
                    0 -> { require(frame.size < 80000); l.entries = stream.readTable(); recompute() }
                    1, 2 -> runCatching { receive(stream.packet(), type==2, peer) }
                    3 -> runCatching {
                        val (item,p)=stream.parcel(System.currentTimeMillis())
                        if (p.from==store.id) return@runCatching
                        l.known.add(item.key)
                        if(p.to==store.id) receive(p,false,peer,item.expires)
                        else if(p.left<=1 || !courier.store(p.copy(left=p.left-1),item.expires)) return@runCatching
                        l.enqueue(bytes { writeByte(4); writeUTF(item.key) })
                    }
                    4 -> {
                        val token=stream.readUTF()
                        if(l.offered.remove(token)!=null) {
                            l.known.add(token)
                            l.waiting.remove(token)?.let { store.markCarried(it) }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            link?.let { links.remove(it.id, it) }
            sockets.remove(socket)
            runCatching { socket.close() }
            recompute()
        }
    }
    @Synchronized private fun recompute() {
        if (active) store.paths.value = routes(store.id, links.mapValues { it.value.entries })
    }
    private var nextTable = 0L
    private fun tick() {
        phone.tick()
        if (now() >= nextTable) {
            nextTable = now()+4000
            val frame = table(store.name.value, store.paths.value.values)
            for (l in links.values) {
                if (now()-l.last > 45000) l.socket.close() else l.enqueue(frame)
            }
        }
        if (store.call.value != null) return
        val time=System.currentTimeMillis()
        val pending = store.notes.value.filter { !it.delivered && it.time+LIFETIME>time }
        val cached=courier.entries()
        val paths=store.paths.value
        for (link in links.values) {
            val peer=link.id
            if(link.entries.isEmpty()) continue
            // Hand off stored mail first when the destination itself reappears.
            val candidates=cached.filter { eligible(it,peer,paths) }
                .sortedBy { when { it.to==peer -> 0; it.to in paths -> 1; it.ack -> 2; else -> 3 } }
            for (item in candidates) {
                if(link.offer(item) { checkNotNull(courier.read(item)) }) {
                    store.relays.value++
                    break
                }
            }
            for (n in pending) {
                if(n.peer in paths || n.peer==peer) continue
                val item=ParcelInfo(store.id,n.peer,n.uuid,false,n.time+LIFETIME,HOPS)
                if(link.offer(item) {
                    val encrypted=store.identity.transform(n.peer,n.uuid,false,store.payload(n),true)
                    Packet(store.id,n.peer,n.uuid,false,encrypted).carry(item.expires)
                }) break
            }
        }
        retries.keys.retainAll(pending.map { it.uuid }.toSet())
        pending.firstOrNull { it.peer in store.paths.value && (retries[it.uuid] ?: 0) <= now() }?.let {
            retries[it.uuid] = now() + if (it.kind=="Text") 15000 else 180000
            val encrypted = store.identity.transform(it.peer, it.uuid, false, store.payload(it), true)
            if (!send(Packet(store.id, it.peer, it.uuid, false, encrypted), false)) retries.remove(it.uuid)
        }
    }
    private fun send(p: Packet, audio: Boolean): Boolean {
        val hop = store.paths.value[p.to]?.path?.first() ?: return false
        val link = links[hop] ?: return false
        val frame = p.frame()
        if (audio) frame[0] = 2
        return link.enqueue(frame)
    }
    private fun receive(p: Packet, audio: Boolean, previous: String, expires:Long?=null) {
        if (p.from == store.id) return
        if (p.to != store.id) {
            if (p.left > 1 && store.paths.value[p.to]?.path?.first() != previous &&
                send(p.copy(left=p.left-1), audio) && !audio) store.relays.value++
            return
        }
        if (audio) { phone.audio(p); return }
        val plain = store.identity.transform(p.from, p.uuid, p.ack, p.body, false)
        if (p.ack) { store.delivered(p); return }
        val input = plain.reader()
        val name = input.readUTF().clean()
        val kind = input.readUTF()
        if (kind.startsWith("call:")) {
            phone.control(p, name, kind, input.readBytes())
            return
        }
        val fresh = store.notes.value.none { it.uuid == p.uuid }
        if (store.save(p.from, name, kind, input.readUTF(), input.readBytes(), p.uuid)) {
            if (fresh) notifyUser("New note")
            val receipt=Packet(store.id, p.from, p.uuid, true,
                store.identity.transform(p.from, p.uuid, true, byteArrayOf(), true))
            if(!send(receipt,false) || expires!=null) {
                courier.store(receipt,System.currentTimeMillis()+LIFETIME)
            }
        }
    }
    fun dial(peer: String, name: String) = phone.dial(peer, name)
    fun accepts(token:String?) = alerts.accepts(token)
    fun answer(uuid:String) = phone.answer(uuid)
    fun mute(value:Boolean)=phone.mute(value)
    fun hangup() = phone.end(true)
    companion object { @Volatile var current: MeshService? = null; private set }
}
