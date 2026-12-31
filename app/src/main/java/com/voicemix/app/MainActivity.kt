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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            tracks.add(Track(uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "Audio", uri))
        }
    }
    fun play(i: Int) {
        if (i !in tracks.indices) return
        runCatching { player?.release() }
        player = MediaPlayer().apply {
            setDataSource(context, tracks[i].uri)
            setOnPreparedListener { it.start(); playing = true }
            setOnCompletionListener { playing = false }
            prepareAsync()
        }
        current = i
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE8B18B), background = Color(0xFF171311), surface = Color(0xFF251D19))) {
        Column(Modifier.fillMaxSize().background(Color(0xFF171311))) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF583A32), Color(0xFF211815)))).padding(22.dp)) {
                Text("VOICEMIX", color = Color(0xFFE8B18B), letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                Text(if (tab == "Inicio") "Hecho para sonar" else tab, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("Tu música. Tus sonidos. Tu espacio.", color = Color(0xFFE3D0C4), fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Inicio", "Biblioteca", "Soundboard").forEach { label ->
                    FilterChip(selected = tab == label, onClick = { tab = label }, label = { Text(label) })
                }
            }
            when (tab) {
                "Biblioteca" -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Canciones: ${tracks.size}", color = Color.White, modifier = Modifier.weight(1f))
                        Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Icon(Icons.Default.Add, null); Text("Importar") }
                    }
                    LazyColumn(Modifier.weight(1f).padding(12.dp)) {
                        itemsIndexed(tracks) { i, t ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF30231E)).clickable { play(i) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MusicNote, null, tint = Color(0xFFE8B18B))
                                Text(t.title, color = Color.White, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
                                Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                            }
                        }
                    }
                }
                "Soundboard" -> {
                    Text("Panel de sonidos", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
                    Text("Añade clips desde la biblioteca en la siguiente iteración. Estos pads son una vista inicial.", color = Color.LightGray, modifier = Modifier.padding(horizontal = 16.dp))
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Meme", "Efecto").forEach { label ->
                            Box(Modifier.weight(1f).height(110.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF392820)), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.GraphicEq, null, tint = Color(0xFFE8B18B)); Text(label, color = Color.White) }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                }
                else -> {
                    Column(Modifier.weight(1f).padding(18.dp)) {
                        Text("Tu espacio musical", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Importa canciones y organiza tus clips favoritos.", color = Color(0xFFD6C4B8), modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(18.dp))
                        listOf("Biblioteca" to Icons.Default.LibraryMusic, "Soundboard" to Icons.Default.GraphicEq).forEach { (label, icon) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF30231E)).clickable { tab = label }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = Color(0xFFE8B18B))
                                Text(label, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Nota de compatibilidad", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Android no ofrece a apps normales una API pública para enviar este audio a la entrada de micrófono de Roblox. La reproducción local sí funciona.", color = Color(0xFFD6C4B8), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            if (current in tracks.indices) {
                Row(Modifier.fillMaxWidth().background(Color(0xFF30231E)).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tracks[current].title, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                    IconButton(onClick = {
                        val p = player
                        if (p != null) { if (playing) p.pause() else p.start(); playing = !playing }
                        else play(current)
                    }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White) }
                }
            }
            NavigationBar(containerColor = Color(0xFF211815)) {
                listOf("Inicio" to Icons.Default.Home, "Biblioteca" to Icons.Default.LibraryMusic, "Soundboard" to Icons.Default.GraphicEq).forEach { (label, icon) ->
                    NavigationBarItem(selected = tab == label, onClick = { tab = label }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }
    }
}
