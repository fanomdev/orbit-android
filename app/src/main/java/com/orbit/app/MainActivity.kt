package com.orbit.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* notifications on/off; app still works */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Orbit.init(this)
        ensureChannels(this)
        rescheduleAllReminders(this)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            OrbitTheme(Orbit.settings.value.theme) {
                OrbitApp()
            }
        }
    }
}

@Composable
private fun OrbitApp() {
    var tab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("Home") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text("Tasks") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { FocusGlyph() },
                    label = { Text("Focus") },
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.Email, contentDescription = null) },
                    label = { Text("Vault") },
                )
                NavigationBarItem(
                    selected = tab == 4, onClick = { tab = 4 },
                    icon = { StatsGlyph() },
                    label = { Text("Stats") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> HomeScreen(onOpenSettings = { showSettings = true })
                1 -> TasksScreen()
                2 -> FocusScreen()
                3 -> VaultScreen()
                4 -> StatsScreen()
            }
        }
    }

    if (showSettings) {
        SettingsDialog(onDismiss = { showSettings = false })
    }
}

private val glyphStroke = Stroke(width = 2.6f, cap = StrokeCap.Round)

@Composable
private fun FocusGlyph() {
    val c = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        drawCircle(c, radius = size.minDimension / 2, style = glyphStroke)
        drawCircle(c, radius = 2.4f)
    }
}

@Composable
private fun StatsGlyph() {
    val c = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val w = size.width / 5
        val left = 0f
        drawLine(c, androidx.compose.ui.geometry.Offset(left, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), strokeWidth = 2.2f, cap = StrokeCap.Round)
        listOf(0.55f to 0, 0.9f to 1, 0.35f to 2, 0.7f to 3).let { bars ->
            bars.forEach { (h, i) ->
                val x = left + w + i * w * 1.05f
                drawLine(c, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x, size.height * (1f - h)), strokeWidth = 3.2f, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<CityInfo>>(emptyList()) }
    val settings = Orbit.settings.value

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Theme", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                listOf(
                    "coal" to "Coal, brass on charcoal",
                    "evergreen" to "Evergreen, sage on deep green",
                    "porcelain" to "Porcelain, deep brass on paper",
                ).forEach { (id, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                Orbit.settings.value = settings.copy(theme = id)
                                Orbit.persistSettings()
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.theme == id, onClick = {
                            Orbit.settings.value = settings.copy(theme = id)
                            Orbit.persistSettings()
                        })
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Clock format", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Clock and date follow your selected city's time zone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                listOf(
                    "24-hour" to true,
                    "12-hour" to false,
                ).forEach { (label, value) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                Orbit.settings.value = settings.copy(use24Hour = value)
                                Orbit.persistSettings()
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.use24Hour == value, onClick = {
                            Orbit.settings.value = settings.copy(use24Hour = value)
                            Orbit.persistSettings()
                        })
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("City for weather", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = query,
                    onValueChange = { q ->
                        query = q
                        if (q.trim().length >= 2) {
                            scope.launch {
                                val online = withContext(Dispatchers.IO) { WeatherClient.geocode(q) }
                                hits = (RegionCities.search(q) + online).distinctBy { it.display }.take(8)
                            }
                        } else hits = emptyList()
                    },
                    placeholder = { Text("Search a city") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
                hits.forEach { hit ->
                    Text(
                        hit.display,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                Orbit.settings.value = settings.copy(cityName = hit.display, cityLat = hit.latitude, cityLon = hit.longitude, cityTz = hit.timezone)
                                Orbit.persistSettings()
                                query = ""
                                hits = emptyList()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
                TextButton(onClick = {
                    postReminder(context, "This is what an Orbit reminder looks like.")
                }) { Text("Send a test notification") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
