package com.orbit.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.UUID

/* ── models ─────────────────────────────────────────────────────────── */

@Serializable
data class Task(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val priority: Int = 2, // 1 now, 2 soon, 3 later
    val due: Long? = null, // epoch millis, day precision (local midnight)
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
)

@Serializable
data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String = "",
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class FocusSession(val id: String = UUID.randomUUID().toString(), val at: Long, val minutes: Int)

@Serializable
data class OrbitSettings(
    val theme: String = "coal",
    val cityName: String = "Lisbon",
    val cityLat: Double = 38.7223,
    val cityLon: Double = -9.1393,
    val cityTz: String = "Europe/Lisbon",
    val use24Hour: Boolean = true,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val longBreakEvery: Int = 4,
)

@Serializable
data class WeatherSnapshot(
    val city: String,
    val fetchedAt: Long,
    val tempC: Int,
    val code: Int,
    val windKph: Int,
    val highC: Int,
    val lowC: Int,
)

data class WeatherState(
    val loading: Boolean = true,
    val snapshot: WeatherSnapshot? = null,
    val error: Boolean = false,
)

val WMO: Map<Int, String> = mapOf(
    0 to "Clear sky", 1 to "Mostly clear", 2 to "Partly cloudy", 3 to "Overcast",
    45 to "Fog", 48 to "Rime fog",
    51 to "Light drizzle", 53 to "Drizzle", 55 to "Heavy drizzle",
    61 to "Light rain", 63 to "Rain", 65 to "Heavy rain",
    71 to "Light snow", 73 to "Snow", 75 to "Heavy snow", 77 to "Snow grains",
    80 to "Light showers", 81 to "Showers", 82 to "Violent showers",
    95 to "Thunderstorm", 96 to "Storm with hail", 99 to "Storm with hail",
)

/* ── store: prefs + JSON, single source of truth ───────────────────── */

object Orbit {
    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val tasks = mutableStateListOf<Task>()
    val notes = mutableStateListOf<Note>()
    val sessions = mutableStateListOf<FocusSession>()
    var settings = mutableStateOf(OrbitSettings())
    var weather = mutableStateOf(WeatherState())

    fun init(context: Context) {
        prefs = context.getSharedPreferences("orbit", Context.MODE_PRIVATE)
        tasks.clear(); tasks.addAll(decode("tasks") { s -> json.decodeFromString<List<Task>>(s) }.orEmpty())
        notes.clear(); notes.addAll(decode("notes") { s -> json.decodeFromString<List<Note>>(s) }.orEmpty())
        sessions.clear(); sessions.addAll(decode("sessions") { s -> json.decodeFromString<List<FocusSession>>(s) }.orEmpty())
        val loadedSettings = prefs.getString("settings", null)?.let { runCatching { json.decodeFromString<OrbitSettings>(it) }.getOrNull() }
        if (loadedSettings == null) {
            settings.value = OrbitSettings()
            persistSettings()
        } else {
            settings.value = loadedSettings
        }
        if (tasks.isEmpty() && notes.isEmpty()) seed()
        // prime weather from cache so reopening works offline
        prefs.getString("weather", null)?.let { raw ->
            runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()?.let { weather.value = WeatherState(loading = false, snapshot = it) }
        }
    }

    private fun <T> decode(key: String, block: (String) -> T): T? =
        prefs.getString(key, null)?.let { runCatching { block(it) }.getOrNull() }

    fun persist() {
        prefs.edit()
            .putString("tasks", json.encodeToString(tasks.toList()))
            .putString("notes", json.encodeToString(notes.toList()))
            .putString("sessions", json.encodeToString(sessions.toList()))
            .apply()
    }

    fun persistSettings() {
        prefs.edit().putString("settings", json.encodeToString(settings.value)).apply()
    }

    fun persistWeather(w: WeatherSnapshot) {
        prefs.edit().putString("weather", json.encodeToString(w)).apply()
    }

    fun addTask(title: String, priority: Int, due: Long?) {
        tasks.add(0, Task(title = title.trim(), priority = priority, due = due))
        persist()
    }

    fun toggleTask(id: String) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = tasks[i]
        tasks[i] = t.copy(done = !t.done, completedAt = if (!t.done) System.currentTimeMillis() else null)
        persist()
    }

    fun deleteTask(id: String) {
        tasks.removeAll { it.id == id }
        persist()
    }

    fun addNote(title: String, body: String): String {
        val n = Note(title = title, body = body)
        notes.add(0, n)
        persist()
        return n.id
    }

    fun updateNote(id: String, title: String, body: String, pinned: Boolean? = null) {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return
        val n = notes[i]
        notes[i] = n.copy(title = title, body = body, pinned = pinned ?: n.pinned, updatedAt = System.currentTimeMillis())
        persist()
    }

    fun deleteNote(id: String) {
        notes.removeAll { it.id == id }
        persist()
    }

    fun logSession(minutes: Int) {
        sessions.add(0, FocusSession(at = System.currentTimeMillis(), minutes = minutes))
        persist()
    }

    private fun seed() {
        val now = System.currentTimeMillis()
        tasks.addAll(listOf(
            Task(title = "Review the ORBIT launch brief", priority = 1, due = todayAtMidnight()),
            Task(title = "Plan this week's three outcomes", priority = 2, due = todayAtMidnight()),
            Task(title = "Morning pages", priority = 3, due = todayAtMidnight(), done = true, completedAt = now - 2 * 3_600_000),
            Task(title = "Read, a chapter a day", priority = 3),
        ))
        notes.addAll(listOf(
            Note(title = "ORBIT design principles", body = "One accent per theme. Density is the design. Motion is state, not decoration.", tags = listOf("orbit"), pinned = true),
            Note(title = "Sunday review", body = "20 minutes. Clear inbox, check last week's analytics, pick the three outcomes for the week.", tags = listOf("rituals")),
        ))
        persist()
    }

    fun ringTotal(): Int =
        tasks.count { (it.due != null && isSameDay(it.due!!, System.currentTimeMillis())) || (it.completedAt != null && isSameDay(it.completedAt!!, System.currentTimeMillis())) }

    fun ringDone(): Int =
        tasks.count { it.done && ((it.due != null && isSameDay(it.due!!, System.currentTimeMillis())) || (it.completedAt != null && isSameDay(it.completedAt!!, System.currentTimeMillis()))) }
}

fun todayAtMidnight(): Long {
    val c = Calendar.getInstance()
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

fun isSameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

/* ── weather: Open-Meteo, no key, cached ────────────────────────────── */

object WeatherClient {
    fun fetch(s: OrbitSettings): WeatherSnapshot? {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${s.cityLat}&longitude=${s.cityLon}" +
            "&current=temperature_2m,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto"
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 10_000; requestMethod = "GET"
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = org.json.JSONObject(body)
            val cur = o.getJSONObject("current")
            val daily = o.getJSONObject("daily")
            WeatherSnapshot(
                city = s.cityName,
                fetchedAt = System.currentTimeMillis(),
                tempC = cur.getDouble("temperature_2m").toInt(),
                code = cur.getInt("weather_code"),
                windKph = cur.getDouble("wind_speed_10m").toInt(),
                highC = daily.getJSONArray("temperature_2m_max").getDouble(0).toInt(),
                lowC = daily.getJSONArray("temperature_2m_min").getDouble(0).toInt(),
            )
        }.getOrNull()
    }

    fun geocode(query: String): List<CityInfo> {
        if (query.trim().length < 2) return emptyList()
        return runCatching {
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}&count=6&language=en&format=json"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 8_000; readTimeout = 8_000 }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val results = org.json.JSONObject(body).optJSONArray("results") ?: JSONArray()
            buildList {
                for (i in 0 until results.length()) {
                    val r = results.getJSONObject(i)
                    val name = r.getString("name")
                    val country = r.optString("country")
                    add(
                        CityInfo(
                            name = name,
                            country = country,
                            latitude = r.getDouble("latitude"),
                            longitude = r.getDouble("longitude"),
                            timezone = r.optString("timezone").takeIf { it.isNotEmpty() && it != "null" } ?: "UTC",
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
