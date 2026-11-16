package com.orbit.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun rememberNow(stepMillis: Long = 1000): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(stepMillis)
        }
    }
    return now
}


private val noteDateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
private val taskDueFmt = SimpleDateFormat("MMM d", Locale.getDefault())

@Composable
fun LogoMark(mark: Modifier = Modifier.size(22.dp)) {
    val scheme = MaterialTheme.colorScheme
    Canvas(mark) {
        drawCircle(scheme.primary, radius = size.minDimension / 4.4f)
        // tilted orbit ring
        drawArc(
            color = scheme.onSurface.copy(alpha = 0.85f),
            startAngle = 200f, sweepAngle = 180f, useCenter = false,
            style = Stroke(width = 3f),
        )
    }
}

/* ── Home ───────────────────────────────────────────────────────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    val settings = Orbit.settings.value
    val weather = Orbit.weather.value
    val zone = remember(settings.cityTz) { java.util.TimeZone.getTimeZone(settings.cityTz) }
    val timeFmtUi = remember(settings.use24Hour, zone) {
        SimpleDateFormat(if (settings.use24Hour) "HH:mm:ss" else "h:mm:ss a", Locale.getDefault()).apply { timeZone = zone }
    }
    val dayFmtUi = remember(zone) {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).apply { timeZone = zone }
    }
    var cityQuery by remember { mutableStateOf("") }
    var cityHits by remember { mutableStateOf<List<CityInfo>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(settings.cityLat, settings.cityLon) {
        // refresh forecast on entry / city change
        val snap = kotlinx.coroutines.withContext(Dispatchers.IO) { WeatherClient.fetch(settings) }
        if (snap != null) {
            Orbit.weather.value = WeatherState(loading = false, snapshot = snap)
            Orbit.persistWeather(snap)
        } else if (weather.snapshot == null) {
            Orbit.weather.value = weather.copy(loading = false, error = true)
        }
    }

    ScreenScroll {
        // masthead
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LogoMark()
            Spacer(Modifier.width(8.dp))
            Text(
                "ORBIT",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings and themes")
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            dayFmtUi.format(Date(now)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            timeFmtUi.format(Date(now)),
            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
        )

        Spacer(Modifier.height(16.dp))

        // weather card
        OrbitCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(settings.cityName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    if (weather.loading && weather.snapshot == null) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = {
                            scope.launch {
                                Orbit.weather.value = weather.copy(loading = true, error = false)
                                val snap = kotlinx.coroutines.withContext(Dispatchers.IO) { WeatherClient.fetch(settings) }
                                Orbit.weather.value = if (snap != null) {
                                    Orbit.persistWeather(snap)
                                    WeatherState(loading = false, snapshot = snap)
                                } else weather.copy(loading = false, error = true)
                            }
                        }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh weather", modifier = Modifier.size(18.dp)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = cityQuery,
                    onValueChange = { q ->
                        cityQuery = q
                        if (q.trim().length >= 2 && !searching) {
                            searching = true
                            scope.launch {
                                val online = kotlinx.coroutines.withContext(Dispatchers.IO) { WeatherClient.geocode(q) }
                                cityHits = (RegionCities.search(q) + online).distinctBy { it.display }.take(8)
                                searching = false
                            }
                        }
                        if (q.trim().isEmpty()) cityHits = emptyList()
                    },
                    label = { Text("Change city") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { Icon(Icons.Filled.Search, null) },
                )
                cityHits.forEach { hit ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            Orbit.settings.value = settings.copy(cityName = hit.display, cityLat = hit.latitude, cityLon = hit.longitude, cityTz = hit.timezone)
                            Orbit.persistSettings()
                            cityQuery = ""
                            cityHits = emptyList()
                        }.padding(vertical = 8.dp, horizontal = 4.dp)
                    ) { Text(hit.display, color = MaterialTheme.colorScheme.primary) }
                }
                Spacer(Modifier.height(14.dp))
                val snap = weather.snapshot
                when {
                    snap != null -> Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${snap.tempC}°",
                                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(Modifier.width(18.dp))
                            Column(Modifier.padding(bottom = 6.dp)) {
                                Text(WMO[snap.code] ?: "Current conditions", color = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "High ${snap.highC}°, low ${snap.lowC}°",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "Wind ${snap.windKph} km/h",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    weather.error -> Column {
                        Text("Could not reach the forecast.", color = MaterialTheme.colorScheme.onSurface)
                        Text("Showing the last cached value when available; check your connection.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // today's progress
        OrbitCard {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                RingProgress(
                    progress = if (Orbit.ringTotal() == 0) 0f else Orbit.ringDone().toFloat() / Orbit.ringTotal(),
                )
                Spacer(Modifier.width(18.dp))
                Column {
                    Text("Today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val total = Orbit.ringTotal()
                    val done = Orbit.ringDone()
                    Text(
                        if (total == 0) "Clear skies" else "$done of $total done",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        if (total == 0) "Nothing due today" else "Tasks due or finished today",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // up next
        val upNext = Orbit.tasks.filter { !it.done && it.due != null }.sortedBy { it.due }.take(2)
        OrbitCard {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Up next", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                if (upNext.isEmpty()) {
                    Text("No deadlines on the horizon.", color = MaterialTheme.colorScheme.onSurface)
                } else {
                    upNext.forEach { t ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (t.priority == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                                val due = t.due!!
                                val overdue = due < todayAtMidnight()
                                Text(
                                    when {
                                        overdue -> "Overdue, ${taskDueFmt.format(Date(due))}"
                                        isSameDay(due, System.currentTimeMillis()) -> "Due today"
                                        else -> "Due ${taskDueFmt.format(Date(due))}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ── Tasks ──────────────────────────────────────────────────────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen() {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(2) }
    var dueDate by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dueDate = datePickerState.selectedDateMillis?.let { millis ->
                        Calendar.getInstance().apply {
                            timeInMillis = millis
                            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                        }.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState, showModeToggle = false)
        }
    }

    ScreenScroll {
        Text("Tasks", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(14.dp))

        // capture — full-width field with the add action inside its trailing slot
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = { Text("Capture something") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                FilledIconButton(onClick = {
                    val t = title.trim()
                    if (t.isEmpty()) return@FilledIconButton
                    Orbit.addTask(t, priority, dueDate)
                    val added = Orbit.tasks.first()
                    scheduleReminder(context, added)
                    title = ""; dueDate = null
                }) { Icon(Icons.Filled.Add, contentDescription = "Add task") }
            },
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(1 to "Now", 2 to "Soon", 3 to "Later").forEach { (p, label) ->
                FilterChip(
                    selected = priority == p,
                    onClick = { priority = p },
                    label = { Text(label) },
                )
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showDatePicker = true }) {
                Icon(Icons.Filled.DateRange, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(dueDate?.let { taskDueFmt.format(Date(it)) } ?: "Date")
            }
        }
        Spacer(Modifier.height(10.dp))

        if (Orbit.tasks.isEmpty()) {
            Text("Nothing here yet. Capture the first thing on your mind.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Orbit.tasks.sortedWith(compareBy({ it.done }, { it.due ?: Long.MAX_VALUE }, { it.priority })).forEach { t ->
            OrbitCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            Orbit.toggleTask(t.id)
                            if (Orbit.tasks.first { it.id == t.id }.done) cancelReminder(context, t.id)
                            else Orbit.tasks.first { it.id == t.id }.let { scheduleReminder(context, it) }
                        },
                        modifier = Modifier.semantics { contentDescription = if (t.done) "Mark not done" else "Mark done" },
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .then(if (t.done) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier.border(1.6.dp, MaterialTheme.colorScheme.outline, CircleShape)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (t.done) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            t.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (t.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (t.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(if (t.priority == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant).align(Alignment.CenterVertically))
                            Spacer(Modifier.width(6.dp))
                            Text("P${t.priority}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            t.due?.let {
                                Spacer(Modifier.width(10.dp))
                                Text("due ${taskDueFmt.format(Date(it))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    IconButton(onClick = {
                        cancelReminder(context, t.id)
                        Orbit.deleteTask(t.id)
                    }) { Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

/* ── Focus ──────────────────────────────────────────────────────────── */

@Composable
fun FocusScreen() {
    val context = LocalContext.current
    val settings = Orbit.settings.value
    // single source of truth: FocusTimer (service keeps running in background)
    val phase = FocusTimer.phase.value
    val running = FocusTimer.running.value
    val endsAt = FocusTimer.endsAt.value
    val pausedRemaining = FocusTimer.pausedRemaining.value
    val phaseLen = when (phase) {
        "focus" -> settings.focusMinutes
        "short" -> settings.shortBreakMinutes
        else -> settings.longBreakMinutes
    } * 60
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (FocusTimer.running.value) {
            tick = System.currentTimeMillis()
            delay(500)
        }
    }
    val remaining = when {
        running -> {
            // reading tick makes the clock recompose every second
            tick
            remainingSecFrom(endsAt)
        }
        pausedRemaining > 0 -> pausedRemaining
        else -> phaseLen
    }.coerceAtMost(phaseLen)

    val ringTrack = MaterialTheme.colorScheme.outline
    val ringAccent = MaterialTheme.colorScheme.primary
    val phaseLabel = when (phase) {
        "focus" -> "focus"
        "short" -> "short break"
        else -> "long break"
    }

    ScreenScroll {
        Text("Focus", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(4.dp))
        Text("One thing. A bell when the block ends.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        // phase modes
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("focus" to "Focus", "short" to "Short break", "long" to "Long break").forEach { (id, label) ->
                FilterChip(
                    selected = phase == id,
                    onClick = {
                        stopTimerService(context)
                        FocusTimer.phase.value = id
                        FocusTimer.endsAt.value = 0L
                        FocusTimer.pausedRemaining.value = 0
                    },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(240.dp)) {
                val stroke = 10.dp.toPx()
                drawArc(
                    color = ringTrack,
                    startAngle = -90f, sweepAngle = 360f, useCenter = false,
                    style = Stroke(width = stroke),
                )
                drawArc(
                    color = ringAccent,
                    startAngle = -90f, sweepAngle = 360f * (remaining.toFloat() / phaseLen), useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val mm = remaining / 60
                val ss = remaining % 60
                Text(
                    String.format(Locale.getDefault(), "%02d:%02d", mm, ss),
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(phaseLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            OutlinedIconButton(onClick = {
                stopTimerService(context)
                FocusTimer.pausedRemaining.value = 0
            }) { Icon(Icons.Filled.Refresh, "Reset") }
            Spacer(Modifier.width(18.dp))
            FilledIconButton(
                onClick = {
                    if (running) {
                        pauseTimerService(context)
                    } else {
                        val toStart = if (pausedRemaining > 0) pausedRemaining else phaseLen
                        startTimerService(context, phase, toStart)
                    }
                },
                modifier = Modifier.size(64.dp),
            ) {
                if (running) PauseGlyph(Modifier.size(22.dp), MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.Filled.PlayArrow, "Start", modifier = Modifier.size(30.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        // interval configuration
        OrbitCard {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Intervals", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                listOf(
                    listOf("focus", "Focus", settings.focusMinutes.toString(), "5", "90", "5"),
                    listOf("short", "Short break", settings.shortBreakMinutes.toString(), "1", "30", "1"),
                    listOf("long", "Long break", settings.longBreakMinutes.toString(), "5", "60", "5"),
                ).forEach { spec ->
                    val id = spec[0]
                    val label = spec[1]
                    val current = spec[2].toInt()
                    val min = spec[3].toInt()
                    val max = spec[4].toInt()
                    val step = spec[5].toInt()
                    fun setMinutes(v: Int) {
                        val clamped = v.coerceIn(min, max)
                        Orbit.settings.value = when (id) {
                            "focus" -> settings.copy(focusMinutes = clamped)
                            "short" -> settings.copy(shortBreakMinutes = clamped)
                            else -> settings.copy(longBreakMinutes = clamped)
                        }
                        Orbit.persistSettings()
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        IconButton(onClick = { setMinutes(current - step) }) { MinusGlyph(Modifier.size(18.dp), MaterialTheme.colorScheme.onSurface) }
                        Text("$current min", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { setMinutes(current + step) }) { Icon(Icons.Filled.Add, "Increase $label") }
                    }
                }
                Text("Long break every ${settings.longBreakEvery} focus sessions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "Sessions this week: ${Orbit.sessions.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "A quiet room, one thing, a bell when the block ends. Notifications must be allowed for the bell to ring.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PauseGlyph(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val barW = size.width * 0.26f
        val gap = size.width * 0.22f
        val top = size.height * 0.18f
        val barH = size.height * 0.64f
        val corner = androidx.compose.ui.geometry.CornerRadius(3f, 3f)
        drawRoundRect(
            color = tint,
            topLeft = androidx.compose.ui.geometry.Offset(size.width / 2 - gap / 2 - barW, top),
            size = androidx.compose.ui.geometry.Size(barW, barH),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = tint,
            topLeft = androidx.compose.ui.geometry.Offset(size.width / 2 + gap / 2, top),
            size = androidx.compose.ui.geometry.Size(barW, barH),
            cornerRadius = corner,
        )
    }
}

@Composable
private fun MinusGlyph(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(size.width * 0.16f, size.height / 2f),
            end = androidx.compose.ui.geometry.Offset(size.width * 0.84f, size.height / 2f),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round,
        )
    }
}

/* ── Vault ──────────────────────────────────────────────────────────── */

@Composable
fun VaultScreen() {
    var query by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }

    val filtered = Orbit.notes.filter {
        val q = query.trim().lowercase(Locale.getDefault())
        q.isEmpty() || it.title.lowercase(Locale.getDefault()).contains(q) || it.body.lowercase(Locale.getDefault()).contains(q)
    }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })

    ScreenScroll {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Vault", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.weight(1f))
            FilledIconButton(onClick = { showNew = true }) { Icon(Icons.Filled.Add, "New note") }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search notes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Filled.Search, null) },
        )
        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Text("No notes match. The vault holds what you write down.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        filtered.forEach { n ->
            OrbitCard(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { editingId = n.id }) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (n.pinned) Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            n.title.ifBlank { "Untitled" },
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(noteDateFmt.format(Date(n.updatedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (n.body.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(n.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showNew) {
        NoteEditorDialog(
            initialTitle = "", initialBody = "",
            onDismiss = { showNew = false },
            onSave = { t, b ->
                if (t.isNotBlank() || b.isNotBlank()) Orbit.addNote(t.ifBlank { "Untitled" }, b)
                showNew = false
            },
        )
    }

    editingId?.let { id ->
        val note = Orbit.notes.find { it.id == id }
        if (note != null) {
            NoteEditorDialog(
                initialTitle = note.title, initialBody = note.body, initialPinned = note.pinned,
                onDismiss = { editingId = null },
                onDelete = { Orbit.deleteNote(id); editingId = null },
                onSave = { t, b -> Orbit.updateNote(id, t, b); editingId = null },
                onPin = { pinned -> Orbit.updateNote(id, note.title, note.body, pinned = pinned) },
            )
        } else editingId = null
    }
}

@Composable
private fun NoteEditorDialog(
    initialTitle: String,
    initialBody: String,
    initialPinned: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onPin: ((Boolean) -> Unit)? = null,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var body by remember { mutableStateOf(initialBody) }
    var pinned by remember { mutableStateOf(initialPinned) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Note") },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, placeholder = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = body, onValueChange = { body = it }, placeholder = { Text("Write it down…") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onPin != null) {
                        IconButton(onClick = { pinned = !pinned; onPin(pinned) }) {
                            Icon(Icons.Filled.Star, contentDescription = "Pin note", tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (onDelete != null) {
                        if (confirmDelete) {
                            TextButton(onClick = onDelete) { Text("Delete forever?", color = MaterialTheme.colorScheme.error) }
                        } else {
                            TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, body) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/* ── Stats ──────────────────────────────────────────────────────────── */

@Composable
fun StatsScreen() {
    val accent = MaterialTheme.colorScheme.primary
    val now = rememberNow(60_000)
    val days = (6 downTo 0).map { offset ->
        val cal = Calendar.getInstance()
        cal.timeInMillis = now - offset * 86_400_000L
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        val end = start + 86_400_000L
        val done = Orbit.tasks.count { it.completedAt != null && it.completedAt!! in start until end }
        val focus = Orbit.sessions.filter { it.at in start until end }.sumOf { it.minutes }
        Triple(cal, done, focus)
    }
    val maxDone = (days.maxOf { it.second }).coerceAtLeast(1)
    val totalDone = days.sumOf { it.second }
    val totalFocus = days.sumOf { it.third }

    ScreenScroll {
        Text("Analytics", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OrbitCard(Modifier.weight(1f)) {
                Column(Modifier.padding(18.dp)) {
                    Text("Done this week", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$totalDone", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold))
                }
            }
            OrbitCard(Modifier.weight(1f)) {
                Column(Modifier.padding(18.dp)) {
                    Text("Focus minutes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$totalFocus", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        OrbitCard {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Tasks completed per day", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Canvas(Modifier.fillMaxWidth().height(160.dp)) {
                    val barW = size.width / days.size * 0.55f
                    days.forEachIndexed { i, (cal, done, _) ->
                        val x = (i + 0.225f) * (size.width / days.size)
                        val h = (done.toFloat() / maxDone) * (size.height - 24f)
                        val top = size.height - 16f - h
                        val accentColor = accent
                        val barColor = if (i == days.lastIndex) accentColor else accentColor.copy(alpha = 0.45f)
                        drawRoundRect(
                            color = barColor,
                            topLeft = androidx.compose.ui.geometry.Offset(x, top),
                            size = androidx.compose.ui.geometry.Size(barW, h.coerceAtLeast(2f)),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f),
                        )
                        drawContext.canvas.nativeCanvas.apply {
                            val p = android.graphics.Paint().apply {
                                color = 0xFFA5A29A.toInt()
                                textSize = 26f
                                textAlign = android.graphics.Paint.Align.CENTER
                                isAntiAlias = true
                            }
                            drawText(
                                (cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault()) ?: "").take(1),
                                x + barW / 2,
                                size.height - 2f,
                                p,
                            )
                        }
                    }
                }
            }
        }
    }
}


