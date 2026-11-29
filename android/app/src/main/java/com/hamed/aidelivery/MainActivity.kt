package com.hamed.aidelivery

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { HamedApp() }
    }

    override fun onPause() {
        LocationTracker.stop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

private val Ink = Color(0xFF101923)
private val Panel = Color(0xFF1B2A38)
private val Mint = Color(0xFF5BE0B5)
private val Muted = Color(0xFFB8C5D0)

private enum class Destination(val title: String, val symbol: String) {
    HOME("الرئيسية", "⌂"),
    TASKS("ورديتي", "◷"),
    ASSISTANT("المساعد", "✦"),
    SETTINGS("الإعدادات", "⚙")
}

@Composable
private fun HamedApp() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("hamed_ai_delivery_settings", Context.MODE_PRIVATE) }
    var destination by remember { mutableStateOf(Destination.HOME) }
    var soundEnabled by remember { mutableStateOf(preferences.getBoolean("sound_enabled", true)) }
    var vibrationEnabled by remember { mutableStateOf(preferences.getBoolean("vibration_enabled", true)) }
    var routeAlertsEnabled by remember { mutableStateOf(preferences.getBoolean("route_alerts_enabled", true)) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Mint,
        background = Ink,
        surface = Panel,
        onPrimary = Ink,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Ink,
            bottomBar = {
                NavigationBar(containerColor = Panel, contentColor = Color.White) {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = { Text(item.symbol, fontSize = 19.sp) },
                            label = { Text(item.title, fontSize = 10.sp) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Header()
                when (destination) {
                    Destination.HOME -> HomeScreen(onOpenTasks = { destination = Destination.TASKS })
                    Destination.TASKS -> ShiftScreen()
                    Destination.ASSISTANT -> AssistantScreen()
                    Destination.SETTINGS -> SettingsScreen(
                        soundEnabled, {
                            soundEnabled = it
                            preferences.edit().putBoolean("sound_enabled", it).apply()
                        },
                        vibrationEnabled, {
                            vibrationEnabled = it
                            preferences.edit().putBoolean("vibration_enabled", it).apply()
                        },
                        routeAlertsEnabled, {
                            routeAlertsEnabled = it
                            preferences.edit().putBoolean("route_alerts_enabled", it).apply()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("HAMED AI DELIVERY", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("مركز قيادة السائق", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        }
        Surface(color = Panel, shape = RoundedCornerShape(50)) {
            Text("تجريبي", color = Mint, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
}

internal fun chooseLocationProvider(hasFineLocation: Boolean, gpsEnabled: Boolean, networkEnabled: Boolean): String? = when {
    hasFineLocation && gpsEnabled -> LocationManager.GPS_PROVIDER
    networkEnabled -> LocationManager.NETWORK_PROVIDER
    else -> null
}

private object LocationTracker {
    var status by mutableStateOf("لم يبدأ تتبع الموقع")
        private set
    var isTracking by mutableStateOf(false)
        private set

    private var manager: LocationManager? = null
    private var listener: LocationListener? = null

    @SuppressLint("MissingPermission")
    fun start(context: Context) {
        if (isTracking) return
        val locationManager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val hasFineLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val provider = chooseLocationProvider(
            hasFineLocation,
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER),
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        )
        if (provider == null) {
            status = "خدمات الموقع معطلة في الجهاز"
            return
        }
        val locationListener = LocationListener { location ->
            status = String.format(
                java.util.Locale.US, "%.5f, %.5f · دقة %.0f م",
                location.latitude, location.longitude, location.accuracy
            )
        }
        try {
            locationManager.requestLocationUpdates(provider, 5000L, 10f, locationListener, Looper.getMainLooper())
            manager = locationManager
            listener = locationListener
            isTracking = true
            status = "جارٍ انتظار قراءة الموقع..."
        } catch (_: SecurityException) {
            status = "تعذر الوصول إلى الموقع؛ تحقق من الأذونات"
            isTracking = false
        }
    }

    fun stop() {
        val activeManager = manager
        val activeListener = listener
        if (activeManager != null && activeListener != null) {
            activeManager.removeUpdates(activeListener)
        }
        manager = null
        listener = null
        isTracking = false
        status = "تم إيقاف تحديث الموقع"
    }
}

@Composable
private fun HomeScreen(onOpenTasks: () -> Unit) {
    val context = LocalContext.current
    val locationStatus = LocationTracker.status
    val isLocationTracking = LocationTracker.isTracking
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!permissionGranted) {
            // Keep location collection off unless the driver grants access.
        } else {
            LocationTracker.start(context)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("مساحة عملك تبدأ من هنا", color = Muted, fontSize = 13.sp)
                Text("خلّ تركيزك على الطريق.", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "منصة مساعدة للسائق تجمع الوردية والموقع والإرشادات في مكان واحد.",
                    color = Muted, fontSize = 13.sp, lineHeight = 20.sp
                )
                Button(
                    onClick = onOpenTasks,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) { Text("إدارة الوردية", fontWeight = FontWeight.Bold) }
            }
        }
        Text("حالة الخدمات", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(17.dp)) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("الموقع الجغرافي", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(locationStatus, color = Muted, fontSize = 12.sp)
                Button(
                    onClick = {
                        if (isLocationTracking) {
                            LocationTracker.stop()
                        } else if (permissionGranted) {
                            LocationTracker.start(context)
                        } else {
                            permissionLauncher.launch(arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) {
                    Text(
                        when {
                            isLocationTracking -> "إيقاف تحديث الموقع"
                            permissionGranted -> "بدء تحديث الموقع أثناء استخدام التطبيق"
                            else -> "السماح بالموقع وبدء التحديث"
                        }
                    )
                }
            }
        }
        StatusRow("الطلبات", "غير متصل", "لا يوجد مصدر طلبات مربوط")
        StatusRow("المساعد الذكي", "محلي", "إرشادات السائق تعمل دون اتصال")
        Spacer(Modifier.weight(1f))
        Text(
            "لا تُعرض بيانات تجريبية على أنها بيانات تشغيل مباشرة.",
            color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StatusRow(title: String, state: String, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(17.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(detail, color = Muted, fontSize = 11.sp)
            }
            Text(state, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ShiftScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hamed_ai_delivery_settings", Context.MODE_PRIVATE) }
    var startedAt by remember { mutableStateOf(prefs.getLong("shift_started_at", 0L)) }
    var elapsedMs by remember { mutableStateOf(if (startedAt > 0L) System.currentTimeMillis() - startedAt else prefs.getLong("last_shift_duration", 0L)) }
    var completedDeliveries by remember { mutableStateOf(prefs.getInt("completed_deliveries", 0)) }
    var earningsText by remember { mutableStateOf(prefs.getString("shift_earnings", "") ?: "") }

    LaunchedEffect(startedAt) {
        while (startedAt > 0L) {
            elapsedMs = System.currentTimeMillis() - startedAt
            delay(1000L)
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("إدارة الوردية", fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (startedAt > 0L) "الوردية جارية" else "الوردية متوقفة", color = if (startedAt > 0L) Mint else Muted, fontSize = 13.sp)
                Text(formatDuration(elapsedMs), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = {
                        if (startedAt == 0L) {
                            startedAt = System.currentTimeMillis()
                            prefs.edit().putLong("shift_started_at", startedAt).apply()
                        } else {
                            val finalDuration = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                            elapsedMs = finalDuration
                            startedAt = 0L
                            prefs.edit().remove("shift_started_at").putLong("last_shift_duration", finalDuration).apply()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) {
                    Text(if (startedAt > 0L) "إنهاء الوردية" else "بدء الوردية", fontWeight = FontWeight.Bold)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إنجازاتك", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("$completedDeliveries طلبات مكتملة", color = Muted, fontSize = 13.sp)
                Button(
                    onClick = {
                        completedDeliveries += 1
                        prefs.edit().putInt("completed_deliveries", completedDeliveries).apply()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = startedAt > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) { Text("تسجيل طلب مكتمل +1") }
                OutlinedTextField(
                    value = earningsText,
                    onValueChange = {
                        earningsText = sanitizeEarningsInput(it)
                        prefs.edit().putString("shift_earnings", earningsText).apply()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("الدخل الذي أدخلته يدوياً (ر.س)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Text("الأرقام هنا سجل شخصي يدوي، وليست بيانات مستلمة من شركة توصيل.", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

internal fun formatDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

internal fun sanitizeEarningsInput(value: String): String = value.filter { it.isDigit() || it == '.' || it == ',' }

@Composable
private fun AssistantScreen() {
    val context = LocalContext.current
    var destination by remember { mutableStateOf("") }
    var navigationMessage by remember { mutableStateOf("") }
    var speechInitStatus by remember { mutableStateOf(TextToSpeech.ERROR) }
    val speechEngine = remember(context) { TextToSpeech(context) { status -> speechInitStatus = status } }
    DisposableEffect(speechEngine) {
        onDispose { speechEngine.stop(); speechEngine.shutdown() }
    }
    var selectedTip by remember { mutableStateOf(0) }
    val tips = listOf(
        "قبل الانطلاق" to "تأكد من تثبيت الهاتف، وشحنه، ووضوح الرؤية. اضبط وجهتك قبل التحرك ولا تكتب أثناء القيادة.",
        "إذا تأخر الطلب" to "تحقق من عنوان الاستلام وملاحظات العميل، ثم استخدم قناة الدعم الرسمية قبل اتخاذ أي إجراء.",
        "راحة وتركيز" to "إذا شعرت بالإرهاق، توقف في مكان آمن وخذ استراحة. لا تجعل ضغط الوقت يسبق سلامتك.",
        "تسليم مرتب" to "راجع اسم المستلم ورقم الطلب قبل التسليم، واحفظ إثبات التسليم داخل تطبيق الشركة المعتمد.",
        "المطعم متأخر" to "اسأل عن وقت التجهيز المتوقع، وحدّث العميل عبر تطبيق الشركة عند الحاجة. لا تؤكد الاستلام قبل أن يكون الطلب معك فعلياً.",
        "العميل لا يرد" to "حاول التواصل عبر القنوات الرسمية، واتبع مهلة وتعليمات منصة التوصيل. وثّق محاولاتك ولا تترك الطلب في مكان غير آمن.",
        "العنوان غير واضح" to "طابق الدبوس مع وصف العنوان، واطلب معلماً قريباً من العميل. إذا بقي الالتباس، تواصل مع دعم المنصة.",
        "مشكلة بالمركبة" to "توقف في مكان آمن وشغّل إشارات التحذير عند الحاجة. لا تواصل القيادة إذا كانت المركبة غير آمنة."
    )
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("مساعد السائق", fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("انتقل إلى وجهتك", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("اسم المكان أو العنوان") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (destination.isBlank()) {
                            navigationMessage = "اكتب الوجهة أولاً"
                        } else {
                            val encoded = Uri.encode(destination.trim())
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded")))
                                navigationMessage = "تم فتح تطبيق الملاحة"
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")))
                                    navigationMessage = "تم فتح تطبيق الخرائط المتاح"
                                } catch (_: Exception) {
                                    navigationMessage = "لم يتم العثور على تطبيق خرائط في الجهاز"
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) { Text("فتح الملاحة", fontWeight = FontWeight.Bold) }
                if (navigationMessage.isNotBlank()) {
                    Text(navigationMessage, color = Muted, fontSize = 11.sp)
                }
                Text("تُفتح الملاحة في تطبيق الخرائط المثبت على جهازك؛ يلزم اتصال وبيانات خرائط من مزودها.", color = Muted, fontSize = 11.sp)
            }
        }
        Text("إرشادات سريعة دون إنترنت", color = Muted, fontSize = 12.sp)
        tips.forEachIndexed { index, item ->
            Button(
                onClick = { selectedTip = index },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedTip == index) Mint else Panel,
                    contentColor = if (selectedTip == index) Ink else Color.White
                )
            ) { Text(item.first, fontWeight = FontWeight.SemiBold) }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tips[selectedTip].first, color = Mint, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(tips[selectedTip].second, color = Color.White, fontSize = 14.sp, lineHeight = 23.sp)
                Button(
                    onClick = {
                        if (speechInitStatus == TextToSpeech.SUCCESS) {
                            val languageStatus = speechEngine.setLanguage(Locale("ar", "SA"))
                            if (languageStatus != TextToSpeech.LANG_MISSING_DATA && languageStatus != TextToSpeech.LANG_NOT_SUPPORTED) {
                                speechEngine.speak(tips[selectedTip].second, TextToSpeech.QUEUE_FLUSH, null, "hamed-driver-tip")
                            } else {
                                navigationMessage = "حمّل بيانات النطق العربية من إعدادات تحويل النص إلى كلام في جهازك"
                            }
                        } else {
                            navigationMessage = "محرك النطق لم يجهز بعد أو غير متاح"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) { Text("استمع إلى الإرشاد") }
            }
        }
        if (navigationMessage.isNotBlank()) {
            Text(navigationMessage, color = Muted, fontSize = 11.sp)
        }
        Text("هذه إرشادات محلية ثابتة وليست محادثة مع نموذج ذكاء اصطناعي متصل.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsScreen(
    soundEnabled: Boolean,
    onSoundChange: (Boolean) -> Unit,
    vibrationEnabled: Boolean,
    onVibrationChange: (Boolean) -> Unit,
    routeAlertsEnabled: Boolean,
    onRouteAlertsChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("الإعدادات", fontSize = 21.sp, fontWeight = FontWeight.Bold)
        SettingSwitch("التنبيهات الصوتية", "تشغيل الصوت عند توفر تنبيهات مدعومة", soundEnabled, onSoundChange)
        SettingSwitch("الاهتزاز", "السماح بالاهتزاز مع التنبيهات", vibrationEnabled, onVibrationChange)
        SettingSwitch("تنبيهات تغيّر المسار", "إعداد مبدئي؛ يتطلب ربط خدمة الملاحة", routeAlertsEnabled, onRouteAlertsChange)
        Text("تُحفظ التفضيلات على هذا الجهاز. تفعيل التنبيهات الفعلية مرتبط بإكمال خدمات الملاحة والتنبيه.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(17.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(15.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(description, color = Muted, fontSize = 11.sp)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
