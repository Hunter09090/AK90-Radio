package com.ak90.radio

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Pearl = Color(0xFFFFFCF5)
private val White = Color(0xFFFFFFFF)
private val Gold = Color(0xFFC69A42)
private val GoldDark = Color(0xFF98702B)
private val GoldPale = Color(0xFFFFF3D7)
private val Ink = Color(0xFF4B463D)
private val SoftText = Color(0xFF8C8374)
private val BorderGold = Color(0xFFE9D9B8)
private val Green = Color(0xFF39845B)

class MainActivity : ComponentActivity() {
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var transport: BluetoothRadioTransport
    private lateinit var audio: PcmAudioEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(BluetoothManager::class.java)
        bluetoothAdapter = manager.adapter
        audio = PcmAudioEngine()
        transport = BluetoothRadioTransport(bluetoothAdapter)
        transport.onFrame = { audio.playFrame(it) }
        audio.onFrame = { transport.sendFrame(it) }
        createNotificationChannel()

        setContent {
            var hasPermissions by remember { mutableStateOf(false) }
            var connected by remember { mutableStateOf(false) }
            var status by remember { mutableStateOf("Ready when you are") }
            var transmitting by remember { mutableStateOf(false) }
            var callMode by remember { mutableStateOf(false) }
            var paired by remember { mutableStateOf(emptyList<BluetoothDevice>()) }
            var updateMessage by remember { mutableStateOf("Checking for updates…") }
            var updateUrl by remember { mutableStateOf<String?>(null) }
            var showUpdate by remember { mutableStateOf(false) }

            val permissions = remember {
                buildList {
                    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
                    add(Manifest.permission.RECORD_AUDIO)
                }.toTypedArray()
            }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                hasPermissions = permissions.all {
                    ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
                }
                if (hasPermissions) {
                    paired = safeBondedDevices()
                    status = "Permissions ready • Pair a phone to begin"
                } else {
                    status = "Allow Microphone and Nearby devices to use Radio"
                }
            }
            val bluetoothEnableLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                status = if (bluetoothAdapter.isEnabled) "Bluetooth is ready" else "Please turn Bluetooth on"
            }
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                hasPermissions = permissions.all {
                    ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
                }
                if (!hasPermissions) permissionLauncher.launch(permissions)
                else {
                    paired = safeBondedDevices()
                    status = "Pair both phones in Android Bluetooth settings"
                }
                checkForUpdates { version, url ->
                    runOnUiThread {
                        if (version != null && url != null) {
                            updateMessage = "Version $version is available"
                            updateUrl = url
                            showUpdate = true
                            postUpdateNotification(version, url)
                        } else updateMessage = "You are using the latest available version"
                    }
                }
            }

            val colors = lightColorScheme(
                primary = GoldDark,
                onPrimary = White,
                secondary = Gold,
                background = Pearl,
                surface = White,
                onBackground = Ink,
                onSurface = Ink,
                outline = BorderGold
            )

            MaterialTheme(colorScheme = colors) {
                Column(
                    Modifier.fillMaxSize()
                        .background(Brush.verticalGradient(listOf(White, Pearl, Color(0xFFFFF7E8))))
                        .statusBarsPadding().navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(17.dp), color = GoldPale) {
                            Image(painter = painterResource(id = R.drawable.ak90_logo), contentDescription = "AK90 Radio premium logo", modifier = Modifier.padding(4.dp).size(44.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("AK90 RADIO", color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                            Text("PREMIUM VOICE COMMUNICATION", color = SoftText, style = MaterialTheme.typography.labelSmall)
                        }
                        Surface(color = GoldPale, shape = RoundedCornerShape(50)) {
                            Text("v0.2.0", color = GoldDark, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(22.dp))
                    Surface(
                        color = White, shape = RoundedCornerShape(24.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("CONNECTION", color = SoftText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Surface(color = if (connected) Color(0xFFE5F4EA) else GoldPale, shape = RoundedCornerShape(50)) {
                                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(7.dp).background(if (connected) Green else Gold, CircleShape))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (connected) "CONNECTED" else "STANDBY", color = if (connected) Green else GoldDark, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(if (connected) "Your radio link is active" else "Ready to connect your radio", color = Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(status, color = SoftText, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (!hasPermissions) permissionLauncher.launch(permissions)
                                else if (!bluetoothAdapter.isEnabled) bluetoothEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                else {
                                    status = "Waiting for another paired AK90 phone…"
                                    transport.startHost(
                                        onConnected = { runOnUiThread { connected = true; status = "Peer connected • Audio link ready" } },
                                        onDisconnected = { runOnUiThread { connected = false; transmitting = false; status = "Radio link disconnected" } }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold)
                        ) { Text("Start Radio", color = White, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                if (!hasPermissions) permissionLauncher.launch(permissions)
                                else {
                                    paired = safeBondedDevices()
                                    status = "Paired device list refreshed"
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(15.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = GoldDark)
                            Spacer(Modifier.width(5.dp))
                            Text("Refresh", color = GoldDark)
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("PAIRED DEVICES", color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.weight(1f))
                        Text("${paired.size} FOUND", color = SoftText, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = White, shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (paired.isEmpty()) {
                            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Bluetooth, null, tint = Gold, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.height(7.dp))
                                Text("No paired devices yet", color = Ink, fontWeight = FontWeight.SemiBold)
                                Text("Pair another Android phone in Settings → Bluetooth, then tap Refresh.", color = SoftText, style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            LazyColumn(Modifier.heightIn(max = 210.dp).padding(8.dp)) {
                                items(paired) { device ->
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(color = GoldPale, shape = CircleShape) {
                                            Icon(Icons.Default.Bluetooth, null, tint = GoldDark, modifier = Modifier.padding(9.dp))
                                        }
                                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                            Text(device.name ?: "Bluetooth device", color = Ink, fontWeight = FontWeight.SemiBold)
                                            Text(device.address, color = SoftText, style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(onClick = {
                                            status = "Connecting to ${device.name ?: "device"}…"
                                            transport.connect(device,
                                                onConnected = { runOnUiThread { connected = true; status = "Connected • ${device.name ?: "peer"}" } },
                                                onFailed = { msg -> runOnUiThread { status = msg } })
                                        }) { Text("CONNECT", color = GoldDark, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Text("CHOOSE YOUR RADIO MODE", color = SoftText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(9.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = !callMode,
                            onClick = { callMode = false; if (transmitting) { audio.stopTransmit(); transmitting = false } },
                            label = { Text("Push to Talk") },
                            leadingIcon = { Icon(Icons.Default.Mic, null) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = callMode,
                            onClick = { callMode = true },
                            label = { Text("Two-way Call") },
                            leadingIcon = { Icon(Icons.Default.HeadsetMic, null) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(15.dp))
                    Surface(
                        color = GoldPale,
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGold),
                        modifier = Modifier.size(188.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Button(
                                onClick = {
                                    if (!connected) { status = "Connect to a paired phone first"; return@Button }
                                    if (!hasPermissions) { permissionLauncher.launch(permissions); return@Button }
                                    try {
                                        if (!transmitting) {
                                            audio.startTransmit()
                                            transmitting = true
                                            status = if (callMode) "Two-way voice session active" else "You are transmitting"
                                        } else {
                                            audio.stopTransmit()
                                            transmitting = false
                                            status = "Microphone transmission stopped"
                                        }
                                    } catch (e: SecurityException) {
                                        transmitting = false
                                        status = "Microphone permission is required"
                                        permissionLauncher.launch(permissions)
                                    } catch (e: Exception) {
                                        transmitting = false
                                        status = "Audio could not start: ${e.message ?: "Please retry"}"
                                    }
                                },
                                modifier = Modifier.size(148.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = if (transmitting) Color(0xFFB85C50) else Gold)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(if (callMode) Icons.Default.HeadsetMic else Icons.Default.Mic, null, modifier = Modifier.size(38.dp))
                                    Text(if (transmitting) "STOP" else if (callMode) "CALL" else "TALK", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(if (transmitting) "MICROPHONE ACTIVE" else "Tap to start voice transmission", color = if (transmitting) GoldDark else SoftText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(18.dp))

                    Surface(
                        color = White, shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null, tint = Green)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Permissions & device status", color = Ink, fontWeight = FontWeight.SemiBold)
                                Text(if (hasPermissions) "Microphone and Bluetooth ready • Notifications are optional" else "Microphone or Bluetooth permission is missing", color = SoftText, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { permissionLauncher.launch(permissions) }) { Text("REVIEW", color = GoldDark) }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Surface(color = White, shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, BorderGold), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SystemUpdate, null, tint = GoldDark)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("App updates", color = Ink, fontWeight = FontWeight.SemiBold)
                                Text(updateMessage, color = SoftText, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = {
                                updateMessage = "Checking GitHub releases…"
                                checkForUpdates { version, url ->
                                    runOnUiThread {
                                        if (version != null && url != null) {
                                            updateMessage = "Version $version is available"
                                            updateUrl = url
                                            showUpdate = true
                                            postUpdateNotification(version, url)
                                        } else updateMessage = "You are using the latest available version"
                                    }
                                }
                            }) { Text("CHECK", color = GoldDark, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("AK90 RADIO  •  PRIVATE VOICE, SIMPLE CONNECTION", color = SoftText, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (showUpdate && updateUrl != null) {
                AlertDialog(
                    onDismissRequest = { showUpdate = false },
                    title = { Text("Update available", color = Ink) },
                    text = { Text("$updateMessage\nOpen the official AK90 Radio release page to download and install the update?", color = SoftText) },
                    confirmButton = {
                        TextButton(onClick = {
                            showUpdate = false
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateUrl)))
                        }) { Text("VIEW UPDATE", color = GoldDark, fontWeight = FontWeight.Bold) }
                    },
                    dismissButton = { TextButton(onClick = { showUpdate = false }) { Text("LATER", color = SoftText) } },
                    containerColor = White
                )
            }
        }
    }

    private fun checkForUpdates(callback: (String?, String?) -> Unit) {
        Thread {
            var version: String? = null
            var page: String? = null
            try {
                val connection = (URL("https://api.github.com/repos/Hunter09090/AK90-Radio/releases/latest").openConnection() as HttpURLConnection)
                connection.connectTimeout = 7000
                connection.readTimeout = 7000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "AK90-Radio-Android")
                if (connection.responseCode == 200) {
                    val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    val tag = json.optString("tag_name", "").removePrefix("v")
                    page = json.optString("html_url").takeIf { it.isNotBlank() }
                    if (isNewerVersion(tag, BuildConfig.VERSION_NAME)) version = tag else page = null
                }
                connection.disconnect()
            } catch (_: Exception) { }
            callback(version, page)
        }.start()
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        fun parts(value: String) = value.split(".").map { it.toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("ak90_updates", "AK90 Radio updates", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "Notifications about new AK90 Radio versions"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun postUpdateNotification(version: String, url: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            android.app.Notification.Builder(this, "ak90_updates")
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(this)
        }.setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("AK90 Radio update available")
            .setContentText("Version $version is ready to view")
            .setAutoCancel(true)
            .setContentIntent(android.app.PendingIntent.getActivity(
                this, 90, Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
            )).build()
        getSystemService(NotificationManager::class.java).notify(90, notification)
    }

    private fun safeBondedDevices(): List<BluetoothDevice> = try {
        bluetoothAdapter.bondedDevices?.toList()?.sortedBy { it.name ?: it.address } ?: emptyList()
    } catch (_: SecurityException) { emptyList() }

    override fun onDestroy() {
        audio.release()
        transport.close()
        super.onDestroy()
    }
}
