package it.franco.canzoniere.data

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Immutable
data class AuthorGroup(
    val author: String,
    val authorNormalized: String,
    val totalCount: Int,
    val chordsCount: Int,
    val minYear: Int?,
)

@Dao
interface SongDao {

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun countSongs(): Int

    @Query("SELECT * FROM songs ORDER BY title ASC")
    suspend fun getAllSongsSnapshot(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    fun observeSongById(id: String): Flow<SongEntity?>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongById(id: String): SongEntity?

    @Query(
        """
        SELECT * FROM songs
        WHERE (:category = 'ALL' OR category = :category)
          AND (:subCategory = 'ALL' OR subCategory = :subCategory)
          AND (:onlyWithChords = 0 OR hasChords = 1)
          AND (
              :query = ''
              OR titleNormalized LIKE '%' || :query || '%'
              OR authorNormalized LIKE '%' || :query || '%'
          )
        ORDER BY hasChords DESC, title ASC
        """
    )
    fun observeFilteredSongs(
        category: String,
        subCategory: String,
        onlyWithChords: Boolean,
        query: String,
    ): Flow<List<SongEntity>>

    @Query(
        """
        SELECT songs.* FROM songs
        JOIN songs_fts ON songs.rowid = songs_fts.rowid
        WHERE songs_fts MATCH :ftsQuery
        ORDER BY hasChords DESC, title ASC
        LIMIT 120
        """
    )
    fun searchWithFts(ftsQuery: String): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM songs
        WHERE titleNormalized LIKE '%' || :query || '%'
           OR authorNormalized LIKE '%' || :query || '%'
        ORDER BY hasChords DESC,
                 CASE WHEN titleNormalized LIKE :query || '%' THEN 0
                      WHEN authorNormalized LIKE :query || '%' THEN 1
                      ELSE 2 END,
                 title ASC
        LIMIT 200
        """
    )
    fun searchGlobalFast(query: String): Flow<List<SongEntity>>

    @Query(
        """
        SELECT author,
               authorNormalized,
               COUNT(*) AS totalCount,
               SUM(CASE WHEN hasChords = 1 THEN 1 ELSE 0 END) AS chordsCount,
               MIN(year) AS minYear
        FROM songs
        WHERE category = :category
          AND (:decade = 'ALL' OR decade = :decade)
          AND (:query = '' OR authorNormalized LIKE '%' || :query || '%' OR titleNormalized LIKE '%' || :query || '%')
        GROUP BY authorNormalized
        ORDER BY author ASC
        """
    )
    fun observeAuthorsByCategory(
        category: String,
        decade: String,
        query: String,
    ): Flow<List<AuthorGroup>>

    @Query(
        """
        SELECT * FROM songs
        WHERE category = :category
          AND authorNormalized = :authorNormalized
          AND (:decade = 'ALL' OR decade = :decade)
          AND (:onlyWithChords = 0 OR hasChords = 1)
        ORDER BY hasChords DESC, year ASC, title ASC
        """
    )
    fun observeSongsByAuthor(
        category: String,
        authorNormalized: String,
        decade: String,
        onlyWithChords: Boolean,
    ): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE setlistOrder IS NOT NULL ORDER BY setlistOrder ASC")
    fun observeSetlist(): Flow<List<SongEntity>>

    @Query("SELECT COALESCE(MAX(setlistOrder), -1) FROM songs WHERE setlistOrder IS NOT NULL")
    suspend fun getMaxSetlistOrder(): Int

    @Query("UPDATE songs SET setlistOrder = :order WHERE id = :id")
    suspend fun updateSetlistOrder(id: String, order: Int?)

    @Query("UPDATE songs SET setlistOrder = NULL WHERE setlistOrder IS NOT NULL")
    suspend fun clearSetlist()

    @Query("UPDATE songs SET chordProText = :chordProText, hasChords = 1, source = :source WHERE id = :id")
    suspend fun updateChords(id: String, chordProText: String, source: String)

    @Query("UPDATE songs SET chordProText = :chordProText, hasChords = 1, source = :source WHERE id = :id AND (hasChords = 0 OR source IN ('CANZONIERE CFM.pdf', 'Preloaded Classic'))")
    suspend fun refreshSeededChordsIfDefault(id: String, chordProText: String, source: String)

    @Query("UPDATE songs SET transposeSemitones = :semitones WHERE id = :id")
    suspend fun updateTranspose(id: String, semitones: Int)

    @Query("UPDATE songs SET scrollSpeed = :speed WHERE id = :id")
    suspend fun updateScrollSpeed(id: String, speed: Float)

    @Query("UPDATE songs SET bpm = :bpm, timeSignature = :timeSignature WHERE id = :id")
    suspend fun updateRhythm(id: String, bpm: Int, timeSignature: String)

    @Query("UPDATE songs SET localAudioUri = :uri WHERE id = :id")
    suspend fun updateLocalAudioUri(id: String, uri: String?)

    @Query("UPDATE songs SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(songs: List<SongEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Update
    suspend fun updateSong(song: SongEntity)
}
