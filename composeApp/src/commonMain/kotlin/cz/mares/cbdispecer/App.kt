package cz.mares.cbdispecer

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun App(isPreview: Boolean = false, forceDarkPreview: Boolean? = null) {
    var themeMode by remember { mutableStateOf(if (isPreview) "auto" else platformLoadPref("theme_mode", "auto")) }
    val sysDark = isSystemInDarkTheme()
    val useDark = forceDarkPreview ?: when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> sysDark
    }

    val permRevision = if (isPreview) 0 else rememberPlatformPermissionRevision()
    val hasLocalNetPerm = if (isPreview) true else remember(permRevision) { platformHasLocalNetworkPermission() }

    var serverUrl1 by remember {
        mutableStateOf(
            if (isPreview) "http://192.168.100.27:17580"
            else normalizeServerUrl(platformLoadPref("server_url_1", "http://192.168.100.27:17580"))
        )
    }
    var serverUrl2 by remember { mutableStateOf(if (isPreview) "" else platformLoadPref("server_url_2", "")) }
    var activeSlot by remember { mutableStateOf(if (isPreview) 1 else (platformLoadPref("active_slot", "1").toIntOrNull() ?: 1)) }
    val activeBaseUrl = if (activeSlot == 2 && serverUrl2.isNotBlank()) normalizeServerUrl(serverUrl2) else normalizeServerUrl(serverUrl1)

    var showServerCfg by remember { mutableStateOf(false) }
    var urlDraft1 by remember { mutableStateOf(serverUrl1) }
    var urlDraft2 by remember { mutableStateOf(serverUrl2) }

    var status by remember { mutableStateOf(if (isPreview) buildSamplePreviewStatus() else DispecerStatus()) }
    var actionFeedback by remember { mutableStateOf("") }
    var showPreviewImg by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showLogs by remember { mutableStateOf(false) }

    var penInput by remember { mutableStateOf("20") }
    var attInput by remember { mutableStateOf("110") }
    var marInput by remember { mutableStateOf("0") }
    var limitsInitialized by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun fetchNow() {
        if (isPreview) return
        platformHttpGetText("$activeBaseUrl/api/status").onSuccess { raw ->
            val parsed = parseDispecerStatusJson(raw)
            status = parsed
            if (!limitsInitialized && parsed.bridgeOnline) {
                penInput = parsed.maxPenalty.toString()
                attInput = parsed.maxAttrition.toString()
                marInput = parsed.stopMargin.toString()
                limitsInitialized = true
            }
        }.onFailure { err ->
            val permHint = if (!platformHasLocalNetworkPermission()) {
                "Chybí povolení Místní síť v Androidu • klepni níže na Povolit přístup k místní síti"
            } else {
                "Nelze se spojit s PC ($activeBaseUrl) • zkontroluj Wi-Fi, VPN nebo oprávnění Místní síť (${err.message ?: "offline"})"
            }
            status = status.copy(online = false, engineNote = permHint)
        }
    }

    fun sendAction(jsonPayload: String, feedbackMsg: String = "") {
        if (isPreview) return
        if (feedbackMsg.isNotEmpty()) actionFeedback = feedbackMsg
        scope.launch {
            platformHttpPostJson("$activeBaseUrl/api/action", jsonPayload)
                .onSuccess { fetchNow() }
                .onFailure { err -> actionFeedback = "Chyba spojení se serverem: ${err.message ?: "nedostupný"}" }
        }
    }

    if (!isPreview) {
        LaunchedEffect(activeBaseUrl, permRevision) {
            limitsInitialized = false
            while (true) {
                fetchNow()
                delay(900L)
            }
        }
        LaunchedEffect(activeBaseUrl, showPreviewImg, permRevision) {
            while (showPreviewImg) {
                val ts = platformCurrentEpochMs()
                platformHttpGetBytes("$activeBaseUrl/api/screenshot.jpg?t=$ts").onSuccess { bytes ->
                    platformDecodeImage(bytes)?.let { previewBitmap = it }
                }
                delay(1600L)
            }
        }
    }

    MaterialTheme(colorScheme = if (useDark) DispecerDarkScheme else DispecerLightScheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeaderAndServerCard(
                        status = status,
                        activeBaseUrl = activeBaseUrl,
                        themeMode = themeMode,
                        onSelectTheme = { nextMode ->
                            themeMode = nextMode
                            if (!isPreview) platformSavePref("theme_mode", nextMode)
                        },
                        showServerCfg = showServerCfg,
                        onToggleCfg = {
                            urlDraft1 = serverUrl1
                            urlDraft2 = serverUrl2
                            showServerCfg = !showServerCfg
                        },
                        hasSecondSlot = serverUrl2.isNotBlank(),
                        activeSlot = activeSlot,
                        onToggleSlot = {
                            activeSlot = if (activeSlot == 1) 2 else 1
                            if (!isPreview) platformSavePref("active_slot", activeSlot.toString())
                        },
                        urlDraft1 = urlDraft1,
                        onDraft1Change = { urlDraft1 = it },
                        urlDraft2 = urlDraft2,
                        onDraft2Change = { urlDraft2 = it },
                        onSaveServers = {
                            serverUrl1 = normalizeServerUrl(urlDraft1)
                            serverUrl2 = if (urlDraft2.isBlank()) "" else normalizeServerUrl(urlDraft2)
                            if (activeSlot == 2 && serverUrl2.isBlank()) activeSlot = 1
                            if (!isPreview) {
                                platformSavePref("server_url_1", serverUrl1)
                                platformSavePref("server_url_2", serverUrl2)
                                platformSavePref("active_slot", activeSlot.toString())
                            }
                            showServerCfg = false
                            scope.launch { fetchNow() }
                        }
                    )

                    StatusSummaryCard(
                        status = status,
                        isPreview = isPreview,
                        hasLocalNetPerm = hasLocalNetPerm,
                        actionFeedback = actionFeedback,
                        onRequestPerm = { platformRequestLocalNetworkPermission() },
                        onRetryNow = { scope.launch { fetchNow() } },
                        onOpenAppSettings = { platformOpenAppSettings() }
                    )

                    MainControlsCard(
                        status = status,
                        onSendAction = ::sendAction
                    )

                    TargetsSectionCard(targets = status.targets)

                    LimitsSectionCard(
                        status = status,
                        penInput = penInput,
                        attInput = attInput,
                        marInput = marInput,
                        onPenChange = { penInput = it },
                        onAttChange = { attInput = it },
                        onMarChange = { marInput = it },
                        onLoadFromPc = {
                            penInput = status.maxPenalty.toString()
                            attInput = status.maxAttrition.toString()
                            marInput = status.stopMargin.toString()
                        },
                        onSaveToPc = {
                            val p = (penInput.toIntOrNull() ?: 20).coerceIn(0, 100)
                            val a = (attInput.toIntOrNull() ?: 110).coerceIn(1, 5000)
                            val m = (marInput.toIntOrNull() ?: 0).coerceIn(0, 50)
                            penInput = p.toString()
                            attInput = a.toString()
                            marInput = m.toString()
                            sendAction(
                                "{\"action\":\"browser_patch\",\"patch\":{\"maxPenalty\":$p,\"maxAttrition\":$a,\"stopMargin\":$m}}",
                                "Limity odeslány: postih $p %, oslabení $a, rezerva $m"
                            )
                        }
                    )

                    PreviewAndLogsCard(
                        showPreviewImg = showPreviewImg,
                        onTogglePreview = { showPreviewImg = !showPreviewImg },
                        previewBitmap = previewBitmap,
                        showLogs = showLogs,
                        onToggleLogs = { showLogs = !showLogs },
                        logs = status.logs
                    )

                    Text(
                        text = "© 2026 Created by Pavel Mareš",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun HeaderAndServerCard(
    status: DispecerStatus,
    activeBaseUrl: String,
    themeMode: String,
    onSelectTheme: (String) -> Unit,
    showServerCfg: Boolean,
    onToggleCfg: () -> Unit,
    hasSecondSlot: Boolean,
    activeSlot: Int,
    onToggleSlot: () -> Unit,
    urlDraft1: String,
    onDraft1Change: (String) -> Unit,
    urlDraft2: String,
    onDraft2Change: (String) -> Unit,
    onSaveServers: () -> Unit
) {
    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.weight(1f)
            ) {
                val dotCol = if (!status.online) ErrRed else if (status.autoToggle) OkGreenBright else WarnAmber
                Box(Modifier.size(11.dp).clip(CircleShape).background(dotCol))
                Shield3DLogo(Modifier.size(30.dp))
                Column {
                    val titleTxt = if (status.worldLabel.isNotBlank()) "CB Dispečer (${status.worldLabel})" else "CB Dispečer PM"
                    Text(titleTxt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (status.online) "Online • $activeBaseUrl" else "Čekám na spojení • $activeBaseUrl",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ThemeSelectorBar(themeMode, onSelectTheme)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryTileButton(
                label = if (showServerCfg) "🔼 Skrýt nastavení IP / VPN" else "⚙️ Nastavení IP / VPN serveru",
                highlighted = showServerCfg,
                modifier = Modifier.weight(1f),
                onClick = onToggleCfg
            )
            if (hasSecondSlot) {
                ActionTileButton(
                    label = if (activeSlot == 1) "🔄 Profil 1" else "🔄 Profil 2",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.primary,
                    borderColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier,
                    onClick = onToggleSlot
                )
            }
        }

        if (showServerCfg) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            OutlinedTextField(
                value = urlDraft1,
                onValueChange = onDraft1Change,
                label = { Text("Profil 1 (hlavní IP:port, např. 192.168.100.27:17580)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = urlDraft2,
                onValueChange = onDraft2Change,
                label = { Text("Profil 2 (volitelná 2. VPN IP:port)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (status.lanUrls.isNotEmpty()) {
                Text(
                    text = "Detekované IP na PC: ${status.lanUrls.joinToString(" | ")}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ActionTileButton(
                label = "💾 Uložit a připojit server",
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxWidth(),
                onClick = onSaveServers
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusSummaryCard(
    status: DispecerStatus,
    isPreview: Boolean,
    hasLocalNetPerm: Boolean,
    actionFeedback: String,
    onRequestPerm: () -> Unit,
    onRetryNow: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    DispecerCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val f9Col = if (status.autoToggle) OkGreenBright else WarnAmber
            StatusPill(if (status.autoToggle) "🟢 F9: ZAPNUTO" else "⏸ F9: VYPNUTO", f9Col, f9Col)
            val attStr = status.attrition?.toString() ?: "?"
            val limStr = if (status.ignoreLimits) "∞" else status.maxAttrition.toString()
            val attCol = if (!status.ignoreLimits && (status.attrition ?: 0) >= status.maxAttrition) ErrRed else OkGreenBright
            StatusPill("Oslabení: $attStr / $limStr", attCol, attCol)
            if (status.seasonRemainingTxt.isNotBlank()) {
                val seaCol = if (status.campCutoffActive) WarnAmber else OkGreenBright
                StatusPill("🏁 ${status.seasonRemainingTxt}", seaCol, seaCol)
            }
            val campsPart = if (status.sessionCampsBuilt > 0) " • 🏰 ${status.sessionCampsBuilt}" else ""
            StatusPill("Bojů: ${status.sessionFights}$campsPart", MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.onSurface)
        }

        Text(
            text = status.statusText.ifBlank { status.engineNote.ifBlank { status.cmd } },
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        val winInfo = when {
            !status.online -> "PC server nedostupný"
            !status.foeWindowFound -> "Prohlížeč s FoE neběží"
            status.foeForeground -> "Okno FoE v popředí"
            else -> "Okno FoE na pozadí (připraveno)"
        }
        val mapState = if (status.inCbMap) "Mapa CB aktivní" else "Mimo CB (město)"
        Text("$winInfo • $mapState • Povel: ${status.cmd}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (!hasLocalNetPerm) {
            ActionTileButton(
                label = "🔓 Povolit přístup k místní síti (Android)",
                containerColor = WarnAmber,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
                onClick = onRequestPerm
            )
        } else if (!status.online && !isPreview) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryTileButton(
                    label = "🔄 Zkusit spojit hned",
                    highlighted = true,
                    modifier = Modifier.weight(1f),
                    onClick = onRetryNow
                )
                SecondaryTileButton(
                    label = "⚙️ Oprávnění aplikace",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenAppSettings
                )
            }
        }

        if (actionFeedback.isNotBlank()) {
            Text(actionFeedback, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MainControlsCard(
    status: DispecerStatus,
    onSendAction: (String, String) -> Unit
) {
    DispecerCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTileButton(
                label = if (status.autoToggle) "⏸ Pozastavit F9" else "▶ Zapnout F9",
                containerColor = if (status.autoToggle) WarnAmber else OkGreen,
                contentColor = Color.White,
                modifier = Modifier.weight(1f)
            ) { onSendAction("{\"action\":\"toggle_auto\"}", "") }
            ActionTileButton(
                label = "🛑 Nouzový STOP",
                containerColor = ErrRed,
                contentColor = Color.White,
                modifier = Modifier.weight(1f)
            ) { onSendAction("{\"action\":\"emergency_stop\"}", "Odeslán Nouzový STOP") }
        }

        ActionTileButton(
            label = if (status.inCbMap) "✅ Mapa CB je otevřená (ověřit znovu)" else "⚔️ Vstoupit do CB z města",
            containerColor = if (status.inCbMap) MaterialTheme.colorScheme.surfaceVariant else AccentCyanLight,
            contentColor = if (status.inCbMap) OkGreenBright else Color.White,
            borderColor = if (status.inCbMap) OkGreenBright else AccentCyanLight,
            modifier = Modifier.fillMaxWidth()
        ) {
            onSendAction("{\"action\":\"enter_cb\"}", "Otevírám Cechovní bitvy na PC (${status.cbEntryX}, ${status.cbEntryY})...")
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryTileButton("🌐 Probudit / FoE", modifier = Modifier.weight(1f)) {
                onSendAction("{\"action\":\"wake_foe\"}", "Probouzím prohlížeč s FoE...")
            }
            SecondaryTileButton("🧭 Srovnat (LT)", modifier = Modifier.weight(1f)) {
                onSendAction("{\"action\":\"align_lt\"}", "Srovnávám mapu CB na LT...")
            }
        }
    }

    DispecerCard {
        val modeActive = status.fightUnmarked
        SecondaryTileButton(
            label = if (modeActive) "🗺️ Cíl: VŠECHNY OTEVŘENÉ (🎯 přednost)" else "🎯 Cíl: JEN TERČE (+ ruční)",
            highlighted = modeActive,
            modifier = Modifier.fillMaxWidth()
        ) { onSendAction("{\"action\":\"browser_patch\",\"patch\":{\"fightUnmarked\":${!modeActive}}}", "") }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryTileButton(
                label = if (status.ignoreLimits) "♾️ Bez limitů: ZAP" else "♾️ Bez limitů: VYP",
                highlighted = status.ignoreLimits,
                modifier = Modifier.weight(1f)
            ) { onSendAction("{\"action\":\"browser_patch\",\"patch\":{\"ignoreLimits\":${!status.ignoreLimits}}}", "") }
            SecondaryTileButton(
                label = if (status.autoBuildCamps) "🏰 Oblehy: ZAP" else "🏰 Oblehy: VYP",
                highlighted = status.autoBuildCamps,
                modifier = Modifier.weight(1f)
            ) { onSendAction("{\"action\":\"browser_patch\",\"patch\":{\"autoBuildCamps\":${!status.autoBuildCamps}}}", "") }
        }
    }
}
