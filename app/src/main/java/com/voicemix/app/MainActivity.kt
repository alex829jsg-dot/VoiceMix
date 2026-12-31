package com.voicemix.app

import android.media.MediaPlayer
import android.media.AudioDeviceInfo
import android.content.Intent
import androidx.core.content.ContextCompat
import com.voicemix.app.audio.AudioPlaybackService
import com.voicemix.app.audio.VoiceMixAudioEngine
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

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
    val updater = remember { AppUpdater(context) }
    val updateScope = rememberCoroutineScope()
    var availableUpdate by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var permissionNeeded by remember { mutableStateOf(false) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    val audioEngine = remember { VoiceMixAudioEngine(context) }
    var outputDevices by remember { mutableStateOf(audioEngine.outputDevices()) }
    var selectedOutputId by remember { mutableIntStateOf(-1) }
    var outputGain by remember { mutableFloatStateOf(0.7f) }
    var overlayMode by remember { mutableStateOf(true) }
    var keepAudioActive by remember { mutableStateOf(false) }

    fun checkUpdates(showResult: Boolean) {
        if (checkingUpdates) return
        checkingUpdates = true
        updateError = null
        updateScope.launch {
            try {
                val found = updater.checkForUpdates()
                availableUpdate = found
                if (showResult && found == null) updateError = "Ya tienes la versión más reciente de VOICEMIX."
            } catch (e: Exception) {
                if (showResult) updateError = e.localizedMessage ?: "No se pudo comprobar si hay actualizaciones."
            } finally {
                checkingUpdates = false
            }
        }
    }

    fun beginUpdateDownload() {
        val release = availableUpdate ?: return
        if (downloadingUpdate) return
        downloadJob = updateScope.launch {
            downloadingUpdate = true
            downloadProgress = 0
            updateError = null
            try {
                val file = updater.downloadApk(release.downloadUrl) { downloadProgress = it }
                downloadedApk = file
                if (updater.canInstallPackages()) {
                    updater.installApk(file, release.version)
                    availableUpdate = null
                } else {
                    permissionNeeded = true
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    updateError = e.localizedMessage ?: "No se pudo descargar la actualización."
                }
            } finally {
                downloadingUpdate = false
                downloadJob = null
            }
        }
    }

    LaunchedEffect(Unit) {
        // Una comprobación automática por apertura de la app; los errores silenciosos no interrumpen al usuario.
        checkUpdates(showResult = false)
    }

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

    fun stopAndRelease(stopServicePlayback: Boolean = true) {
        if (keepAudioActive && stopServicePlayback) {
            val serviceIntent = Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_STOP_PLAYERS)
            context.startService(serviceIntent)
        }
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
                if (keepAudioActive) {
                    mp.setVolume(0f, 0f)
                    val serviceIntent = Intent(context, AudioPlaybackService::class.java)
                        .setAction(AudioPlaybackService.ACTION_PLAY_URI)
                        .putExtra(AudioPlaybackService.EXTRA_URI, tracks[index].uri)
                    ContextCompat.startForegroundService(context, serviceIntent)
                    mp.start()
                } else {
                    mp.setVolume(outputGain, outputGain)
                    mp.start()
                }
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
                if (keepAudioActive) context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_PAUSE_ALL))
                playing = false
            } else {
                if (duration > 0 && position >= duration) p.seekTo(0)
                p.start()
                if (keepAudioActive) context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_RESUME_ALL))
                playing = true
            }
        }.onFailure { errorMessage = "No se pudo cambiar la reproducción." }
    }

    DisposableEffect(Unit) {
        onDispose { introView?.stopPlayback(); stopAndRelease(stopServicePlayback = false) }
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
            Column(Modifier.fillMaxWidth().statusBarsPadding().background(Brush.verticalGradient(listOf(Color(0xFF583A32), Color(0xFF211815)))).padding(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("VOICEMIX", color = Color(0xFFE8B18B), letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                Text(if (tab == "Inicio") "Hecho para sonar" else tab, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("Tu música. Tus sonidos. Tu espacio.", color = Color(0xFFE3D0C4), fontSize = 12.sp)
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                "Modo Roblox" -> {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                        Text("Salida de audio", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Selecciona una salida física para una interfaz USB o un adaptador de audio. Esto no crea un micrófono virtual.", color = Color(0xFFD6C4B8), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Dispositivo de salida", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { outputDevices = audioEngine.outputDevices() }) { Text("Actualizar", color = Color(0xFFE8B18B)) }
                        }
                        OutlinedButton(onClick = {
                            selectedOutputId = -1
                            val intent = Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_DEVICE).putExtra(AudioPlaybackService.EXTRA_DEVICE_ID, -1)
                            if (keepAudioActive) ContextCompat.startForegroundService(context, intent)
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (selectedOutputId == -1) "Automático ✓" else "Automático") }
                        outputDevices.forEach { device ->
                            val label = when (device.type) {
                                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Altavoz"
                                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Auriculares / cable"
                                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Audio"
                                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
                                else -> "Salida ${device.productName}"
                            }
                            OutlinedButton(onClick = {
                                selectedOutputId = device.id
                                val intent = Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_DEVICE).putExtra(AudioPlaybackService.EXTRA_DEVICE_ID, device.id)
                                if (keepAudioActive) ContextCompat.startForegroundService(context, intent)
                            }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text(if (selectedOutputId == device.id) "$label ✓" else label) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("Ganancia maestra: ${(outputGain * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Slider(value = outputGain, onValueChange = { outputGain = it }, onValueChangeFinished = {
                            val intent = Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_GAIN).putExtra(AudioPlaybackService.EXTRA_GAIN, outputGain)
                            ContextCompat.startForegroundService(context, intent)
                        }, valueRange = 0f..1f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("No interrumpir otras apps", color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text("No solicitar foco de audio en modo superposición.", color = Color(0xFFD6C4B8), fontSize = 11.sp)
                            }
                            Switch(checked = overlayMode, onCheckedChange = { enabled ->
                                overlayMode = enabled
                                val intent = Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_OVERLAY).putExtra(AudioPlaybackService.EXTRA_OVERLAY, enabled)
                                if (keepAudioActive) context.startService(intent)
                            })
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Mantener activo en segundo plano", color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text("Mantiene el servicio de reproducción disponible.", color = Color(0xFFD6C4B8), fontSize = 11.sp)
                            }
                            Switch(checked = keepAudioActive, onCheckedChange = { enabled ->
                                keepAudioActive = enabled
                                if (enabled) {
                                    ContextCompat.startForegroundService(context, Intent(context, AudioPlaybackService::class.java))
                                    context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_GAIN).putExtra(AudioPlaybackService.EXTRA_GAIN, outputGain))
                                    context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_OVERLAY).putExtra(AudioPlaybackService.EXTRA_OVERLAY, overlayMode))
                                    if (selectedOutputId >= 0) context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SET_DEVICE).putExtra(AudioPlaybackService.EXTRA_DEVICE_ID, selectedOutputId))
                                    if (playing && current in tracks.indices) {
                                        runCatching { player?.setVolume(0f, 0f) }
                                        context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_PLAY_URI).putExtra(AudioPlaybackService.EXTRA_URI, tracks[current].uri))
                                    }
                                } else {
                                    context.startService(Intent(context, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_STOP_ALL))
                                    runCatching { player?.setVolume(outputGain, outputGain) }
                                    if (playing && player != null) runCatching { player?.start() }
                                }
                            })
                        }
                        Text("Conexión física: utiliza una interfaz USB con entrada y salida simultáneas, o un adaptador loopback compatible. La salida debe volver a una entrada de micrófono real que Roblox pueda seleccionar. Comprueba el nivel de señal y evita saturación.", color = Color(0xFFD6C4B8), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 14.dp))
                        Text("Android estándar no permite inyectar audio directamente en el micrófono virtual de Roblox. Esta pantalla configura una ruta de salida física; no garantiza que Roblox use automáticamente esa entrada.", color = Color(0xFFE8B18B), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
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
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text("Tus pads de sonido", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("Cada pad reproduce el audio que importaste.", color = Color(0xFFD6C4B8), fontSize = 12.sp)
                        }
                        IconButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Default.Add, "Importar sonido", tint = Color(0xFFE8B18B))
                        }
                    }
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.Start) {
                                Text("Tu espacio musical", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                Text("Versión ${BuildConfig.VERSION_NAME}", color = Color(0xFFD6C4B8), fontSize = 11.sp)
                            }
                            TextButton(onClick = { checkUpdates(showResult = true) }, enabled = !checkingUpdates) {
                                Text(if (checkingUpdates) "Comprobando…" else "Buscar actualizaciones", color = Color(0xFFE8B18B), fontSize = 11.sp)
                            }
                        }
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
                listOf("Inicio" to Icons.Default.Home, "Biblioteca" to Icons.Default.LibraryMusic, "Soundboard" to Icons.Default.GraphicEq, "Modo Roblox" to Icons.Default.Mic).forEach { (label, icon) ->
                    NavigationBarItem(selected = tab == label, onClick = { tab = label }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }
        if (availableUpdate != null && !downloadingUpdate && !permissionNeeded && updateError == null) {
            val release = availableUpdate!!
            AlertDialog(
                onDismissRequest = { availableUpdate = null },
                containerColor = Color(0xFF30231E),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD6C4B8),
                title = { Text("Actualización disponible") },
                text = {
                    Column {
                        Text("Versión ${BuildConfig.VERSION_NAME} → ${release.version}", color = Color(0xFFE8B18B), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("Novedades", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(release.changelog, maxLines = 9)
                        if (release.size > 0L) {
                            Spacer(Modifier.height(8.dp))
                            Text("Tamaño: ${"%.1f".format(release.size / 1_048_576.0)} MB", fontSize = 11.sp)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { beginUpdateDownload() }) { Text("Actualizar", color = Color(0xFFE8B18B)) } },
                dismissButton = { TextButton(onClick = { availableUpdate = null }) { Text("Ahora no", color = Color.White) } }
            )
        }
        if (downloadingUpdate) {
            AlertDialog(
                onDismissRequest = { downloadJob?.cancel(); downloadingUpdate = false },
                containerColor = Color(0xFF30231E),
                title = { Text("Descargando actualización", color = Color.White) },
                text = {
                    Column {
                        LinearProgressIndicator(progress = { downloadProgress / 100f }, modifier = Modifier.fillMaxWidth(), color = Color(0xFFE8B18B), trackColor = Color(0xFF59443A))
                        Text("$downloadProgress%", color = Color(0xFFD6C4B8), modifier = Modifier.padding(top = 8.dp))
                    }
                },
                confirmButton = { TextButton(onClick = { downloadJob?.cancel(); downloadingUpdate = false }) { Text("Cancelar", color = Color.White) } }
            )
        }
        if (permissionNeeded) {
            AlertDialog(
                onDismissRequest = { permissionNeeded = false },
                containerColor = Color(0xFF30231E),
                title = { Text("Permiso de instalación", color = Color.White) },
                text = { Text("Android necesita que permitas instalar actualizaciones de VOICEMIX desde esta app.", color = Color(0xFFD6C4B8)) },
                confirmButton = {
                    TextButton(onClick = {
                        if (updater.canInstallPackages()) {
                            runCatching { downloadedApk?.let { updater.installApk(it, availableUpdate?.version) }; permissionNeeded = false }
                                .onFailure { updateError = it.localizedMessage ?: "No se pudo abrir el instalador." }
                        } else updater.openInstallPermissionSettings()
                    }) { Text(if (updater.canInstallPackages()) "Instalar ahora" else "Abrir ajustes", color = Color(0xFFE8B18B)) }
                },
                dismissButton = { TextButton(onClick = { permissionNeeded = false }) { Text("Cancelar", color = Color.White) } }
            )
        }
        updateError?.let { message ->
            AlertDialog(
                onDismissRequest = { updateError = null },
                containerColor = Color(0xFF30231E),
                title = { Text("Actualizaciones", color = Color.White) },
                text = { Text(message, color = Color(0xFFD6C4B8)) },
                confirmButton = {
                    TextButton(onClick = {
                        updateError = null
                        if (availableUpdate != null && downloadedApk == null) beginUpdateDownload()
                        else checkUpdates(showResult = true)
                    }) { Text("Reintentar", color = Color(0xFFE8B18B)) }
                },
                dismissButton = { TextButton(onClick = { updateError = null }) { Text("Cerrar", color = Color.White) } }
            )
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
