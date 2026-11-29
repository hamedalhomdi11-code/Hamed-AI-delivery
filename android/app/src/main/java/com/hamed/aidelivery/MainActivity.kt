package com.hamed.aidelivery

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { HamedApp() }
    }

    override fun onPause() {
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
    TASKS("المهام", "▤"),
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
                    Destination.TASKS -> TasksScreen()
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

@Composable
private fun HomeScreen(onOpenTasks: () -> Unit) {
    val context = LocalContext.current
    val locationManager = remember { context.getSystemService(Context.LOCATION_SERVICE) as LocationManager }
    var locationStatus by remember { mutableStateOf("لم يبدأ تتبع الموقع") }
    var isLocationTracking by remember { mutableStateOf(false) }
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val locationListener = remember {
        LocationListener { location ->
            locationStatus = String.format(
                java.util.Locale.US, "%.5f, %.5f · دقة %.0f م",
                location.latitude, location.longitude, location.accuracy
            )
        }
    }
    @SuppressLint("MissingPermission")
    fun startLocationUpdates() {
        if (!permissionGranted) return
        val provider = when {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) {
            locationStatus = "خدمات الموقع معطلة في الجهاز"
            isLocationTracking = false
            return
        }
        try {
            locationManager.requestLocationUpdates(provider, 5000L, 10f, locationListener, Looper.getMainLooper())
            isLocationTracking = true
            locationStatus = "جارٍ انتظار قراءة الموقع..."
        } catch (_: SecurityException) {
            isLocationTracking = false
            locationStatus = "تعذر الوصول إلى الموقع؛ تحقق من الأذونات"
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!permissionGranted) {
            locationStatus = "لم يتم منح إذن الموقع"
        } else {
            startLocationUpdates()
        }
    }
    DisposableEffect(locationManager) {
        onDispose { locationManager.removeUpdates(locationListener) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("مساحة عملك تبدأ من هنا", color = Muted, fontSize = 13.sp)
                Text("خلّ تركيزك على الطريق.", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "منصة مساعدة للسائق تجمع المهام والملاحة والتنبيهات في مكان واحد.",
                    color = Muted, fontSize = 13.sp, lineHeight = 20.sp
                )
                Button(
                    onClick = onOpenTasks,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)
                ) { Text("فتح مركز المهام", fontWeight = FontWeight.Bold) }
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
                            locationManager.removeUpdates(locationListener)
                            isLocationTracking = false
                            locationStatus = "تم إيقاف تحديث الموقع"
                        } else if (permissionGranted) {
                            startLocationUpdates()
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
        StatusRow("المساعد الذكي", "غير متصل", "ينتظر إعداد خدمة الذكاء")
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
private fun TasksScreen() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("مركز المهام", fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("▤", color = Mint, fontSize = 34.sp)
                Text("لا توجد مهام متصلة", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "سيظهر سجل المهام هنا بعد ربط مزود الطلبات والتحقق من صلاحية الاتصال.",
                    color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun AssistantScreen() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("مساعد حامد الذكي", fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("✦", color = Mint, fontSize = 30.sp)
                Text("مركز المساعدة", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "سيقدم المساعد إرشادات مرتبطة بحالة الطريق والمهام بعد ربط خدمات البيانات والذكاء الاصطناعي.",
                    color = Muted, fontSize = 13.sp, lineHeight = 21.sp
                )
                Text("حالة الخدمة: غير مهيأة", color = Muted, fontSize = 12.sp)
            }
        }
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
