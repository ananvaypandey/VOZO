package app.hopnote

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*

val Ink = Color(0xff202e47)
val Paper = Color(0xfffff9eb)
val Blue = Color(0xff304dd4)
val Yellow = Color(0xffffd365)
val Mint = Color(0xffa8ebcc)
val Coral = Color(0xffff987f)
val Quiet = Color(0xff536079)
val Round = RoundedCornerShape(18.dp)
val Hand = FontFamily(Font(R.font.caveat))
val Body = FontFamily(Font(R.font.nunito))
fun Modifier.paper() = drawBehind {
    val step = 17.dp.toPx()
    for (i in 0..(size.width/step).toInt()) for (j in 0..(size.height/step).toInt())
        drawCircle(Ink.copy(alpha=.14f),.8.dp.toPx(),Offset(i*step,j*step))
}
fun Modifier.sticker(color: Color, shape: Shape=Round) = drawBehind {
    val outline = shape.createOutline(size, layoutDirection,this)
    drawContext.canvas.save()
    drawContext.canvas.translate(1.5.dp.toPx(),3.dp.toPx())
    drawOutline(outline,Ink)
    drawContext.canvas.restore()
}.background(color,shape).border(1.6.dp,Ink,shape)

@Composable fun Label(s:String, size:Int=16, color: Color=Ink, bold:Boolean=false,
                      mod:Modifier=Modifier, hand:Boolean=false, center:Boolean=false, lines:Int=Int.MAX_VALUE) {
    Text(s,mod,color,size.sp,fontFamily=if(hand) Hand else Body,
        fontWeight=if(bold) FontWeight.Bold else FontWeight.Normal, lineHeight=(size*1.27).sp,
        textAlign=if(center) TextAlign.Center else TextAlign.Start, maxLines=lines, overflow=TextOverflow.Ellipsis)
}
@Composable fun Action(s:String, color:Color=Blue, click:()->Unit) {
    Box(Modifier.sticker(color,CircleShape).clip(CircleShape).clickable(onClick=click)
        .padding(horizontal=23.dp,vertical=13.dp)) {
        Label(s,16,if(color==Blue) Color.White else Ink,true,center=true)
    }
}
@Composable fun Gap(n:Int=14) = Spacer(Modifier.size(n.dp))
@Composable fun Logo() {
    Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.rotate(-4f)) {
        "VOZO".forEachIndexed { i,c ->
            Box(Modifier.rotate(listOf(-5f,6f,-2f,6f)[i]).sticker(listOf(Blue,Yellow,Coral,Mint)[i],
                RoundedCornerShape(5.dp)).size(30.dp,36.dp),contentAlignment=Alignment.Center) {
                Label(c.toString(),25,if(i==0)Color.White else Ink,true)
            }
        }
    }
}
@Composable fun Postcard(caption:String) {
    Box(Modifier.fillMaxWidth().padding(vertical=15.dp).rotate(-2f)) {
        Column(Modifier.shadow(5.dp).background(Color.White).border(1.dp,Ink.copy(.25f)).padding(8.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.postcard),null,Modifier.fillMaxWidth().aspectRatio(1500f/780))
            Label(caption,24,Ink,true,hand=true,center=true)
        }
        for (left in listOf(true,false)) Box(Modifier.align(if(left) Alignment.TopStart else Alignment.TopEnd)
            .offset(y=(-3).dp).rotate(if(left)-27f else 27f).size(76.dp,21.dp)
            .background(Color(0xe6ffdb87)).drawBehind {
                for(i in 0..8) drawLine(Color.White.copy(.38f),Offset(i*10.dp.toPx(),0f),
                    Offset((i-1)*10.dp.toPx(),size.height),3.dp.toPx())
            })
    }
}

@Composable fun NamePage(save:(String)->Boolean) {
    var draft by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    fun submit() {
        error=when {
            draft.profileName().isEmpty() -> "Enter a name people can recognize."
            !save(draft) -> "Couldn't save your name. Please try again."
            else -> ""
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Logo()
        Gap(22)
        Postcard("This notebook belongs to…")
        Gap(6)
        Label("What’s your name?",35,Ink,true,hand=true,center=true)
        Gap(6)
        Label("People on the Bluetooth mesh will see this name in chats, calls and the mesh map.",15,Quiet,center=true)
        Gap(18)
        OutlinedTextField(draft,{if(it.length<=28) draft=it; error=""},Modifier.fillMaxWidth(),
            label={Text("Your name or nickname")},singleLine=true,isError=error.isNotEmpty(),
            shape=Round,colors=OutlinedTextFieldDefaults.colors(focusedContainerColor=Color.White,
                unfocusedContainerColor=Color.White),
            keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(
                capitalization=androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                imeAction=androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={submit()}))
        if(error.isNotEmpty()) Label(error,14,Color(0xffa72c21),true,Modifier.padding(top=6.dp))
        Gap(20)
        Action("Continue  →",Yellow) { submit() }
        Gap(15)
        Label("You can change it later in Me.",14,Quiet)
    }
}

@Composable fun Welcome(gate:String, asked:Boolean, next:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Logo()
        Gap(20)
        Postcard("No signal? No problem.")
        Gap()
        Label("Hello, nearby!",39,Ink,true,hand=true)
        Gap(6)
        Label(when(gate) {
            "Bluetooth unavailable" -> "This device needs Bluetooth Low Energy to run VOZO."
            "Enable location" -> "Android 10 and 11 need location services to scan for nearby Bluetooth devices."
            "Turn on Bluetooth" -> "Keep airplane mode on if you like. VOZO just needs Bluetooth to find your people."
            else -> "Chat without Wi-Fi, data or a SIM. Bluetooth shares your nickname and lets phones carry encrypted notes for up to 7 days, even in the background."
        },16,Quiet,center=true)
        Gap(25)
        Action(if(asked && gate.startsWith("Allow")) "Review permissions" else gate,click=next)
        Gap(18)
        Label("Bluetooth only  •  No account",14,Quiet,true)
    }
}
@Composable fun Home(store:Store, retry:()->Unit) {
    val context=LocalContext.current
    val paths by store.paths.collectAsState()
    val notes by store.notes.collectAsState()
    val status by store.status.collectAsState()
    val call by store.call.collectAsState()
    val feedback by store.feedback.collectAsState()
    val consent=remember { BannerConsent() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var peer by rememberSaveable { mutableStateOf<String?>(null) }
    var person by rememberSaveable { mutableStateOf("") }
    var addressBook by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val open:(String,String)->Unit = { id,n -> peer=id; person=n }
    if(addressBook) AlertDialog(onDismissRequest={addressBook=false},
        title={Label("Find a friend",30,bold=true,hand=true)},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Label("Ask your friend to copy their VOZO ID from Me. They can be offline when you send.",15)
                OutlinedTextField(code,{code=it.take(250);invalid=false},label={Text("Paste VOZO ID")},maxLines=3,isError=invalid)
                if(invalid) Label("Use your friend's full VOZO ID, not your own or a fingerprint.",14,Blue)
                OutlinedTextField(nickname,{nickname=it.take(28)},label={Text("Nickname (optional)")},singleLine=true)
                Label("Other phones can carry encrypted notes for up to 7 days. Delivery depends on who comes into range.",13,Quiet)
            }
        },confirmButton={ TextButton({
            val key=runCatching { readContact(code,store.id) }.getOrNull()
            if(key==null) invalid=true else {
                open(key,paths[key]?.name ?: nickname.trim().ifBlank {
                    notes.lastOrNull { it.peer==key }?.name ?: "ID ${tag(key).take(9)}"
                })
                code="";nickname="";addressBook=false
            }
        }) { Text("Open chat") } },
        dismissButton={ TextButton({addressBook=false;tab=1}) { Text("Browse nearby") } })
    BackHandler(peer!=null || tab!=0) { if(peer!=null) peer=null else tab=0 }
    LaunchedEffect(feedback) {
        if(feedback.isNotBlank()) {
            Toast.makeText(context,feedback,Toast.LENGTH_LONG).show()
            store.feedback.value=""
        }
    }
    if(call!=null) {
        CallPage(store,call!!,paths[call!!.peer])
        return
    }
    val id=peer
    if(id!=null) {
        key(id) { Chat(store,id,paths[id]?.name ?: person,paths[id],notes.filter { it.peer==id }) { peer=null } }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(21.dp,18.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceBetween) {
            Logo()
            Row(Modifier.sticker(if(status=="Scanning")Mint else Yellow,CircleShape)
                .clickable { if(status=="Scanning") tab=1 else retry() }.padding(13.dp,7.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(Ink,CircleShape))
                Gap(7)
                Label(if(status=="Scanning") "Bluetooth on" else "Retry",13,bold=true)
            }
        }
        if(status!="Scanning") Label(status,14,Blue,true,Modifier.padding(horizontal=20.dp))
        CallPermission()
        if(tab==0) ChatBanner(consent)
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(20.dp,5.dp,20.dp,28.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp),state=key(tab){rememberLazyListState()}) {
            when(tab) {
                0 -> {
                    item { Postcard(if(paths.isEmpty()) "Looking for your people…" else "${paths.size} in reach • no internet needed") }
                    item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Label("Your chats",34,bold=true,hand=true)
                        Action("+ New chat",Yellow) { addressBook=true }
                    } }
                    val recent=notes.asReversed().distinctBy { it.peer }
                    if(recent.isEmpty() && paths.isEmpty()) item {
                        Column(Modifier.padding(top=10.dp).fillMaxWidth().rotate(1.3f).sticker(Color(0xffffefb6))
                            .padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Label("Psst… bring a friend!",27,Blue,true,hand=true)
                            Gap(5)
                            Label("Open this version of VOZO on another phone nearby. Keep Bluetooth on for both.",15,center=true)
                            TextButton({tab=1}) { Label("See mesh map  →",15,Blue,true) }
                        }
                    }
                    items(recent,key={it.peer}) { n ->
                        Contact(n.peer,paths[n.peer]?.name ?: n.name,paths[n.peer],if(n.kind=="Text")n.label else n.kind,open)
                    }
                    val fresh=paths.values.filter { r -> recent.none { it.peer==r.id } }
                    if(fresh.isNotEmpty()) item { Label("In reach",24,Blue,true,hand=true) }
                    items(fresh,key={it.id}) { Contact(it.id,it.name,it,null,open) }
                }
                1 -> {
                    item { Label("Mesh map",36,bold=true,hand=true) }
                    item { MapCard(paths,store.relays.collectAsState().value) }
                    item { Label("People in reach  ·  ${paths.size}",21,bold=true) }
                    items(paths.values.toList(),key={it.id}) { r ->
                        Contact(r.id,r.name,r,if(r.hops>1) "Via "+r.path.dropLast(1).joinToString(" → ") { paths[it]?.name ?: tag(it).take(4) } else "Tap to chat",open)
                    }
                    item { Action("Message by ID",Yellow) { addressBook=true } }
                    item { Label("Even without a live chain, VOZO phones can carry encrypted notes until they meet your friend or another relay.",15,Quiet) }
                }
                else -> item { Profile(store,consent) }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color.White).drawBehind {
            drawLine(Ink,Offset.Zero,Offset(size.width,0f),2.dp.toPx())
        }.padding(vertical=11.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
            listOf("Chats","Mesh","Me").forEachIndexed { i,s ->
                Row((if(i==tab) Modifier.rotate(-3f).sticker(Yellow,CircleShape) else Modifier)
                    .clickable {tab=i}.padding(14.dp,12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(listOf(Icons.Default.Email,Icons.Default.Share,Icons.Default.Person)[i],null,Modifier.size(20.dp),Ink)
                    Gap(6)
                    Label(s,15,bold=true)
                }
            }
        }
    }
}
@Composable fun Contact(id:String,name:String,r:Route?,preview:String?,open:(String,String)->Unit) {
    Row(Modifier.fillMaxWidth().sticker(Color.White).clickable { open(id,name) }.padding(14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(45.dp).rotate(-6f).sticker(listOf(Mint,Coral,Yellow)[(id.hashCode() and Int.MAX_VALUE)%3],CircleShape),
            contentAlignment=Alignment.Center) { Label(name.take(1).uppercase(),26,bold=true,hand=true) }
        Gap(13)
        Column(Modifier.weight(1f)) {
            Label(name,17,bold=true,lines=1)
            Label(preview ?: tag(id).take(9),14,Quiet,lines=1)
        }
        Gap(8)
        Label(distance(r),12,if(r==null)Quiet else Blue,true)
    }
}
fun distance(r:Route?)=when(r?.hops) { null->"Out of range"; 1->"Direct"; else->"${r.hops} hops" }

@Composable fun MapCard(paths:Map<String,Route>,relays:Int) {
    val shown=paths.values.take(10)
    val depth=shown.maxOfOrNull { it.hops } ?: 1
    Column(Modifier.sticker(Color(0xffe2efff)).paper().padding(15.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(max(180,shown.size*35).dp)) {
            val points=mutableMapOf<String,Pair<Dp,Dp>>()
            points[""]=if(shown.isEmpty()) maxWidth/2 to maxHeight/2 else 23.dp to maxHeight/2
            shown.groupBy { it.hops }.forEach { (h,rs) ->
                rs.forEachIndexed { i,r -> points[r.id]=(23.dp+(maxWidth-46.dp)*h/depth) to
                    maxHeight*((i+.5f)/rs.size) }
            }
            Canvas(Modifier.fillMaxSize()) {
                fun pt(s:String)=points[s]?.let { Offset(it.first.toPx(),it.second.toPx()) }
                if(shown.isEmpty()) for(i in 1..3) drawCircle(Blue.copy(.16f),i*28.dp.toPx(),
                    style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                shown.forEach { r ->
                    val start=pt(r.path.dropLast(1).lastOrNull() ?: "")
                    if(start!=null) drawLine(Blue,start,pt(r.id)!!,2.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(12f,8f)))
                }
            }
            points.forEach { (id,p) ->
                Box(Modifier.offset(p.first-18.dp,p.second-18.dp).size(36.dp)
                    .sticker(if(id=="")Yellow else Mint,CircleShape),contentAlignment=Alignment.Center) {
                    Label(paths[id]?.name?.take(2) ?: "Me",14,bold=true)
                }
            }
        }
        val direct=paths.values.count { it.hops==1 }
        Label("$direct direct   •   ${paths.size-direct} indirect   •   $relays forwarded",14,Blue,true)
        if(shown.isEmpty()) Label("Listening for nearby phones…",14,Quiet)
        if(paths.size>10) Label("Showing 10 nearest phones",13,Quiet)
    }
}
@Composable fun Profile(store:Store,consent:BannerConsent) {
    val name by store.name.collectAsState()
    var edit by rememberSaveable { mutableStateOf(name) }
    val context=LocalContext.current
    Column {
        Label("My field notes",36,bold=true,hand=true)
        Postcard("This notebook belongs to…")
        OutlinedTextField(edit,{edit=it.take(28)},Modifier.fillMaxWidth(),singleLine=true,label={Text("Mesh nickname")})
        Gap()
        Action("Save name",Yellow) {
            if(store.rename(edit)) { edit=store.name.value; store.feedback.value="Nickname saved" }
            else store.feedback.value="Enter a valid name"
        }
        Gap(26)
        Action("Copy my VOZO ID") {
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("VOZO ID",contactCode(store.id)))
            store.feedback.value="ID copied · Share it with a friend"
        }
        Gap(16)
        Label("My fingerprint",19,bold=true)
        Label("Compare this code in person with the code in your friend's chat.",14,Quiet)
        Gap()
        Label(tag(store.id),14,Blue,true,Modifier.sticker(Color.White).padding(14.dp))
        Gap(26)
        Label("VOZO 2.2  •  Bluetooth mesh",15,bold=true)
        if(consent.privacy) TextButton({consent.options(context as MainActivity)}) { Text("Ad privacy options") }
        TextButton({context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:${context.packageName}")))}) { Text("Battery & notification settings") }
        Label("Leaving the mesh pauses delivery. Encrypted relay copies expire after 7 days.",14,Quiet)
        Gap()
        Action("Leave mesh & close",Coral) {
            context.stopService(android.content.Intent(context,MeshService::class.java))
            (context as MainActivity).finishAndRemoveTask()
        }
    }
}
