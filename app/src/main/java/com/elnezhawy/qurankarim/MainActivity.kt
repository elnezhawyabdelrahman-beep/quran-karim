package com.elnezhawy.qurankarim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.launch

data class Chapter(val id: Int, val name: String, val verses: Int, val place: String)
data class Juz(val id: Int)
data class Ayah(val key: String, val text: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QuranApp() }
    }
}

private data class Palette(val name: String, val primary: Color, val background: Color, val card: Color, val accent: Color)
private val palettes = listOf(
    Palette("الأخضر والذهبي", Color(0xFF176B50), Color(0xFFF5F8F4), Color.White, Color(0xFFC49A45)),
    Palette("الأبيض والأخضر الهادئ", Color(0xFF56836F), Color(0xFFF7FAF8), Color.White, Color(0xFFA8C8B5)),
    Palette("الكحلي والذهبي", Color(0xFF233653), Color(0xFFF5F6F9), Color.White, Color(0xFFC7A45B)),
    Palette("الزيتي", Color(0xFF626F3B), Color(0xFFF7F7F0), Color.White, Color(0xFFB5A56A))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("quran_settings", 0) }
    var paletteIndex by remember { mutableIntStateOf(prefs.getInt("palette", 0).coerceIn(palettes.indices)) }
    val palette = palettes[paletteIndex]
    val repo = remember { QuranRepository(context) }
    val scope = rememberCoroutineScope()
    var chapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    var juzs by remember { mutableStateOf<List<Juz>>(emptyList()) }
    var ayahs by remember { mutableStateOf<List<Ayah>>(emptyList()) }
    var page by remember { mutableStateOf("home") }
    var tab by remember { mutableStateOf("surahs") }
    var selectedTitle by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        loading = true
        try {
            chapters = repo.getChapters()
            juzs = repo.getJuzs()
            if (chapters.isEmpty() || juzs.isEmpty()) error = "تعذر تحميل الفهارس. تحقق من اتصال الإنترنت ثم أعد المحاولة."
        } catch (_: Exception) { error = "تعذر الاتصال بالمصدر. حاول مرة أخرى." }
        loading = false
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = palette.primary, secondary = palette.accent, background = palette.background, surface = palette.card)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(containerColor = palette.background, topBar = {
                CenterAlignedTopAppBar(
                    title = { Text(if (page == "reader") selectedTitle else "القرآن الكريم", fontWeight = FontWeight.Bold, color = palette.primary) },
                    navigationIcon = {
                        if (page == "reader") IconButton(onClick = { page = "home"; ayahs = emptyList() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    },
                    actions = { if (page == "home") Icon(Icons.Default.MenuBook, null, tint = palette.accent, modifier = Modifier.padding(end = 16.dp)) },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = palette.background)
                )
            }, bottomBar = {
                if (page == "home") NavigationBar(containerColor = palette.card) {
                    NavigationBarItem(selected = tab == "surahs", onClick = { tab = "surahs" }, icon = { Text("۞") }, label = { Text("السور") })
                    NavigationBarItem(selected = tab == "juz", onClick = { tab = "juz" }, icon = { Text("٣٠") }, label = { Text("الأجزاء") })
                    NavigationBarItem(selected = tab == "settings", onClick = { tab = "settings" }, icon = { Text("⚙") }, label = { Text("الإعدادات") })
                }
            }) { padding ->
                when (page) {
                    "reader" -> ReaderScreen(ayahs, loading, error, palette, Modifier.padding(padding))
                    else -> when (tab) {
                        "settings" -> SettingsScreen(paletteIndex, { index ->
                            paletteIndex = index
                            prefs.edit().putInt("palette", index).apply()
                        }, palette, Modifier.padding(padding))
                        "juz" -> IndexScreen(juzs.map { "الجزء ${it.id}" }, loading, error, palette, Modifier.padding(padding)) { index ->
                            selectedTitle = "الجزء $index"
                            page = "reader"; loading = true; error = ""; ayahs = emptyList()
                            scope.launch {
                                try { ayahs = repo.getJuz(index) } catch (_: Exception) { error = "تعذر تحميل الجزء. تحقق من الإنترنت أو افتحه بعد الاتصال." }
                                loading = false
                            }
                        }
                        else -> IndexScreen(chapters.map { "${it.name}  •  ${it.verses} آية" }, loading, error, palette, Modifier.padding(padding)) { index ->
                            val chapter = chapters[index - 1]
                            selectedTitle = chapter.name
                            page = "reader"; loading = true; error = ""; ayahs = emptyList()
                            scope.launch {
                                try { ayahs = repo.getChapter(chapter.id) } catch (_: Exception) { error = "تعذر تحميل السورة. تحقق من الإنترنت أو افتحها بعد الاتصال." }
                                loading = false
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IndexScreen(items: List<String>, loading: Boolean, error: String, palette: Palette, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("اختر ما تريد قراءته", color = palette.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
            items(items.size) { i ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(i + 1) }, colors = CardDefaults.cardColors(containerColor = palette.card), shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(1.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(palette.primary.copy(alpha = .09f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Text((i + 1).toString(), color = palette.primary, fontWeight = FontWeight.Bold)
                        }
                        Text(items[i], modifier = Modifier.weight(1f).padding(start = 12.dp), textAlign = TextAlign.End, color = Color(0xFF26332D), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderScreen(ayahs: List<Ayah>, loading: Boolean, error: String, palette: Palette, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), textAlign = TextAlign.Center, color = palette.primary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(ayahs) { ayah ->
                Text("${ayah.text}  ۞", modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), textAlign = TextAlign.Justify, color = Color(0xFF222B26), fontSize = 25.sp, lineHeight = 2.0.em)
                HorizontalDivider(color = palette.accent.copy(alpha = .25f))
            }
        }
    }
}

@Composable
private fun SettingsScreen(selected: Int, onSelect: (Int) -> Unit, palette: Palette, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("المظهر والألوان", color = palette.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("اختار الشكل المناسب لك، وسيتم حفظ اختيارك تلقائيًا.", color = Color.Gray)
        palettes.forEachIndexed { index, item ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(index) }, colors = CardDefaults.cardColors(containerColor = palette.card), border = if (selected == index) BorderStroke(2.dp, palette.primary) else null) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(item.primary, RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.name, fontWeight = FontWeight.Bold, color = Color(0xFF26332D))
                        Text("لون أساسي مع خلفية مريحة للقراءة", color = Color.Gray, fontSize = 12.sp)
                    }
                    RadioButton(selected == index, onClick = { onSelect(index) })
                }
            }
        }
        Text("مصدر النص القرآني: Quran.com API، والنص العثماني يُعرض كما يقدمه المصدر.", color = Color.Gray, fontSize = 12.sp)
    }
}
