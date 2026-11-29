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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

@Composable
private fun HamedApp() {
    var selected by remember { mutableStateOf("الرئيسية") }
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Mint, background = Ink, surface = Panel,
        onPrimary = Ink, onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text("HAMED AI", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("مركز قيادة السائق", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("● متصل محلياً", color = Mint, fontSize = 12.sp)
                }
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("مساحة عملك تبدأ من هنا", color = Color.LightGray, fontSize = 14.sp)
                        Text("خلّ تركيزك على الطريق.", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("لوحة تجريبية محلية — لا توجد طلبات أو بيانات مباشرة متصلة حتى الآن.", color = Color(0xFFB8C5D0), fontSize = 13.sp)
                        Button(onClick = { selected = "المهام" }, modifier = Modifier.fillMaxWidth()) {
                            Text("استعراض المهام")
                        }
                    }
                }
                Text("نظرة سريعة", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard("الطلبات", "—", "بانتظار الربط", Modifier.weight(1f))
                    MetricCard("المسافة", "—", "بانتظار GPS", Modifier.weight(1f))
                }
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(18.dp)) {
                        Text(if (selected == "الرئيسية") "مساعد حامد الذكي" else "قسم $selected", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(if (selected == "الرئيسية") "سيعرض هنا ملخصاً واضحاً وتوصيات مبنية على بيانات فعلية بعد ربط الخدمات." else "سيتم تفعيل هذا القسم بعد بناء طبقة البيانات والاختبارات.", color = Color(0xFFB8C5D0), fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("الرئيسية", "المهام", "الإعدادات").forEach { item ->
                        Button(onClick = { selected = item }) { Text(item, fontSize = 11.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, note: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = Color.LightGray, fontSize = 12.sp)
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(note, color = Color(0xFFB8C5D0), fontSize = 10.sp)
        }
    }
}
