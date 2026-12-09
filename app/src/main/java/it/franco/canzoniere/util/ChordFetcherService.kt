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
    suspend fun tryDirectAutoFetch(
        title: String,
        author: String,
        bpm: Int = 100,
        timeSignature: String = "4/4",
    ): ChordFetchResult = withContext(Dispatchers.IO) {
        val slugTitle = slugItalianSite(title)
        val slugAuthor = slugItalianSite(author)

        // Stadio 1: Accordi e Spartiti (wholeText su pre div.chiave)
        val accordiCandidates = listOf(
            "https://www.accordiespartiti.it/accordi/italiani/$slugAuthor/$slugTitle/",
            "https://www.accordiespartiti.it/accordi/$slugAuthor/$slugTitle/",
            "https://www.accordiespartiti.it/?s=${URLEncoder.encode("$title $author", "UTF-8")}",
        )
        for (url in accordiCandidates) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15; POCO F7) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val html = resp.body?.string() ?: return@use
                    val doc = Jsoup.parse(html, url)
                    if (url.contains("?s=")) {
                        val firstHit = doc.select("article h2 a, .entry-title a").firstOrNull()?.attr("abs:href")
                        if (!firstHit.isNullOrBlank()) {
                            val subText = fetchPreBlockFromUrl(firstHit)
                            if (subText != null) return@withContext ChordFetchResult.Success(subText, firstHit)
                        }
                        return@use
                    }
                    val preText = extractFromDocument(doc)
                    if (preText != null) return@withContext ChordFetchResult.Success(preText, url)
                }
            } catch (_: Exception) {
                // Next candidate
            }
        }

        // Stadio 2: CifraClub
        val cifraUrl = "https://www.cifraclub.com/$slugAuthor/$slugTitle/"
        try {
            val req = Request.Builder()
                .url(cifraUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15; POCO F7) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val html = resp.body?.string()
                    if (html != null) {
                        val doc = Jsoup.parse(html, cifraUrl)
                        val cifraText = extractFromDocument(doc)
                        if (cifraText != null) return@withContext ChordFetchResult.Success(cifraText, cifraUrl)
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to LRCLIB
        }

        // Stadio 3: Fallback Anti-Copyright LRCLIB + Progressione Armonica
        val lrcLyrics = fetchLrclibLyrics(title, author)
        if (!lrcLyrics.isNullOrBlank()) {
            val aligned = HarmonicLyricsAligner.associateProgressionWithLyrics(
                lyricsOrLrc = lrcLyrics,
                verseChords = listOf("Do", "Sol", "Lam", "Fa"),
                chorusChords = listOf("Fa", "Sol", "Do", "Lam"),
                bpm = bpm,
                timeSignature = timeSignature,
            )
            if (aligned.isNotBlank()) {
                return@withContext ChordFetchResult.Success(aligned, "https://lrclib.net")
            }
        }

        // Stadio 4: WebView fallback
        ChordFetchResult.NeedsWebView(
            searchUrl = buildGoogleSearchUrl(title, author),
            reason = "Seleziona la versione migliore nel browser integrato e tocca 'Cattura Accordi'."
        )
    }

    fun extractFromDocument(doc: org.jsoup.nodes.Document): String? {
        // CifraClub: article[data-chord-container=true] pre[data-chord-content=true]
        val cifraPre = doc.select("article[data-chord-container=true] pre[data-chord-content=true], pre[data-chord-content=true]").firstOrNull()
        if (cifraPre != null) {
            val divs = cifraPre.select("div")
            val raw = if (divs.isNotEmpty()) divs.joinToString("\n") { it.wholeText() } else cifraPre.wholeText()
            extractBestChordBlock(raw)?.let { return it }
        }
        // Accordi e Spartiti: pre div.chiave o pre con wholeText()
        val chiave = doc.select("pre div.chiave").firstOrNull()
        if (chiave != null) {
            extractBestChordBlock(chiave.wholeText())?.let { return it }
        }
        for (pre in doc.select("pre, .tab-content, .accordi, .entry-content pre")) {
            extractBestChordBlock(pre.wholeText())?.let { return it }
        }
        return null
    }

    private fun fetchLrclibLyrics(title: String, author: String): String? {
        val qTitle = URLEncoder.encode(title.replace(Regex("\\s*\\([^)]*\\)\\s*"), " ").trim(), "UTF-8")
        val qAuthor = URLEncoder.encode(author.split(",", "&").first().trim(), "UTF-8")
        val urls = listOf(
            "https://lrclib.net/api/get?artist_name=$qAuthor&track_name=$qTitle",
            "https://lrclib.net/api/search?q=$qAuthor+$qTitle",
        )
        for (u in urls) {
            try {
                val req = Request.Builder().url(u).header("User-Agent", "ChitarraEBranco/1.4.1").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
                    if (body.trimStart().startsWith("[")) {
                        val arr = com.google.gson.JsonParser.parseString(body).asJsonArray
                        val first = arr.firstOrNull()?.asJsonObject ?: return@use
                        val synced = first.get("syncedLyrics")?.takeIf { !it.isJsonNull }?.asString
                        val plain = first.get("plainLyrics")?.takeIf { !it.isJsonNull }?.asString
                        return synced ?: plain
                    } else {
                        val obj = com.google.gson.JsonParser.parseString(body).asJsonObject
                        val synced = obj.get("syncedLyrics")?.takeIf { !it.isJsonNull }?.asString
                        val plain = obj.get("plainLyrics")?.takeIf { !it.isJsonNull }?.asString
                        return synced ?: plain
                    }
                }
            } catch (_: Exception) {
                // next
            }
        }
        return null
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
