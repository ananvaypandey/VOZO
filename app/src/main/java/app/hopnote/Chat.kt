@file:Suppress("DEPRECATION")
package app.hopnote

import android.content.Context
import android.graphics.*
import android.media.*
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.*
import java.text.SimpleDateFormat
import java.util.*

private fun photo(context:Context,uri:Uri):ByteArray {
    val image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) { decoder,info,_ ->
        val ratio=maxOf(info.size.width,info.size.height)/1440.0
        if(ratio>1) decoder.setTargetSize(maxOf(1,(info.size.width/ratio).toInt()),maxOf(1,(info.size.height/ratio).toInt()))
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val out=ByteArrayOutputStream()
    for(q in listOf(84,65,45)) {
        out.reset()
        if(image.compress(Bitmap.CompressFormat.JPEG,q,out) && out.size()<=MAX) return out.toByteArray()
    }
    error("Too large")
}
private fun document(context:Context,uri:Uri):Pair<String,ByteArray> {
    val cr=context.contentResolver
    val name=cr.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
        if(it.moveToFirst()) it.getString(0) else null
    } ?: "Document"
    val data=checkNotNull(cr.openInputStream(uri)).use { input ->
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true) {
            val n=input.read(buffer)
            if(n<0) break
            require(out.size()+n<=MAX)
            out.write(buffer,0,n)
        }
        out.toByteArray()
    }
    return name.take(160) to data
}
@Composable fun Chat(store:Store,id:String,name:String,r:Route?,notes:List<Note>,back:()->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val mic=microphone()
    val carried by store.carried.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    var recording by remember { mutableStateOf<MediaRecorder?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    val clip=remember { File(ctx.cacheDir,"voice-${UUID.randomUUID()}.m4a") }
    val list=rememberLazyListState()
    fun send(kind:String,content:()->Pair<String,ByteArray>) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val (label,bytes)=content()
                store.save(id,name,kind,label,bytes)
            }.onFailure { store.feedback.value="Couldn’t attach $kind. Use a local file up to 1 MiB." }
        }
    }
    val pickPhoto=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) send("Photo") { "VOZO.jpg" to photo(ctx,uri) }
    }
    val pickFile=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) send("Document") { document(ctx,uri) }
    }
    val export=rememberLauncherForActivityResult(CreateDocument("*/*")) { uri ->
        val uuid=saving
        if(uri!=null && uuid!=null) scope.launch(Dispatchers.IO) {
            store.feedback.value=runCatching {
                checkNotNull(ctx.contentResolver.openOutputStream(uri)).use { target ->
                    store.file(uuid).inputStream().use { it.copyTo(target) }
                }
                "Saved"
            }.getOrDefault("Couldn't save file")
        }
    }
    fun stopAudio() { player?.release(); player=null; playing=null }
    fun play(n:Note) {
        val same=playing==n.uuid
        stopAudio()
        if(same) return
        runCatching {
            val audio=MediaPlayer()
            player=audio
            playing=n.uuid
            audio.setDataSource(store.file(n.uuid).path)
            audio.setOnCompletionListener { stopAudio() }
            audio.setOnErrorListener { _,_,_-> stopAudio(); true }
            audio.setOnPreparedListener { it.start() }
            audio.prepareAsync()
        }.onFailure { stopAudio(); store.feedback.value="Audio unavailable" }
    }
    fun finish(keep:Boolean) {
        val rec=recording ?: return
        recording=null
        val ok=runCatching { rec.stop() }.isSuccess
        rec.release()
        if(keep && ok) {
            val data=clip.readBytes()
            val duration=maxOf(1,seconds)
            send("Voice") { "$duration sec" to data }
        } else if(keep) store.feedback.value="Record a longer note"
        clip.delete()
    }
    fun record() {
        stopAudio()
        val rec=MediaRecorder()
        runCatching {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(22050)
            rec.setAudioEncodingBitRate(40000)
            rec.setOutputFile(clip.path)
            rec.setMaxDuration(91000)
            rec.prepare()
            rec.start()
            seconds=0
            recording=rec
        }.onFailure { rec.release(); store.feedback.value="Microphone unavailable" }
    }
    DisposableEffect(Unit) {
        val lifecycle=(ctx as MainActivity).lifecycle
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) { finish(false); stopAudio() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); finish(false); stopAudio() }
    }
    val call by store.call.collectAsState()
    LaunchedEffect(call) { if(call!=null) { finish(false); stopAudio() } }
    LaunchedEffect(recording) {
        if(recording!=null) {
            while(seconds<90) { delay(1000); seconds++ }
            finish(true)
        }
    }
    LaunchedEffect(notes.size) { if(notes.isNotEmpty()) list.scrollToItem(notes.lastIndex) }
    if(details) AlertDialog(onDismissRequest={details=false},title={Label(name,22,bold=true)},
        text={Label("Compare this identity with their Me tab in person. Nicknames can be copied.\n\n${tag(id)}",15)},
        confirmButton={TextButton({details=false}) { Text("Done") }})
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(7.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back") }
            Column(Modifier.weight(1f).clickable { details=true }) {
                Label(name,19,bold=true,lines=1)
                Label("${distance(r)}  ·  ${tag(id).take(9)}",13,Blue,true)
            }
            val ready=r!=null && recording==null
            Row(Modifier.padding(end=6.dp,bottom=3.dp).rotate(-3f)
                .sticker(if(ready) Yellow else Paper,CircleShape)
                .clickable {
                    if(ready) mic {stopAudio(); MeshService.current?.dial(id,name)}
                    else store.feedback.value=if(r==null) "Calls need a live mesh connection" else "Finish your voice note first"
                }.heightIn(min=50.dp).padding(horizontal=15.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.Call,null,Modifier.size(29.dp),if(ready) Ink else Quiet)
                Gap(6)
                Label("Call",18,if(ready) Ink else Quiet,true)
            }
        }
        HorizontalDivider(color=Ink)
        if(notes.isEmpty()) Column(Modifier.weight(1f).padding(26.dp),verticalArrangement=Arrangement.Center,
            horizontalAlignment=Alignment.CenterHorizontally) {
            Postcard("First page, first hello!")
            Label("Tap their name to check their identity before sharing private notes.",14,Quiet,center=true)
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(14.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            items(notes,key={it.uuid}) { n ->
                Box(Modifier.fillMaxWidth(),contentAlignment=if(n.outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(Modifier.widthIn(max=266.dp).rotate(if(n.kind=="Photo")-1.5f else 0f)
                        .sticker(if(n.outgoing)Color(0xffffedac) else Color.White).padding(12.dp)) {
                        when(n.kind) {
                            "Voice" -> TextButton({play(n)}) {
                                Label("${if(playing==n.uuid)"■" else "▶"}  ıIıIIııIıIIıIıı   ${n.label}",16,Blue,true)
                            }
                            "Text" -> Label(n.label,17)
                            else -> {
                                if(n.kind=="Photo") {
                                    val image by produceState<Bitmap?>(null,n.uuid) {
                                        value=withContext(Dispatchers.IO) {
                                            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(store.file(n.uuid))) { decoder,info,_ ->
                                                decoder.setTargetSampleSize(maxOf(1,maxOf(info.size.width,info.size.height)/600))
                                            } }.getOrNull()
                                        }
                                    }
                                    image?.let { Image(it.asImageBitmap(),"Photo",Modifier.heightIn(max=240.dp)) }
                                }
                                TextButton({
                                    saving=n.uuid
                                    export.launch(n.label.replace(Regex("[/\\\\\\p{C}]"),"_"))
                                }) { Label("↓  Save ${n.label}",15,Blue,true,lines=3) }
                            }
                        }
                        Label(SimpleDateFormat("d MMM · HH:mm",Locale.getDefault()).format(Date(n.time))+
                            when {
                                !n.outgoing->""
                                n.delivered->"   ✓ Delivered"
                                n.time+LIFETIME<=System.currentTimeMillis()->"   Expired"
                                n.uuid in carried->"   With relay"
                                else->"   Queued"
                            },11,Quiet)
                    }
                }
            }
        }
        if(r==null) Label("Offline · Nearby phones can carry notes for 7 days",13,Blue,true,Modifier.padding(10.dp))
        Row(Modifier.fillMaxWidth().background(Color.White).padding(6.dp,10.dp),
            verticalAlignment=Alignment.CenterVertically) {
            if(recording!=null) {
                TextButton({finish(false)}) {Text("Discard")}
                Label("●  ${seconds}s / 90s",16,Ink,true,Modifier.weight(1f))
                Action("Send") { finish(true) }
            } else {
                Box {
                    IconButton({menu=true}) { Icon(Icons.Default.Add,"Attach") }
                    DropdownMenu(menu,{menu=false}) {
                        DropdownMenuItem({Text("Photo")},{menu=false; pickPhoto.launch(arrayOf("image/*"))})
                        DropdownMenuItem({Text("Document · 1 MiB")},{menu=false; pickFile.launch(arrayOf("*/*"))})
                    }
                }
                OutlinedTextField(draft,{draft=it.take(4000)},Modifier.weight(1f),maxLines=4,
                    placeholder={Text("Write a note…")},shape=Round)
                Gap(7)
                if(draft.isBlank()) Box(Modifier.sticker(Yellow,CircleShape).clickable { mic { record() } }
                    .size(54.dp),contentAlignment=Alignment.Center) { Label("Voice",14,bold=true) }
                else IconButton({
                    val text=draft.trim()
                    send("Text") { text to byteArrayOf() }
                    draft=""
                },Modifier.sticker(Blue,CircleShape)) {Icon(Icons.AutoMirrored.Filled.Send,"Send",tint=Color.White)}
            }
        }
    }
}
