package it.franco.canzoniere.util

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import it.franco.canzoniere.data.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class ChordFetchResult {
    data class Success(val chordProText: String, val sourceUrl: String) : ChordFetchResult()
    data class NeedsWebView(val searchUrl: String, val reason: String) : ChordFetchResult()
}

data class BackupSongJson(
    val id: String,
    val title: String,
    val author: String,
    val category: String,
    val subCategory: String,
    val year: Int? = null,
    val decade: String = "",
    val chordProText: String = "",
    val hasChords: Boolean = false,
    val timeSignature: String = "4/4",
    val bpm: Int = 100,
    val strummingPattern: String = "↓  ↓ ↑  ↑ ↓ ↑",
    val transposeSemitones: Int = 0,
    val scrollSpeed: Float = 1.0f,
    val localAudioUri: String? = null,
    val isFavorite: Boolean = false,
    val setlistOrder: Int? = null,
    val source: String = "Backup",
)

data class BackupEnvelope(
    val app: String = "ChitarraEBranco",
    val version: Int = 1,
    val songs: List<BackupSongJson> = emptyList(),
)

object ChordFetcherService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun buildGoogleSearchUrl(title: String, author: String): String {
        val query = "$title $author accordi chitarra"
        val encoded = URLEncoder.encode(query, "UTF-8")
        return "https://www.google.com/search?q=$encoded"
    }

    fun buildUltimateGuitarSearchUrl(title: String, author: String): String {
        val query = "$title $author"
        val encoded = URLEncoder.encode(query, "UTF-8")
        return "https://www.ultimate-guitar.com/search.php?search_type=title&value=$encoded"
    }

    private fun slugItalianSite(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val ascii = Regex("\\p{InCombiningDiacriticalMarks}+").replace(decomposed, "")
        return ascii.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
    }

    /**
     * Engine 1: Attempts direct fast HTTP extraction from open Italian chord pages
     * (e.g. accordiespartiti.it / skusku / direct search). Falls back gracefully to WebView
     * if anti-bot/JS rendering is required.
     */
    suspend fun tryDirectAutoFetch(title: String, author: String): ChordFetchResult = withContext(Dispatchers.IO) {
        val slugTitle = slugItalianSite(title)
        val slugAuthor = slugItalianSite(author)
        val candidates = listOf(
            "https://www.accordiespartiti.it/accordi/italiani/$slugAuthor/$slugTitle/",
            "https://www.accordiespartiti.it/accordi/$slugAuthor/$slugTitle/",
            "https://www.accordiespartiti.it/?s=${URLEncoder.encode("$title $author", "UTF-8")}",
        )

        for (url in candidates) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15; POCO F7) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val html = resp.body?.string() ?: return@use
                    val doc = Jsoup.parse(html, url)

                    // If it's a search page, grab the first result link
                    if (url.contains("?s=")) {
                        val firstHit = doc.select("article h2 a, .entry-title a").firstOrNull()?.attr("abs:href")
                        if (!firstHit.isNullOrBlank()) {
                            val subText = fetchPreBlockFromUrl(firstHit)
                            if (subText != null) {
                                return@withContext ChordFetchResult.Success(subText, firstHit)
                            }
                        }
                        return@use
                    }

                    val preText = extractBestChordBlock(doc.select("pre, .tab-content, .accordi, .entry-content pre").text())
                        ?: extractBestChordBlock(doc.select("pre").firstOrNull()?.wholeText())
                    if (preText != null) {
                        return@withContext ChordFetchResult.Success(preText, url)
                    }
                }
            } catch (_: Exception) {
                // Move to next candidate or WebView fallback
            }
        }
        ChordFetchResult.NeedsWebView(
            searchUrl = buildGoogleSearchUrl(title, author),
            reason = "Seleziona la versione migliore nel browser integrato e tocca 'Cattura Accordi'."
        )
    }

    private fun fetchPreBlockFromUrl(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15; POCO F7) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string() ?: return null
                val doc = Jsoup.parse(html, url)
                val block = doc.select("pre, code, [data-name=tab-content]").firstOrNull()?.wholeText()
                    ?: doc.select(".entry-content, .tab_content, .js-tab-content").firstOrNull()?.wholeText()
                extractBestChordBlock(block)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun extractBestChordBlock(rawBlock: String?): String? {
        if (rawBlock.isNullOrBlank() || rawBlock.length < 40) return null
        val converted = ItalianChordConverter.convertRawTextToItalianChordPro(rawBlock)
        val chordCount = Regex("\\[[^\\]]+]").findAll(converted).count()
        return if (chordCount >= 3 && converted.lines().size >= 3) converted else null
    }

    fun exportSongsToJson(songs: List<SongEntity>): String {
        val dtos = songs.map { s ->
            BackupSongJson(
                id = s.id,
                title = s.title,
                author = s.author,
                category = s.category,
                subCategory = s.subCategory,
                year = s.year,
                decade = s.decade,
                chordProText = s.chordProText,
                hasChords = s.hasChords,
                timeSignature = s.timeSignature,
                bpm = s.bpm,
                strummingPattern = s.strummingPattern,
                transposeSemitones = s.transposeSemitones,
                scrollSpeed = s.scrollSpeed,
                localAudioUri = s.localAudioUri,
                isFavorite = s.isFavorite,
                setlistOrder = s.setlistOrder,
                source = s.source,
            )
        }
        return gson.toJson(BackupEnvelope(songs = dtos))
    }

    fun parseBackupOrPackageJson(jsonText: String): List<SongEntity> {
        val trimmed = jsonText.trim()
        val list: List<BackupSongJson> = if (trimmed.startsWith("[")) {
            val t = object : TypeToken<List<BackupSongJson>>() {}.type
            gson.fromJson(trimmed, t)
        } else {
            val env: BackupEnvelope = gson.fromJson(trimmed, BackupEnvelope::class.java)
            env.songs
        }
        return list.filter { it.title.isNotBlank() }.map { dto ->
            val converted = if (dto.chordProText.isNotBlank()) {
                ItalianChordConverter.convertRawTextToItalianChordPro(dto.chordProText)
            } else ""
            val hasChords = dto.hasChords || (converted.contains("[") && converted.contains("]"))
            SongEntity(
                id = dto.id.ifBlank {
                    "custom-${ItalianChordConverter.normalizeSearchText(dto.title).replace(" ", "-")}"
                },
                title = dto.title,
                titleNormalized = ItalianChordConverter.normalizeSearchText(dto.title),
                author = dto.author.ifBlank { "Autore Personalizzato" },
                authorNormalized = ItalianChordConverter.normalizeSearchText(dto.author.ifBlank { "Autore Personalizzato" }),
                category = dto.category.ifBlank { "ITALIANA" },
                subCategory = dto.subCategory.ifBlank { "Personalizzati" },
                year = dto.year,
                decade = dto.decade,
                chordProText = converted,
                hasChords = hasChords,
                timeSignature = dto.timeSignature.ifBlank { "4/4" },
                bpm = dto.bpm.coerceIn(40, 220),
                strummingPattern = dto.strummingPattern.ifBlank { "↓  ↓ ↑  ↑ ↓ ↑" },
                transposeSemitones = dto.transposeSemitones,
                scrollSpeed = dto.scrollSpeed,
                localAudioUri = dto.localAudioUri,
                isFavorite = dto.isFavorite,
                setlistOrder = dto.setlistOrder,
                source = dto.source.ifBlank { "JSON Import" },
            )
        }
    }
}
