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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.text.style.TextOverflow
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
    val wolSender: WolSender? = if (isPreview) null else rememberWolSender()

    var serverUrl1 by remember {
        mutableStateOf(
            if (isPreview) "http://192.168.100.27:17580"
            else normalizeServerUrl(platformLoadPref("server_url_1", "http://192.168.100.27:17580"))
        )
    }
    var serverUrl2 by remember { mutableStateOf(if (isPreview) "" else platformLoadPref("server_url_2", "")) }
    var activeSlot by remember { mutableStateOf(if (isPreview) 1 else (platformLoadPref("active_slot", "1").toIntOrNull() ?: 1)) }
    val activeBaseUrl = if (activeSlot == 2 && serverUrl2.isNotBlank()) normalizeServerUrl(serverUrl2) else normalizeServerUrl(serverUrl1)

    var savedWolMac by remember {
        mutableStateOf(if (isPreview) "A8:5E:45:C1:88:22" else normalizeMacAddress(platformLoadPref("wol_mac", "")))
    }
    var savedWolLanIp by remember {
        mutableStateOf(if (isPreview) "192.168.100.27" else platformLoadPref("wol_lan_ip", ""))
    }
    var savedWolPort by remember {
        mutableStateOf(if (isPreview) 9 else (platformLoadPref("wol_port", "9").toIntOrNull()?.coerceIn(1, 65535) ?: 9))
    }
    var wakeCountdownSec by remember { mutableStateOf(0) }
    var wolBusy by remember { mutableStateOf(false) }

    var selectedWorld by remember {
        mutableStateOf(if (isPreview) "H" else findWorldSpec(platformLoadPref("selected_world", "H")).letter)
    }
    var worldSyncedFromServer by remember { mutableStateOf(isPreview) }
    var showExtraWorlds by remember { mutableStateOf(false) }

    var showServerCfg by remember { mutableStateOf(false) }
    var urlDraft1 by remember { mutableStateOf(serverUrl1) }
    var urlDraft2 by remember { mutableStateOf(serverUrl2) }
    var macDraft by remember { mutableStateOf(savedWolMac) }

    var status by remember { mutableStateOf(if (isPreview) buildSamplePreviewStatus() else DispecerStatus()) }
    var actionFeedback by remember { mutableStateOf("") }
    var showPreviewImg by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showLogs by remember { mutableStateOf(false) }

    var penInput by remember { mutableStateOf("20") }
    var attInput by remember { mutableStateOf("110") }
    var marInput by remember { mutableStateOf("0") }
    var limitsSyncedWorld by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun fetchNow() {
        if (isPreview) return
        platformHttpGetText("$activeBaseUrl/api/status?world=$selectedWorld").onSuccess { raw ->
            val parsed = parseDispecerStatusJson(raw)
            val wasWaking = wakeCountdownSec > 0 && !status.online
            status = parsed
            if (wasWaking) {
                wakeCountdownSec = 0
                actionFeedback = "✅ Notebook je vzhůru a připojen!"
            } else if (wakeCountdownSec > 0) {
                wakeCountdownSec = 0
            }

            if (parsed.wol.mac.isNotBlank() && parsed.wol.mac != savedWolMac) {
                savedWolMac = parsed.wol.mac
                macDraft = parsed.wol.mac
                platformSavePref("wol_mac", parsed.wol.mac)
            }
            if (parsed.wol.ip.isNotBlank() && parsed.wol.ip != savedWolLanIp) {
                savedWolLanIp = parsed.wol.ip
                platformSavePref("wol_lan_ip", parsed.wol.ip)
            }
            if (parsed.wol.port in 1..65535 && parsed.wol.port != savedWolPort) {
                savedWolPort = parsed.wol.port
                platformSavePref("wol_port", parsed.wol.port.toString())
            }

            if (!worldSyncedFromServer && parsed.activeWorld.isNotBlank()) {
                selectedWorld = findWorldSpec(parsed.activeWorld).letter
                worldSyncedFromServer = true
            }
            val matchesSelected = parsed.telemetryWorld.isEmpty() || parsed.telemetryWorld == selectedWorld
            if (parsed.bridgeOnline && matchesSelected && limitsSyncedWorld != selectedWorld) {
                penInput = parsed.maxPenalty.toString()
                attInput = parsed.maxAttrition.toString()
                marInput = parsed.stopMargin.toString()
                limitsSyncedWorld = selectedWorld
            }
        }.onFailure { err ->
            val permHint = when {
                !platformHasLocalNetworkPermission() ->
                    "Chybí povolení Místní síť v Androidu • klepni níže na Povolit přístup k místní síti"
                wakeCountdownSec > 0 ->
                    "⚡ Magic Packet odeslán • čekám na probuzení notebooku a Wi-Fi (${wakeCountdownSec} s)..."
                else ->
                    "Notebook nedostupný (${compactServerHost(activeBaseUrl)}) • pokud spí, probuď ho tlačítkem níže (${err.message ?: "offline"})"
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

    fun triggerWakeOnLan() {
        if (isPreview || wolBusy) return
        val effMac = normalizeMacAddress(savedWolMac)
        if (effMac.isEmpty()) {
            urlDraft1 = serverUrl1
            urlDraft2 = serverUrl2
            macDraft = savedWolMac
            showServerCfg = true
            actionFeedback = "Zadej MAC adresu Wi-Fi karty notebooku (nebo zapni PC pro automatické spárování)."
            return
        }
        val sender = wolSender ?: return
        val targets = collectWolTargetHosts(
            primaryUrl = activeBaseUrl,
            secondaryUrl = if (activeSlot == 1) serverUrl2 else serverUrl1,
            rememberedLanIp = savedWolLanIp
        )
        wolBusy = true
        actionFeedback = "⚡ Odesílám Wake-on-LAN Magic Packet ($effMac)..."
        scope.launch {
            sender.sendWakePacket(macAddress = effMac, targetHosts = targets, port = savedWolPort)
                .onSuccess { res ->
                    wakeCountdownSec = 45
                    actionFeedback = "⚡ ${res.summary} • čekám na náběh Wi-Fi..."
                }
                .onFailure { err ->
                    actionFeedback = "Chyba WoL: ${err.message ?: "paket se nepodařilo odeslat"}"
                }
            wolBusy = false
        }
    }

    if (!isPreview) {
        LaunchedEffect(activeBaseUrl, permRevision, selectedWorld) {
            while (true) {
                fetchNow()
                delay(900L)
            }
        }
        LaunchedEffect(wakeCountdownSec) {
            if (wakeCountdownSec > 0) {
                delay(1000L)
                if (wakeCountdownSec > 0) wakeCountdownSec -= 1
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

    val activeSpec = findWorldSpec(selectedWorld)
    val telemetryMatchesWorld = !status.online || status.telemetryWorld.isEmpty() || status.telemetryWorld == activeSpec.letter
    val visibleTargets = if (telemetryMatchesWorld) status.targets else emptyList()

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
                        activeSpec = activeSpec,
                        activeBaseUrl = activeBaseUrl,
                        savedWolMac = savedWolMac,
                        themeMode = themeMode,
                        onSelectTheme = { next ->
                            themeMode = next
                            if (!isPreview) platformSavePref("theme_mode", next)
                        },
                        showServerCfg = showServerCfg,
                        onToggleCfg = {
                            urlDraft1 = serverUrl1
                            urlDraft2 = serverUrl2
                            macDraft = savedWolMac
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
                        macDraft = macDraft,
                        onMacDraftChange = { macDraft = it },
                        onSaveServers = {
                            val trimmedMac = macDraft.trim()
                            val cleanMac = normalizeMacAddress(trimmedMac)
                            if (trimmedMac.isNotEmpty() && cleanMac.isEmpty()) {
                                actionFeedback = "Neplatná MAC adresa • zadej 12 hex znaků (např. A8:5E:45:C1:88:22)"
                                return@HeaderAndServerCard
                            }
                            serverUrl1 = normalizeServerUrl(urlDraft1)
                            serverUrl2 = if (urlDraft2.isBlank()) "" else normalizeServerUrl(urlDraft2)
                            savedWolMac = cleanMac
                            macDraft = cleanMac
                            if (activeSlot == 2 && serverUrl2.isBlank()) activeSlot = 1
                            if (!isPreview) {
                                platformSavePref("server_url_1", serverUrl1)
                                platformSavePref("server_url_2", serverUrl2)
                                platformSavePref("active_slot", activeSlot.toString())
                                platformSavePref("wol_mac", savedWolMac)
                            }
                            showServerCfg = false
                            worldSyncedFromServer = false
                            limitsSyncedWorld = ""
                            scope.launch { fetchNow() }
                        }
                    )

                    StatusSummaryCard(
                        status = status,
                        activeSpec = activeSpec,
                        telemetryMatchesWorld = telemetryMatchesWorld,
                        isPreview = isPreview,
                        hasLocalNetPerm = hasLocalNetPerm,
                        savedWolMac = savedWolMac,
                        wakeCountdownSec = wakeCountdownSec,
                        wolBusy = wolBusy,
                        actionFeedback = actionFeedback,
                        onTriggerWol = ::triggerWakeOnLan,
                        onOpenServerCfgForMac = {
                            urlDraft1 = serverUrl1
                            urlDraft2 = serverUrl2
                            macDraft = savedWolMac
                            showServerCfg = true
                        },
                        onRequestPerm = { platformRequestLocalNetworkPermission() },
                        onRetryNow = { scope.launch { fetchNow() } },
                        onOpenAppSettings = { platformOpenAppSettings() }
                    )

                    WorldsSectionCard(
                        status = status,
                        selectedWorld = selectedWorld,
                        showExtraWorlds = showExtraWorlds,
                        onToggleExtraWorlds = { showExtraWorlds = !showExtraWorlds },
                        onSelectWorld = { spec ->
                            selectedWorld = spec.letter
                            worldSyncedFromServer = true
                            limitsSyncedWorld = ""
                            if (!isPreview) platformSavePref("selected_world", spec.letter)
                            val msg = if (status.worlds[spec.letter]?.online == true) {
                                "Přepnuto na ${spec.title} (${spec.czCode})"
                            } else {
                                "Vybrán ${spec.title} (${spec.czCode}) • klepni níže pro otevření v novém okně"
                            }
                            sendAction("{\"action\":\"select_world\",\"world\":\"${spec.letter}\",\"focusWindow\":true}", msg)
                        },
                        onFocusWorldWindow = { spec ->
                            sendAction(
                                "{\"action\":\"select_world\",\"world\":\"${spec.letter}\",\"focusWindow\":true}",
                                "Přepínám okno ${spec.title} (${spec.czCode}) do popředí..."
                            )
                        },
                        onOpenWorldNewWindow = { spec ->
                            selectedWorld = spec.letter
                            worldSyncedFromServer = true
                            if (!isPreview) platformSavePref("selected_world", spec.letter)
                            val warnOld = if (status.online && !status.multiWorldServer) " (vyžaduje aktualizaci PC serveru)" else ""
                            sendAction(
                                "{\"action\":\"open_world_window\",\"world\":\"${spec.letter}\",\"url\":\"${spec.gameUrl}\",\"newWindow\":true}",
                                "Otevírám ${spec.title} (${spec.czCode}) v novém okně Chrome$warnOld..."
                            )
                        }
                    )

                    MainControlsCard(
                        status = status,
                        activeSpec = activeSpec,
                        telemetryMatchesWorld = telemetryMatchesWorld,
                        onSendAction = ::sendAction
                    )

                    TargetsSectionCard(targets = visibleTargets)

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
                                "{\"action\":\"browser_patch\",\"world\":\"${activeSpec.letter}\",\"patch\":{\"maxPenalty\":$p,\"maxAttrition\":$a,\"stopMargin\":$m}}",
                                "Limity (${activeSpec.title}): postih $p %, oslabení $a, rezerva $m"
                            )
                        }
                    )

                    if (status.online) {
                        PcPowerSectionCard(
                            status = status,
                            savedMac = savedWolMac,
                            onDisplayOff = {
                                sendAction("{\"action\":\"display_off\"}", "🌙 Displej notebooku zhasnut (Wi-Fi i server běží dál)")
                            },
                            onDisplayOn = {
                                sendAction("{\"action\":\"display_on\"}", "☀️ Displej notebooku rozsvícen")
                            },
                            onSleepPc = {
                                if (isPreview) return@PcPowerSectionCard
                                scope.launch {
                                    actionFeedback = "💤 Uspávám notebook do režimu spánku (S3)..."
                                    platformHttpPostJson("$activeBaseUrl/api/action", "{\"action\":\"sleep_pc\"}")
                                        .onSuccess {
                                            delay(900L)
                                            status = status.copy(
                                                online = false,
                                                autoToggle = false,
                                                engineNote = "💤 Notebook uspán do S3 spánku • probuď ho tlačítkem ⚡ Probudit notebook (WoL)"
                                            )
                                            actionFeedback = "💤 Notebook přešel do spánku (S3)."
                                        }
                                        .onFailure { err ->
                                            actionFeedback = "Chyba uspání PC: ${err.message ?: "nedostupný"}"
                                        }
                                }
                            }
                        )
                    }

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
    activeSpec: FoeWorldSpec,
    activeBaseUrl: String,
    savedWolMac: String,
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
    macDraft: String,
    onMacDraftChange: (String) -> Unit,
    onSaveServers: () -> Unit
) {
    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val dotCol = if (!status.online) ErrRed else if (status.autoToggle) OkGreenBright else WarnAmber
            Box(Modifier.size(11.dp).clip(CircleShape).background(dotCol))
            Shield3DLogo(Modifier.size(32.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CB Dispečer • ${activeSpec.title}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val hostLabel = compactServerHost(activeBaseUrl)
                val wolTag = if (savedWolMac.isNotBlank()) " • ⚡ WoL" else ""
                Text(
                    text = if (status.online) "Online • $hostLabel$wolTag" else "Offline • $hostLabel$wolTag",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ThemeSelectorBar(themeMode, onSelectTheme)

        EqualHeightRow {
            SecondaryTileButton(
                label = if (showServerCfg) "🔼 Skrýt IP / WoL" else "⚙️ Nastavení IP / VPN / WoL",
                highlighted = showServerCfg,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onToggleCfg
            )
            if (hasSecondSlot) {
                ActionTileButton(
                    label = if (activeSlot == 1) "🔄 Profil 1" else "🔄 Profil 2",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.primary,
                    borderColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxHeight(),
                    onClick = onToggleSlot
                )
            }
        }

        if (showServerCfg) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            OutlinedTextField(
                value = urlDraft1,
                onValueChange = onDraft1Change,
                label = { Text("Profil 1 (hlavní IP:port)") },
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
            OutlinedTextField(
                value = macDraft,
                onValueChange = onMacDraftChange,
                label = { Text("MAC adresa Wi-Fi / LAN pro Wake-on-LAN") },
                placeholder = { Text("Načte se automaticky z PC (např. A8:5E:45:C1:88:22)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (status.lanUrls.isNotEmpty()) {
                Text(
                    text = "IP na PC: ${status.lanUrls.joinToString(" | ") { compactServerHost(it) }}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ActionTileButton(
                label = "💾 Uložit nastavení a připojit",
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
    activeSpec: FoeWorldSpec,
    telemetryMatchesWorld: Boolean,
    isPreview: Boolean,
    hasLocalNetPerm: Boolean,
    savedWolMac: String,
    wakeCountdownSec: Int,
    wolBusy: Boolean,
    actionFeedback: String,
    onTriggerWol: () -> Unit,
    onOpenServerCfgForMac: () -> Unit,
    onRequestPerm: () -> Unit,
    onRetryNow: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    DispecerCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val f9Col = if (status.autoToggle) OkGreenBright else WarnAmber
            StatusPill(if (status.autoToggle) "🟢 F9: ZAPNUTO" else "⏸ F9: VYPNUTO", f9Col, f9Col)
            val attStr = if (telemetryMatchesWorld) (status.attrition?.toString() ?: "?") else "?"
            val limStr = if (status.ignoreLimits) "∞" else status.maxAttrition.toString()
            val attCol = if (telemetryMatchesWorld && !status.ignoreLimits && (status.attrition ?: 0) >= status.maxAttrition) ErrRed else OkGreenBright
            StatusPill("Oslabení: $attStr / $limStr", attCol, attCol)
            if (telemetryMatchesWorld && status.seasonRemainingTxt.isNotBlank()) {
                val seaCol = if (status.campCutoffActive) WarnAmber else OkGreenBright
                StatusPill("🏁 ${status.seasonRemainingTxt}", seaCol, seaCol)
            }
            val fightsVal = if (telemetryMatchesWorld) status.sessionFights else 0
            val campsPart = if (telemetryMatchesWorld && status.sessionCampsBuilt > 0) " • 🏰 ${status.sessionCampsBuilt}" else ""
            StatusPill("Bojů: $fightsVal$campsPart", MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.onSurface)
        }

        val headline = when {
            !status.online -> status.engineNote
            !telemetryMatchesWorld -> "${activeSpec.title} (${activeSpec.czCode}) zatím neposílá data • otevři ho v novém okně"
            else -> status.statusText.ifBlank { status.engineNote.ifBlank { status.cmd } }
        }
        Text(headline, fontSize = 15.sp, fontWeight = FontWeight.Bold)

        val subLine = if (!telemetryMatchesWorld && status.online) {
            "Na PC teď běží ${findWorldSpec(status.telemetryWorld).title} • přepni nebo otevři vybraný svět výše"
        } else {
            val winInfo = when {
                !status.online -> if (savedWolMac.isNotBlank()) "WoL MAC: $savedWolMac" else "PC server nedostupný"
                !status.foeWindowFound -> "Okno FoE neběží"
                status.foeForeground -> "Okno FoE v popředí"
                else -> "Okno FoE na pozadí"
            }
            val mapState = if (status.inCbMap) "Mapa CB aktivní" else "Mimo CB (město)"
            "${activeSpec.title} • $winInfo • $mapState • ${status.cmd}"
        }
        Text(subLine, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (!hasLocalNetPerm) {
            ActionTileButton(
                label = "🔓 Povolit přístup k místní síti (Android)",
                containerColor = WarnAmber,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
                onClick = onRequestPerm
            )
        } else if (!status.online && !isPreview) {
            if (savedWolMac.isNotBlank()) {
                val wolLabel = when {
                    wolBusy -> "⚡ Odesílám Magic Packet..."
                    wakeCountdownSec > 0 -> "⚡ Probouzím notebook (${wakeCountdownSec} s) • Poslat znovu"
                    else -> "⚡ Probudit notebook ze spánku (WoL)"
                }
                ActionTileButton(
                    label = wolLabel,
                    containerColor = if (wakeCountdownSec > 0) WarnAmber else OkGreen,
                    contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onTriggerWol
                )
            } else {
                SecondaryTileButton(
                    label = "⚡ Nastavit MAC pro probuzení PC (nebo zapni PC pro auto-spárování)",
                    highlighted = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenServerCfgForMac
                )
            }

            EqualHeightRow {
                SecondaryTileButton(
                    label = "🔄 Spojit hned",
                    highlighted = true,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = onRetryNow
                )
                SecondaryTileButton(
                    label = "⚙️ Oprávnění",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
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
    activeSpec: FoeWorldSpec,
    telemetryMatchesWorld: Boolean,
    onSendAction: (String, String) -> Unit
) {
    val worldInCb = telemetryMatchesWorld && status.inCbMap
    DispecerCard {
        EqualHeightRow {
            ActionTileButton(
                label = if (status.autoToggle) "⏸ Pozastavit F9" else "▶ Zapnout F9",
                containerColor = if (status.autoToggle) WarnAmber else OkGreen,
                contentColor = Color.White,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) { onSendAction("{\"action\":\"toggle_auto\",\"world\":\"${activeSpec.letter}\"}", "") }
            ActionTileButton(
                label = "🛑 Nouzový STOP",
                containerColor = ErrRed,
                contentColor = Color.White,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) { onSendAction("{\"action\":\"emergency_stop\"}", "Odeslán Nouzový STOP") }
        }

        ActionTileButton(
            label = if (worldInCb) "✅ Mapa CB otevřená (${activeSpec.title})" else "⚔️ Vstoupit do CB z města (${activeSpec.title})",
            containerColor = if (worldInCb) MaterialTheme.colorScheme.surfaceVariant else AccentCyanLight,
            contentColor = if (worldInCb) OkGreenBright else Color.White,
            borderColor = if (worldInCb) OkGreenBright else AccentCyanLight,
            modifier = Modifier.fillMaxWidth()
        ) {
            onSendAction(
                "{\"action\":\"enter_cb\",\"world\":\"${activeSpec.letter}\"}",
                "Otevírám Cechovní bitvy (${activeSpec.title}: ${status.cbEntryX}, ${status.cbEntryY})..."
            )
        }

        EqualHeightRow {
            SecondaryTileButton(
                label = "🌐 Probudit ${activeSpec.title}",
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                onSendAction(
                    "{\"action\":\"wake_foe\",\"world\":\"${activeSpec.letter}\",\"url\":\"${activeSpec.gameUrl}\"}",
                    "Probouzím ${activeSpec.title} (${activeSpec.czCode})..."
                )
            }
            SecondaryTileButton(
                label = "🧭 Srovnat (LT)",
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                onSendAction(
                    "{\"action\":\"align_lt\",\"world\":\"${activeSpec.letter}\"}",
                    "Srovnávám mapu CB na LT..."
                )
            }
        }
    }

    DispecerCard {
        val modeActive = status.fightUnmarked
        SecondaryTileButton(
            label = if (modeActive) "🗺️ Cíl: VŠECHNY OTEVŘENÉ (🎯 přednost)" else "🎯 Cíl: JEN TERČE (+ ruční)",
            highlighted = modeActive,
            modifier = Modifier.fillMaxWidth()
        ) {
            onSendAction(
                "{\"action\":\"browser_patch\",\"world\":\"${activeSpec.letter}\",\"patch\":{\"fightUnmarked\":${!modeActive}}}",
                ""
            )
        }

        EqualHeightRow {
            SecondaryTileButton(
                label = if (status.ignoreLimits) "♾️ Bez limitů: ZAP" else "♾️ Bez limitů: VYP",
                highlighted = status.ignoreLimits,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                onSendAction(
                    "{\"action\":\"browser_patch\",\"world\":\"${activeSpec.letter}\",\"patch\":{\"ignoreLimits\":${!status.ignoreLimits}}}",
                    ""
                )
            }
            SecondaryTileButton(
                label = if (status.autoBuildCamps) "🏰 Oblehy: ZAP" else "🏰 Oblehy: VYP",
                highlighted = status.autoBuildCamps,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                onSendAction(
                    "{\"action\":\"browser_patch\",\"world\":\"${activeSpec.letter}\",\"patch\":{\"autoBuildCamps\":${!status.autoBuildCamps}}}",
                    ""
                )
            }
        }
    }
}
