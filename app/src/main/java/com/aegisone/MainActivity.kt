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
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.fragment.app.FragmentActivity
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executor

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151E32)
private val Cyan = Color(0xFF50D8E8)

class MainActivity : FragmentActivity() {
    private var locationResult by mutableStateOf("لم يتم طلب الموقع بعد")
    private var mapsLink by mutableStateOf<String?>(null)
    private var statusMessage by mutableStateOf("الحماية المحلية جاهزة")
    private var batteryText by mutableStateOf("غير معروف")
    private val eventLines = mutableStateListOf<String>()
    private var alarmActive by mutableStateOf(false)
    private var unlocked by mutableStateOf(false)
    private var lockEnabled by mutableStateOf(false)
    private var emergencyContact by mutableStateOf("")
    private var contactInput by mutableStateOf("")
    private var toneGenerator: ToneGenerator? = null
    private var pendingExportJson: String = ""

    private val snapshotExporter = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            statusMessage = "تم إلغاء تصدير النسخة الاحتياطية"
            return@registerForActivityResult
        }
        runCatching {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(pendingExportJson.toByteArray(Charsets.UTF_8))
            } ?: error("تعذر فتح ملف التصدير")
            statusMessage = "تم حفظ نسخة AEGIS ONE على الجهاز"
            addEvent("تم تصدير نسخة بيانات محلية")
        }.onFailure { statusMessage = "فشل التصدير: ${it.message ?: "خطأ غير معروف"}" }
    }

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) readLastKnownLocation()
        else { statusMessage = "لم يتم منح إذن الموقع"; addEvent("تم رفض إذن الموقع") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("aegis_local", Context.MODE_PRIVATE)
        lockEnabled = prefs.getBoolean("app_lock", false)
        emergencyContact = prefs.getString("emergency_contact", "") ?: ""
        contactInput = emergencyContact
        loadEvents()
        updateBattery()
        if (!lockEnabled) unlocked = true
        addEvent("تم فتح التطبيق")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Ink, surface = Panel, primary = Cyan,
                onBackground = Color.White, onSurface = Color.White
            )) {
                if (!unlocked) LockScreen(
                    status = statusMessage,
                    onUnlock = { authenticate("التحقق من هويتك للدخول") }
                ) else Dashboard(
                    location = locationResult, status = statusMessage, battery = batteryText,
                    events = eventLines.toList(), alarmActive = alarmActive,
                    lockEnabled = lockEnabled, contact = contactInput,
                    onLocate = { requestLocation() },
                    onAlarmToggle = { toggleAlarm() },
                    onClearEvents = { clearEvents() },
                    onShareLocation = { shareLocation() },
                    onShareEvents = { shareEvents() },
                    onExportSnapshot = { exportDesktopSnapshot() },
                    onRefreshBattery = { updateBattery() },
                    onContactChange = { contactInput = it },
                    onSaveContact = { saveEmergencyContact() },
                    onEmergency = { sendEmergencyMessage() },
                    onLockChange = { enable ->
                        if (enable) enableAppLock() else disableAppLock()
                    }
                )
            }
        }
        if (lockEnabled) authenticate("افتح AEGIS ONE")
    }

    private fun authenticate(reason: String, onSuccess: (() -> Unit)? = null) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            statusMessage = "فعّل بصمة أو قفل شاشة الهاتف أولاً"
            if (!lockEnabled) unlocked = true
            addEvent("تعذر التحقق: لا توجد وسيلة قفل مدعومة")
            return
        }
        val executor: Executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlocked = true
                statusMessage = "تم التحقق بنجاح"
                addEvent("نجح التحقق من هوية المستخدم")
                onSuccess?.invoke()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                statusMessage = "لم يكتمل التحقق: $errString"
                if (!lockEnabled) unlocked = true
            }
            override fun onAuthenticationFailed() {
                statusMessage = "لم يتم التعرف على البصمة، حاول مجدداً"
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("AEGIS ONE")
            .setSubtitle(reason)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    private fun enableAppLock() {
        authenticate("تأكيد تفعيل قفل التطبيق") {
            lockEnabled = true
            getSharedPreferences("aegis_local", MODE_PRIVATE).edit().putBoolean("app_lock", true).apply()
            addEvent("تم تفعيل قفل التطبيق")
        }
    }

    private fun disableAppLock() {
        authenticate("تأكيد إيقاف قفل التطبيق") {
            lockEnabled = false
            getSharedPreferences("aegis_local", MODE_PRIVATE).edit().putBoolean("app_lock", false).apply()
            addEvent("تم إيقاف قفل التطبيق")
        }
    }

    private fun saveEmergencyContact() {
        val cleaned = contactInput.trim()
        if (cleaned.length < 6) {
            statusMessage = "أدخل رقم هاتف صحيحاً"
            return
        }
        emergencyContact = cleaned
        getSharedPreferences("aegis_local", MODE_PRIVATE).edit()
            .putString("emergency_contact", cleaned).apply()
        statusMessage = "تم حفظ جهة اتصال الطوارئ على الهاتف"
        addEvent("تم تحديث جهة اتصال الطوارئ")
    }

    private fun sendEmergencyMessage() {
        if (emergencyContact.isBlank()) {
            statusMessage = "احفظ رقم جهة اتصال الطوارئ أولاً"
            return
        }
        val sms = Intent(Intent.ACTION_SENDTO).apply {
            data = android.net.Uri.parse("smsto:${android.net.Uri.encode(emergencyContact)}")
            putExtra("sms_body", "هذه رسالة طوارئ أعددتها يدوياً عبر AEGIS ONE. أحتاج إلى التواصل معك.")
        }
        runCatching { startActivity(sms); addEvent("فتح رسالة الطوارئ للمراجعة والإرسال") }
            .onFailure { statusMessage = "تعذر فتح تطبيق الرسائل" }
    }

    private fun updateBattery() {
        val level = (getSystemService(BATTERY_SERVICE) as BatteryManager)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        batteryText = if (level in 0..100) "$level%" else "غير متاح"
    }

    private fun addEvent(message: String) {
        eventLines.add(0, "${DateFormat.getDateTimeInstance().format(Date())} — $message")
        while (eventLines.size > 30) eventLines.removeAt(eventLines.lastIndex)
        saveEvents()
    }

    private fun loadEvents() {
        val raw = getSharedPreferences("aegis_local", MODE_PRIVATE).getString("events", "[]") ?: "[]"
        runCatching { val a = JSONArray(raw); for (i in 0 until a.length()) eventLines.add(a.getString(i)) }
    }

    private fun saveEvents() {
        val a = JSONArray(); eventLines.forEach { a.put(it) }
        getSharedPreferences("aegis_local", MODE_PRIVATE).edit().putString("events", a.toString()).apply()
    }

    private fun shareLocation() {
        val link = mapsLink ?: run { statusMessage = "حدد الموقع أولاً قبل مشاركته"; return }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "موقعي الذي اخترت مشاركته عبر AEGIS ONE: $link")
        }
        startActivity(Intent.createChooser(send, "مشاركة الموقع"))
        addEvent("فتح قائمة مشاركة الموقع")
    }

    private fun exportDesktopSnapshot() {
        val snapshot = JSONObject().apply {
            put("format", "aegis-one-desktop-snapshot")
            put("schemaVersion", 1)
            put("appVersion", "0.6.0")
            put("exportedAt", Date().time)
            put("battery", batteryText)
            put("appLockEnabled", lockEnabled)
            put("alarmActive", alarmActive)
            put("events", JSONArray().also { array -> eventLines.forEach { array.put(it) } })
            put("privacyNote", "لا يتضمن هذا الملف رقم الطوارئ أو إحداثيات الموقع.")
        }
        pendingExportJson = snapshot.toString(2)
        snapshotExporter.launch("aegis-one-snapshot.json")
    }

    private fun shareEvents() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "AEGIS ONE - سجل الأحداث")
            putExtra(Intent.EXTRA_TEXT, eventLines.joinToString("\n"))
        }
        startActivity(Intent.createChooser(send, "تصدير سجل الأحداث"))
        addEvent("تم تصدير سجل الأحداث")
    }

    private fun clearEvents() { eventLines.clear(); saveEvents(); addEvent("تم مسح السجل") }

    private fun toggleAlarm() {
        if (alarmActive) { stopAlarm(); return }
        runCatching {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            alarmActive = toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE) == true
            statusMessage = if (alarmActive) "الإنذار الصوتي يعمل" else "تعذر تشغيل الإنذار"
            addEvent("تم تشغيل الإنذار يدوياً")
        }.onFailure { statusMessage = "تعذر تشغيل الإنذار" }
    }

    private fun stopAlarm() {
        runCatching { toneGenerator?.stopTone(); toneGenerator?.release() }
        toneGenerator = null
        if (alarmActive) addEvent("تم إيقاف الإنذار")
        alarmActive = false
    }

    override fun onPause() { if (alarmActive) stopAlarm(); super.onPause() }
    override fun onDestroy() {
        runCatching { toneGenerator?.stopTone(); toneGenerator?.release() }
        toneGenerator = null; super.onDestroy()
    }

    private fun requestLocation() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED)
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        else readLastKnownLocation()
    }

    @Suppress("MissingPermission")
    private fun readLastKnownLocation() {
        try {
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val best: Location? = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
            if (best == null) {
                mapsLink = null; locationResult = "لا يوجد موقع معروف. فعّل GPS وحاول مجدداً."
                statusMessage = "تعذر العثور على موقع محفوظ"; addEvent("لم يتوفر موقع معروف")
            } else {
                mapsLink = "https://maps.google.com/?q=${best.latitude},${best.longitude}"
                locationResult = "خط العرض: %.5f\nخط الطول: %.5f\nآخر تحديث: %s".format(
                    best.latitude, best.longitude, DateFormat.getDateTimeInstance().format(Date(best.time)))
                statusMessage = "تم جلب آخر موقع معروف"; addEvent("تم طلب آخر موقع معروف")
            }
        } catch (_: Exception) { statusMessage = "تعذر قراءة الموقع"; addEvent("حدث خطأ في قراءة الموقع") }
    }
}

@Composable
private fun LockScreen(status: String, onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ink).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("AEGIS ONE", color = Cyan, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(12.dp))
        Text("التطبيق مقفل", color = Color.White, style = MaterialTheme.typography.titleLarge)
        Text(status, color = Color.LightGray)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onUnlock) { Text("فتح بالبصمة أو قفل الشاشة") }
    }
}

@Composable
private fun Dashboard(
    location: String, status: String, battery: String, events: List<String>, alarmActive: Boolean,
    lockEnabled: Boolean, contact: String,
    onLocate: () -> Unit, onAlarmToggle: () -> Unit, onClearEvents: () -> Unit,
    onShareLocation: () -> Unit, onShareEvents: () -> Unit, onExportSnapshot: () -> Unit, onRefreshBattery: () -> Unit,
    onContactChange: (String) -> Unit, onSaveContact: () -> Unit, onEmergency: () -> Unit,
    onLockChange: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("AEGIS ONE", style = MaterialTheme.typography.headlineLarge, color = Cyan)
        Text("مركز حماية الهاتف • الإصدار 0.6.0", color = Color.LightGray)
        OutlinedButton(onClick = onExportSnapshot, modifier = Modifier.fillMaxWidth()) {
            Text("تصدير نسخة للوحة الكمبيوتر")
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("حالة النظام", style = MaterialTheme.typography.titleLarge)
                Text(status, color = Cyan); Text("البطارية: $battery", color = Color.LightGray)
                OutlinedButton(onClick = onRefreshBattery) { Text("تحديث البطارية") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("قفل التطبيق بالبصمة")
                    Spacer(Modifier.weight(1f))
                    Switch(checked = lockEnabled, onCheckedChange = onLockChange)
                }
                Text("يتطلب بصمة مسجلة أو رمز/نمط قفل شاشة Android.", color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("العثور على الهاتف", style = MaterialTheme.typography.titleLarge)
                Text("يعرض آخر موقع معروف بعد موافقتك؛ قد لا يكون آنياً.")
                Button(onClick = onLocate, modifier = Modifier.fillMaxWidth()) { Text("تحديد آخر موقع معروف") }
                Text(location, color = Color(0xFFB8C7D9))
                OutlinedButton(onClick = onShareLocation, modifier = Modifier.fillMaxWidth()) { Text("مشاركة الموقع") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("جهة اتصال الطوارئ", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = contact, onValueChange = onContactChange,
                    label = { Text("رقم الهاتف") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = onSaveContact, modifier = Modifier.fillMaxWidth()) { Text("حفظ الرقم") }
                OutlinedButton(onClick = onEmergency, modifier = Modifier.fillMaxWidth()) {
                    Text("إعداد رسالة طوارئ")
                }
                Text("لن تُرسل الرسالة تلقائياً؛ تراجعها وترسلها بنفسك.", color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الإنذار الصوتي", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onAlarmToggle, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = if (alarmActive) Color(0xFFB83245) else Cyan,
                        contentColor = if (alarmActive) Color.White else Ink)) {
                    Text(if (alarmActive) "إيقاف الإنذار" else "تشغيل الإنذار")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("سجل الأحداث", style = MaterialTheme.typography.titleLarge); Spacer(Modifier.weight(1f))
                    TextButton(onClick = onShareEvents) { Text("تصدير") }
                    TextButton(onClick = onClearEvents) { Text("مسح") }
                }
                events.take(8).forEach { Text("• $it", color = Color(0xFFB8C7D9),
                    style = MaterialTheme.typography.bodySmall) }
                Text("السجل محفوظ محلياً.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("لا يلتقط التطبيق صوراً أو صوتاً خفية، ولا يمنع إطفاء الهاتف أو يعمل بعد إطفائه بالكامل.",
            color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
    }
}
