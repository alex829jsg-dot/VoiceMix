package com.voicemix.app

import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.VideoView
import kotlinx.coroutines.delay

data class Track(val title: String, val uri: Uri)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VoiceMix() }
    }
}

@Composable
fun VoiceMix() {
    val context = LocalContext.current
    val tracks = remember { mutableStateListOf<Track>() }
    var tab by remember { mutableStateOf("Inicio") }
    var current by remember { mutableIntStateOf(-1) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showIntro by remember { mutableStateOf(true) }
    var introView by remember { mutableStateOf<VideoView?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.substringAfterLast('.') ?: "Audio"
            tracks.add(Track(name.ifBlank { "Audio ${tracks.size + 1}" }, uri))
            errorMessage = null
        }
    }

    fun stopAndRelease() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        playing = false
        position = 0
        duration = 0
    }

    fun playTrack(index: Int) {
        if (index !in tracks.indices) return
        stopAndRelease()
        current = index
        errorMessage = null
        try {
            val next = MediaPlayer()
            player = next
            next.setOnPreparedListener { mp ->
                duration = mp.duration.coerceAtLeast(0)
                mp.start()
                playing = true
            }
            next.setOnCompletionListener { mp ->
                playing = false
                position = mp.duration
            }
            next.setOnErrorListener { _, what, extra ->
                errorMessage = "No se pudo reproducir este audio (error $what/$extra)."
                playing = false
                true
            }
            next.setDataSource(context, tracks[index].uri)
            next.prepareAsync()
        } catch (e: Exception) {
            errorMessage = "No se pudo abrir el archivo: ${e.localizedMessage ?: "formato no compatible"}"
            stopAndRelease()
        }
    }

    fun togglePlayback() {
        val p = player
        if (p == null) {
            if (current in tracks.indices) playTrack(current)
            return
        }
        runCatching {
            if (playing) {
                p.pause()
                playing = false
            } else {
                if (duration > 0 && position >= duration) p.seekTo(0)
                p.start()
                playing = true
            }
        }.onFailure { errorMessage = "No se pudo cambiar la reproducción." }
    }

    DisposableEffect(Unit) {
        onDispose { introView?.stopPlayback(); stopAndRelease() }
    }

    LaunchedEffect(player, playing) {
        while (playing) {
            val p = player
            if (p != null) position = runCatching { p.currentPosition }.getOrDefault(position)
            delay(400)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE8B18B), background = Color(0xFF171311), surface = Color(0xFF251D19))) {
        Box(Modifier.fillMaxSize().background(Color(0xFF171311))) {
        Image(
            painter = painterResource(id = R.drawable.chopper_background),
            contentDescription = "Chopper",
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
        Box(Modifier.fillMaxSize().background(Color(0xE6171311)))
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().background(Brush.verticalGradient(listOf(Color(0xFF583A32), Color(0xFF211815)))).padding(22.dp)) {
                Text("VOICEMIX", color = Color(0xFFE8B18B), letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                Text(if (tab == "Inicio") "Hecho para sonar" else tab, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("Tu música. Tus sonidos. Tu espacio.", color = Color(0xFFE3D0C4), fontSize = 12.sp)
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                "Biblioteca" -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Audios: ${tracks.size}", color = Color.White, modifier = Modifier.weight(1f))
                        Button(onClick = { picker.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Importar")
                        }
                    }
                    if (tracks.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState("Tu biblioteca está vacía", "Importa archivos de audio desde tu teléfono para reproducirlos aquí.")
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                            itemsIndexed(tracks) { i, track ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF30231E)).clickable { playTrack(i) }.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.MusicNote, null, tint = Color(0xFFE8B18B))
                                    Text(track.title, color = Color.White, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
                                    IconButton(onClick = { playTrack(i) }) { Icon(Icons.Default.PlayArrow, null, tint = Color.White) }
                                    IconButton(onClick = {
                                        if (current == i) stopAndRelease()
                                        tracks.removeAt(i)
                                        if (current == i) current = -1 else if (current > i) current--
                                    }) { Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFCE9A83)) }
                                }
                            }
                        }
                    }
                }
                "Soundboard" -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Tus pads de sonido", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Icon(Icons.Default.Add, "Importar sonido", tint = Color(0xFFE8B18B)) }
                    }
                    Text("Cada pad reproduce el audio que importaste.", color = Color(0xFFD6C4B8), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    if (tracks.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState("Todavía no hay sonidos", "Pulsa + para importar un clip y convertirlo en un pad.")
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
                            itemsIndexed(tracks) { i, track ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 66.dp).clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF50352B), Color(0xFF2A211D)))).clickable { playTrack(i) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.GraphicEq, null, tint = Color(0xFFE8B18B))
                                    Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1)
                                    Icon(Icons.Default.PlayCircle, null, tint = Color(0xFFE8B18B), modifier = Modifier.size(30.dp))
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                        Text("Tu espacio musical", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Importa canciones y organiza tus clips favoritos.", color = Color(0xFFD6C4B8), modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(18.dp))
                        listOf("Biblioteca" to Icons.Default.LibraryMusic, "Soundboard" to Icons.Default.GraphicEq).forEach { (label, icon) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF30231E)).clickable { tab = label }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = Color(0xFFE8B18B))
                                Text(label, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
                                Spacer(Modifier.weight(1f))
                                Icon(Icons.Default.ChevronRight, null, tint = Color.LightGray)
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Compatibilidad con Roblox", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("VoiceMix reproduce audio localmente. Android no ofrece a las apps normales una API pública para enviar directamente ese audio al micrófono de otra app, así que la transmisión a Roblox no está garantizada.", color = Color(0xFFD6C4B8), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            }

            errorMessage?.let { msg ->
                Text(msg, color = Color(0xFFFFB4AB), fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp))
            }

            if (current in tracks.indices) {
                Column(Modifier.fillMaxWidth().background(Color(0xFF30231E)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tracks[current].title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(if (playing) "Reproduciendo" else "En pausa", color = Color(0xFFD6C4B8), fontSize = 11.sp)
                        }
                        IconButton(onClick = { togglePlayback() }) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White)
                        }
                    }
                    Slider(
                        value = if (duration > 0) position.coerceIn(0, duration).toFloat() else 0f,
                        onValueChange = { value ->
                            position = value.toInt()
                            runCatching { player?.seekTo(position) }
                        },
                        valueRange = 0f..(duration.coerceAtLeast(1)).toFloat()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(position), color = Color.LightGray, fontSize = 10.sp)
                        Text(formatTime(duration), color = Color.LightGray, fontSize = 10.sp)
                    }
                }
            }
            NavigationBar(
                modifier = Modifier.navigationBarsPadding(),
                windowInsets = WindowInsets(0, 0, 0, 0),
                containerColor = Color(0xFF211815)
            ) {
                listOf("Inicio" to Icons.Default.Home, "Biblioteca" to Icons.Default.LibraryMusic, "Soundboard" to Icons.Default.GraphicEq).forEach { (label, icon) ->
                    NavigationBarItem(selected = tab == label, onClick = { tab = label }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }
        if (showIntro) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            introView = this
                            setVideoURI(Uri.parse("android.resource://" + ctx.packageName + "/" + R.raw.voicemix_intro))
                            setOnPreparedListener { mediaPlayer ->
                                mediaPlayer.isLooping = false
                                start()
                            }
                            setOnCompletionListener { showIntro = false }
                            setOnErrorListener { _, _, _ ->
                                showIntro = false
                                true
                            }
                        }
                    }
                )
                TextButton(
                    onClick = {
                        introView?.stopPlayback()
                        showIntro = false
                    },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
                ) {
                    Text("OMITIR  ›", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
    }
}

@Composable
private fun EmptyState(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.LibraryMusic, null, tint = Color(0xFFE8B18B), modifier = Modifier.size(42.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        Text(description, color = Color(0xFFD6C4B8), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
    }
}

private fun formatTime(ms: Int): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
