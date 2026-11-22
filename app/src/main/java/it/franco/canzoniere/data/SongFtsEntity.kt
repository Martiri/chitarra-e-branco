package it.franco.canzoniere.data

import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = SongEntity::class)
@Entity(tableName = "songs_fts")
data class SongFtsEntity(
    val title: String,
    val author: String,
    val titleNormalized: String,
    val authorNormalized: String,
    val chordProText: String,
)
