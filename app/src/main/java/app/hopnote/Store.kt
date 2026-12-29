package app.hopnote

import android.content.*
import android.database.sqlite.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.security.*
import java.security.spec.*
import java.util.UUID

data class Note(val uuid: String, val peer: String, val name: String, val outgoing: Boolean,
                val kind: String, val label: String, val time: Long, val delivered: Boolean)

class Store(val context: Context) : SQLiteOpenHelper(context, "notes.db", null, 1) {
    private val prefs = context.getSharedPreferences("profile", 0)
    val identity = Identity(if (!prefs.contains("pub")) generate().also {
        check(prefs.edit().putString("pub", encode(it.public.encoded))
            .putString("priv", encode(it.private.encoded)).commit())
    } else KeyFactory.getInstance("EC").run {
        KeyPair(generatePublic(X509EncodedKeySpec(decode(prefs.getString("pub", "")!!))),
            generatePrivate(PKCS8EncodedKeySpec(decode(prefs.getString("priv", "")!!))))
    })
    val id = identity.id
    val name = MutableStateFlow(prefs.getString("name",null).orEmpty().profileName())
    val notes = MutableStateFlow<List<Note>>(emptyList())
    val paths = MutableStateFlow<Map<String,Route>>(emptyMap())
    val status = MutableStateFlow("Starting…")
    val relays = MutableStateFlow(0)
    val carried = MutableStateFlow(prefs.getStringSet("carried",emptySet())!!.toSet())
    @Synchronized fun markCarried(uuid:String) {
        if (notes.value.none { it.uuid==uuid && it.outgoing && !it.delivered }) return
        carried.value=carried.value+uuid
        prefs.edit().putStringSet("carried",carried.value).apply()
    }
    val call = MutableStateFlow<Call?>(null)
    val muted = MutableStateFlow(false)
    val feedback = MutableStateFlow("")
    fun rename(s: String):Boolean {
        val selected=s.profileName()
        if(selected.isEmpty()) return false
        if(!prefs.edit().putString("name",selected).commit()) return false
        name.value=selected
        return true
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes(uuid TEXT PRIMARY KEY,peer TEXT,name TEXT,outgoing INTEGER,kind TEXT,label TEXT,time INTEGER,delivered INTEGER)")
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}
    init { refresh() }
    private fun refresh() {
        notes.value = readableDatabase.rawQuery("SELECT * FROM notes ORDER BY rowid", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Note(c.getString(0), c.getString(1), c.getString(2),
                    c.getInt(3)==1, c.getString(4), c.getString(5), c.getLong(6), c.getInt(7)==1))
            }
        }
    }
    fun file(uuid: String) = File(context.filesDir, UUID.fromString(uuid).toString())
    @Synchronized fun save(peer: String, person: String, kind: String, label: String,
                           data: ByteArray = byteArrayOf(), incoming: String? = null): Boolean {
        val uuid = incoming ?: UUID.randomUUID().toString()
        require(UUID.fromString(uuid).toString() == uuid)
        require(kind in listOf("Photo", "Document", "Voice", "Text") && data.size <= MAX)
        require(label.length in 1..(if (kind=="Text") 4000 else 160))
        require((kind=="Text") == data.isEmpty())
        notes.value.find { it.uuid == uuid }?.let { return !it.outgoing && it.peer == peer }
        if (data.isNotEmpty()) {
            check(context.filesDir.usableSpace > MAX * 32L)
            file(uuid).writeBytes(data)
        }
        writableDatabase.execSQL("INSERT INTO notes VALUES(?,?,?,?,?,?,?,?)",
            arrayOf<Any>(uuid, peer, person.clean(), if (incoming==null) 1 else 0, kind, label,
                System.currentTimeMillis(), if (incoming==null) 0 else 1))
        refresh()
        return true
    }
    @Synchronized fun delivered(packet: Packet) {
        writableDatabase.execSQL("UPDATE notes SET delivered=1 WHERE outgoing=1 AND uuid=? AND peer=?",
            arrayOf(packet.uuid, packet.from))
        refresh()
        carried.value=carried.value-packet.uuid
        prefs.edit().putStringSet("carried",carried.value).apply()
    }
    fun payload(note: Note) = bytes {
        writeUTF(name.value)
        writeUTF(note.kind)
        writeUTF(note.label)
        if (note.kind != "Text") write(file(note.uuid).readBytes())
    }
    companion object {
        @Volatile private var instance: Store? = null
        fun get(c: Context) = instance ?: synchronized(this) {
            instance ?: Store(c.applicationContext).also { instance = it }
        }
    }
}
