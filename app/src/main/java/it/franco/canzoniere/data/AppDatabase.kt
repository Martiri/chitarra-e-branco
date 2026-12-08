package it.franco.canzoniere.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import it.franco.canzoniere.util.ItalianChordConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Database(
    entities = [SongEntity::class, SongFtsEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun songDao(): SongDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private const val TARGET_SEED_VERSION = 4

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chitarra_branco.db"
                ).build().also { INSTANCE = it }
            }
        }

        private data class SeedAssetWrapper(
            val version: Int = 1,
            val count: Int = 0,
            val songs: List<SeedSongDto> = emptyList(),
        )

        data class SeedSongDto(
            val id: String,
            val title: String,
            val author: String = "",
            val category: String = "ITALIANA",
            val subCategory: String = "",
            val year: Int? = null,
            val decade: String = "",
            val chordProText: String = "",
            val hasChords: Boolean = false,
            val timeSignature: String = "4/4",
            val bpm: Int = 100,
            val strummingPattern: String = "↓  ↓ ↑  ↑ ↓ ↑",
            val source: String = "Database",
        )

        suspend fun seedDatabaseIfNeeded(context: Context, db: AppDatabase) = withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("canzoniere_seed", Context.MODE_PRIVATE)
            val seededVersion = prefs.getInt("seeded_version", 0)
            val dao = db.songDao()
            val existingCount = dao.countSongs()
            if (existingCount > 0 && seededVersion >= TARGET_SEED_VERSION) return@withContext

            val jsonText = context.assets.open("songs_db.json").bufferedReader().use { it.readText() }
            val wrapperType = object : TypeToken<SeedAssetWrapper>() {}.type
            val wrapper: SeedAssetWrapper = Gson().fromJson(jsonText, wrapperType)
            val entities = wrapper.songs.map { dto ->
                SongEntity(
                    id = dto.id,
                    title = dto.title,
                    titleNormalized = ItalianChordConverter.normalizeSearchText(dto.title),
                    author = dto.author,
                    authorNormalized = ItalianChordConverter.normalizeSearchText(dto.author),
                    category = dto.category,
                    subCategory = dto.subCategory,
                    year = dto.year,
                    decade = dto.decade,
                    chordProText = dto.chordProText,
                    hasChords = dto.hasChords,
                    timeSignature = dto.timeSignature,
                    bpm = dto.bpm,
                    strummingPattern = dto.strummingPattern,
                    source = dto.source,
                )
            }
            // Run bulk insert + chord refresh in a single SQLite transaction for fast startup
            db.withTransaction {
                entities.chunked(250).forEach { chunk ->
                    dao.insertAllIgnore(chunk)
                }
                if (existingCount > 0) {
                    entities.filter { it.hasChords && it.chordProText.isNotBlank() }.forEach { song ->
                        dao.refreshSeededChordsIfDefault(song.id, song.chordProText, song.source)
                    }
                }
            }
            prefs.edit().putInt("seeded_version", TARGET_SEED_VERSION).apply()
        }
    }
}
