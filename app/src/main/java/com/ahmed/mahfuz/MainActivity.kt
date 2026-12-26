package com.ahmed.mahfuz

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

// سكينة الموج — إعادة التصميم المعتمدة (redesign.png)
data class Palette(
    val bg: Color, val surface: Color, val ink: Color, val muted: Color,
    val primary: Color, val accent: Color, val coral: Color, val border: Color,
    val dark: Boolean
)

fun palette(dark: Boolean) = if (dark) Palette(
    bg = Color(0xFF101C26), surface = Color(0xFF192B37), ink = Color(0xFFEDF4F6),
    muted = Color(0xFF9FB2BD), primary = Color(0xFF69C5DA), accent = Color(0xFF81C7B3),
    coral = Color(0xFFE7A089), border = Color(0xFF30434F), dark = true
) else Palette(
    bg = Color(0xFFE9EFF2), surface = Color(0xFFF7FAFB), ink = Color(0xFF172D3A),
    muted = Color(0xFF576B76), primary = Color(0xFF176B80), accent = Color(0xFF327D70),
    coral = Color(0xFFB65D43), border = Color(0xFFD5E0E5), dark = false
)

val Alexandria = FontFamily(Font(R.font.alexandria))
val Uthmanic = FontFamily(Font(R.font.uthmanic_hafs))
val AmiriQuran = FontFamily(Font(R.font.amiri_quran))
fun quranFont(i: Int) = when (i) { 1 -> AmiriQuran; 2 -> Alexandria; else -> Uthmanic }

// مرآة منطق نواة Rust (core/src/lib.rs) — تباعد ١/٣/٧/١٦
val INTERVALS = longArrayOf(1, 3, 7, 16)
data class Spot(var id: String, var label: String, var reason: String, var stage: Int,
                var dueDay: Long, var stumbles: Int, var heard: Boolean) {
    // الجدولة من نواة Rust عبر UniFFI، ولو المكتبة ما اتحملتش (معمارية قديمة) نرجع لمنطق Kotlin
    fun succeed(today: Long) {
        try {
            val r = com.ahmed.mahfuz.core.spotSucceed(
                com.ahmed.mahfuz.core.SpotState(id, stage, dueDay, stumbles, heard), today)
            stage = r.stage; dueDay = r.dueDay; stumbles = r.stumbles; heard = r.heard
        } catch (e: Throwable) {
            if (stage < INTERVALS.size) stage++
            dueDay = today + if (stage < INTERVALS.size) INTERVALS[stage] else 30
        }
        reason = "حان وقتها"
    }
    fun stumble(today: Long) {
        try {
            val r = com.ahmed.mahfuz.core.spotStumble(
                com.ahmed.mahfuz.core.SpotState(id, stage, dueDay, stumbles, heard), today)
            stage = r.stage; dueDay = r.dueDay; stumbles = r.stumbles; heard = r.heard
        } catch (e: Throwable) {
            stumbles++; stage = maxOf(0, stage - 1); dueDay = today + 1
        }
        reason = "تعثرت هنا"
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
    private fun currentVersionCode(): Long = try {
        @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
    } catch (_: Exception) { -1L }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val crashFile = File(filesDir, "last-crash.txt")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { crashFile.writeText("versionCode=" + currentVersionCode() + "\n" + e.stackTraceToString()) } catch (_: Exception) {}
            prev?.uncaughtException(t, e)
        }
        if (crashFile.exists() && crashFile.length() > 0) {
            val raw = try { crashFile.readText() } catch (_: Exception) { "" }
            crashFile.delete()
            val stamp = raw.lineSequence().firstOrNull()
                ?.removePrefix("versionCode=")?.trim()?.toLongOrNull()
            if (stamp != null && stamp == currentVersionCode()) {
                val trace = raw.substringAfter("\n", raw).take(3000)
                showDiag("محفوظ وقع المرة اللي فاتت، وده سبب الوقوع:\n\n$trace\n\nلو اتكرر ابعت صورة الشاشة دي.")
                return
            }
        }
        startApp()
    }

    private fun startApp() {
        try {
            assets.open("quran-uthmani.txt").close()
            Dispatchers.Main.immediate
            setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { App() } }
        } catch (e: Throwable) {
            showDiag("محفوظ ما قدرش يبدأ:\n\n${e.stackTraceToString().take(3000)}\n\nابعت صورة الشاشة دي.")
        }
    }

    private fun showDiag(text: String) {
        try { File(filesDir, "last-crash.txt").delete() } catch (_: Exception) {}
        startActivity(android.content.Intent(this, DiagActivity::class.java).putExtra("trace", text))
        finish()
    }
}

// ---------- مكونات نضيفة ----------
@Composable
fun Pill(p: Palette, text: String, selected: Boolean = false, onClick: () -> Unit = {}) {
    Box(
        Modifier.clip(RoundedCornerShape(99.dp))
            .background(if (selected) p.primary else p.surface)
            .border(1.dp, if (selected) p.primary else p.border, RoundedCornerShape(99.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text, color = if (selected) Color.White else p.ink, fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun Tag(p: Palette, text: String, coral: Boolean) {
    Box(
        Modifier.clip(RoundedCornerShape(99.dp))
            .background(if (coral) p.coral.copy(alpha = 0.16f) else p.accent.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) { Text(text, color = if (coral) p.coral else p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun CircleBtn(p: Palette, text: String, size: Int, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(if (filled) p.primary else p.surface)
            .border(1.dp, if (filled) p.primary else p.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (filled) Color.White else p.ink,
            fontSize = if (filled) 26.sp else 18.sp)
    }
}

@Composable
fun CleanCard(p: Palette, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = p.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth()
    ) { Column(Modifier.padding(20.dp), content = content) }
}

@Composable
fun Header(p: Palette, title: String, icon: String, onIcon: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
        CircleBtn(p, icon, 42) { onIcon() }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var prefs by remember { mutableStateOf(SettingsStore.load(ctx)) }
    val systemDark = isSystemInDarkTheme()
    val dark = when (prefs.darkMode) { 1 -> false; 2 -> true; else -> systemDark }
    val p = palette(dark)
    var spots by remember { mutableStateOf(store.load()) }
    var tab by remember { mutableIntStateOf(0) } // 0 ورد · 1 مراجعة · 2 إعدادات
    var msg by remember { mutableStateOf("") }
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    var dlProgress by remember { mutableIntStateOf(-1) }
    var dlFile by remember { mutableStateOf<File?>(null) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = ctx as androidx.lifecycle.LifecycleOwner

    fun savePrefs() { SettingsStore.save(ctx, prefs); prefs = prefs.copy() }
    fun persist() { store.save(spots); spots = spots.toMutableList() }

    suspend fun checkUpdates(manual: Boolean) {
        val rel = withContext(Dispatchers.IO) { Updater.check() }
        if (rel != null && dlFile == null) update = rel
        else if (manual) msg = "إصدار ${Updater.CURRENT_CODE} هو الأحدث"
        val packs = withContext(Dispatchers.IO) { ContentPacks.check() }
        val stale = packs.filter { it.version > ContentPacks.installed(ctx, it.id) }
        if (stale.isNotEmpty()) {
            msg = "بينزل محتوى جديد جوا البرنامج…"
            val ok = withContext(Dispatchers.IO) { stale.all { ContentPacks.download(ctx, it) {} } }
            msg = if (ok) "المحتوى اتحدث" else "تنزيل المحتوى فشل، هيعيد المحاولة"
        } else if (manual && rel == null) msg = "إصدار ${Updater.CURRENT_CODE} · المحتوى محدّث"
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) scope.launch { checkUpdates(false) }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    DisposableEffect(Unit) {
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                val label = i?.getStringExtra("label") ?: return
                val sp = spots.firstOrNull { it.label == label }
                    ?: Spot(label, label, "تعثرت هنا", 0, today(), 0, false).also { spots.add(it) }
                sp.stumble(today()); persist(); msg = "تلخبطت اتسجلت من زر السماعة — ترجع بكرة"
            }
        }
        ctx.registerReceiver(rx, IntentFilter(AudioService.ACTION_STUMBLE_EVENT),
            Context.RECEIVER_NOT_EXPORTED)
        onDispose { try { ctx.unregisterReceiver(rx) } catch (_: Exception) {} }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportText(spots).toByteArray()) }
            msg = "تم تصدير تقدمك"
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) try {
            val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
            val arr = JSONArray(text)
            spots = MutableList(arr.length()) { Spot.fromJson(arr.getJSONObject(it)) }
            persist(); msg = "تم استيراد تقدمك"
        } catch (e: Exception) { msg = "ملف غير صالح" }
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }

    fun ensureNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    MaterialTheme(
        typography = Typography(bodyLarge = androidx.compose.ui.text.TextStyle(fontFamily = Alexandria), bodyMedium = androidx.compose.ui.text.TextStyle(fontFamily = Alexandria), titleLarge = androidx.compose.ui.text.TextStyle(fontFamily = Alexandria)),
        colorScheme = if (dark) darkColorScheme(primary = p.primary, background = p.bg, surface = p.surface)
        else lightColorScheme(primary = p.primary, background = p.bg, surface = p.surface)
    ) {
        Scaffold(containerColor = p.bg, bottomBar = {
            Box(Modifier.fillMaxWidth().background(p.bg).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(24.dp))
                        .background(p.surface).border(1.dp, p.border, RoundedCornerShape(24.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("◉ ورد اليوم", "↺ المراجعة").forEachIndexed { i, label ->
                        Box(Modifier.weight(1f).fillMaxHeight().clickable { tab = i },
                            contentAlignment = Alignment.Center) {
                            Text(label, color = if (tab == i) p.primary else p.muted,
                                fontWeight = if (tab == i) FontWeight.ExtraBold else FontWeight.Normal,
                                fontSize = 15.sp)
                        }
                    }
                }
            }
        }) { pad ->
            Column(
                Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                if (msg.isNotEmpty()) {
                    Text(msg, color = p.primary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(10.dp))
                }
                update?.let { rel ->
                    CleanCard(p) {
                        Text("في إصدار أحدث: ${rel.name} (v${rel.code})", color = p.ink,
                            fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(10.dp))
                        when {
                            dlFile != null -> Button(onClick = {
                                if (Updater.canInstall(ctx)) Updater.install(ctx, dlFile!!)
                                else ctx.startActivity(Updater.installPermissionIntent(ctx))
                            }, colors = ButtonDefaults.buttonColors(containerColor = p.primary),
                                shape = RoundedCornerShape(99.dp)) {
                                Text(if (Updater.canInstall(ctx)) "تثبيت التحديث" else "السماح بالتثبيت من محفوظ")
                            }
                            dlProgress >= 0 -> {
                                LinearProgressIndicator(progress = { dlProgress / 100f }, color = p.primary,
                                    modifier = Modifier.fillMaxWidth())
                                Text("بينزل جوا البرنامج… $dlProgress٪", color = p.muted)
                            }
                            else -> Button(onClick = {
                                dlProgress = 0
                                scope.launch {
                                    val f = withContext(Dispatchers.IO) {
                                        Updater.download(ctx, rel) { pr -> scope.launch { dlProgress = pr } }
                                    }
                                    dlProgress = -1; dlFile = f
                                    msg = if (f != null) "نزل التحديث، جاهز للتثبيت" else "التنزيل فشل، جرب تاني"
                                }
                            }, colors = ButtonDefaults.buttonColors(containerColor = p.primary),
                                shape = RoundedCornerShape(99.dp)) { Text("نزّل وحدّث من جوا البرنامج") }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                when (tab) {
                    0 -> Wird(p, prefs, onPrefs = { savePrefs() }, onSettings = { tab = 2 }) { label ->
                        val s = spots.firstOrNull { it.label == label }
                            ?: Spot(label, label, "تعثرت هنا", 0, today(), 0, false).also { spots.add(it) }
                        s.stumble(today()); persist(); msg = "تم تسجيل الموضع — يرجع بكرة"
                    }
                    1 -> Review(p, spots, onSettings = { tab = 2 },
                        onResult = { spot, ok ->
                            if (ok) spot.succeed(today()) else spot.stumble(today())
                            persist(); msg = if (ok) "ثبت — الموعد الجاي اتحدد" else "يرجع بكرة بلا ذنب"
                        },
                        onTeacher = { label ->
                            spots.add(0, Spot("t-${System.nanoTime()}", label, "من المعلم", 0, today(), 0, true))
                            persist(); msg = "أضيف خطأ المعلم على رأس المراجعة"
                        })
                    else -> SettingsScreen(p, prefs,
                        onChange = { savePrefs(); Reminder.apply(ctx, prefs) },
                        onReminderOn = { ensureNotifPermission() },
                        onClose = { tab = 0 },
                        onCheckUpdate = { scope.launch { checkUpdates(true) } },
                        onExport = { exportLauncher.launch("mahfuz-export.json") },
                        onImport = { importLauncher.launch(arrayOf("application/json")) })
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// إخفاء تدريجي للعرض فقط — النص المخزن حرفيًا لا يمس
fun hideWords(text: String, level: Int): String {
    if (level <= 0) return text
    val step = when (level) { 1 -> 4; 2 -> 3; 3 -> 2; else -> 1 }
    return text.split(" ").mapIndexed { i, w ->
        when {
            level >= 4 && i == 0 -> w
            level >= 4 -> "…"
            (i + 1) % step == 0 -> "…"
            else -> w
        }
    }.joinToString(" ")
}

@Composable
fun Wird(p: Palette, prefs: Prefs, onPrefs: () -> Unit, onSettings: () -> Unit,
         onStumble: (String) -> Unit) {
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var repeats by remember { mutableIntStateOf(0) }
    var tafsirOpen by remember { mutableStateOf(false) }
    var mode by remember { mutableIntStateOf(0) } // 0 إخفاء · 1 استمع · 2 انتقال
    var hideLevel by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    val surah = prefs.surah
    val count = remember(surah) { Quran.ayahCount(ctx, surah) }
    val fromA = prefs.fromA.coerceIn(1, maxOf(1, count))
    val toA = prefs.toA.coerceIn(fromA, maxOf(fromA, count))
    val verses = remember(surah, fromA, toA) { Quran.verses(ctx, surah, fromA, toA) }
    val font = quranFont(prefs.font)

    LaunchedEffect(playing, mode) {
        while (playing && mode == 1) {
            delay(prefs.pauseSec * 1000L)
            if (playing) repeats++
        }
    }

    Header(p, "محفوظ", "⚙", onSettings)
    Spacer(Modifier.height(6.dp))
    Text("ورد اليوم · ${Quran.SURAHS[surah - 1]} الآيات $fromA–$toA · 6 دقائق", color = p.muted)
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)).background(p.border)) {
        Box(Modifier.fillMaxWidth(0.45f).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(p.primary))
    }
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Pill(p, "سورة ›") {
            if (surah < 114) { prefs.surah = surah + 1; prefs.fromA = 1; prefs.toA = 3; onPrefs() }
        }
        Spacer(Modifier.width(8.dp))
        Pill(p, "${Quran.SURAHS[surah - 1]} ($surah)", selected = true)
        Spacer(Modifier.width(8.dp))
        Pill(p, "‹ سورة") {
            if (surah > 1) { prefs.surah = surah - 1; prefs.fromA = 1; prefs.toA = 3; onPrefs() }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) {
        Pill(p, "من −") { if (fromA > 1) { prefs.fromA = fromA - 1; onPrefs() } }
        Text("من $fromA", color = p.ink, fontWeight = FontWeight.Medium)
        Pill(p, "من +") { if (fromA < toA) { prefs.fromA = fromA + 1; onPrefs() } }
        Pill(p, "إلى −") { if (toA > fromA) { prefs.toA = toA - 1; onPrefs() } }
        Text("إلى $toA", color = p.ink, fontWeight = FontWeight.Medium)
        Pill(p, "إلى +") { if (toA < count) { prefs.toA = toA + 1; onPrefs() } }
    }
    Spacer(Modifier.height(14.dp))
    CleanCard(p) {
        val shown = when (mode) {
            0 -> verses.joinToString(" ") { (n, t) -> "${hideWords(t, hideLevel)} ﴿$n﴾" }
            2 -> if (revealed || verses.size < 2)
                verses.joinToString(" ") { (n, t) -> "$t ﴿$n﴾" }
            else verses.dropLast(1).joinToString(" ") { (n, t) -> "$t ﴿$n﴾" } +
                " أكمل الآية ${verses.last().first} من حفظك…"
            else -> verses.joinToString(" ") { (n, t) -> "$t ﴿$n﴾" }
        }
        Text(shown, fontSize = prefs.textSize.sp, lineHeight = (prefs.textSize * 1.9f).sp,
            textAlign = TextAlign.Center, fontFamily = font, color = p.ink,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Text("النص: مشروع تنزيل Tanzil العثماني 1.1 — tanzil.net", color = p.muted,
            fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 12.dp))
        Text(if (tafsirOpen) "التفسير الميسر ▴" else "التفسير الميسر ▾", color = p.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { tafsirOpen = !tafsirOpen }.padding(6.dp))
        if (tafsirOpen) {
            var tafsir by remember(surah, fromA, toA) {
                mutableStateOf(Tafsir.cached(ctx, surah, fromA, toA))
            }
            var tafsirMsg by remember(surah, fromA, toA) { mutableStateOf("") }
            LaunchedEffect(surah, fromA, toA) {
                if (tafsir == null) {
                    tafsirMsg = "بينزل التفسير الميسر…"
                    val got = withContext(Dispatchers.IO) { Tafsir.fetch(ctx, surah, fromA, toA) }
                    tafsir = got
                    tafsirMsg = if (got == null) "محتاج نت أول مرة، وبعدها يشتغل أوفلاين" else ""
                }
            }
            if (tafsirMsg.isNotEmpty()) Text(tafsirMsg, color = p.muted,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            tafsir?.forEach { (n, t) ->
                Text("﴿$n﴾ $t", color = p.ink, fontSize = 16.sp,
                    lineHeight = 30.sp, fontFamily = Alexandria,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            }
            Text("التفسير الميسر — مجمع الملك فهد لطباعة المصحف الشريف، حرفيًا عبر AlQuran Cloud",
                color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth())
        }
        if (mode == 0) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Pill(p, if (hideLevel >= 4) "إظهار النص" else "اخفي أكتر (${hideLevel + 1}/4)") {
                    hideLevel = if (hideLevel >= 4) 0 else hideLevel + 1
                }
            }
        }
        if (mode == 2 && verses.size >= 2) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Pill(p, if (revealed) "اخفي الآية تاني" else "أظهر الآية للتحقق") { revealed = !revealed }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Pill(p, "إخفاء تدريجي", mode == 0) { mode = 0 }
        Spacer(Modifier.width(8.dp))
        Pill(p, "استمع وردّد", mode == 1) { mode = 1 }
        Spacer(Modifier.width(8.dp))
        Pill(p, "اختبر الانتقال", mode == 2) { mode = 2; revealed = false }
    }
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        CircleBtn(p, "⏮", 46) {
            if (fromA > 1) { prefs.fromA = fromA - 1; prefs.toA = toA - 1; onPrefs() }
        }
        Spacer(Modifier.width(22.dp))
        CircleBtn(p, if (playing) "❚❚" else "▶", 72, filled = true) {
            playing = !playing
            if (playing) {
                if (mode != 1) mode = 1
                AudioService.start(ctx, surah, fromA, toA, prefs.reciter, prefs.pauseSec,
                    "${Quran.SURAHS[surah - 1]} $fromA–$toA")
            } else AudioService.stop(ctx)
        }
        Spacer(Modifier.width(22.dp))
        CircleBtn(p, "⏭", 46) {
            if (toA < count) { prefs.fromA = fromA + 1; prefs.toA = toA + 1; onPrefs() }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        if (mode == 1) "بيتلو ${SettingsStore.RECITERS[prefs.reciter]} آية آية ويلف المقطع · وقفة ${prefs.pauseSec} ثوانٍ · تكرار $repeats · شغال والشاشة مقفولة · زر السماعة = تلخبطت"
        else "دوس ▶ لتلاوة المقطع آية آية، وتتخزن فتشتغل أوفلاين بعد أول مرة",
        color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Button(onClick = { onStumble("${Quran.SURAHS[surah - 1]} $fromA–$toA") },
            shape = RoundedCornerShape(99.dp),
            colors = ButtonDefaults.buttonColors(containerColor = p.coral),
            modifier = Modifier.width(190.dp).height(54.dp)) {
            Text("تلخبطت", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun Review(p: Palette, spots: List<Spot>, onSettings: () -> Unit,
           onResult: (Spot, Boolean) -> Unit, onTeacher: (String) -> Unit) {
    val t = today()
    val due = spots.filter { it.dueDay <= t }.sortedWith(compareBy(
        { if (it.heard) 0 else if (it.stumbles > 0) 1 else 2 }, { it.dueDay }))
    var teacherLabel by remember { mutableStateOf("") }
    var started by remember { mutableStateOf(false) }
    var doneCount by remember { mutableIntStateOf(0) }

    Header(p, "المراجعة", "⚙", onSettings)
    Spacer(Modifier.height(6.dp))
    Text("ثبت هذا الأسبوع: ${spots.count { it.stage >= 4 }} مواضع · مستحق اليوم ${due.size}", color = p.muted)
    Spacer(Modifier.height(14.dp))
    Button(onClick = { started = !started; doneCount = 0 },
        colors = ButtonDefaults.buttonColors(containerColor = p.primary),
        shape = RoundedCornerShape(99.dp),
        modifier = Modifier.fillMaxWidth().height(54.dp)) {
        Text(if (started) "إنهاء جلسة المراجعة" else "ابدأ مراجعة اليوم",
            fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
    Spacer(Modifier.height(14.dp))

    if (started) {
        val current = due.firstOrNull()
        CleanCard(p) {
            if (current == null) {
                Text("خلصت مراجعة اليوم · أنجزت $doneCount مواضع", color = p.ink,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
            } else {
                Text("استرجع من حفظك قبل ما تتحقق", color = p.muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Text(current.label, color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (current.heard) "سمعه معلم" else "لم يسمعه أحد", color = p.muted, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Button(onClick = { onResult(current, true); doneCount++ },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent),
                        shape = RoundedCornerShape(99.dp)) { Text("عرفت") }
                    Button(onClick = { onResult(current, false); doneCount++ },
                        colors = ButtonDefaults.buttonColors(containerColor = p.coral),
                        shape = RoundedCornerShape(99.dp)) { Text("تلخبطت") }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    CleanCard(p) {
        if (due.isEmpty()) Text("لا مواضع مستحقة اليوم", color = p.muted)
        due.forEachIndexed { i, spot ->
            if (i > 0) HorizontalDivider(color = p.border)
            Row(Modifier.fillMaxWidth().padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spot.label, color = p.ink, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            spot.reason == "من المعلم" -> "خطأ من التسميع الأسبوعي"
                            spot.stumbles > 0 -> "تلخبطت فيها · ترجع بكرة"
                            else -> "مستحقة اليوم"
                        } + if (spot.heard) "" else " · لم يسمعه أحد",
                        color = p.muted, fontSize = 13.sp)
                }
                Tag(p, when {
                    spot.reason == "من المعلم" -> "المعلم"
                    spot.stumbles > 0 -> "تلخبطت"
                    else -> "ثابتة"
                }, coral = spot.stumbles > 0 || spot.reason == "من المعلم")
            }
            Row {
                TextButton(onClick = { onResult(spot, true) }) { Text("عرفت", color = p.accent) }
                TextButton(onClick = { onResult(spot, false) }) { Text("تلخبطت", color = p.coral) }
            }
        }
        val upcoming = spots.filter { it.dueDay > t }.sortedBy { it.dueDay }.take(3)
        upcoming.forEach { spot ->
            HorizontalDivider(color = p.border)
            Row(Modifier.fillMaxWidth().padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spot.label, color = p.ink, fontWeight = FontWeight.Bold)
                    Text("مستحقة بعد ${spot.dueDay - t} يوم", color = p.muted, fontSize = 13.sp)
                }
                Tag(p, "ثابتة", coral = false)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    CleanCard(p) {
        Text("التسميع الأسبوعي", color = p.ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Text("الخميس 8 مساءً · 15 دقيقة مع المعلم — أخطاؤه تتصدر المراجعة", color = p.muted)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(teacherLabel, { teacherLabel = it },
            label = { Text("خطأ من تسميع المعلم") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Button(onClick = { if (teacherLabel.isNotBlank()) { onTeacher(teacherLabel); teacherLabel = "" } },
            colors = ButtonDefaults.buttonColors(containerColor = p.primary),
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("سجّل أخطاء التسميع", fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun SettingRow(p: Palette, title: String, sub: String, last: Boolean = false,
               trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.ink, fontWeight = FontWeight.Bold)
            Text(sub, color = p.muted, fontSize = 13.sp)
        }
        trailing()
    }
    if (!last) HorizontalDivider(color = p.border)
}

@Composable
fun SettingsScreen(p: Palette, prefs: Prefs, onChange: () -> Unit,
                   onReminderOn: () -> Unit, onClose: () -> Unit,
                   onCheckUpdate: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    Header(p, "الإعدادات", "✕", onClose)
    Spacer(Modifier.height(14.dp))
    CleanCard(p) {
        Text("حجم نص القرآن", color = p.ink, fontWeight = FontWeight.Bold)
        Text("${prefs.textSize.toInt()}", color = p.muted, fontSize = 13.sp)
        Slider(
            value = prefs.textSize,
            onValueChange = { prefs.textSize = it; onChange() },
            valueRange = 24f..42f, steps = 17,
            colors = SliderDefaults.colors(thumbColor = p.primary, activeTrackColor = p.primary)
        )
        Text("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", color = p.ink,
            fontSize = prefs.textSize.sp, textAlign = TextAlign.Center,
fontFamily = quranFont(prefs.font), modifier = Modifier.fillMaxWidth())
        HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 8.dp))
        SettingRow(p, "خط القرآن", SettingsStore.FONTS[prefs.font]) {
            Pill(p, "تغيير ›") { prefs.font = (prefs.font + 1) % SettingsStore.FONTS.size; onChange() }
        }
        SettingRow(p, "الوضع الليلي", SettingsStore.DARK_LABELS[prefs.darkMode]) {
            Pill(p, "تغيير ›") { prefs.darkMode = (prefs.darkMode + 1) % 3; onChange() }
        }
        SettingRow(p, "القارئ", SettingsStore.RECITERS[prefs.reciter] + " · آية آية من EveryAyah") {
            Pill(p, "تغيير ›") {
                prefs.reciter = (prefs.reciter + 1) % SettingsStore.RECITERS.size; onChange()
            }
        }
        SettingRow(p, "سرعة الترديد", "وقفة ${prefs.pauseSec} ثوانٍ بين الآيات") {
            Pill(p, "${prefs.pauseSec}ث ›") {
                prefs.pauseSec = when (prefs.pauseSec) { 2 -> 3; 3 -> 5; else -> 2 }; onChange()
            }
        }
        SettingRow(p, "تذكير الورد",
            "كل يوم ${prefs.wirdHour}:${prefs.wirdMinute.toString().padStart(2, '0')} صباحًا") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(p, "الوقت ›") {
                    val times = listOf(5 to 30, 6 to 30, 7 to 0, 8 to 0, 20 to 0)
                    val i = times.indexOfFirst { it.first == prefs.wirdHour && it.second == prefs.wirdMinute }
                    val next = times[(i + 1).mod(times.size)]
                    prefs.wirdHour = next.first; prefs.wirdMinute = next.second; onChange()
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = prefs.wirdReminder, onCheckedChange = {
                    prefs.wirdReminder = it; if (it) onReminderOn(); onChange()
                }, colors = SwitchDefaults.colors(checkedTrackColor = p.primary))
            }
        }
        SettingRow(p, "تذكير التسميع", "الخميس 7:45 مساءً") {
            Switch(checked = prefs.tasmeeReminder, onCheckedChange = {
                prefs.tasmeeReminder = it; if (it) onReminderOn(); onChange()
            }, colors = SwitchDefaults.colors(checkedTrackColor = p.primary))
        }
        SettingRow(p, "التحديثات والمحتوى",
            "إصدار ${Updater.CURRENT_CODE} · يفحص عند كل دخول", last = true) {
            Pill(p, "فحص الآن", selected = true) { onCheckUpdate() }
        }
    }
    Spacer(Modifier.height(14.dp))
    CleanCard(p) {
        Text("البيانات", color = p.ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Text("تصدير واستيراد تقدمك، بلا حساب وبلا خادم.", color = p.muted)
        Spacer(Modifier.height(12.dp))
        Row {
            Pill(p, "تصدير") { onExport() }
            Spacer(Modifier.width(8.dp))
            Pill(p, "استيراد") { onImport() }
        }
        Spacer(Modifier.height(12.dp))
        Text("النص: تنزيل Tanzil العثماني 1.1 — tanzil.net · الصوت: EveryAyah.com بإسناده · التفسير الميسر: مجمع الملك فهد عبر AlQuran Cloud · الخط العثماني: مجمع الملك فهد بلا تعديل · Alexandria وAmiri Quran برخصة OFL · التطبيق لا يحكم بصحة التلاوة",
            color = p.muted, fontSize = 12.sp)
    }
}
