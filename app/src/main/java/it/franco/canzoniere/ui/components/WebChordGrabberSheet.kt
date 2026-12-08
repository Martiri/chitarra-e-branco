package it.franco.canzoniere.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import it.franco.canzoniere.util.ChordFetchResult
import it.franco.canzoniere.util.HarmonicLyricsAligner
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import it.franco.canzoniere.ui.theme.CanzoniereThemeTokens
import it.franco.canzoniere.util.ChordFetcherService
import it.franco.canzoniere.util.ItalianChordConverter
import org.json.JSONTokener

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebChordGrabberSheet(
    songTitle: String,
    songAuthor: String,
    initialRawText: String = "",
    initialUrl: String? = null,
    onSaveChordPro: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember { mutableIntStateOf(if (initialRawText.isNotBlank()) 1 else 0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember {
        mutableStateOf(initialUrl ?: ChordFetcherService.buildGoogleSearchUrl(songTitle, songAuthor))
    }
    var rawPasteText by remember { mutableStateOf(initialRawText) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    val colors = CanzoniereThemeTokens.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxWidth()
                .height(640.dp),
            containerColor = colors.bgBase,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text("Accordi Online -> Offline", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("$songTitle — $songAuthor", fontSize = 12.sp, maxLines = 1)
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Chiudi")
                            }
                        }
                    )
                    TabRow(selectedTabIndex = selectedMode) {
                        Tab(
                            selected = selectedMode == 0,
                            onClick = { selectedMode = 0 },
                            text = { Text("Browser & Cattura") },
                            icon = { Icon(Icons.Default.Language, contentDescription = null) }
                        )
                        Tab(
                            selected = selectedMode == 1,
                            onClick = { selectedMode = 1 },
                            text = { Text("Incolla / Modifica") },
                            icon = { Icon(Icons.Default.ContentPaste, contentDescription = null) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (selectedMode == 0) {
                    FloatingActionButton(
                        onClick = {
                            val js = """
                                (function() {
                                  var cifra = document.querySelector('article[data-chord-container="true"] pre[data-chord-content="true"], pre[data-chord-content="true"]');
                                  if (cifra) {
                                    var divs = cifra.querySelectorAll('div');
                                    if (divs.length > 0) {
                                      return Array.from(divs).map(function(d){ return d.innerText || d.textContent || ''; }).join('\n');
                                    }
                                    return cifra.innerText || cifra.textContent || '';
                                  }
                                  var chiave = document.querySelector('pre div.chiave');
                                  if (chiave && (chiave.innerText || '').length > 40) {
                                    return chiave.innerText;
                                  }
                                  var candidates = [];
                                  var nodes = document.querySelectorAll('pre, code, [data-name="tab-content"], .tab-content, .js-tab-content, .accordi, article');
                                  for (var i = 0; i < nodes.length; i++) {
                                    var t = nodes[i].innerText || nodes[i].textContent || '';
                                    if (t.length > 60) candidates.push(t);
                                  }
                                  if (candidates.length === 0) {
                                    return document.body ? document.body.innerText : '';
                                  }
                                  candidates.sort(function(a,b){ return b.length - a.length; });
                                  return candidates[0];
                                })();
                            """.trimIndent()
                            webViewRef?.evaluateJavascript(js) { rawJson ->
                                try {
                                    val extracted = JSONTokener(rawJson).nextValue() as? String ?: ""
                                    if (extracted.isBlank()) {
                                        statusMessage = "Nessun testo trovato: apri la pagina della canzone e riprova."
                                    } else {
                                        val converted = ItalianChordConverter.convertRawTextToItalianChordPro(extracted)
                                        rawPasteText = converted
                                        selectedMode = 1
                                        statusMessage = "Accordi estratti e convertiti in notazione italiana! Verifica e premi Salva."
                                    }
                                } catch (e: Exception) {
                                    statusMessage = "Errore estrazione DOM: ${e.message}"
                                }
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.DownloadDone, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cattura Accordi", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                if (selectedMode == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = currentUrl.contains("google."),
                            onClick = {
                                val url = ChordFetcherService.buildGoogleSearchUrl(songTitle, songAuthor)
                                currentUrl = url
                                webViewRef?.loadUrl(url)
                            },
                            label = { Text("Google Accordi") }
                        )
                        FilterChip(
                            selected = currentUrl.contains("ultimate-guitar"),
                            onClick = {
                                val url = ChordFetcherService.buildUltimateGuitarSearchUrl(songTitle, songAuthor)
                                currentUrl = url
                                webViewRef?.loadUrl(url)
                            },
                            label = { Text("Ultimate Guitar") }
                        )
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            if (url != null) currentUrl = url
                                        }
                                    }
                                    loadUrl(currentUrl)
                                    webViewRef = this
                                }
                            }
                        )
                    }
                } else {
                    val convertedPreview = remember(rawPasteText) {
                        ItalianChordConverter.convertRawTextToItalianChordPro(rawPasteText)
                    }
                    val haptics = LocalHapticFeedback.current
                    val scope = rememberCoroutineScope()
                    var isRefetching by remember { mutableStateOf(false) }
                    var progressionMode by remember { mutableStateOf(false) }
                    var chordProgressionInput by remember { mutableStateOf("Do Sol Lam Fa") }

                    val effectivePreview = remember(rawPasteText, progressionMode, chordProgressionInput, convertedPreview) {
                        if (!progressionMode) {
                            convertedPreview
                        } else {
                            val chords = chordProgressionInput
                                .split(Regex("[\\s,;\\-|]+"))
                                .filter { it.isNotBlank() }
                                .map { ItalianChordConverter.normalizeChord(it) }
                            HarmonicLyricsAligner.associateProgressionWithLyrics(rawPasteText, chords)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                modifier = Modifier.heightIn(min = 48.dp),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    clipboard.getText()?.text?.let { clip ->
                                        rawPasteText = clip
                                        statusMessage = "Incollato dagli appunti e tradotto in accordi italiani."
                                    }
                                }
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Incolla")
                            }
                            OutlinedButton(
                                modifier = Modifier.heightIn(min = 48.dp),
                                enabled = !isRefetching,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isRefetching = true
                                    statusMessage = "Ricerca online su fonti aperte..."
                                    scope.launch {
                                        when (val res = ChordFetcherService.tryDirectAutoFetch(songTitle, songAuthor)) {
                                            is ChordFetchResult.Success -> {
                                                rawPasteText = ItalianChordConverter.convertRawTextToItalianChordPro(res.chordProText)
                                                progressionMode = false
                                                statusMessage = "Riscaricato da ${res.sourceUrl}"
                                            }
                                            is ChordFetchResult.NeedsWebView -> {
                                                statusMessage = "Nessuno spartito diretto trovato: usa il tab Browser."
                                            }
                                        }
                                        isRefetching = false
                                    }
                                }
                            ) {
                                Text(if (isRefetching) "..." else "Riscarica Online")
                            }
                            Button(
                                modifier = Modifier.heightIn(min = 48.dp),
                                enabled = effectivePreview.isNotBlank(),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSaveChordPro(effectivePreview)
                                    onDismiss()
                                }
                            ) {
                                Icon(Icons.Default.DownloadDone, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Salva")
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = progressionMode,
                                onClick = { progressionMode = !progressionMode },
                                label = { Text("Giro Accordi + Testo") }
                            )
                        }

                        if (progressionMode) {
                            OutlinedTextField(
                                value = chordProgressionInput,
                                onValueChange = { chordProgressionInput = it },
                                label = { Text("Giro accordi (es. Do Sol Lam Fa)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = rawPasteText,
                            onValueChange = { rawPasteText = it },
                            label = {
                                Text(
                                    if (progressionMode) "Testo fedele (o LRC con timestamp)"
                                    else "Testo + Accordi (anche inglesi C/Am/G o Ultimate Guitar)"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                        )

                        Text(
                            text = "Anteprima ChordPro Italiano:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = effectivePreview.ifBlank { "(L'anteprima apparirà qui...)" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
