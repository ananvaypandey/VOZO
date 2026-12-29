package app.hopnote

import java.io.*
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.UUID

const val LIFETIME = 7L * 24 * 60 * 60 * 1000

fun contactCode(id:String) = "VOZO:" + id
fun readContact(text:String, me:String):String {
    val id=text.trim().removePrefix("VOZO:").trim()
    require(id!=me && id.length==me.length)
    val key=KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(id)))
    require(encode(key.encoded)==id && id.take(35)==me.take(35))
    return id
}

fun ticket(from:String,to:String,uuid:String,ack:Boolean) =
    encode(MessageDigest.getInstance("SHA-256").digest("$from:$to:$uuid:$ack".toByteArray()))
        .replace('/','_').replace('+','-')

data class ParcelInfo(val from:String,val to:String,val uuid:String,val ack:Boolean,val expires:Long,val left:Int) {
    val key=ticket(from,to,uuid,ack)
    fun keyForReply()=ticket(to,from,uuid,!ack)
}
fun Packet.info(expires:Long)=ParcelInfo(from,to,uuid,ack,expires,left)
fun Packet.carry(expires:Long)=bytes {
    writeByte(3)
    writeLong(expires)
    write(frame())
}
fun DataInputStream.parcel(now:Long):Pair<ParcelInfo,Packet> {
    val expires=readLong()
    require(expires>now && expires<=now+LIFETIME+3600000 && readByte().toInt()==1)
    val p=packet()
    require(UUID.fromString(p.uuid).toString()==p.uuid && p.from!=p.to)
    require(!p.ack || p.body.size==28)
    return p.info(expires) to p
}

// A cache entry contains only the opaque endpoint packet and its routing metadata.
// Commit the file before telling a previous hop that custody was accepted.
class Courier(private val dir:File, private val now:()->Long=System::currentTimeMillis) {
    private val index=linkedMapOf<String,ParcelInfo>()
    private val limit=24L*MAX
    private var size=0L
    init {
        dir.mkdirs()
        dir.listFiles()?.forEach { f ->
            runCatching {
                require(f.length()<=MAX+16384 && index.size<256 && size+f.length()<=limit)
                val stream=f.readBytes().reader()
                require(stream.readByte().toInt()==3)
                val item=stream.parcel(now()).first
                require(item.key==f.name)
                index[item.key]=item
                size+=f.length()
            }.onFailure { f.delete() }
        }
    }
    @Synchronized fun entries():List<ParcelInfo> {
        val time=now()
        index.values.filter { it.expires<=time }.forEach { remove(it.key) }
        return index.values.toList()
    }
    @Synchronized fun remove(key:String) {
        if(index.remove(key)==null) return
        val f=File(dir,key)
        size-=f.length()
        f.delete()
    }
    @Synchronized fun store(p:Packet,expires:Long):Boolean {
        val item=p.info(expires)
        if(expires<=now() || p.left<1) return false
        val previous=index[item.key]
        if(previous!=null && previous.left>=p.left) return true
        val frame=p.carry(expires)
        if(frame.size>MAX+16384 || index.size>=256 || size+frame.size>limit || dir.usableSpace<32L*MAX) return false
        val temp=File(dir,"pending")
        FileOutputStream(temp).use { it.write(frame); it.fd.sync() }
        val f=File(dir,item.key)
        val old=f.length()
        if(!temp.renameTo(f)) return false
        size+=frame.size-old
        index[item.key]=item
        return true
    }
    @Synchronized fun read(item:ParcelInfo):ByteArray? =
        if(index[item.key]==item && item.expires>now()) File(dir,item.key).readBytes() else null
}

// Prefer the live next hop. With no path, replicate to new neighbors and
// retain the copy so the original carrier can also meet the destination.
fun eligible(item:ParcelInfo,peer:String,paths:Map<String,Route>):Boolean {
    if(peer==item.from) return false
    if(peer==item.to) return true
    if(item.left<=1) return false
    val route=paths[item.to] ?: return true
    return route.hops<=item.left && route.path.first()==peer
}
