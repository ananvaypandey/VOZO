package app.hopnote

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ProtocolTest {
    private val a=Identity(generate())
    private val b=Identity(generate())
    private val c=Identity(generate())
    private val uuid=UUID.randomUUID().toString()
    @Test fun chosenNamesAreRequiredAndReachTheMesh() {
        for(s in listOf("", "  \t\n", "\u200b\u202e\u2066")) assertEquals("",s.profileName())
        val chosen="  अनन्य 🌙  ".profileName()
        assertEquals("अनन्य 🌙",chosen)
        val bRoutes=routes(b.id,mapOf(a.id to advertised(chosen,emptyMap())))
        val cRoutes=routes(c.id,mapOf(b.id to advertised("Mira",bRoutes)))
        assertEquals(chosen,cRoutes[a.id]?.name)
        assertEquals("A".repeat(27),("A".repeat(27)+"🌙").profileName())
    }
    @Test fun carryAcrossOfflineEncounters() {
        val temp=java.nio.file.Files.createTempDirectory("vozo-test").toFile()
        try {
            var time=100000L
            val id=readContact(contactCode(c.id),a.id)
            assertThrows(IllegalArgumentException::class.java) { readContact(contactCode(a.id),a.id) }
            val message="Meet at the station".toByteArray()
            val encrypted=a.transform(id,uuid,false,message,true)
            val wire=Packet(a.id,id,uuid,false,encrypted).carry(time+LIFETIME)
            fun unpack(data:ByteArray)=data.reader().run { readByte();parcel(time) }
            val (meta,p)=unpack(wire)
            assertTrue(eligible(meta,b.id, emptyMap()))
            val bCache=Courier(temp){time}
            repeat(2) { assertTrue(bCache.store(p.copy(left=7),meta.expires)) }
            assertEquals(1,bCache.entries().size)
            // A is gone. B restarts a day later, then meets C.
            time+=86400000
            val restarted=Courier(temp){time}
            val saved=restarted.entries().single()
            assertFalse(eligible(saved,a.id,emptyMap()))
            assertTrue(eligible(saved,c.id,emptyMap()))
            val atC=unpack(restarted.read(saved)!!).second
            assertEquals(7,atC.left)
            assertArrayEquals(message,c.transform(atC.from,uuid,false,atC.body,false))
            val ack=Packet(c.id,a.id,uuid,true,c.transform(a.id,uuid,true,byteArrayOf(),true))
            assertTrue(restarted.store(ack,time+LIFETIME))
            val reply=restarted.entries().single { it.ack }
            assertTrue(eligible(reply,a.id,emptyMap()))
            val atA=unpack(restarted.read(reply)!!).second
            assertEquals(0,a.transform(c.id,uuid,true,atA.body,false).size)
            time+=LIFETIME
            assertTrue(restarted.entries().isEmpty())
            assertTrue(temp.listFiles()!!.isEmpty())
            assertThrows(IllegalArgumentException::class.java) { unpack(wire) }
        } finally { temp.deleteRecursively() }
    }
    @Test fun interleavedTransfer() {
        val file=ByteArray(MAX+93) { (it%251).toByte() }
        val voice=ByteArray(640) { 7 }
        val wire=bytes {
            for (i in file.indices step SLICE) {
                slice(file,i)
                if(i==SLICE) slice(voice,0)
            }
        }
        val reader=FrameReader(wire.reader())
        assertArrayEquals(voice,reader.next {})
        assertArrayEquals(file,reader.next {})
        assertThrows(IllegalArgumentException::class.java) {
            FrameReader(bytes { writeInt(Int.MIN_VALUE) }.reader()).next {}
        }
    }
    private fun advertised(name:String, paths:Map<String,Route>) =
        table(name,paths.values).reader().run { readByte(); readTable() }
    @Test fun chainAndDisconnect() {
        val center=routes(b.id,mapOf(a.id to advertised("A",emptyMap()),c.id to advertised("C",emptyMap())))
        val atA=routes(a.id,mapOf(b.id to advertised("B",center)))
        assertEquals(listOf(b.id,c.id),atA[c.id]?.path)
        assertFalse(atA.containsKey(a.id))
        val afterDrop=routes(b.id,mapOf(a.id to advertised("A",atA)))
        assertEquals(setOf(a.id),afterDrop.keys)
        val shortcut=routes(a.id,mapOf(b.id to advertised("B",center),c.id to advertised("C",emptyMap())))
        assertEquals(1,shortcut[c.id]?.hops)
    }
    @Test fun attachmentAndReceipt() {
        val data=ByteArray(MAX){it.toByte()}
        val encrypted=a.transform(c.id,uuid,false,data,true)
        val frame=Packet(a.id,c.id,uuid,false,encrypted).frame()
        val packet=frame.reader().run { readByte(); packet() }
        assertThrows(Exception::class.java){ b.transform(a.id,uuid,false,packet.body,false) }
        assertArrayEquals(data,c.transform(a.id,uuid,false,packet.body,false))
        val receipt=c.transform(a.id,uuid,true,byteArrayOf(),true)
        assertEquals(0,a.transform(c.id,uuid,true,receipt,false).size)
        assertThrows(Exception::class.java){ a.transform(c.id,uuid,false,receipt,false) }
        encrypted[20]=encrypted[20].inc()
        assertThrows(Exception::class.java){ c.transform(a.id,uuid,false,encrypted,false) }
    }
}
