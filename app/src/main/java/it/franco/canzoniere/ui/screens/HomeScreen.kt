package it.franco.canzoniere.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.franco.canzoniere.data.AuthorGroup
import it.franco.canzoniere.data.SongEntity
import it.franco.canzoniere.ui.components.SongListSkeleton
import it.franco.canzoniere.ui.theme.CanzoniereThemeTokens
import it.franco.canzoniere.ui.theme.TabularNumberStyle
import it.franco.canzoniere.ui.viewmodel.CanzoniereViewModel
import it.franco.canzoniere.ui.viewmodel.MainTab
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: CanzoniereViewModel,
    onOpenSong: (songId: String, inSetlistMode: Boolean) -> Unit,
) {
    val isReady by viewModel.isDatabaseReady.collectAsStateWithLifecycle()
    val campfireMode by viewModel.campfireMode.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val onlyWithChords by viewModel.onlyWithChords.collectAsStateWithLifecycle()
    val groupByAuthor by viewModel.groupByAuthor.collectAsStateWithLifecycle()
    val selectedDecade by viewModel.selectedDecade.collectAsStateWithLifecycle()
    val selectedAuthor by viewModel.selectedAuthor.collectAsStateWithLifecycle()
    val scoutSubFilter by viewModel.scoutSubFilter.collectAsStateWithLifecycle()
    val liturgiaSubFilter by viewModel.liturgiaSubFilter.collectAsStateWithLifecycle()

    val globalResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
    val authors by viewModel.authorGroups.collectAsStateWithLifecycle()
    val authorSongs by viewModel.selectedAuthorSongs.collectAsStateWithLifecycle()
    val tabSongs by viewModel.currentTabSongs.collectAsStateWithLifecycle()
    val setlistSongs by viewModel.setlistSongs.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = CanzoniereThemeTokens.colors
    val scope = rememberCoroutineScope()
    var showMenu by remember { mutableStateOf(false) }
    var showAddSongDialog by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = viewModel.exportAllSongsJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    viewModel.showToast("Backup JSON esportato con successo!")
                } catch (e: Exception) {
                    viewModel.showToast("Errore esportazione: ${e.message}")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (!text.isNullOrBlank()) {
                        viewModel.importBackupJson(text)
                    }
                } catch (e: Exception) {
                    viewModel.showToast("Errore lettura JSON: ${e.message}")
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = colors.bgBase,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.bgGlass,
                        titleContentColor = colors.textPrimary
                    ),
                    title = {
                        Column {
                            Text(
                                text = "Chitarra & Branco",
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp
                            )
                            Text(
                                text = if (campfireMode) "Modalità Fuoco di Bivacco (OLED)" else "Canzoniere Offline 120Hz",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleCampfireMode()
                        }) {
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = "Modalità Fuoco di Bivacco",
                                tint = if (campfireMode) colors.accent else colors.textMuted
                            )
                        }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Aggiungi / Incolla Brano") },
                                leadingIcon = { Icon(Icons.Default.Add, null) },
                                onClick = {
                                    showMenu = false
                                    showAddSongDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Backup Completo JSON") },
                                leadingIcon = { Icon(Icons.Default.Backup, null) },
                                onClick = {
                                    showMenu = false
                                    exportJsonLauncher.launch("chitarra_e_branco_backup.json")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Importa / Ripristina JSON") },
                                leadingIcon = { Icon(Icons.Default.Restore, null) },
                                onClick = {
                                    showMenu = false
                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                        }
                    }
                }
                )
                HorizontalDivider(thickness = 1.dp, color = colors.borderGlass)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 1.dp, color = colors.borderGlass)
                NavigationBar(containerColor = colors.bgGlass) {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectTab(tab)
                            },
                        icon = {
                            when (tab) {
                                MainTab.SCOUT -> Box {
                                    Icon(Icons.Default.LocalFireDepartment, contentDescription = tab.title)
                                    if (setlistSongs.isNotEmpty()) {
                                        Badge(modifier = Modifier.align(Alignment.TopEnd)) {
                                            Text("${setlistSongs.size}")
                                        }
                                    }
                                }
                                MainTab.ITALIANA -> Icon(Icons.Default.LibraryMusic, contentDescription = tab.title)
                                MainTab.ESTERI -> Icon(Icons.Default.Person, contentDescription = tab.title)
                                MainTab.LITURGIA -> Icon(Icons.Default.LibraryMusic, contentDescription = tab.title)
                            }
                        },
                        label = {
                            Text(
                                text = when (tab) {
                                    MainTab.ITALIANA -> "Italiana"
                                    MainTab.ESTERI -> "Esteri"
                                    MainTab.SCOUT -> "Scout"
                                    MainTab.LITURGIA -> "Liturgia"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 11.sp
                            )
                        }
                    )
                }
            }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSongDialog = true },
                shape = CircleShape,
                containerColor = colors.accent,
                contentColor = colors.bgBase
            ) {
                Icon(Icons.Default.Add, contentDescription = "Aggiungi brano")
            }
        }
    ) { innerPadding ->
        if (!isReady) {
            SongListSkeleton(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Global Instant Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                placeholder = { Text("Cerca titolo o autore in tutto il canzoniere...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Cancella")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            // Quick global filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = onlyWithChords,
                    onClick = { viewModel.toggleOnlyWithChords() },
                    label = { Text("Solo Accordi Pronti") },
                    leadingIcon = {
                        Icon(Icons.Default.DownloadDone, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                if (selectedTab == MainTab.ITALIANA || selectedTab == MainTab.ESTERI) {
                    FilterChip(
                        selected = groupByAuthor,
                        onClick = { viewModel.toggleGroupByAuthor(true) },
                        label = { Text("Per Autore") }
                    )
                    FilterChip(
                        selected = !groupByAuthor,
                        onClick = { viewModel.toggleGroupByAuthor(false) },
                        label = { Text("Tutti i Brani") }
                    )
                }
            }

            // If user typed in global search (and not inside author filter), show instant global results
            if (searchQuery.isNotBlank() && selectedAuthor == null && !(groupByAuthor && (selectedTab == MainTab.ITALIANA || selectedTab == MainTab.ESTERI))) {
                Text(
                    text = "Risultati globali: ${globalResults.size}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
                SongListColumn(
                    songs = globalResults,
                    onOpenSong = { onOpenSong(it.id, false) },
                    onToggleSetlist = { viewModel.toggleSetlist(it) }
                )
            } else {
                when (selectedTab) {
                    MainTab.ITALIANA, MainTab.ESTERI -> {
                        val decades = listOf("ALL", "1960s", "1970s", "1980s", "1990s", "2000s", "2010s", "2020s")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            decades.forEach { dec ->
                                FilterChip(
                                    selected = selectedDecade == dec,
                                    onClick = { viewModel.selectDecade(dec) },
                                    label = { Text(if (dec == "ALL") "Tutti gli anni" else dec) }
                                )
                            }
                        }

                        if (groupByAuthor) {
                            val activeAuthor = selectedAuthor
                            if (activeAuthor == null) {
                                Text(
                                    text = "${authors.size} autori in catalogo",
                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                                )
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 92.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(
                                        items = authors,
                                        key = { it.authorNormalized },
                                        contentType = { "author_card" }
                                    ) { auth ->
                                        AuthorCard(
                                            author = auth,
                                            onClick = { viewModel.selectAuthor(auth) }
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { viewModel.selectAuthor(null) }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Torna agli autori")
                                    }
                                    Column {
                                        Text(activeAuthor.author, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        Text(
                                            "${authorSongs.size} brani visualizzati",
                                            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                SongListColumn(
                                    songs = authorSongs,
                                    onOpenSong = { onOpenSong(it.id, false) },
                                    onToggleSetlist = { viewModel.toggleSetlist(it) }
                                )
                            }
                        } else {
                            val filtered = if (searchQuery.isBlank()) tabSongs else globalResults
                            SongListColumn(
                                songs = filtered,
                                onOpenSong = { onOpenSong(it.id, false) },
                                onToggleSetlist = { viewModel.toggleSetlist(it) }
                            )
                        }
                    }

                    MainTab.SCOUT -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL" to "Tutti",
                                "Canti Scout" to "Canti Scout",
                                "Giungla & Bosco" to "Giungla & Bosco",
                                "SCALETTA" to "Scaletta Cerchio (${setlistSongs.size})"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = scoutSubFilter == key,
                                    onClick = { viewModel.selectScoutSubFilter(key) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        if (scoutSubFilter == "SCALETTA") {
                            SetlistSection(
                                setlist = setlistSongs,
                                onOpenSong = { id -> onOpenSong(id, true) },
                                onMove = { idx, delta -> viewModel.moveSetlistItem(setlistSongs, idx, delta) },
                                onRemove = { song -> viewModel.toggleSetlist(song) },
                                onClearAll = { viewModel.clearSetlist() }
                            )
                        } else {
                            SongListColumn(
                                songs = tabSongs,
                                onOpenSong = { onOpenSong(it.id, false) },
                                onToggleSetlist = { viewModel.toggleSetlist(it) }
                            )
                        }
                    }

                    MainTab.LITURGIA -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL" to "Tutti",
                                "Canti Liturgici" to "Canti Liturgici",
                                "Canoni di Taizé" to "Canoni di Taizé"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = liturgiaSubFilter == key,
                                    onClick = { viewModel.selectLiturgiaSubFilter(key) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        SongListColumn(
                            songs = tabSongs,
                            onOpenSong = { onOpenSong(it.id, false) },
                            onToggleSetlist = { viewModel.toggleSetlist(it) }
                        )
                    }
                }
            }
        }
    }

    if (showAddSongDialog) {
        AddCustomSongDialog(
            onDismiss = { showAddSongDialog = false },
            onSave = { title, author, category, subCat, raw ->
                viewModel.addCustomSong(title, author, category, subCat, raw)
                showAddSongDialog = false
            }
        )
    }
}

@Composable
private fun AuthorCard(
    author: AuthorGroup,
    onClick: () -> Unit,
) {
    val colors = CanzoniereThemeTokens.colors
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
        border = BorderStroke(1.dp, colors.borderGlass),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(author.author, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.textPrimary)
                Text(
                    text = "${author.totalCount} brani in catalogo" + (author.minYear?.let { " · dal $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                    color = colors.textMuted
                )
            }
            if (author.chordsCount > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.accentSubtle
                ) {
                    Text(
                        text = "${author.chordsCount} con accordi",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = colors.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun SongListColumn(
    songs: List<SongEntity>,
    onOpenSong: (SongEntity) -> Unit,
    onToggleSetlist: (SongEntity) -> Unit,
) {
    val colors = CanzoniereThemeTokens.colors
    if (songs.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
                border = BorderStroke(1.dp, colors.borderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted)
                    Text(
                        text = "Nessun brano trovato con questi filtri.",
                        color = colors.textMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(
            items = songs,
            key = { it.id },
            contentType = { "song_card" }
        ) { song ->
            SongItemCard(
                song = song,
                onClick = { onOpenSong(song) },
                onToggleSetlist = { onToggleSetlist(song) }
            )
        }
    }
}

@Composable
private fun SongItemCard(
    song: SongEntity,
    onClick: () -> Unit,
    onToggleSetlist: () -> Unit,
) {
    val colors = CanzoniereThemeTokens.colors
    val haptic = LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
        border = BorderStroke(1.dp, colors.borderGlass),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    append(song.author)
                    if (song.subCategory.isNotBlank()) append(" • ${song.subCategory}")
                    if (song.year != null) append(" (${song.year})")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (song.hasChords) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (song.hasChords) Icons.Default.DownloadDone else Icons.Default.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = if (song.hasChords) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (song.hasChords) "Offline OK" else "Scarica 1-Tap",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (song.hasChords) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Text(
                        text = "${song.timeSignature} · ${song.bpm} BPM",
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = colors.textMuted,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
            IconButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleSetlist()
            }) {
                Icon(
                    imageVector = if (song.setlistOrder != null) Icons.AutoMirrored.Filled.PlaylistAddCheck else Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = "Scaletta Cerchio",
                    tint = if (song.setlistOrder != null) colors.accent else colors.textMuted
                )
            }
        }
    }
}

@Composable
private fun SetlistSection(
    setlist: List<SongEntity>,
    onOpenSong: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (SongEntity) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                enabled = setlist.isNotEmpty(),
                onClick = { setlist.firstOrNull()?.let { onOpenSong(it.id) } }
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Avvia Cerchio")
            }
            OutlinedButton(
                enabled = setlist.isNotEmpty(),
                onClick = onClearAll
            ) {
                Icon(Icons.Default.Delete, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Svuota")
            }
        }
        if (setlist.isEmpty()) {
            val colors = CanzoniereThemeTokens.colors
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.TopStart
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = null,
                            tint = colors.textMuted
                        )
                        Text(
                            text = "Tocca l'icona scaletta sui canti per preparare il Cerchio.",
                            color = colors.textMuted,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            val colors = CanzoniereThemeTokens.colors
            val haptic = LocalHapticFeedback.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = setlist,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "setlist_card" }
                ) { index, song ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSong(song.id) },
                        colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}.",
                                style = TabularNumberStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = colors.accent
                                ),
                                modifier = Modifier.width(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.subCategory, style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                            }
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMove(index, -1)
                                }
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Su")
                            }
                            IconButton(
                                enabled = index < setlist.lastIndex,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMove(index, 1)
                                }
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Giù")
                            }
                            IconButton(onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRemove(song)
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Rimuovi")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCustomSongDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, author: String, category: String, subCategory: String, raw: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("ITALIANA") }
    var rawText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuovo Brano / Incolla da Ultimate Guitar", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titolo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Autore") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ITALIANA", "ESTERI", "SCOUT", "LITURGIA").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Incolla testo e accordi (C/Am/G o Do/Lam/Sol)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val sub = when (category) {
                        "SCOUT" -> "Canti Scout"
                        "LITURGIA" -> "Canti Liturgici"
                        else -> "Personalizzati"
                    }
                    onSave(title, author, category, sub, rawText)
                }
            ) {
                Text("Converti e Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}
