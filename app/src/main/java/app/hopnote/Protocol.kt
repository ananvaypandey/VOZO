package app.hopnote

import java.io.*
import java.security.*
import java.security.interfaces.ECPublicKey
import java.security.spec.*
import java.util.Base64
import javax.crypto.*
import javax.crypto.spec.*

const val MAX = 1024 * 1024
const val HOPS = 8
const val CAP = 48
const val SLICE = 4096

// A link can carry short frames (audio, receipts, chat, routing) between
// attachment slices. Only one large transfer is in progress in each direction.
class FrameReader(private val input: DataInputStream) {
    private var pending: ByteArray? = null
    private var pos = 0
    fun next(progress: () -> Unit): ByteArray {
        while (true) {
            val header = input.readInt()
            if (header>0) {
                require(header<=SLICE)
                return ByteArray(header).also { input.readFully(it); progress() }
            }
            if (header<0) {
                require(pending==null && -header in SLICE+1..MAX+16384)
                pending=ByteArray(-header)
                pos=0
            }
            val frame=checkNotNull(pending)
            val n=minOf(SLICE,frame.size-pos)
            input.readFully(frame,pos,n)
            progress()
            pos+=n
            if (pos==frame.size) {
                pending=null
                return frame
            }
        }
    }
}
fun DataOutputStream.slice(frame: ByteArray, offset: Int) {
    writeInt(when { offset!=0 -> 0; frame.size>SLICE -> -frame.size; else -> frame.size })
    write(frame,offset,minOf(SLICE,frame.size-offset))
    flush()
}
fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
fun decode(s: String): ByteArray = Base64.getDecoder().decode(s)
fun tag(id: String) = MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
    .joinToString("") { "%02X".format(it) }.chunked(4).joinToString(" ")
fun bytes(write: DataOutputStream.() -> Unit): ByteArray {
    val b = ByteArrayOutputStream()
    DataOutputStream(b).use(write)
    return b.toByteArray()
}
fun ByteArray.reader() = DataInputStream(inputStream())
fun generate(): KeyPair = KeyPairGenerator.getInstance("EC").apply {
    initialize(ECGenParameterSpec("secp256r1"))
}.generateKeyPair()

class Identity(private val pair: KeyPair) {
    val id = encode(pair.public.encoded)
    fun transform(peer: String, uuid: String, ack: Boolean, body: ByteArray, sending: Boolean): ByteArray {
        val from = if (sending) id else peer
        val to = if (sending) peer else id
        val info = "VOZO/1:$from:$to:$uuid:$ack".toByteArray()
        val public = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(peer))) as ECPublicKey
        require(public.params.order == (pair.public as ECPublicKey).params.order && encode(public.encoded) == peer)
        val secret = KeyAgreement.getInstance("ECDH").run {
            init(pair.private)
            doPhase(public, true)
            generateSecret()
        }
        // HKDF-SHA256, one 32-byte output block, bound to this direction and message.
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(ByteArray(32), "HmacSHA256"))
        mac.init(SecretKeySpec(mac.doFinal(secret), "HmacSHA256"))
        val key = SecretKeySpec(mac.doFinal(info + 1.toByte()), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.updateMode(sending, key, body)
        cipher.updateAAD(info)
        return if (sending) cipher.iv + cipher.doFinal(body) else cipher.doFinal(body, 12, body.size - 12)
    }
    private fun Cipher.updateMode(send: Boolean, key: SecretKey, data: ByteArray) {
        if (send) init(Cipher.ENCRYPT_MODE, key)
        else init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data.copyOf(12)))
        require(iv.size == 12)
    }
}

data class Route(val name: String, val path: List<String>) {
    val id get() = path.last()
    val hops get() = path.size
}

// Each neighbor advertises complete paths, excluding the sender. Never import our own path.
fun routes(me: String, neighbors: Map<String, List<Route>>): Map<String, Route> {
    val result = linkedMapOf<String, Route>()
    for ((via, table) in neighbors) {
        for (entry in table) {
            val path = listOf(via) + entry.path
            if (me in path || path.size > HOPS || path.distinct().size != path.size) continue
            val r = Route(entry.name, path)
            if ((result[r.id]?.hops ?: Int.MAX_VALUE) > r.hops) result[r.id] = r
        }
    }
    return result.values.sortedBy { it.hops }.take(CAP).associateBy { it.id }
}

fun table(name: String, routes: Collection<Route>) = bytes {
    writeByte(0)
    writeUTF(name)
    writeByte(routes.size)
    for (r in routes) {
        writeUTF(r.name)
        writeByte(r.hops)
        r.path.forEach { writeUTF(it) }
    }
}
fun DataInputStream.readTable(): List<Route> {
    val self = Route(readUTF().clean(), emptyList())
    return listOf(self) + List(readUnsignedByte().also { require(it <= CAP) }) {
        Route(readUTF().clean(), List(readUnsignedByte().also { require(it in 1..HOPS) }) { key() })
    }
}
fun DataInputStream.key() = readUTF().also { require(it.length in 100..160) }
fun String.profileName():String {
    val value=filterNot { it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }
        .trim().take(28).trimEnd { it.isHighSurrogate() || it.isWhitespace() }
    return value.takeIf { s -> s.codePoints().anyMatch {
        Character.isLetterOrDigit(it) || Character.getType(it) in 20..30
    } }.orEmpty()
}
fun String.clean() = profileName().ifEmpty { "Unknown" }
data class Packet(val from: String, val to: String, val uuid: String, val ack: Boolean,
                  val body: ByteArray, val left: Int = HOPS) {
    fun frame() = bytes {
        writeByte(1)
        writeUTF(from)
        writeUTF(to)
        writeUTF(uuid)
        writeBoolean(ack)
        writeByte(left)
        write(body)
    }
}
fun DataInputStream.packet(): Packet {
    val from = key()
    val to = key()
    val uuid = readUTF().also { require(it.length == 36) }
    val ack = readBoolean()
    val left = readUnsignedByte().also { require(it in 1..HOPS) }
    return Packet(from, to, uuid, ack, readBytes(), left)
}
