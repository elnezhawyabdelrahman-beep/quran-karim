package com.elnezhawy.qurankarim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QuranApp() }
    }
}

private data class Palette(val name:String,val primary:Color,val background:Color,val card:Color,val accent:Color)
private val palettes = listOf(
    Palette("الأخضر القرآني",Color(0xFF17634D),Color(0xFFF6F5EF),Color(0xFFFFFEFA),Color(0xFFB99452)),
    Palette("الأخضر الفاتح",Color(0xFF477A63),Color(0xFFF5F8F4),Color(0xFFFFFFFF),Color(0xFFB5A16D)),
    Palette("الأزرق الهادئ",Color(0xFF355C72),Color(0xFFF3F6F7),Color(0xFFFFFFFF),Color(0xFFB99B5B)),
    Palette("البني الدافئ",Color(0xFF795B43),Color(0xFFF8F4ED),Color(0xFFFFFEFA),Color(0xFFC2A36B))
)

private fun juzDisplayName(number:Int):String = when(number) {
    30 -> "جزء عمّ"
    29 -> "جزء تبارك"
    28 -> "قد سمع"
    27 -> "قال فما خطبكم"
    26 -> "حم"
    1 -> "الجزء الأول"
    else -> "الجزء $number"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranApp() {
    val context=LocalContext.current
    val prefs= remember { context.getSharedPreferences("quran_settings",0) }
    val repo= remember { QuranRepository(context) }
    val scope= rememberCoroutineScope()
    var paletteIndex by remember { mutableIntStateOf(prefs.getInt("palette",0).coerceIn(0,palettes.lastIndex)) }
    val palette=palettes[paletteIndex]
    var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode",false)) }
    var chapters by remember { mutableStateOf(emptyList<Chapter>()) }
    var juzs by remember { mutableStateOf(emptyList<Juz>()) }
    var juzSurahs by remember { mutableStateOf(emptyList<Chapter>()) }
    var surahPages by remember { mutableStateOf(emptyList<Int>()) }
    var searchResults by remember { mutableStateOf(emptyList<SearchHit>()) }
    var searchText by remember { mutableStateOf(prefs.getString("last_search","") ?: "") }
    var screen by remember { mutableStateOf(prefs.getString("last_screen","reader") ?: "reader") }
    var origin by remember { mutableStateOf(prefs.getString("last_origin","reader") ?: "reader") }
    var selectedJuz by remember { mutableIntStateOf(prefs.getInt("last_juz",0)) }
    var selectedChapter by remember { mutableStateOf<Chapter?>(null) }
    var selectedTitle by remember { mutableStateOf("المصحف الشريف") }
    var pageStart by remember { mutableIntStateOf(prefs.getInt("last_page",1).coerceIn(1,604)) }
    var showTools by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val bookmarks = remember { mutableStateListOf<Int>().apply {
        addAll((prefs.getStringSet("bookmarks", emptySet()) ?: emptySet()).mapNotNull { it.toIntOrNull() }.filter { it in 1..604 }.distinct().sorted())
    } }

    fun persistNavigation() {
        prefs.edit().putString("last_screen",screen).putString("last_origin",origin)
            .putInt("last_juz",selectedJuz).putString("last_search",searchText)
            .putInt("last_page",pageStart).apply()
    }
    fun loadChapters() {
        scope.launch {
            loading=true; error=""
            try { chapters=repo.getChapters(); juzs=repo.getJuzs() }
            catch (_:Exception) { error="تعذر تحميل الفهرس. اتصل بالإنترنت ثم حاول مجددًا." }
            loading=false
        }
    }
    LaunchedEffect(Unit) {
        chapters=repo.cachedChapters()
        juzs=repo.cachedJuzs()
        if(chapters.isEmpty() || juzs.isEmpty()) loadChapters()
    }
    LaunchedEffect(chapters, screen) {
        if(chapters.isNotEmpty() && screen=="surah_pages" && selectedChapter==null) {
            val id=prefs.getInt("last_chapter",0)
            selectedChapter=chapters.firstOrNull { it.id==id }
            selectedChapter?.let { ch ->
                selectedTitle=ch.name
                loading=true
                try { surahPages=repo.getChapterPages(ch.id) } catch (_:Exception) { error="تعذر تحميل صفحات السورة." }
                loading=false
            } ?: run { screen="reader" }
        }
        if(chapters.isNotEmpty() && screen=="juz_surahs" && selectedJuz in 1..30) {
            loading=true
            try { val ids=repo.getJuzSurahIds(selectedJuz); juzSurahs=chapters.filter { it.id in ids } }
            catch (_:Exception) { error="تعذر تحميل سور الجزء." }
            loading=false
        }
    }
    LaunchedEffect(screen,origin,selectedJuz,selectedChapter?.id,searchText,pageStart) { persistNavigation() }

    fun openSurah(ch:Chapter) {
        selectedChapter=ch; selectedTitle=ch.name; prefs.edit().putInt("last_chapter",ch.id).apply()
        screen="surah_pages"; loading=true; error=""
        scope.launch {
            try { surahPages=repo.getChapterPages(ch.id) }
            catch (_:Exception) { error="تعذر تحديد صفحات السورة. حاول الاتصال بالإنترنت." }
            loading=false
        }
    }
    fun openJuz(id:Int) {
        selectedJuz=id; screen="juz_surahs"; loading=true; error=""
        scope.launch {
            try { val ids=repo.getJuzSurahIds(id); juzSurahs=chapters.filter { it.id in ids } }
            catch (_:Exception) { error="تعذر تحميل سور الجزء. اتصل بالإنترنت لأول مرة." }
            loading=false
        }
    }
    fun runSearch(query:String) {
        scope.launch {
            loading=true; error=""
            try { searchResults=repo.search(query) }
            catch (_:Exception) { searchResults=emptyList(); error="تعذر البحث. تحقق من الاتصال بالإنترنت." }
            loading=false
        }
    }
    fun toggleBookmark(page:Int) {
        if(bookmarks.contains(page)) bookmarks.remove(page) else bookmarks.add(page)
        prefs.edit().putStringSet("bookmarks",bookmarks.map { it.toString() }.toSet()).apply()
    }

    val colors=if(darkMode) darkColorScheme(
        primary=Color(0xFFB8D9C4),onPrimary=Color(0xFF10251B),
        secondary=Color(0xFFE0C27A),onSecondary=Color(0xFF2B2414),
        background=Color(0xFF101A16),onBackground=Color(0xFFF1F3EF),
        surface=Color(0xFF1D2B24),onSurface=Color(0xFFF3F5F1),
        surfaceVariant=Color(0xFF293A31),onSurfaceVariant=Color(0xFFE0E8E1),
        error=Color(0xFFFFB4AB)
    ) else lightColorScheme(
        primary=palette.primary,onPrimary=Color.White,secondary=palette.accent,
        background=palette.background,onBackground=Color(0xFF202820),
        surface=palette.card,onSurface=Color(0xFF202820),
        surfaceVariant=Color(0xFFE9EEE8),onSurfaceVariant=Color(0xFF35453B)
    )
    MaterialTheme(colorScheme=colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(containerColor=colors.background, topBar={
                if(screen!="reader") CenterAlignedTopAppBar(
                    title={ Text(when(screen) {
                        "juz_list"->"الأجزاء"; "juz_surahs"->"الجزء $selectedJuz"; "surah_list"->"فهرس السور"
                        "surah_pages"->selectedTitle; "search"->"البحث في القرآن"; "settings"->"الإعدادات"; "bookmarks"->"علاماتي المرجعية"; "listen"->"الاستماع للقرآن الكريم"; else->"القرآن الكريم"
                    },fontWeight=FontWeight.Bold,color=colors.primary) },
                    navigationIcon={ IconButton(onClick={
                        screen=when(screen) { "juz_surahs"->"juz_list"; "surah_pages"->if(origin=="juz") "juz_surahs" else "surah_list"; "surah_list","juz_list","search","settings","bookmarks","listen"->"reader"; else->"reader" }
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"رجوع") } }
                )
            }) { pad ->
                when(screen) {
                    "reader" -> ReaderScreen(pageStart,palette,Modifier.padding(pad),showTools,bookmarks.contains(pageStart),
                        onTap={showTools=!showTools},
                        onPage={p->pageStart=p.coerceIn(1,604)},
                        onBookmark={toggleBookmark(it)},
                        onTools={screen=it;showTools=false})
                    "juz_list" -> IndexList((30 downTo 1).map { juzDisplayName(it) },loading,error,palette,Modifier.padding(pad)) { position -> openJuz(31-position) }
                    "juz_surahs" -> IndexList(juzSurahs.map{it.name},loading,error,palette,Modifier.padding(pad),details=juzSurahs.map{"${it.verses} آية"}) { i -> origin="juz";openSurah(juzSurahs[i-1]) }
                    "surah_list" -> IndexList(chapters.map{it.name},loading,error,palette,Modifier.padding(pad),details=chapters.map{"${it.verses} آية"}) { i -> origin="surah";openSurah(chapters[i-1]) }
                    "surah_pages" -> PageGallery(surahPages,palette,Modifier.padding(pad),loading,error){p->pageStart=p;screen="reader"}
                    "search" -> SearchScreen(searchText,{searchText=it},searchResults,loading,error,palette,chapters,Modifier.padding(pad),::runSearch){p->pageStart=p;screen="reader"}
                    "bookmarks" -> IndexList(bookmarks.map{"صفحة $it"},loading,"",palette,Modifier.padding(pad)){i->pageStart=bookmarks[i-1];screen="reader"}
                    "listen" -> AudioScreen(chapters,Modifier.padding(pad),repo)
                    "settings" -> Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text("المظهر والألوان",fontSize=20.sp,fontWeight=FontWeight.Bold,color=colors.primary)
                        palettes.forEachIndexed { i,p -> Card(Modifier.fillMaxWidth().padding(top=10.dp).clickable{paletteIndex=i;prefs.edit().putInt("palette",i).apply()},colors=CardDefaults.cardColors(containerColor=colors.surface)) {
                            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text(p.name,Modifier.weight(1f));RadioButton(paletteIndex==i,{paletteIndex=i;prefs.edit().putInt("palette",i).apply()})}
                        } }
                        Card(Modifier.fillMaxWidth().padding(top=12.dp),colors=CardDefaults.cardColors(containerColor=colors.surface)) {
                            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text("الوضع الليلي",Modifier.weight(1f),fontWeight=FontWeight.Medium)
                                Switch(darkMode,{darkMode=it;prefs.edit().putBoolean("dark_mode",it).apply()})
                            }
                        }
                        Text("يُحفظ آخر موضع وشاشة كنت تستخدمها تلقائيًا على هذا الجهاز.",Modifier.padding(top=18.dp),color=colors.onSurface.copy(alpha=.65f))
                    }
                }
            }
        }
    }
}

@Composable
private fun IndexList(items:List<String>,loading:Boolean,error:String,p:Palette,modifier:Modifier=Modifier,details:List<String> = emptyList(),onSelect:(Int)->Unit) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal=14.dp, vertical=12.dp)) {
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.primary)
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(8.dp))
        LazyColumn(contentPadding=PaddingValues(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            itemsIndexed(items) { index,item ->
                Card(Modifier.fillMaxWidth().clickable{onSelect(index+1)},colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(12.dp),elevation=CardDefaults.cardElevation(1.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(p.primary.copy(alpha=.10f),RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center) {
                            Text((index+1).toString(),color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold,fontSize=14.sp)
                        }
                        Column(Modifier.weight(1f).padding(horizontal=13.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                            Text(item,color=MaterialTheme.colorScheme.onSurface,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                            if(details.getOrNull(index)!=null) Text(details[index],color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                        }
                        Text("‹",color=MaterialTheme.colorScheme.secondary,fontSize=25.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageGallery(pages:List<Int>,p:Palette,modifier:Modifier=Modifier,loading:Boolean,error:String,onOpen:(Int)->Unit) {
    Column(modifier.fillMaxSize().padding(12.dp)) {
        Text("صفحات السورة",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold,fontSize=18.sp,modifier=Modifier.padding(8.dp))
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        LazyVerticalGrid(columns=GridCells.Fixed(2),contentPadding=PaddingValues(5.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(pages.size) { i ->
                Card(Modifier.fillMaxWidth().clickable{onOpen(pages[i])},colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(12.dp),elevation=CardDefaults.cardElevation(1.dp)) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(7.dp)) {
                        AsyncImage(model="file:///android_asset/mushaf_pages/${pages[i]}.png",contentDescription="صفحة المصحف ${pages[i]}",modifier=Modifier.fillMaxWidth().height(190.dp))
                        Text("صفحة ${pages[i]}",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(7.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderScreen(initialPage:Int,p:Palette,modifier:Modifier=Modifier,tools:Boolean,isBookmarked:Boolean,onTap:()->Unit,onPage:(Int)->Unit,onBookmark:(Int)->Unit,onTools:(String)->Unit) {
    val pager= rememberPagerState(initialPage=initialPage-1,pageCount={604})
    LaunchedEffect(initialPage) {
        val target=(initialPage-1).coerceIn(0,603)
        if (pager.currentPage != target) pager.scrollToPage(target)
    }
    LaunchedEffect(pager.currentPage) { onPage(pager.currentPage+1) }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
            HorizontalPager(state=pager,modifier=Modifier.weight(1f).fillMaxWidth()) { index ->
                Box(Modifier.fillMaxSize().padding(horizontal=3.dp,vertical=2.dp)) {
                    AsyncImage(model="file:///android_asset/mushaf_pages/${index+1}.png",contentDescription="صفحة المصحف ${index+1}",modifier=Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().pointerInput(index) { detectTapGestures(onTap={onTap()}) })
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=7.dp)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("صفحة ${pager.currentPage+1} من 604",color=MaterialTheme.colorScheme.primary,fontSize=13.sp)
                    Text("${((pager.currentPage+1)*100/604)}٪",color=MaterialTheme.colorScheme.primary,fontSize=13.sp)
                }
                LinearProgressIndicator(progress={(pager.currentPage+1)/604f},modifier=Modifier.fillMaxWidth().padding(top=5.dp))
            }
        }
        AnimatedVisibility(visible=tools,modifier=Modifier.align(Alignment.BottomCenter),enter=slideInVertically{it}+fadeIn(),exit=slideOutVertically{it}+fadeOut()) {
            Card(Modifier.fillMaxWidth().padding(12.dp),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(8.dp)) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={onTools("surah_list")}) { Text("الفهرس") }
                        TextButton(onClick={onTools("juz_list")}) { Text("الأجزاء") }
                        IconButton(onClick={onTools("search")}) { Icon(Icons.Default.Search,"بحث") }
                        IconButton(onClick={onTools("settings")}) { Icon(Icons.Default.Settings,"الإعدادات") }
                        IconButton(onClick={onBookmark(pager.currentPage+1)}) { Icon(Icons.Default.Bookmark,if(isBookmarked)"إزالة العلامة" else "إضافة علامة",tint=if(isBookmarked) p.accent else MaterialTheme.colorScheme.primary) }
                        IconButton(onClick={onTools("listen")}) { Icon(Icons.Default.MusicNote,"الاستماع للقرآن الكريم",tint=MaterialTheme.colorScheme.primary) }
                    }
                    TextButton(onClick={onTools("bookmarks")},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text("علاماتي المرجعية") }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(query:String,onQuery:(String)->Unit,results:List<SearchHit>,loading:Boolean,error:String,p:Palette,chapters:List<Chapter>,modifier:Modifier=Modifier,onSearch:(String)->Unit,onOpen:(Int)->Unit) {
    LaunchedEffect(query) {
        if(query.isNotBlank()) { delay(450); onSearch(query) }
    }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(value=query,onValueChange=onQuery,modifier=Modifier.fillMaxWidth(),label={Text("اكتب كلمة أو عبارة من القرآن")},singleLine=true)
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=8.dp))
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        if(query.isNotBlank() && !loading && error.isBlank() && results.isEmpty()) Text("لا توجد نتائج مطابقة",modifier=Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onSurface.copy(alpha=.7f))
        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=10.dp)) {
            items(results) { hit -> Card(Modifier.fillMaxWidth().clickable{onOpen(hit.page)},colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                val verseCount=chapters.firstOrNull { it.name==hit.surah }?.verses
                Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(hit.text,color=MaterialTheme.colorScheme.onSurface,fontSize=19.sp)
                        Text("${hit.surah} • الآية ${hit.ayah}" + (verseCount?.let { " • عدد آيات السورة $it" } ?: ""),color=p.primary,fontSize=13.sp)
                    }
                    Text("صفحة ${hit.page}",color=p.accent,fontWeight=FontWeight.Bold,fontSize=12.sp)
                }
            } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioScreen(chapters:List<Chapter>,modifier:Modifier=Modifier,repo:QuranRepository) {
    val context=LocalContext.current
    val player= remember { ExoPlayer.Builder(context).build() }
    var editions by remember { mutableStateOf(emptyList<AudioEdition>()) }
    var selectedEdition by remember { mutableStateOf<AudioEdition?>(null) }
    var selectedChapterId by remember { mutableIntStateOf(1) }
    var audioAyahs by remember { mutableStateOf(emptyList<AudioAyah>()) }
    var fromAyah by remember { mutableStateOf("1") }
    var toAyah by remember { mutableStateOf("7") }
    var repeatCount by remember { mutableIntStateOf(1) }
    var showReciters by remember { mutableStateOf(false) }
    var showSurahs by remember { mutableStateOf(false) }
    var showRepeats by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    var currentAyah by remember { mutableIntStateOf(0) }
    val chapter=chapters.firstOrNull { it.id==selectedChapterId }
    val scope= rememberCoroutineScope()

    DisposableEffect(player) {
        val listener=object:Player.Listener {
            override fun onIsPlayingChanged(isPlaying:Boolean) { playing=isPlaying }
            override fun onMediaItemTransition(mediaItem:MediaItem?,reason:Int) {
                currentAyah=mediaItem?.mediaId?.substringAfter(":")?.toIntOrNull() ?: 0
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(Unit) {
        loading=true
        try {
            editions=repo.getAudioEditions()
            selectedEdition=editions.firstOrNull()
            if(editions.isEmpty()) error="لم يتم العثور على قرّاء متاحين حاليًا."
        } catch(e:Exception) { error="تعذر تحميل قائمة القرّاء. تحقق من اتصال الإنترنت." }
        loading=false
    }
    LaunchedEffect(selectedChapterId,selectedEdition?.identifier) {
        val edition=selectedEdition ?: return@LaunchedEffect
        loading=true; error=""
        try {
            audioAyahs=repo.getSurahAudio(selectedChapterId,edition.identifier)
            fromAyah="1"
            toAyah=(chapters.firstOrNull{it.id==selectedChapterId}?.verses ?: 7).toString()
        } catch(e:Exception) {
            audioAyahs=emptyList()
            error="تعذر تحميل التلاوة لهذا القارئ. جرّب قارئًا آخر أو تحقق من الإنترنت."
        }
        loading=false
    }
    fun startPlayback() {
        val start=fromAyah.toIntOrNull() ?: 1
        val end=toAyah.toIntOrNull() ?: (chapter?.verses ?: 1)
        val maxAyah=chapter?.verses ?: 1
        if(start !in 1..maxAyah || end !in start..maxAyah) {
            error="حدد نطاق آيات صحيحًا داخل السورة."
            return
        }
        val selected=audioAyahs.filter { it.numberInSurah in start..end }
        if(selected.size != end-start+1) {
            error="بعض ملفات التلاوة غير متاحة لهذا القارئ في المقطع المحدد."
            return
        }
        val repeated=if(repeatCount==0) selected else List(repeatCount){selected}.flatten()
        val items=repeated.map { ayah ->
            MediaItem.Builder().setMediaId("$selectedChapterId:${ayah.numberInSurah}")
                .setUri(ayah.audioUrl).build()
        }
        player.stop()
        player.setMediaItems(items)
        player.prepare()
        player.play()
        currentAyah=start
        error=""
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("اختر القارئ",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                Box {
                    OutlinedButton(onClick={showReciters=true},modifier=Modifier.fillMaxWidth()) {
                        Text(selectedEdition?.name ?: "اختر الشيخ")
                    }
                    DropdownMenu(expanded=showReciters,onDismissRequest={showReciters=false},modifier=Modifier.heightIn(max=360.dp)) {
                        editions.forEach { edition ->
                            DropdownMenuItem(text={Text(edition.name)},onClick={showReciters=false;selectedEdition=edition})
                        }
                    }
                }
                Text("اختر السورة",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                Box {
                    OutlinedButton(onClick={showSurahs=true},modifier=Modifier.fillMaxWidth()) {
                        Text(chapter?.let{"سورة ${it.name}"} ?: "اختر السورة")
                    }
                    DropdownMenu(expanded=showSurahs,onDismissRequest={showSurahs=false},modifier=Modifier.heightIn(max=420.dp)) {
                        chapters.forEach { item ->
                            DropdownMenuItem(text={Text(item.name)},onClick={showSurahs=false;selectedChapterId=item.id})
                        }
                    }
                }
                Text("حدد الآيات",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value=fromAyah,onValueChange={fromAyah=it.filter(Char::isDigit)},modifier=Modifier.weight(1f),label={Text("من آية")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                    OutlinedTextField(value=toAyah,onValueChange={toAyah=it.filter(Char::isDigit)},modifier=Modifier.weight(1f),label={Text("إلى آية")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                }
                Text("التكرار",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                Box {
                    OutlinedButton(onClick={showRepeats=true},modifier=Modifier.fillMaxWidth()) {
                        Text(when(repeatCount){0->"تكرار مستمر";1->"مرة واحدة";else->"${repeatCount} مرات"})
                    }
                    DropdownMenu(expanded=showRepeats,onDismissRequest={showRepeats=false}) {
                        listOf(1,2,3,5,0).forEach { count ->
                            DropdownMenuItem(text={Text(when(count){0->"تكرار مستمر";1->"مرة واحدة";else->"${count} مرات"})},onClick={showRepeats=false;repeatCount=count})
                        }
                    }
                }
                if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
                Button(onClick={startPlayback},modifier=Modifier.fillMaxWidth(),enabled=!loading && audioAyahs.isNotEmpty()) {
                    Icon(Icons.Default.PlayArrow,null)
                    Spacer(Modifier.width(8.dp))
                    Text("تشغيل التلاوة المحددة")
                }
            }
        }
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("يُقرأ الآن",color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(chapter?.name?.let{"سورة $it"} ?: "القرآن الكريم",fontWeight=FontWeight.Bold,fontSize=20.sp,color=MaterialTheme.colorScheme.primary)
                Text(if(currentAyah>0)"الآية $currentAyah" else "لم يبدأ التشغيل بعد",color=MaterialTheme.colorScheme.onSurface)
                Row(horizontalArrangement=Arrangement.spacedBy(24.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={player.seekToPreviousMediaItem()},enabled=player.mediaItemCount>0) { Icon(Icons.Default.SkipPrevious,"الآية السابقة") }
                    FilledIconButton(onClick={if(player.isPlaying) player.pause() else if(player.mediaItemCount>0) player.play() else startPlayback()}) {
                        Icon(if(playing) Icons.Default.Pause else Icons.Default.PlayArrow,if(playing)"إيقاف مؤقت" else "تشغيل")
                    }
                    IconButton(onClick={player.seekToNextMediaItem()},enabled=player.mediaItemCount>0) { Icon(Icons.Default.SkipNext,"الآية التالية") }
                    IconButton(onClick={player.stop();playing=false;currentAyah=0},enabled=player.mediaItemCount>0) { Icon(Icons.Default.Stop,"إيقاف") }
                }
                Text("يمكنك تغيير القارئ أو السورة أو نطاق الآيات ثم بدء تشغيل جديد.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
