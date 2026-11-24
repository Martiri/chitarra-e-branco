package it.franco.canzoniere.data

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["authorNormalized"]),
        Index(value = ["titleNormalized"]),
        Index(value = ["category"]),
        Index(value = ["subCategory"]),
        Index(value = ["hasChords"]),
        Index(value = ["setlistOrder"]),
    ]
)
data class SongEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val titleNormalized: String,
    val author: String,
    val authorNormalized: String,
    val category: String, // ITALIANA, ESTERI, SCOUT, LITURGIA
    val subCategory: String, // 1960s..2020s, Canti Scout, Giungla & Bosco, Canti Liturgici, Canoni di Taizé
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
    val source: String = "Database",
)
