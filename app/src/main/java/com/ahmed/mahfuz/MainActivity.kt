package com.ahmed.mahfuz

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

// سكينة الموج
val Petrol = Color(0xFF176B80); val Bg = Color(0xFFE9EFF2); val Surface = Color(0xFFF7FAFB)
val Coral = Color(0xFFB65D43); val Ink = Color(0xFF172D3A); val Muted = Color(0xFF576B76)
val Border = Color(0xFFD5E0E5)
val DarkBg = Color(0xFF101C26); val DarkSurface = Color(0xFF192B37)
val DarkInk = Color(0xFFEDF4F6); val DarkPrimary = Color(0xFF69C5DA); val DarkCoral = Color(0xFFE7A089)

// مرآة منطق نواة Rust (core/src/lib.rs) — تباعد ١/٣/٧/١٦
val INTERVALS = longArrayOf(1, 3, 7, 16)
data class Spot(var id: String, var label: String, var reason: String, var stage: Int,
                var dueDay: Long, var stumbles: Int, var heard: Boolean) {
    fun succeed(today: Long) {
        if (stage < INTERVALS.size) stage++
        dueDay = today + if (stage < INTERVALS.size) INTERVALS[stage] else 30
        reason = "حان وقتها"
    }
    fun stumble(today: Long) {
        stumbles++; stage = maxOf(0, stage - 1); dueDay = today + 1; reason = "تعثرت هنا"
    }
    fun toJson() = JSONObject().apply {
        put("id", id); put("label", label); put("reason", reason); put("stage", stage)
        put("dueDay", dueDay); put("stumbles", stumbles); put("heard", heard)
    }
    companion object {
        fun fromJson(o: JSONObject) = Spot(o.getString("id"), o.getString("label"),
            o.optString("reason", "حان وقتها"), o.optInt("stage"), o.optLong("dueDay"),
            o.optInt("stumbles"), o.optBoolean("heard"))
    }
}

fun today() = LocalDate.now().toEpochDay()

class Store(ctx: Context) {
    private val file = File(ctx.filesDir, "mahfuz.json")
    fun load(): MutableList<Spot> {
        if (!file.exists()) return seed()
        return try {
            val arr = JSONArray(file.readText())
            MutableList(arr.length()) { Spot.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) { seed() }
    }
    fun save(spots: List<Spot>) {
        val arr = JSONArray(); spots.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
    }
    fun exportText(spots: List<Spot>): String {
        val arr = JSONArray(); spots.forEach { arr.put(it.toJson()) }; return arr.toString(2)
    }
    private fun seed(): MutableList<Spot> {
        val t = today()
        return mutableListOf(
            Spot("yusuf-5", "يوسف ٥", "تعثرت هنا", 1, t, 1, false),
            Spot("yusuf-4-5", "يوسف ٤ ← ٥ · انتقالة", "حان وقتها", 0, t, 0, false),
            Spot("yusuf-6", "يوسف ٦", "من المعلم", 2, t, 0, true),
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { App() } }
    }
}

@Composable
fun App() {
    val dark = isSystemInDarkTheme()
    val bg = if (dark) DarkBg else Bg
    val surface = if (dark) DarkSurface else Surface
    val ink = if (dark) DarkInk else Ink
    val primary = if (dark) DarkPrimary else Petrol
    val coral = if (dark) DarkCoral else Coral
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var spots by remember { mutableStateOf(store.load()) }
    var tab by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("") }
    fun persist() { store.save(spots); spots = spots.toMutableList() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportText(spots).toByteArray()) }
            msg = "تم تصدير سجلك"
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) try {
            val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
            val arr = JSONArray(text)
            spots = MutableList(arr.length()) { Spot.fromJson(arr.getJSONObject(it)) }
            persist(); msg = "تم استيراد سجلك"
        } catch (e: Exception) { msg = "ملف غير صالح" }
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = primary, background = bg, surface = surface)
        else lightColorScheme(primary = primary, background = bg, surface = surface)) {
        Scaffold(containerColor = bg, bottomBar = {
            NavigationBar(containerColor = surface) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                    icon = { Text("◉") }, label = { Text("ورد اليوم") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                    icon = { Text("↺") }, label = { Text("المراجعة") })
            }
        }) { pad ->
            Column(Modifier.padding(pad).padding(20.dp).fillMaxSize()) {
                if (msg.isNotEmpty()) Text(msg, color = primary)
                if (tab == 0) Wird(surface, ink, primary, coral) { label ->
                    val s = spots.firstOrNull { it.label == label }
                        ?: Spot(label, label, "تعثرت هنا", 0, today(), 0, false).also { spots.add(it) }
                    s.stumble(today()); persist(); msg = "تم تسجيل الموضع — يرجع بكرة"
                } else Review(spots, surface, ink, primary, coral,
                    onResult = { spot, ok ->
                        if (ok) spot.succeed(today()) else spot.stumble(today())
                        persist(); msg = if (ok) "ثبت — الموعد الجاي اتحدد" else "يرجع بكرة بلا ذنب"
                    },
                    onTeacher = { label ->
                        spots.add(0, Spot("t-${System.nanoTime()}", label, "من المعلم", 0, today(), 0, true))
                        persist(); msg = "أضيف خطأ المعلم على رأس المراجعة"
                    },
                    onExport = { exportLauncher.launch("mahfuz-export.json") },
                    onImport = { importLauncher.launch(arrayOf("application/json")) })
            }
        }
    }
}

@Composable
fun Wird(surface: Color, ink: Color, primary: Color, coral: Color, onStumble: (String) -> Unit) {
    var playing by remember { mutableStateOf(false) }
    var tafsirOpen by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("محفوظ", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = ink)
        Text("⚙", fontSize = 22.sp, color = ink)
    }
    Text("يوسف · الآيات ٤–٦ · الاستماع والترديد · ٦ دقائق", color = Muted)
    Spacer(Modifier.height(12.dp))
    LinearProgressIndicator(progress = { 0.45f }, color = primary, modifier = Modifier.fillMaxWidth().height(3.dp))
    Spacer(Modifier.height(18.dp))
    Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = surface),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // محتوى تجريبي — النص المرخص والتفسير والصوت قيد التحقق من الإذن
            Text(if (hidden) "﴿ … استرجع من حفظك … ﴾"
                 else "﴿إِذْ قَالَ يُوسُفُ لِأَبِيهِ يَا أَبَتِ إِنِّي رَأَيْتُ أَحَدَ عَشَرَ كَوْكَبًا وَالشَّمْسَ وَالْقَمَرَ رَأَيْتُهُمْ لِي سَاجِدِينَ﴾",
                fontSize = 30.sp, lineHeight = 57.sp, textAlign = TextAlign.Center,
                fontFamily = FontFamily.Serif, color = ink)
            Text("محتوى تجريبي لحين اعتماد النص المرخص", color = coral, fontSize = 12.sp)
            HorizontalDivider(color = Border, modifier = Modifier.padding(vertical = 12.dp))
            TextButton(onClick = { tafsirOpen = !tafsirOpen }) {
                Text(if (tafsirOpen) "التفسير الميسر ▴" else "التفسير الميسر ▾", color = primary) }
            if (tafsirOpen) Text("موضع التفسير الميسر حرفيًا بعد التحقق من إذن النشر — لا تفسير مولّد.",
                color = Muted, textAlign = TextAlign.Center)
            TextButton(onClick = { hidden = !hidden }) {
                Text(if (hidden) "إظهار النص للتحقق" else "إخفاء النص والاسترجاع", color = primary) }
        }
    }
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = {}, shape = CircleShape, modifier = Modifier.size(44.dp)) { Text("⏮") }
        Spacer(Modifier.width(18.dp))
        Button(onClick = { playing = !playing }, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = primary),
            modifier = Modifier.size(72.dp)) { Text(if (playing) "❚❚" else "▶", fontSize = 24.sp) }
        Spacer(Modifier.width(18.dp))
        OutlinedButton(onClick = {}, shape = CircleShape, modifier = Modifier.size(44.dp)) { Text("⏭") }
    }
    Text("الصوت المرخص قيد الاعتماد — المشغل واجهة الآن", color = Muted, fontSize = 12.sp,
        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Button(onClick = { onStumble("يوسف ٥") }, shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = coral),
            modifier = Modifier.width(160.dp).height(48.dp)) { Text("تلخبطت", fontSize = 17.sp) }
    }
}

@Composable
fun Review(spots: List<Spot>, surface: Color, ink: Color, primary: Color, coral: Color,
           onResult: (Spot, Boolean) -> Unit, onTeacher: (String) -> Unit,
           onExport: () -> Unit, onImport: () -> Unit) {
    val t = today()
    val due = spots.filter { it.dueDay <= t }.sortedWith(compareBy(
        { if (it.heard) 0 else if (it.stumbles > 0) 1 else 2 }, { it.dueDay }))
    var teacherLabel by remember { mutableStateOf("") }
    Text("المراجعة", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = ink)
    Text("${due.size} مواضع مستحقة الآن · ثبت هذا الأسبوع: ${spots.count { it.stage >= 4 }} مواضع", color = Muted)
    Spacer(Modifier.height(12.dp))
    LazyColumn(Modifier.height(320.dp)) {
        items(due) { spot ->
            Card(shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = surface),
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(spot.label, color = ink, fontWeight = FontWeight.Medium)
                        Text(spot.reason, color = if (spot.reason == "تعثرت هنا") coral else primary)
                    }
                    Text(if (spot.heard) "سمعه معلم" else "لم يسمعه أحد", color = Muted, fontSize = 12.sp)
                    Row {
                        TextButton(onClick = { onResult(spot, true) }) { Text("عرفت") }
                        TextButton(onClick = { onResult(spot, false) }) { Text("تلخبطت", color = coral) }
                    }
                }
            }
        }
    }
    OutlinedTextField(teacherLabel, { teacherLabel = it }, label = { Text("خطأ من تسميع المعلم") },
        modifier = Modifier.fillMaxWidth())
    Button(onClick = { if (teacherLabel.isNotBlank()) { onTeacher(teacherLabel); teacherLabel = "" } },
        colors = ButtonDefaults.buttonColors(containerColor = primary),
        modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("إضافة من المعلم") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(onClick = onExport) { Text("تصدير JSON") }
        TextButton(onClick = onImport) { Text("استيراد JSON") }
    }
}
