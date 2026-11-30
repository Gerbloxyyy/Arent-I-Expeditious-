package com.example.expeditious

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    val tabs = listOf("✉️" to "Postcards", "🏛️" to "Museum", "⏳" to "Capsules")
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                Column(
                    Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text("Aren’t I Expeditious?", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Postcards, exhibits and letters to your future self.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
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
}
