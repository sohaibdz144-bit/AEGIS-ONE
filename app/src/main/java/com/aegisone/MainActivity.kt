package com.aegisone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import java.text.DateFormat
import java.util.Date

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151E32)
private val Cyan = Color(0xFF50D8E8)

class MainActivity : ComponentActivity() {
    private var locationResult by mutableStateOf("لم يتم طلب الموقع بعد")
    private var mapsLink by mutableStateOf<String?>(null)
    private var statusMessage by mutableStateOf("الحماية المحلية جاهزة")
    private var batteryText by mutableStateOf("جارٍ قراءة البطارية")
    private val eventLines = mutableStateListOf<String>()
    private var alarmActive by mutableStateOf(false)
    private var toneGenerator: ToneGenerator? = null

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            readLastKnownLocation()
        } else {
            statusMessage = "لم يتم منح إذن الموقع"
            addEvent("تم رفض إذن الموقع")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadEvents()
        updateBattery()
        addEvent("تم فتح التطبيق")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Ink, surface = Panel, primary = Cyan,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Dashboard(
                    location = locationResult,
                    status = statusMessage,
                    battery = batteryText,
                    events = eventLines.toList(),
                    alarmActive = alarmActive,
                    onLocate = { requestLocation() },
                    onAlarmToggle = { toggleAlarm() },
                    onClearEvents = { clearEvents() },
                    onShareLocation = { shareLocation() },
                    onShareEvents = { shareEvents() },
                    onRefreshBattery = { updateBattery() }
                )
            }
        }
    }

    private fun updateBattery() {
        val battery = getSystemService(BATTERY_SERVICE) as BatteryManager
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        batteryText = if (level in 0..100) "$level%" else "غير متاح"
        addEvent("تم تحديث حالة البطارية")
    }

    private fun addEvent(message: String) {
        val stamp = DateFormat.getDateTimeInstance().format(Date())
        eventLines.add(0, "$stamp — $message")
        while (eventLines.size > 30) eventLines.removeAt(eventLines.lastIndex)
        saveEvents()
    }

    private fun loadEvents() {
        val raw = getSharedPreferences("aegis_local", Context.MODE_PRIVATE)
            .getString("events", "[]") ?: "[]"
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) eventLines.add(array.getString(i))
        }
    }

    private fun saveEvents() {
        val array = JSONArray()
        eventLines.forEach { array.put(it) }
        getSharedPreferences("aegis_local", Context.MODE_PRIVATE)
            .edit().putString("events", array.toString()).apply()
    }

    private fun shareLocation() {
        val link = mapsLink
        if (link.isNullOrBlank()) {
            statusMessage = "حدد الموقع أولاً قبل مشاركته"
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "موقعي الذي اخترت مشاركته عبر AEGIS ONE: $link")
        }
        startActivity(Intent.createChooser(send, "مشاركة الموقع"))
        addEvent("فتح قائمة مشاركة الموقع بطلب المستخدم")
    }

    private fun shareEvents() {
        val text = if (eventLines.isEmpty()) "لا توجد أحداث" else eventLines.joinToString("\n")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "AEGIS ONE - سجل الأحداث")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, "تصدير سجل الأحداث"))
        addEvent("تم فتح مشاركة سجل الأحداث")
    }

    private fun clearEvents() {
        eventLines.clear()
        saveEvents()
        addEvent("تم مسح سجل الأحداث بطلب المستخدم")
    }

    private fun toggleAlarm() {
        if (alarmActive) {
            stopAlarm()
            return
        }
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            alarmActive = toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE) == true
            statusMessage = if (alarmActive) "الإنذار الصوتي يعمل" else "تعذر تشغيل الإنذار"
            addEvent(if (alarmActive) "تم تشغيل الإنذار يدوياً" else "فشل تشغيل الإنذار")
        } catch (_: Exception) {
            alarmActive = false
            statusMessage = "تعذر تشغيل الإنذار على هذا الجهاز"
        }
    }

    private fun stopAlarm() {
        runCatching { toneGenerator?.stopTone(); toneGenerator?.release() }
        toneGenerator = null
        if (alarmActive) addEvent("تم إيقاف الإنذار")
        alarmActive = false
        statusMessage = "الإنذار متوقف"
    }

    override fun onPause() {
        if (alarmActive) stopAlarm()
        super.onPause()
    }

    override fun onDestroy() {
        runCatching { toneGenerator?.stopTone(); toneGenerator?.release() }
        toneGenerator = null
        super.onDestroy()
    }

    private fun requestLocation() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
            locationPermission.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
        } else readLastKnownLocation()
    }

    @Suppress("MissingPermission")
    private fun readLastKnownLocation() {
        try {
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val candidates = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            val best: Location? = candidates.maxByOrNull { it.time }
            if (best == null) {
                mapsLink = null
                locationResult = "لا يوجد موقع معروف حالياً. فعّل GPS وحاول مجدداً."
                statusMessage = "تعذر العثور على موقع محفوظ"
                addEvent("لم يتوفر موقع معروف")
            } else {
                mapsLink = "https://maps.google.com/?q=${best.latitude},${best.longitude}"
                locationResult = "خط العرض: %.5f\nخط الطول: %.5f\nآخر تحديث: %s".format(
                    best.latitude, best.longitude,
                    DateFormat.getDateTimeInstance().format(Date(best.time))
                )
                statusMessage = "تم جلب آخر موقع معروف بطلب منك"
                addEvent("تم طلب آخر موقع معروف")
            }
        } catch (_: SecurityException) {
            statusMessage = "إذن الموقع غير متاح"
            addEvent("تعذر الوصول إلى الموقع بسبب الصلاحيات")
        } catch (_: Exception) {
            statusMessage = "حدث خطأ أثناء قراءة الموقع"
            addEvent("حدث خطأ أثناء قراءة الموقع")
        }
    }
}

@Composable
private fun Dashboard(
    location: String,
    status: String,
    battery: String,
    events: List<String>,
    alarmActive: Boolean,
    onLocate: () -> Unit,
    onAlarmToggle: () -> Unit,
    onClearEvents: () -> Unit,
    onShareLocation: () -> Unit,
    onShareEvents: () -> Unit,
    onRefreshBattery: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("AEGIS ONE", style = MaterialTheme.typography.headlineLarge, color = Cyan)
        Text("مركز حماية الهاتف", color = Color.LightGray)

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("حالة النظام", style = MaterialTheme.typography.titleLarge)
                Text(status, color = Cyan)
                Text("البطارية: $battery", color = Color(0xFFB8C7D9))
                Text("الإصدار 0.4.0", color = Color.LightGray)
                OutlinedButton(onClick = onRefreshBattery) { Text("تحديث البطارية") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("العثور على الهاتف", style = MaterialTheme.typography.titleLarge)
                Text("يعرض آخر موقع خزّنه Android بعد موافقتك. قد لا يكون الموقع آنياً.")
                Button(onClick = onLocate, modifier = Modifier.fillMaxWidth()) {
                    Text("تحديد آخر موقع معروف")
                }
                Text(location, color = Color(0xFFB8C7D9))
                OutlinedButton(onClick = onShareLocation, modifier = Modifier.fillMaxWidth()) {
                    Text("مشاركة الموقع")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الإنذار الصوتي", style = MaterialTheme.typography.titleLarge)
                Text("صوت واضح للعثور على هاتفك القريب. يتوقف عند مغادرة التطبيق.")
                Button(
                    onClick = onAlarmToggle,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (alarmActive) Color(0xFFB83245) else Cyan,
                        contentColor = if (alarmActive) Color.White else Ink
                    )
                ) { Text(if (alarmActive) "إيقاف الإنذار" else "تشغيل الإنذار") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("سجل الأحداث", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onShareEvents) { Text("تصدير") }
                    TextButton(onClick = onClearEvents) { Text("مسح") }
                }
                if (events.isEmpty()) {
                    Text("لا توجد أحداث مسجلة بعد.", color = Color.LightGray)
                } else {
                    events.take(8).forEach { entry ->
                        Text("• $entry", color = Color(0xFFB8C7D9), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("يُحفظ السجل محلياً على هذا الهاتف فقط.", color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        Text(
            "الخصوصية: لا يرسل التطبيق موقعك تلقائياً ولا يسجل صوتاً أو يصور خفية. لا يستطيع تطبيق عادي منع إطفاء الهاتف أو العمل بعد إطفائه بالكامل.",
            color = Color.LightGray,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
