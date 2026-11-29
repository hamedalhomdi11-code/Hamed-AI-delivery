package com.hamed.aidelivery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HamedApp() }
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
    var destination by remember { mutableStateOf(Destination.HOME) }
    var soundEnabled by remember { mutableStateOf(true) }
    var vibrationEnabled by remember { mutableStateOf(true) }
    var routeAlertsEnabled by remember { mutableStateOf(true) }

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
                        soundEnabled, { soundEnabled = it },
                        vibrationEnabled, { vibrationEnabled = it },
                        routeAlertsEnabled, { routeAlertsEnabled = it }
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
        StatusRow("الموقع الجغرافي", "غير متصل", "لم يبدأ تتبع الموقع")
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
        Text("هذه التفضيلات محلية مؤقتاً، ولم تُربط بعد بخدمة التنبيهات.", color = Muted, fontSize = 11.sp)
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
