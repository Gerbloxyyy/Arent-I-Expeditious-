package com.example.expeditious

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFFD62839), onPrimary = Color.White,
    secondary = Color(0xFF2A5DB0), onSecondary = Color.White,
    background = Color(0xFFE9EEF2), onBackground = Color(0xFF14213D),
    surface = Color.White, onSurface = Color(0xFF14213D),
    surfaceVariant = Color(0xFFDDE5EE), onSurfaceVariant = Color(0xFF5D6B82),
    outline = Color(0xFFCFD8E3)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFF5A68), onPrimary = Color(0xFF10151C),
    secondary = Color(0xFF6AA0FF), onSecondary = Color(0xFF10151C),
    background = Color(0xFF10151C), onBackground = Color(0xFFE8EDF3),
    surface = Color(0xFF1A222D), onSurface = Color(0xFFE8EDF3),
    surfaceVariant = Color(0xFF243040), onSurfaceVariant = Color(0xFF9AA8BD),
    outline = Color(0xFF2C3746)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val state = AppState(Store(applicationContext))
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) { App(state) }
        }
    }
}

@Composable
fun App(s: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showBackup by remember { mutableStateOf(false) }
    val tabs = listOf("✉️" to "Postcards", "🏛️" to "Museum", "⏳" to "Capsules")
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                Row(
                    Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Aren’t I Expeditious?", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            "Postcards, exhibits and letters to your future self.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = { showBackup = true }) { Text("Backup") }
                }
                AirmailStripe()
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon, fontSize = 22.sp) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> PostcardsScreen(s)
                1 -> MuseumScreen(s)
                else -> CapsulesScreen(s)
            }
        }
    }
    if (showBackup) BackupDialog(s) { showBackup = false }
}

@Composable
fun BackupDialog(s: AppState, onClose: () -> Unit) {
    var msg by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Uri?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        if (u != null) msg = if (s.store.exportTo(u)) "Backup saved." else "Backup failed."
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) pending = u
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Export saves every postcard, exhibit and capsule into one zip file. Restore replaces what’s on this phone with a backup.")
                if (msg.isNotEmpty()) Text(msg, fontWeight = FontWeight.Bold)
                Button(onClick = { export.launch("expeditious-backup.zip") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Export backup")
                }
                OutlinedButton(
                    onClick = { restore.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Restore from backup") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } }
    )
    pending?.let { u ->
        ConfirmDelete(
            "Replace everything on this phone with this backup?",
            onYes = {
                msg = if (s.restore(u)) "Restored." else "That file isn’t a valid backup."
                pending = null
            },
            onNo = { pending = null },
            yesLabel = "Restore"
        )
    }
}
