package com.elnezhawy.qurankarim

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.text.Normalizer

data class Chapter(val id:Int,val name:String,val verses:Int,val place:String)
data class Juz(val id:Int)
data class SearchHit(val text:String,val surah:String,val ayah:Int,val page:Int)
data class AudioEdition(val identifier:String,val name:String)
data class AudioAyah(val numberInSurah:Int,val audioUrl:String)

private interface AudioService {
    @GET("edition") suspend fun editions(
        @Query("format") format:String="audio",
        @Query("language") language:String="ar",
        @Query("type") type:String="versebyverse"
    ):JsonObject
    @GET("surah/{id}/{edition}") suspend fun surahAudio(
        @Path("id") id:Int,
        @Path("edition") edition:String
    ):JsonObject
}

private interface QuranService {
    @GET("chapters") suspend fun chapters(@Query("language") language:String="ar"):JsonObject
    @GET("juzs") suspend fun juzs():JsonObject
    @GET("verses/by_chapter/{id}") suspend fun chapterVerses(@Path("id") id:Int,@Query("language") language:String="ar",@Query("fields") fields:String="text_uthmani,page_number",@Query("per_page") perPage:Int=300):JsonObject
    @GET("verses/by_juz/{id}") suspend fun juzVerses(@Path("id") id:Int,@Query("language") language:String="ar",@Query("fields") fields:String="text_uthmani,page_number",@Query("per_page") perPage:Int=300,@Query("page") page:Int=1):JsonObject
    @GET("search") suspend fun search(@Query("q") query:String,@Query("size") size:Int=50):JsonObject
}

class QuranRepository(context:Context) {
    private val prefs=context.getSharedPreferences("quran_cache",Context.MODE_PRIVATE)
    private val service=Retrofit.Builder().baseUrl("https://api.quran.com/api/v4/").addConverterFactory(GsonConverterFactory.create()).build().create(QuranService::class.java)
    private val gson=com.google.gson.Gson()
    private val audioService=Retrofit.Builder().baseUrl("https://api.alquran.cloud/v1/")
        .addConverterFactory(GsonConverterFactory.create()).build().create(AudioService::class.java)

    suspend fun getAudioEditions():List<AudioEdition> {
        val items=audioService.editions().getAsJsonArray("data")
        return items.mapNotNull { item ->
            val o=item.asJsonObject
            val id=o.get("identifier")?.asString ?: return@mapNotNull null
            val display=o.get("name")?.asString?.takeIf { it.isNotBlank() }
                ?: o.get("englishName")?.asString ?: id
            AudioEdition(id,display)
        }.distinctBy { it.identifier }.sortedBy { it.name }
    }

    suspend fun getSurahAudio(chapterId:Int,edition:String):List<AudioAyah> {
        val ayahs=audioService.surahAudio(chapterId,edition).getAsJsonObject("data").getAsJsonArray("ayahs")
        return ayahs.mapNotNull { item ->
            val o=item.asJsonObject
            val url=o.get("audio")?.asString?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?: return@mapNotNull null
            AudioAyah(o.get("numberInSurah").asInt,url)
        }
    }

    fun cachedChapters():List<Chapter> = read("chapters")
    fun cachedJuzs():List<Juz> = read("juzs")
    suspend fun getChapters():List<Chapter> = cached("chapters") { service.chapters().getAsJsonArray("chapters").map { e->val o=e.asJsonObject;Chapter(o["id"].asInt,o["name_arabic"].asString,o["verses_count"].asInt,o["revelation_place"].asString) } }
    suspend fun getJuzs():List<Juz> = cached("juzs") { service.juzs().getAsJsonArray("juzs").map { Juz(it.asJsonObject["juz_number"].asInt) } }

    suspend fun getJuzSurahIds(id:Int):Set<Int> {
        val key="juz_surahs_v2_$id"; val old=prefs.getString(key,null)
        if(old!=null) return gson.fromJson(old,object:TypeToken<Set<Int>>(){}.type)
        val ids=linkedSetOf<Int>()
        // Fetch all verse pages so the surah list for a juz is never truncated.
        for (page in 1..10) {
            val verses=service.juzVerses(id,page=page).getAsJsonArray("verses")
            verses.forEach { verse ->
                ids.add(verse.asJsonObject["verse_key"].asString.substringBefore(":").toInt())
            }
            if (verses.size() < 300) break
        }
        prefs.edit().putString(key,gson.toJson(ids)).apply()
        return ids
    }
    suspend fun getChapterPages(id:Int):List<Int> = cached("chapter_pages_$id") {
        service.chapterVerses(id).getAsJsonArray("verses").map { it.asJsonObject["page_number"].asInt }.distinct().sorted()
    }
    private fun normalizeForExactSearch(value:String):String {
        val withoutMarks = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]"), "")
        return withoutMarks
            .replace('أ','ا').replace('إ','ا').replace('آ','ا')
            .replace('ى','ي').replace('ؤ','و').replace('ئ','ي')
            .replace(Regex("[^\\u0621-\\u064A\\s]"), " ")
            .replace(Regex("\\s+"), " ").trim()
    }

    suspend fun search(query:String):List<SearchHit> {
        val wanted=normalizeForExactSearch(query)
        if(wanted.isBlank()) return emptyList()
        val root=service.search(query)
        val verses=root.getAsJsonObject("search").getAsJsonArray("results")
        return verses.mapNotNull { el ->
            val o=el.asJsonObject
            val key=o.get("verse_key")?.asString ?: return@mapNotNull null
            val bits=key.split(":")
            val text=o.get("text_uthmani")?.asString ?: o.get("text")?.asString.orEmpty()
            if(!normalizeForExactSearch(text).contains(wanted)) return@mapNotNull null
            SearchHit(text,o.get("chapter_name")?.asString ?: "سورة ${bits[0]}",bits.getOrNull(1)?.toIntOrNull() ?: 0,o.get("page_number")?.asInt ?: 1)
        }
    }
    private inline fun <reified T> read(key:String):T {
        val raw=prefs.getString(key,null) ?: return when(T::class) { List::class-> emptyList<Any>() as T; else->emptyList<Any>() as T }
        return gson.fromJson(raw,object:TypeToken<T>(){}.type)
    }
    private suspend inline fun <reified T> cached(key:String,crossinline load:suspend()->T):T {
        try { val v=load();prefs.edit().putString(key,gson.toJson(v)).apply();return v }
        catch(e:Exception) { val raw=prefs.getString(key,null) ?: throw e;return gson.fromJson(raw,object:TypeToken<T>(){}.type) }
    }
}
