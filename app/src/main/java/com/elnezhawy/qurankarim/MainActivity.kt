package com.elnezhawy.qurankarim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
    var bookmarks by remember { mutableStateOf(prefs.getStringSet("bookmarks", emptySet())?.toSet() ?: emptySet()) }
    var page by remember { mutableStateOf("home") }
    var tab by remember { mutableStateOf("surahs") }
    var selectedTitle by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var pageNumber by remember { mutableStateOf("1") }

    fun loadReader(title: String, request: suspend () -> List<Ayah>) {
        selectedTitle = title
        page = "reader"
        loading = true
        error = ""
        ayahs = emptyList()
        scope.launch {
            try { ayahs = request() }
            catch (_: Exception) { error = "تعذر تحميل الآيات. تحقق من الاتصال ثم حاول مرة أخرى." }
            loading = false
        }
    }
    fun toggleBookmark(key: String) {
        bookmarks = if (key in bookmarks) bookmarks - key else bookmarks + key
        prefs.edit().putStringSet("bookmarks", bookmarks).apply()
    }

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
            }) { padding ->
                if (page == "reader") {
                    ReaderScreen(
                        ayahs, loading, error, palette, bookmarks,
                        onBookmark = ::toggleBookmark,
                        onPreviousPage = {
                            val current = pageNumber.toIntOrNull() ?: 1
                            if (current > 1) { pageNumber = (current - 1).toString(); loadReader("صفحة $pageNumber") { repo.getPage(current - 1) } }
                        },
                        onNextPage = {
                            val current = pageNumber.toIntOrNull() ?: 1
                            if (current < 604) { pageNumber = (current + 1).toString(); loadReader("صفحة $pageNumber") { repo.getPage(current + 1) } }
                        },
                        modifier = Modifier.padding(padding)
                    )
                } else {
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("surahs" to "السور", "juz" to "الأجزاء", "pages" to "الصفحات", "search" to "بحث القرآن", "bookmarks" to "العلامات", "settings" to "الإعدادات").forEach { (id, label) ->
                                FilterChip(selected = tab == id, onClick = { tab = id }, label = { Text(label) })
                            }
                        }
                        when (tab) {
                            "settings" -> SettingsScreen(paletteIndex, { index ->
                                paletteIndex = index
                                prefs.edit().putInt("palette", index).apply()
                            }, palette, Modifier.weight(1f))
                            "juz" -> IndexScreen(juzs.map { "الجزء ${it.id}" }, loading, error, palette, Modifier.weight(1f)) { index ->
                                loadReader("الجزء $index") { repo.getJuz(index) }
                            }
                            "pages" -> PageBrowser(pageNumber, { pageNumber = it }, palette, Modifier.weight(1f)) {
                                val number = pageNumber.toIntOrNull()
                                if (number in 1..604) loadReader("صفحة $number") { repo.getPage(number!!) }
                            }
                            "search" -> SearchScreen(searchText, { searchText = it }, loading, error, palette, Modifier.weight(1f), onSearch = {
                                loading = true; error = ""
                                scope.launch {
                                    try {
                                        ayahs = repo.searchVerses(searchText)
                                        selectedTitle = "نتائج البحث"
                                        page = "reader"
                                    } catch (_: Exception) { error = "تعذر تنفيذ البحث. حاول مرة أخرى." }
                                    loading = false
                                }
                            })
                            "bookmarks" -> BookmarkScreen(bookmarks.sorted(), palette, Modifier.weight(1f)) { key ->
                                loadReader("السورة المرتبطة بالعلامة $key") { repo.getChapter(key.substringBefore(":").toIntOrNull() ?: 1) }
                            }
                            else -> IndexScreen(chapters.map { "${it.name}  •  ${it.verses} آية" }, loading, error, palette, Modifier.weight(1f)) { index ->
                                val chapter = chapters[index - 1]
                                loadReader(chapter.name) { repo.getChapter(chapter.id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageBrowser(value: String, onValueChange: (String) -> Unit, palette: Palette, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("الانتقال إلى صفحة", color = palette.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = value, onValueChange = { onValueChange(it.filter(Char::isDigit).take(3)) }, label = { Text("رقم الصفحة (1–604)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = onOpen, modifier = Modifier.fillMaxWidth(), enabled = value.toIntOrNull()?.let { it in 1..604 } == true) { Text("فتح الصفحة") }
        Text("يمكنك فتح أي صفحة من صفحات المصحف مباشرةً.", color = Color.Gray)
    }
}

@Composable
private fun SearchScreen(query: String, onQueryChange: (String) -> Unit, loading: Boolean, error: String, palette: Palette, modifier: Modifier = Modifier, onSearch: () -> Unit) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("البحث في نص القرآن الكريم", color = palette.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = query, onValueChange = onQueryChange, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("اكتب كلمة أو عبارة من الآية") }, trailingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
        Button(onClick = onSearch, enabled = query.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth()) { Text("بحث") }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Text("ستظهر نتائج البحث المطابقة لعبارة البحث من المصدر.", color = Color.Gray, fontSize = 13.sp)
    }
}

@Composable
private fun BookmarkScreen(keys: List<String>, palette: Palette, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("الآيات المحفوظة", color = palette.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
        if (keys.isEmpty()) Text("لم تضف علامات مرجعية بعد. اضغط علامة الحفظ بجوار أي آية أثناء القراءة.", color = Color.Gray)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(keys) { key ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(key) }, colors = CardDefaults.cardColors(containerColor = palette.card)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = palette.accent)
                        Text("سورة وآية: $key", Modifier.weight(1f).padding(horizontal = 12.dp))
                        Text("فتح", color = palette.primary, fontWeight = FontWeight.Bold)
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
private fun ReaderScreen(
    ayahs: List<Ayah>, loading: Boolean, error: String, palette: Palette, bookmarks: Set<String>,
    onBookmark: (String) -> Unit, onPreviousPage: () -> Unit, onNextPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPreviousPage) { Text("الصفحة السابقة") }
            Text("المصحف", color = palette.primary, fontWeight = FontWeight.Bold)
            TextButton(onClick = onNextPage) { Text("الصفحة التالية") }
        }
        Text("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = TextAlign.Center, color = palette.primary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(ayahs, key = { it.key }) { ayah ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onBookmark(ayah.key) }) {
                        Icon(Icons.Default.Bookmark, contentDescription = "حفظ الآية", tint = if (ayah.key in bookmarks) palette.accent else Color.LightGray)
                    }
                    Text(ayah.key, color = palette.primary, fontSize = 12.sp)
                    Text("${ayah.text}  ۞", modifier = Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 6.dp), textAlign = TextAlign.Justify, color = Color(0xFF222B26), fontSize = 24.sp, lineHeight = 1.9.em)
                }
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
        Text("مصدر النص القرآني: Quran.com API.", color = Color.Gray, fontSize = 12.sp)
    }
}
