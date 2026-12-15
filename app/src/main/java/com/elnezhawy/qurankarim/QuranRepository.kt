package com.elnezhawy.qurankarim

import android.content.Context
import com.google.gson.JsonObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

private interface QuranService {
    @GET("chapters") suspend fun chapters(@Query("language") language: String = "ar"): JsonObject
    @GET("juzs") suspend fun juzs(): JsonObject
    @GET("verses/by_chapter/{id}") suspend fun chapterVerses(
        @Path("id") id: Int, @Query("language") language: String = "ar",
        @Query("words") words: Boolean = false, @Query("fields") fields: String = "text_uthmani",
        @Query("per_page") perPage: Int = 300
    ): JsonObject
    @GET("verses/by_juz/{id}") suspend fun juzVerses(
        @Path("id") id: Int, @Query("language") language: String = "ar",
        @Query("words") words: Boolean = false, @Query("fields") fields: String = "text_uthmani",
        @Query("per_page") perPage: Int = 300
    ): JsonObject
    @GET("verses/by_page/{page}") suspend fun pageVerses(
        @Path("page") page: Int, @Query("language") language: String = "ar",
        @Query("words") words: Boolean = false, @Query("fields") fields: String = "text_uthmani",
        @Query("per_page") perPage: Int = 50
    ): JsonObject
    @GET("search") suspend fun search(
        @Query("q") query: String, @Query("size") size: Int = 50,
        @Query("language") language: String = "ar"
    ): JsonObject
}

class QuranRepository(context: Context) {
    private val prefs = context.getSharedPreferences("quran_cache", Context.MODE_PRIVATE)
    private val service = Retrofit.Builder().baseUrl("https://api.quran.com/api/v4/")
        .addConverterFactory(GsonConverterFactory.create()).build().create(QuranService::class.java)

    suspend fun getChapters(): List<Chapter> = cached("chapters") {
        service.chapters().getAsJsonArray("chapters").map { el ->
            val o = el.asJsonObject
            Chapter(o.get("id").asInt, o.get("name_arabic").asString, o.get("verses_count").asInt, o.get("revelation_place").asString)
        }
    }
    suspend fun getJuzs(): List<Juz> = cached("juzs") {
        service.juzs().getAsJsonArray("juzs").map { el -> Juz(el.asJsonObject.get("juz_number").asInt) }
    }
    suspend fun getChapter(id: Int): List<Ayah> = cached("chapter_$id") { parseVerses(service.chapterVerses(id)) }
    suspend fun getJuz(id: Int): List<Ayah> = cached("juz_$id") { parseVerses(service.juzVerses(id)) }
    suspend fun getPage(page: Int): List<Ayah> {
        require(page in 1..604) { "رقم الصفحة يجب أن يكون بين 1 و604" }
        return cached("page_$page") { parseVerses(service.pageVerses(page)) }
    }
    suspend fun searchVerses(query: String): List<Ayah> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val response = service.search(cleanQuery)
        val results = response.getAsJsonObject("search")?.getAsJsonArray("results")
            ?: response.getAsJsonArray("results")
            ?: return emptyList()
        return results.mapNotNull { element ->
            val item = element.asJsonObject
            val key = item.get("verse_key")?.asString ?: return@mapNotNull null
            val text = item.get("text")?.asString
                ?: item.get("text_uthmani")?.asString
                ?: item.get("highlighted")?.asString
                ?: return@mapNotNull null
            Ayah(key, text)
        }
    }

    private fun parseVerses(json: JsonObject): List<Ayah> = json.getAsJsonArray("verses").map { el ->
        val o = el.asJsonObject
        Ayah(o.get("verse_key").asString, o.get("text_uthmani").asString)
    }

    private suspend inline fun <reified T> cached(key: String, crossinline load: suspend () -> T): T {
        try {
            val value = load()
            prefs.edit().putString(key, com.google.gson.Gson().toJson(value)).apply()
            return value
        } catch (e: Exception) {
            val raw = prefs.getString(key, null) ?: throw e
            return com.google.gson.Gson().fromJson(raw, object : com.google.gson.reflect.TypeToken<T>() {}.type)
        }
    }
}
