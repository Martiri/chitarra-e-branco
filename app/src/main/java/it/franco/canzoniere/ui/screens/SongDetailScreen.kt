package it.franco.canzoniere.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.franco.canzoniere.data.SongEntity
import it.franco.canzoniere.ui.components.ChordDiagramDialog
import it.franco.canzoniere.ui.components.InlineLoadingIndicator
import it.franco.canzoniere.ui.components.SongDetailSkeleton
import it.franco.canzoniere.ui.components.WebChordGrabberSheet
import it.franco.canzoniere.ui.theme.CanzoniereThemeTokens
import it.franco.canzoniere.ui.theme.TabularNumberStyle
import it.franco.canzoniere.ui.viewmodel.CanzoniereViewModel
import it.franco.canzoniere.util.ChordFetchResult
import it.franco.canzoniere.util.ChordLyricSegment
import it.franco.canzoniere.util.ItalianChordConverter
import it.franco.canzoniere.util.MetronomeEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SongDetailScreen(
    songId: String,
    inSetlistMode: Boolean,
    viewModel: CanzoniereViewModel,
    onBack: () -> Unit,
    onOpenSong: (String) -> Unit,
) {
    val songState by viewModel.observeSong(songId).collectAsStateWithLifecycle(initialValue = null)
    val setlistSongs by viewModel.setlistSongs.collectAsStateWithLifecycle()
    val campfireMode by viewModel.campfireMode.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = CanzoniereThemeTokens.colors
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    // Keep Screen Always Awake during performance / campfire
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val song = songState
    if (song == null) {
        SongDetailSkeleton(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bgBase)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        )
        return
    }

    var fontSizeSp by remember { mutableFloatStateOf(17f) }
    var autoScrollEnabled by remember { mutableStateOf(false) }
    var scrollSpeed by remember(song.id) { mutableFloatStateOf(song.scrollSpeed) }
    var selectedChordForDiagram by remember { mutableStateOf<String?>(null) }

    var showGrabberSheet by remember { mutableStateOf(false) }
    var grabberUrl by remember { mutableStateOf<String?>(null) }
    var grabberInitialRaw by remember { mutableStateOf("") }
    var isFetchingOnline by remember { mutableStateOf(false) }

    // Metronome
    val metronome = remember { MetronomeEngine() }
    val metroPlaying by metronome.isPlaying.collectAsStateWithLifecycle()
    val metroBeat by metronome.currentBeat.collectAsStateWithLifecycle()
    var metroSound by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        onDispose { metronome.stop() }
    }

    // Audio player ("Modalità Canzone Sotto")
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var audioPlaying by remember { mutableStateOf(false) }
    var audioSpeed by remember { mutableFloatStateOf(1.0f) }
    var audioPositionMs by remember { mutableIntStateOf(0) }
    var audioDurationMs by remember { mutableIntStateOf(0) }

    DisposableEffect(song.id, song.localAudioUri) {
        mediaPlayer?.release()
        mediaPlayer = null
        audioPlaying = false
        audioPositionMs = 0
        audioDurationMs = 0
        val uriStr = song.localAudioUri
        if (!uriStr.isNullOrBlank()) {
            try {
                val mp = MediaPlayer().apply {
                    setDataSource(context, Uri.parse(uriStr))
                    prepare()
                    playbackParams = playbackParams.setSpeed(audioSpeed)
                }
                mediaPlayer = mp
                audioDurationMs = mp.duration.coerceAtLeast(1)
            } catch (_: Exception) {
                viewModel.showToast("Impossibile aprire il file audio associato.")
            }
        }
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    LaunchedEffect(audioPlaying, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        while (isActive && audioPlaying) {
            try {
                if (mp.isPlaying) {
                    audioPositionMs = mp.currentPosition
                } else {
                    audioPlaying = false
                }
            } catch (_: Exception) {
                audioPlaying = false
            }
            delay(200)
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.updateLocalAudioUri(song.id, uri.toString())
        }
    }

    // 120Hz Smooth Auto-Scroll
    val scrollState = rememberScrollState()
    LaunchedEffect(autoScrollEnabled, scrollSpeed) {
        if (!autoScrollEnabled) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive && autoScrollEnabled) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = (frameNanos - lastNanos) / 1_000_000_000f
                    val deltaPx = (scrollSpeed * 42f) * dtSec
                    if (scrollState.value < scrollState.maxValue) {
                        scrollState.dispatchRawDelta(deltaPx)
                    } else {
                        autoScrollEnabled = false
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    val transposedChordPro = remember(song.chordProText, song.transposeSemitones) {
        ItalianChordConverter.transposeChordPro(song.chordProText, song.transposeSemitones)
    }
    val capoSuggestion = remember(song.chordProText, song.transposeSemitones) {
        ItalianChordConverter.suggestCapo(song.chordProText, song.transposeSemitones)
    }

    // Setlist sequential navigation
    val setlistIdx = if (inSetlistMode) setlistSongs.indexOfFirst { it.id == song.id } else -1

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
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                        }
                    },
                    title = {
                        Column {
                            Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${song.author}${song.year?.let { " ($it)" } ?: ""}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleCampfireMode()
                        }) {
                            Icon(
                                Icons.Default.LocalFireDepartment,
                                contentDescription = "Modalità Fuoco di Bivacco",
                                tint = if (campfireMode) colors.accent else colors.textMuted
                            )
                        }
                        IconButton(
                            onClick = {
                                grabberInitialRaw = song.chordProText
                                grabberUrl = null
                                showGrabberSheet = true
                            }
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Modifica / Cattura accordi")
                        }
                    }
                )
                HorizontalDivider(thickness = 1.dp, color = colors.borderGlass)
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 0.dp,
                color = colors.bgGlass
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HorizontalDivider(thickness = 1.dp, color = colors.borderGlass)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Transpose + Font + Auto-Scroll in FlowRow so controls never overlap on narrow screens
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Transpose -1 / +1
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.updateTranspose(song.id, song.transposeSemitones - 1)
                                    }
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Trasponi -1")
                                }
                                Text(
                                    text = "Tono ${if (song.transposeSemitones > 0) "+${song.transposeSemitones}" else song.transposeSemitones}",
                                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                )
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.updateTranspose(song.id, song.transposeSemitones + 1)
                                    }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Trasponi +1")
                                }
                            }

                            // Font A- / A+
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(13f) }) {
                                    Text("A-", fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(28f) }) {
                                    Text("A+", fontWeight = FontWeight.Bold)
                                }
                            }

                            // Auto-Scroll Toggle
                            FilterChip(
                                selected = autoScrollEnabled,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    autoScrollEnabled = !autoScrollEnabled
                                },
                                label = { Text(if (autoScrollEnabled) "Stop Scroll" else "Scroll 120Hz", fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (autoScrollEnabled) Icons.Default.Stop else Icons.Default.SlowMotionVideo,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }

                        if (autoScrollEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Velocità:", fontSize = 12.sp, color = colors.textMuted)
                                Slider(
                                    value = scrollSpeed,
                                    onValueChange = {
                                        scrollSpeed = it
                                        viewModel.updateScrollSpeed(song.id, it)
                                    },
                                    valueRange = 0.3f..3.5f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                )
                                Text(
                                    text = "${String.format(java.util.Locale.US, "%.1f", scrollSpeed)}x",
                                    style = TabularNumberStyle.copy(fontSize = 12.sp)
                                )
                            }
                        }

                        if (setlistIdx >= 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedButton(
                                    enabled = setlistIdx > 0,
                                    onClick = { onOpenSong(setlistSongs[setlistIdx - 1].id) }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
                                    Text("Precedente")
                                }
                                Text(
                                    text = "Cerchio ${setlistIdx + 1}/${setlistSongs.size}",
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold)
                                )
                                OutlinedButton(
                                    enabled = setlistIdx < setlistSongs.lastIndex,
                                    onClick = { onOpenSong(setlistSongs[setlistIdx + 1].id) }
                                ) {
                                    Text("Successivo")
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. BOX RITMO BASIC + METRONOMO
            RhythmBoxCard(
                song = song,
                metroPlaying = metroPlaying,
                metroBeat = metroBeat,
                metroSound = metroSound,
                onToggleMetro = {
                    metronome.toggle(scope, song.bpm, song.timeSignature, metroSound)
                },
                onToggleSound = {
                    metroSound = !metroSound
                    metronome.updateSettings(song.bpm, song.timeSignature, metroSound)
                },
                onBpmDelta = { delta ->
                    val nextBpm = (song.bpm + delta).coerceIn(40, 220)
                    viewModel.updateRhythm(song.id, nextBpm, song.timeSignature)
                    metronome.updateSettings(nextBpm, song.timeSignature, metroSound)
                },
                onToggleTimeSig = {
                    val nextTs = when (song.timeSignature) {
                        "4/4" -> "3/4"
                        "3/4" -> "6/8"
                        else -> "4/4"
                    }
                    viewModel.updateRhythm(song.id, song.bpm, nextTs)
                    metronome.updateSettings(song.bpm, nextTs, metroSound)
                }
            )

            // 2. MODALITÀ "CANZONE SOTTO" (MP3/M4A LOCALE A 0.75x/0.85x/1.0x + YOUTUBE)
            PracticeAudioPlayerCard(
                hasAudio = !song.localAudioUri.isNullOrBlank(),
                audioPlaying = audioPlaying,
                audioSpeed = audioSpeed,
                audioPositionMs = audioPositionMs,
                audioDurationMs = audioDurationMs,
                onPickAudio = {
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                },
                onTogglePlayPause = {
                    val mp = mediaPlayer ?: return@PracticeAudioPlayerCard
                    if (audioPlaying) {
                        mp.pause()
                        audioPlaying = false
                    } else {
                        mp.playbackParams = mp.playbackParams.setSpeed(audioSpeed)
                        mp.start()
                        audioPlaying = true
                    }
                },
                onSeekTo = { targetMs ->
                    mediaPlayer?.seekTo(targetMs)
                    audioPositionMs = targetMs
                },
                onSelectSpeed = { spd ->
                    audioSpeed = spd
                    mediaPlayer?.let { mp ->
                        try {
                            val wasPlaying = mp.isPlaying
                            mp.playbackParams = mp.playbackParams.setSpeed(spd)
                            if (!wasPlaying && mp.isPlaying) mp.pause()
                        } catch (_: Exception) {
                        }
                    }
                },
                onOpenYouTube = {
                    val query = Uri.encode("${song.title} ${song.author}")
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$query"))
                    context.startActivity(intent)
                }
            )

            // Capo suggestion chip if helpful
            if (capoSuggestion != null && song.hasChords) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = capoSuggestion,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            // 3. TESTO E ACCORDI CHORDPRO OR DOWNLOAD CTA
            if (!song.hasChords || transposedChordPro.isBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
                    border = BorderStroke(1.dp, colors.borderGlass),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Accordi non ancora salvati offline per questo brano.",
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Premi il pulsante qui sotto per cercarli online, tradurli automaticamente in notazione italiana (Do, Re, Mi...) e salvarli per sempre nel telefono.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                        Button(
                            enabled = !isFetchingOnline,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isFetchingOnline = true
                                scope.launch {
                                    when (val res = viewModel.tryAutoFetchChords(song)) {
                                        is ChordFetchResult.Success -> {
                                            viewModel.saveDownloadedChords(song.id, res.chordProText, "Auto-Fetch Online")
                                        }
                                        is ChordFetchResult.NeedsWebView -> {
                                            grabberUrl = res.searchUrl
                                            grabberInitialRaw = ""
                                            showGrabberSheet = true
                                        }
                                    }
                                    isFetchingOnline = false
                                }
                            }
                        ) {
                            if (isFetchingOnline) {
                                InlineLoadingIndicator()
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ricerca accordi...")
                            } else {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Scarica Accordi & Salva Offline", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                val lines = remember(transposedChordPro) { transposedChordPro.lines() }
                val chordColor = colors.accent
                val chordBg = colors.accentSubtle

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lines.forEach { line ->
                        if (line.isBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                        } else {
                            ChordProAlignedLine(
                                line = line,
                                fontSizeSp = fontSizeSp,
                                chordColor = chordColor,
                                chordBg = chordBg,
                                onChordClick = { chord ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedChordForDiagram = chord
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    selectedChordForDiagram?.let { ch ->
        ChordDiagramDialog(
            chordName = ch,
            onDismiss = { selectedChordForDiagram = null }
        )
    }

    if (showGrabberSheet) {
        WebChordGrabberSheet(
            songTitle = song.title,
            songAuthor = song.author,
            initialRawText = grabberInitialRaw,
            initialUrl = grabberUrl,
            onSaveChordPro = { converted ->
                viewModel.saveDownloadedChords(song.id, converted, "WebView / Manuale")
            },
            onDismiss = { showGrabberSheet = false }
        )
    }
}

@Composable
private fun RhythmBoxCard(
    song: SongEntity,
    metroPlaying: Boolean,
    metroBeat: Int,
    metroSound: Boolean,
    onToggleMetro: () -> Unit,
    onToggleSound: () -> Unit,
    onBpmDelta: (Int) -> Unit,
    onToggleTimeSig: () -> Unit,
) {
    val colors = CanzoniereThemeTokens.colors
    val haptic = LocalHapticFeedback.current
    val totalBeats = when {
        song.timeSignature.startsWith("3") -> 3
        song.timeSignature.startsWith("6") -> 6
        else -> 4
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
        border = BorderStroke(1.dp, colors.borderGlass),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.accentSubtle,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTimeSig()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(
                                text = song.timeSignature,
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, color = colors.accent)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBpmDelta(-5)
                            }
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "-5 BPM", modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = "${song.bpm} BPM",
                            style = TabularNumberStyle.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        )
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBpmDelta(5)
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "+5 BPM", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSound()
                        }
                    ) {
                        Icon(
                            imageVector = if (metroSound) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Suono metronomo",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    FilterChip(
                        selected = metroPlaying,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMetro()
                        },
                        label = { Text(if (metroPlaying) "Stop" else "Metro", fontSize = 12.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pennate: ${song.strummingPattern}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = colors.accent
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (b in 1..totalBeats) {
                        val active = metroPlaying && metroBeat == b
                        val beatScale by animateFloatAsState(
                            targetValue = if (active) 1.32f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "beat_scale_$b"
                        )
                        Box(
                            modifier = Modifier
                                .size(if (b == 1) 12.dp else 9.dp)
                                .graphicsLayer {
                                    scaleX = beatScale
                                    scaleY = beatScale
                                }
                                .clip(CircleShape)
                                .background(
                                    if (active) colors.accent
                                    else colors.borderSubtle
                                )
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeAudioPlayerCard(
    hasAudio: Boolean,
    audioPlaying: Boolean,
    audioSpeed: Float,
    audioPositionMs: Int,
    audioDurationMs: Int,
    onPickAudio: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onOpenYouTube: () -> Unit,
) {
    val colors = CanzoniereThemeTokens.colors
    val haptic = LocalHapticFeedback.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.bgSurface),
        border = BorderStroke(1.dp, colors.borderGlass),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Canzone Sotto (Allenamento)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onPickAudio) {
                        Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (hasAudio) "Cambia MP3" else "Scegli MP3/M4A", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onOpenYouTube) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("YouTube", fontSize = 12.sp)
                    }
                }
            }

            if (hasAudio) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onSeekTo((audioPositionMs - 5000).coerceAtLeast(0)) }) {
                        Icon(Icons.Default.Replay5, contentDescription = "-5s")
                    }
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (audioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pausa"
                        )
                    }
                    IconButton(onClick = { onSeekTo((audioPositionMs + 5000).coerceAtMost(audioDurationMs)) }) {
                        Icon(Icons.Default.Forward5, contentDescription = "+5s")
                    }
                    Slider(
                        value = audioPositionMs.toFloat(),
                        onValueChange = { onSeekTo(it.toInt()) },
                        valueRange = 0f..audioDurationMs.coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${formatAudioMs(audioPositionMs)}/${formatAudioMs(audioDurationMs)}",
                        style = TabularNumberStyle.copy(fontSize = 11.sp, color = colors.textMuted),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Velocità:", fontSize = 12.sp, color = colors.textMuted)
                    listOf(0.75f, 0.85f, 1.0f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(audioSpeed - spd) < 0.01f,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSpeed(spd)
                            },
                            label = { Text("${spd}x", style = TabularNumberStyle.copy(fontSize = 12.sp)) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordProAlignedLine(
    line: String,
    fontSizeSp: Float,
    chordColor: Color,
    chordBg: Color,
    onChordClick: (String) -> Unit,
) {
    val segments = remember(line) { ItalianChordConverter.parseChordProLine(line) }
    val hasAnyChord = remember(segments) { segments.any { !it.chord.isNullOrBlank() } }

    if (!hasAnyChord) {
        Text(
            text = line,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.35f).sp,
            fontWeight = if (line.trim().startsWith("Rit", ignoreCase = true)) FontWeight.Bold else FontWeight.Normal
        )
        return
    }

    // Group segments into atomic word clusters so mid-word chords don't break a word across lines
    val clusters = remember(segments) { groupSegmentsIntoWordClusters(segments) }
    val textMeasurer = rememberTextMeasurer()
    val lyricStyle = remember(fontSizeSp) {
        TextStyle(fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp * 1.25f).sp)
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        clusters.forEach { cluster ->
            val fullWord = remember(cluster) {
                cluster.joinToString("") { it.lyric }.ifEmpty { " " }
            }
            val chordOffsets = remember(cluster) {
                buildList {
                    var cursor = 0
                    for (seg in cluster) {
                        if (!seg.chord.isNullOrBlank()) {
                            add(cursor to seg.chord)
                        }
                        cursor += seg.lyric.length
                    }
                }
            }
            val measuredWord = remember(fullWord, lyricStyle) {
                textMeasurer.measure(fullWord, lyricStyle)
            }

            Layout(
                modifier = Modifier.align(Alignment.Bottom),
                content = {
                    chordOffsets.forEach { (_, chord) ->
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = chordBg,
                            modifier = Modifier
                                .padding(bottom = 2.dp)
                                .clickable { onChordClick(chord) }
                        ) {
                            Text(
                                text = chord,
                                color = chordColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = (fontSizeSp * 0.85f).sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = fullWord,
                        style = lyricStyle
                    )
                }
            ) { measurables, constraints ->
                val badgeCount = chordOffsets.size
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val badgePlaceables = measurables.take(badgeCount).map { it.measure(loose) }
                val textPlaceable = measurables.last().measure(loose)

                val badgeRowHeight = badgePlaceables.maxOfOrNull { it.height } ?: 0
                val xPositions = IntArray(badgeCount)
                var prevRight = 0
                badgePlaceables.forEachIndexed { i, p ->
                    val charIdx = chordOffsets[i].first.coerceIn(0, fullWord.length)
                    val rawX = if (fullWord.isNotEmpty() && charIdx < fullWord.length) {
                        measuredWord.getHorizontalPosition(charIdx, usePrimaryDirection = true).toInt()
                    } else {
                        textPlaceable.width
                    }
                    val x = maxOf(rawX, prevRight)
                    xPositions[i] = x
                    prevRight = x + p.width + 4
                }

                val maxBadgeRight = if (badgePlaceables.isEmpty()) 0 else prevRight - 4
                val totalWidth = maxOf(textPlaceable.width, maxBadgeRight)
                val totalHeight = badgeRowHeight + textPlaceable.height

                layout(totalWidth, totalHeight) {
                    badgePlaceables.forEachIndexed { i, p ->
                        p.placeRelative(xPositions[i], badgeRowHeight - p.height)
                    }
                    textPlaceable.placeRelative(0, badgeRowHeight)
                }
            }
        }
    }
}

private fun groupSegmentsIntoWordClusters(segments: List<ChordLyricSegment>): List<List<ChordLyricSegment>> {
    val result = mutableListOf<List<ChordLyricSegment>>()
    var currentCluster = mutableListOf<ChordLyricSegment>()

    for (seg in segments) {
        val parts = seg.lyric.split(Regex("(?<=\\s)"))
        if (parts.size <= 1) {
            currentCluster.add(seg)
            if (seg.lyric.endsWith(" ") || seg.lyric.isEmpty()) {
                result.add(currentCluster)
                currentCluster = mutableListOf()
            }
        } else {
            parts.forEachIndexed { idx, piece ->
                if (piece.isEmpty()) return@forEachIndexed
                val pieceSeg = ChordLyricSegment(chord = if (idx == 0) seg.chord else null, lyric = piece)
                currentCluster.add(pieceSeg)
                if (piece.endsWith(" ")) {
                    result.add(currentCluster)
                    currentCluster = mutableListOf()
                }
            }
        }
    }
    if (currentCluster.isNotEmpty()) {
        result.add(currentCluster)
    }
    return result
}

private fun formatAudioMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%d:%02d".format(mins, secs)
}
