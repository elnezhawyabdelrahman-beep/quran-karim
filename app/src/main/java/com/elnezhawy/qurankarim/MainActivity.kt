package com.elnezhawy.qurankarim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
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
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QuranApp() }
    }
}

private data class Palette(val name:String,val primary:Color,val background:Color,val card:Color,val accent:Color)
private val palettes = listOf(
    Palette("الأخضر والذهبي",Color(0xFF176B50),Color(0xFFF5F8F4),Color.White,Color(0xFFC49A45)),
    Palette("الأبيض والأخضر الهادئ",Color(0xFF56836F),Color(0xFFF7FAF8),Color.White,Color(0xFFA8C8B5)),
    Palette("الكحلي والذهبي",Color(0xFF233653),Color(0xFFF5F6F9),Color.White,Color(0xFFC7A45B)),
    Palette("الزيتي",Color(0xFF626F3B),Color(0xFFF7F7F0),Color.White,Color(0xFFB5A56A))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranApp() {
    val context= LocalContext.current
    val prefs= remember { context.getSharedPreferences("quran_settings",0) }
    val repo= remember { QuranRepository(context) }
    val scope= rememberCoroutineScope()
    var paletteIndex by remember { mutableIntStateOf(prefs.getInt("palette",0).coerceIn(0,palettes.lastIndex)) }
    val palette=palettes[paletteIndex]
    var chapters by remember { mutableStateOf(emptyList<Chapter>()) }
    var juzs by remember { mutableStateOf(emptyList<Juz>()) }
    var juzSurahs by remember { mutableStateOf(emptyList<Chapter>()) }
    var surahPages by remember { mutableStateOf(emptyList<Int>()) }
    var searchResults by remember { mutableStateOf(emptyList<SearchHit>()) }
    var searchText by remember { mutableStateOf("") }
    var screen by remember { mutableStateOf("reader") }
    var origin by remember { mutableStateOf("reader") }
    var selectedJuz by remember { mutableIntStateOf(0) }
    var selectedChapter by remember { mutableStateOf<Chapter?>(null) }
    var selectedTitle by remember { mutableStateOf("المصحف الشريف") }
    var pageStart by remember { mutableIntStateOf(prefs.getInt("last_page",1).coerceIn(1,604)) }
    var showTools by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun loadChapters() {
        scope.launch {
            loading=true; error=""
            try { chapters=repo.getChapters(); juzs=repo.getJuzs() }
            catch (_:Exception) { error="تعذر تحميل الفهرس لأول مرة. اتصل بالإنترنت ثم حاول مجددًا." }
            loading=false
        }
    }
    LaunchedEffect(Unit) {
        chapters=repo.cachedChapters()
        juzs=repo.cachedJuzs()
        if(chapters.isEmpty() || juzs.isEmpty()) loadChapters()
    }
    fun openSurah(ch:Chapter) {
        selectedChapter=ch; selectedTitle=ch.name; screen="surah_pages"; loading=true; error=""
        scope.launch {
            try { surahPages=repo.getChapterPages(ch.id) }
            catch (_:Exception) { error="تعذر تحديد صفحات السورة. حاول الاتصال بالإنترنت." }
            loading=false
        }
    }
    fun openJuz(id:Int) {
        selectedJuz=id; selectedTitle="الجزء $id"; screen="juz_surahs"; loading=true; error=""
        scope.launch {
            try {
                val ids=repo.getJuzSurahIds(id)
                juzSurahs=chapters.filter { it.id in ids }
            } catch (_:Exception) { error="تعذر تحميل سور الجزء. اتصل بالإنترنت لأول مرة." }
            loading=false
        }
    }

    MaterialTheme(colorScheme=lightColorScheme(primary=palette.primary,secondary=palette.accent,background=palette.background,surface=palette.card)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(containerColor=palette.background, topBar={
                if(screen!="reader" || showTools) CenterAlignedTopAppBar(
                    title={ Text(when(screen) {
                        "juz_list"->"الأجزاء"; "juz_surahs"->"الجزء $selectedJuz"; "surah_pages"->selectedTitle
                        "search"->"البحث في القرآن"; "settings"->"الإعدادات"; else->"القرآن الكريم"
                    },fontWeight=FontWeight.Bold,color=palette.primary) },
                    navigationIcon={ if(screen!="reader") IconButton(onClick={
                        screen=when(screen) { "juz_surahs"->"juz_list"; "surah_pages"->if(origin=="juz") "juz_surahs" else "surah_list"; "surah_list"->"reader"; "juz_list"->"reader"; else->"reader" }
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"رجوع") } },
                    actions={ if(screen=="reader") IconButton(onClick={screen="search";showTools=true}) { Icon(Icons.Default.Search,"بحث") } }
                )
            }) { pad ->
                when(screen) {
                    "reader" -> ReaderScreen(pageStart,palette,Modifier.padding(pad),showTools,
                        onTap={showTools=!showTools},
                        onPage={p->pageStart=p.coerceIn(1,604);prefs.edit().putInt("last_page",pageStart).apply()},
                        onTools={screen=it;showTools=true})
                    "juz_list" -> IndexList((1..30).map{"الجزء $it"},loading,error,palette,Modifier.padding(pad)){openJuz(it)}
                    "juz_surahs" -> IndexList(juzSurahs.map{it.name},loading,error,palette,Modifier.padding(pad)){i->origin="juz";openSurah(juzSurahs[i-1])}
                    "surah_list" -> IndexList(chapters.map{it.name},loading,error,palette,Modifier.padding(pad)){i->origin="surah";openSurah(chapters[i-1])}
                    "surah_pages" -> PageGallery(surahPages,palette,Modifier.padding(pad),loading,error){p->pageStart=p; prefs.edit().putInt("last_page",p).apply();screen="reader"}
                    "search" -> SearchScreen(searchText,{searchText=it},searchResults,loading,error,palette,Modifier.padding(pad),{
                        scope.launch { loading=true;error="";try{searchResults=repo.search(searchText)}catch(_:Exception){error="تعذر البحث. تحقق من الاتصال."};loading=false }
                    }){p->pageStart=p;prefs.edit().putInt("last_page",p).apply();screen="reader"}
                    "settings" -> Column(Modifier.padding(pad).padding(16.dp)) {
                        Text("المظهر والألوان",fontSize=20.sp,fontWeight=FontWeight.Bold,color=palette.primary)
                        palettes.forEachIndexed { i,p -> Card(Modifier.fillMaxWidth().padding(top=10.dp).clickable{paletteIndex=i;prefs.edit().putInt("palette",i).apply()}) { Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text(p.name,Modifier.weight(1f));RadioButton(paletteIndex==i,{paletteIndex=i;prefs.edit().putInt("palette",i).apply()})} } }
                        Text("يُحفظ آخر موضع قراءة تلقائيًا على هذا الجهاز.",Modifier.padding(top=18.dp),color=Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun IndexList(items:List<String>,loading:Boolean,error:String,p:Palette,modifier:Modifier=Modifier,onSelect:(Int)->Unit) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(8.dp))
        LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)) {
            itemsIndexed(items) { index,item ->
                Card(Modifier.fillMaxWidth().clickable{onSelect(index+1)},colors=CardDefaults.cardColors(containerColor=p.card),shape=RoundedCornerShape(15.dp)) {
                    Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text((index+1).toString(),color=p.primary,fontWeight=FontWeight.Bold)
                        Text(item,Modifier.weight(1f).padding(horizontal=14.dp),fontSize=17.sp,fontWeight=FontWeight.Medium)
                        Text("‹",color=p.accent,fontSize=25.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageGallery(pages:List<Int>,p:Palette,modifier:Modifier=Modifier,loading:Boolean,error:String,onOpen:(Int)->Unit) {
    Column(modifier.fillMaxSize().padding(12.dp)) {
        Text("صفحات السورة",color=p.primary,fontWeight=FontWeight.Bold,fontSize=18.sp,modifier=Modifier.padding(8.dp))
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        LazyVerticalGrid(columns=GridCells.Fixed(2),contentPadding=PaddingValues(5.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(pages.size) { i ->
                Card(Modifier.fillMaxWidth().clickable{onOpen(pages[i])},colors=CardDefaults.cardColors(containerColor=p.card)) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(8.dp)) {
                        AsyncImage(model="file:///android_asset/mushaf_pages/${pages[i]}.png",contentDescription="صفحة المصحف ${pages[i]}",modifier=Modifier.fillMaxWidth().height(190.dp))
                        Text("صفحة ${pages[i]}",color=p.primary,fontWeight=FontWeight.Bold,modifier=Modifier.padding(7.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderScreen(initialPage:Int,p:Palette,modifier:Modifier=Modifier,tools:Boolean,onTap:()->Unit,onPage:(Int)->Unit,onTools:(String)->Unit) {
    val pager= rememberPagerState(initialPage=initialPage-1,pageCount={604})
    LaunchedEffect(pager.currentPage) { onPage(pager.currentPage+1) }
    Column(modifier.fillMaxSize().clickable{onTap()},horizontalAlignment=Alignment.CenterHorizontally) {
        HorizontalPager(state=pager,modifier=Modifier.weight(1f).fillMaxWidth()) { index ->
            AsyncImage(model="file:///android_asset/mushaf_pages/${index+1}.png",contentDescription="صفحة المصحف ${index+1}",modifier=Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=4.dp))
        }
        Text("صفحة ${pager.currentPage+1} من 604",color=p.primary,modifier=Modifier.padding(8.dp))
        if(tools) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("السور" to "surah_list","الأجزاء" to "juz_list","بحث" to "search","الإعدادات" to "settings").forEach { (label,dest)->Button(onClick={onTools(dest)}){Text(label)} }
        }
    }
}

@Composable
private fun SearchScreen(query:String,onQuery:(String)->Unit,results:List<SearchHit>,loading:Boolean,error:String,p:Palette,modifier:Modifier=Modifier,onSearch:()->Unit,onOpen:(Int)->Unit) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(value=query,onValueChange=onQuery,modifier=Modifier.fillMaxWidth(),label={Text("اكتب كلمة أو عبارة من القرآن")},singleLine=true)
        Button(onClick=onSearch,modifier=Modifier.fillMaxWidth().padding(top=8.dp),enabled=query.isNotBlank()){Text("بحث")}
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(results) { hit -> Card(Modifier.fillMaxWidth().clickable{onOpen(hit.page)},colors=CardDefaults.cardColors(containerColor=p.card)) {
                Column(Modifier.padding(12.dp)) { Text(hit.text,color=Color(0xFF26332D),fontSize=19.sp); Text("${hit.surah} • الآية ${hit.ayah} • صفحة ${hit.page}",color=p.primary,fontSize=13.sp) }
            } }
        }
    }
}
