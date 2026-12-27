package it.franco.canzoniere.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.franco.canzoniere.data.AppDatabase
import it.franco.canzoniere.data.AuthorGroup
import it.franco.canzoniere.data.SongEntity
import it.franco.canzoniere.util.AppUpdateClient
import it.franco.canzoniere.util.AppUpdateInfo
import it.franco.canzoniere.util.ChordFetchResult
import it.franco.canzoniere.util.ChordFetcherService
import it.franco.canzoniere.util.ItalianChordConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(val title: String, val categoryCode: String) {
    ITALIANA("Italiana", "ITALIANA"),
    ESTERI("Esteri", "ESTERI"),
    SCOUT("Scout & Branco", "SCOUT"),
    LITURGIA("Chiesa & Liturgia", "LITURGIA"),
}

@OptIn(ExperimentalCoroutinesApi::class)
class CanzoniereViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val dao = db.songDao()

    private val _isDatabaseReady = MutableStateFlow(false)
    val isDatabaseReady: StateFlow<Boolean> = _isDatabaseReady.asStateFlow()

    private val _campfireMode = MutableStateFlow(false)
    val campfireMode: StateFlow<Boolean> = _campfireMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTab = MutableStateFlow(MainTab.ITALIANA)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _onlyWithChords = MutableStateFlow(false)
    val onlyWithChords: StateFlow<Boolean> = _onlyWithChords.asStateFlow()

    // Italiana / Esteri: true = Vista Per Autore, false = Lista per Titolo
    private val _groupByAuthor = MutableStateFlow(true)
    val groupByAuthor: StateFlow<Boolean> = _groupByAuthor.asStateFlow()

    private val _selectedDecade = MutableStateFlow("ALL")
    val selectedDecade: StateFlow<String> = _selectedDecade.asStateFlow()

    private val _selectedAuthor = MutableStateFlow<AuthorGroup?>(null)
    val selectedAuthor: StateFlow<AuthorGroup?> = _selectedAuthor.asStateFlow()

    // Scout subfilter: ALL, Canti Scout, Giungla & Bosco, SCALETTA
    private val _scoutSubFilter = MutableStateFlow("ALL")
    val scoutSubFilter: StateFlow<String> = _scoutSubFilter.asStateFlow()

    // Liturgia subfilter: ALL, Canti Liturgici, Canoni di Taizé
    private val _liturgiaSubFilter = MutableStateFlow("ALL")
    val liturgiaSubFilter: StateFlow<String> = _liturgiaSubFilter.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    init {
        viewModelScope.launch {
            AppDatabase.seedDatabaseIfNeeded(getApplication(), db)
            _isDatabaseReady.value = true
        }
        viewModelScope.launch {
            _availableUpdate.value = AppUpdateClient().checkLatestRelease()
        }
    }

    val globalSearchResults: StateFlow<List<SongEntity>> = combine(
        _searchQuery,
        _onlyWithChords
    ) { q, onlyChords ->
        ItalianChordConverter.normalizeSearchText(q) to onlyChords
    }.flatMapLatest { (normQuery, onlyChords) ->
        if (normQuery.isBlank()) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else if (normQuery.length >= 3) {
            val ftsTokens = normQuery.split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { "$it*" }
            combine(
                dao.observeFilteredSongs(
                    category = "ALL",
                    subCategory = "ALL",
                    onlyWithChords = onlyChords,
                    query = normQuery
                ),
                dao.searchWithFts(ftsTokens)
            ) { fastHits, ftsHits ->
                val filteredFts = if (onlyChords) ftsHits.filter { it.hasChords } else ftsHits
                (fastHits + filteredFts).distinctBy { it.id }
            }
        } else {
            dao.observeFilteredSongs(
                category = "ALL",
                subCategory = "ALL",
                onlyWithChords = onlyChords,
                query = normQuery
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val authorGroups: StateFlow<List<AuthorGroup>> = combine(
        _selectedTab,
        _selectedDecade,
        _searchQuery
    ) { tab, decade, query ->
        Triple(tab.categoryCode, decade, ItalianChordConverter.normalizeSearchText(query))
    }.flatMapLatest { (cat, decade, normQ) ->
        dao.observeAuthorsByCategory(cat, decade, normQ)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedAuthorSongs: StateFlow<List<SongEntity>> = combine(
        _selectedTab,
        _selectedAuthor,
        _selectedDecade,
        _onlyWithChords
    ) { tab, author, decade, onlyChords ->
        listOf(tab.categoryCode, author?.authorNormalized ?: "", decade, onlyChords)
    }.flatMapLatest { params ->
        val cat = params[0] as String
        val authNorm = params[1] as String
        val decade = params[2] as String
        val onlyChords = params[3] as Boolean
        if (authNorm.isBlank()) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            dao.observeSongsByAuthor(cat, authNorm, decade, onlyChords)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentTabSongs: StateFlow<List<SongEntity>> = combine(
        _selectedTab,
        _scoutSubFilter,
        _liturgiaSubFilter,
        _selectedDecade,
        _onlyWithChords,
    ) { tab, scoutSub, litSub, decade, onlyChords ->
        val sub = when (tab) {
            MainTab.SCOUT -> if (scoutSub == "SCALETTA") "ALL" else scoutSub
            MainTab.LITURGIA -> litSub
            else -> decade
        }
        Triple(tab.categoryCode, sub, onlyChords)
    }.flatMapLatest { (cat, sub, onlyChords) ->
        dao.observeFilteredSongs(
            category = cat,
            subCategory = sub,
            onlyWithChords = onlyChords,
            query = ""
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val setlistSongs: StateFlow<List<SongEntity>> = dao.observeSetlist()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeSong(id: String): Flow<SongEntity?> = dao.observeSongById(id)

    fun toggleCampfireMode() {
        _campfireMode.value = !_campfireMode.value
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
        _selectedAuthor.value = null
    }

    fun toggleOnlyWithChords() {
        _onlyWithChords.value = !_onlyWithChords.value
    }

    fun toggleGroupByAuthor(byAuthor: Boolean) {
        _groupByAuthor.value = byAuthor
        if (!byAuthor) _selectedAuthor.value = null
    }

    fun selectDecade(decade: String) {
        _selectedDecade.value = decade
    }

    fun selectAuthor(author: AuthorGroup?) {
        _selectedAuthor.value = author
    }

    fun selectScoutSubFilter(sub: String) {
        _scoutSubFilter.value = sub
    }

    fun selectLiturgiaSubFilter(sub: String) {
        _liturgiaSubFilter.value = sub
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun dismissUpdate() {
        _availableUpdate.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun toggleSetlist(song: SongEntity) {
        viewModelScope.launch {
            if (song.setlistOrder != null) {
                dao.updateSetlistOrder(song.id, null)
                _toastMessage.value = "Rimossa dalla Scaletta Cerchio"
            } else {
                val nextOrder = dao.getMaxSetlistOrder() + 1
                dao.updateSetlistOrder(song.id, nextOrder)
                _toastMessage.value = "Aggiunta alla Scaletta Cerchio"
            }
        }
    }

    fun moveSetlistItem(items: List<SongEntity>, index: Int, delta: Int) {
        val target = index + delta
        if (index !in items.indices || target !in items.indices) return
        viewModelScope.launch {
            val a = items[index]
            val b = items[target]
            dao.updateSetlistOrder(a.id, target)
            dao.updateSetlistOrder(b.id, index)
        }
    }

    fun clearSetlist() {
        viewModelScope.launch {
            dao.clearSetlist()
            _toastMessage.value = "Scaletta Cerchio svuotata"
        }
    }

    fun saveDownloadedChords(songId: String, chordProText: String, source: String = "Offline Salvato") {
        viewModelScope.launch {
            val clean = ItalianChordConverter.convertRawTextToItalianChordPro(chordProText)
            dao.updateChords(songId, clean, source)
            _toastMessage.value = "Accordi italiani salvati offline!"
        }
    }

    suspend fun tryAutoFetchChords(song: SongEntity): ChordFetchResult {
        return ChordFetcherService.tryDirectAutoFetch(song.title, song.author, song.bpm, song.timeSignature)
    }

    fun updateTranspose(songId: String, semitones: Int) {
        viewModelScope.launch {
            dao.updateTranspose(songId, semitones.coerceIn(-11, 11))
        }
    }

    fun updateScrollSpeed(songId: String, speed: Float) {
        viewModelScope.launch {
            dao.updateScrollSpeed(songId, speed.coerceIn(0.2f, 4.0f))
        }
    }

    fun updateRhythm(songId: String, bpm: Int, timeSignature: String) {
        viewModelScope.launch {
            dao.updateRhythm(songId, bpm.coerceIn(40, 220), timeSignature)
        }
    }

    fun updateLocalAudioUri(songId: String, uri: String?) {
        viewModelScope.launch {
            dao.updateLocalAudioUri(songId, uri)
            _toastMessage.value = if (uri != null) "Traccia audio associata per allenamento!" else "Audio rimosso"
        }
    }

    fun toggleFavorite(song: SongEntity) {
        viewModelScope.launch {
            dao.updateFavorite(song.id, !song.isFavorite)
        }
    }

    fun addCustomSong(
        title: String,
        author: String,
        category: String,
        subCategory: String,
        rawChordText: String,
    ) {
        viewModelScope.launch {
            val converted = ItalianChordConverter.convertRawTextToItalianChordPro(rawChordText)
            val normT = ItalianChordConverter.normalizeSearchText(title)
            val normA = ItalianChordConverter.normalizeSearchText(author.ifBlank { "Autore Personalizzato" })
            val entity = SongEntity(
                id = "custom-${normA.replace(" ", "-")}-${normT.replace(" ", "-")}-${System.currentTimeMillis() % 10000}",
                title = title.trim(),
                titleNormalized = normT,
                author = author.ifBlank { "Autore Personalizzato" }.trim(),
                authorNormalized = normA,
                category = category,
                subCategory = subCategory,
                chordProText = converted,
                hasChords = converted.contains("[") && converted.contains("]"),
                source = "Manuale"
            )
            dao.upsertSongs(listOf(entity))
            _toastMessage.value = "Brano '${entity.title}' salvato offline!"
        }
    }

    suspend fun exportAllSongsJson(): String = withContext(Dispatchers.IO) {
        val snapshot = dao.getAllSongsSnapshot()
        ChordFetcherService.exportSongsToJson(snapshot)
    }

    fun importBackupJson(jsonText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val imported = ChordFetcherService.parseBackupOrPackageJson(jsonText)
                if (imported.isEmpty()) {
                    _toastMessage.value = "Nessun brano valido trovato nel file JSON."
                    return@launch
                }
                imported.chunked(200).forEach { chunk ->
                    dao.upsertSongs(chunk)
                }
                _toastMessage.value = "Importati ${imported.size} brani nel database offline!"
            } catch (e: Exception) {
                _toastMessage.value = "Errore importazione JSON: ${e.message}"
            }
        }
    }
}
