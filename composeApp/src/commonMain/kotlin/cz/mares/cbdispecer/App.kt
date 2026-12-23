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
import kotlin.math.roundToInt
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
    val isAppInForeground = if (isPreview) true else rememberPlatformAppInForeground()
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
        mutableStateOf(if (isPreview) "" else normalizeMacAddress(platformLoadPref("wol_mac", "")))
    }
    var savedWolArmed by remember {
        mutableStateOf(if (isPreview) false else (platformLoadPref("wol_armed", "0") == "1"))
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
    var actionFeedbackAtMs by remember { mutableStateOf(0L) }
    var sawWatchdogRestarting by remember { mutableStateOf(false) }
    var showPreviewImg by remember { mutableStateOf(false) }
    var remoteClickArmed by remember { mutableStateOf(false) }
    var lastClickInfo by remember { mutableStateOf("") }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showLogs by remember { mutableStateOf(false) }

    var cbtWorld by remember { mutableStateOf("H") }
    var cbtTrialInput by remember { mutableStateOf("50") }
    var cbtSyncedOnce by remember { mutableStateOf(isPreview) }
    var cbtServerSigByWorld by remember { mutableStateOf(emptyMap<String, String>()) }

    var penInput by remember { mutableStateOf("20") }
    var attInput by remember { mutableStateOf("110") }
    var marInput by remember { mutableStateOf("0") }
    var limitsSyncedWorld by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun setFeedback(msg: String) {
        actionFeedback = msg
        actionFeedbackAtMs = if (msg.isBlank() || isPreview) 0L else platformCurrentEpochMs()
    }

    suspend fun refreshPreviewOnce() {
        if (isPreview) return
        val reqBaseUrl = activeBaseUrl
        val ts = platformCurrentEpochMs()
        platformHttpGetBytes("$reqBaseUrl/api/screenshot.jpg?t=$ts").onSuccess { bytes ->
            if (activeBaseUrl != reqBaseUrl || !showPreviewImg) return@onSuccess
            platformDecodeImage(bytes)?.let { previewBitmap = it }
        }
    }

    suspend fun fetchNow() {
        if (isPreview) return
        val reqBaseUrl = activeBaseUrl
        val reqSlot = activeSlot
        val reqWorld = selectedWorld
        platformHttpGetText("$reqBaseUrl/api/status?world=$reqWorld").onSuccess { raw ->
            if (activeBaseUrl != reqBaseUrl || activeSlot != reqSlot) return@onSuccess
            val parsed = parseDispecerStatusJson(raw)
            val wasWaking = wakeCountdownSec > 0 && !status.online
            status = parsed
            val nowMs = platformCurrentEpochMs()
            if (parsed.watchdog.restarting) {
                sawWatchdogRestarting = true
            }
            if (wasWaking) {
                wakeCountdownSec = 0
                setFeedback("✅ Notebook je připojen!")
            } else {
                if (wakeCountdownSec > 0) wakeCountdownSec = 0
                val ageMs = if (actionFeedbackAtMs > 0L) (nowMs - actionFeedbackAtMs) else 0L
                val doneRestart = actionFeedback.contains("Restartuji okno Chrome") &&
                    !parsed.watchdog.restarting &&
                    (sawWatchdogRestarting || ageMs >= 3500L)
                val doneEnterCb = actionFeedback.contains("Otevírám Cechovní bitvy") && parsed.inCbMap && ageMs >= 1200L
                val doneEnterKi = actionFeedback.contains("otevírám portál KI") && parsed.ki.inKiMap && ageMs >= 1200L
                val expiredInfo = actionFeedback.isNotBlank() &&
                    !parsed.watchdog.restarting &&
                    !wolBusy &&
                    wakeCountdownSec == 0 &&
                    ageMs >= 7500L
                if (doneRestart || doneEnterCb || doneEnterKi || expiredInfo) {
                    sawWatchdogRestarting = false
                    setFeedback("")
                }
            }
            if (parsed.cbTrial.supported) {
                val nextSigMap = LinkedHashMap<String, String>()
                for (ws in ALL_FOE_WORLDS) {
                    val effVal = resolveEffectiveWorldTrialValue(parsed, ws.letter)
                    val effNd = resolveEffectiveNextDayTrial(parsed, ws.letter) ?: -1
                    nextSigMap[ws.letter] = "$effVal:$effNd"
                }
                if (!cbtSyncedOnce || parsed.cbTrial.armed || parsed.cbTrial.nextDayBusy) {
                    val tgt = findWorldSpec(parsed.cbTrial.targetWorld).letter
                    cbtWorld = tgt
                    val v = if (parsed.cbTrial.armed || parsed.cbTrial.nextDayBusy) {
                        parsed.cbTrial.trial
                    } else {
                        resolveEffectiveWorldTrialValue(parsed, tgt)
                    }
                    cbtTrialInput = v.toString()
                    cbtSyncedOnce = true
                } else {
                    val prevSig = cbtServerSigByWorld[cbtWorld]
                    val curSig = nextSigMap[cbtWorld]
                    if (prevSig != null && curSig != null && prevSig != curSig) {
                        cbtTrialInput = resolveEffectiveWorldTrialValue(parsed, cbtWorld).toString()
                    }
                }
                cbtServerSigByWorld = nextSigMap
            }

            if (parsed.wol.mac.isNotBlank() && parsed.wol.wakeArmed) {
                if (parsed.wol.mac != savedWolMac || !savedWolArmed) {
                    savedWolMac = parsed.wol.mac
                    savedWolArmed = true
                    macDraft = parsed.wol.mac
                    platformSavePref("wol_mac", parsed.wol.mac)
                    platformSavePref("wol_armed", "1")
                }
            }
            if (parsed.wol.ip.isNotBlank() && parsed.wol.ip != savedWolLanIp) {
                savedWolLanIp = parsed.wol.ip
                platformSavePref("wol_lan_ip", parsed.wol.ip)
            }
            if (parsed.wol.port in 1..65535 && parsed.wol.port != savedWolPort) {
                savedWolPort = parsed.wol.port
                platformSavePref("wol_port", parsed.wol.port.toString())
            }

            if (selectedWorld == reqWorld) {
                if (!worldSyncedFromServer && parsed.activeWorld.isNotBlank()) {
                    selectedWorld = findWorldSpec(parsed.activeWorld).letter
                    worldSyncedFromServer = true
                }
                val exactWorldTelemetry = parsed.telemetryWorld == selectedWorld ||
                    (!parsed.multiWorldServer && parsed.telemetryWorld.isEmpty())
                if (parsed.bridgeOnline && exactWorldTelemetry && limitsSyncedWorld != selectedWorld) {
                    penInput = parsed.maxPenalty.toString()
                    attInput = parsed.maxAttrition.toString()
                    marInput = parsed.stopMargin.toString()
                    limitsSyncedWorld = selectedWorld
                }
            }
        }.onFailure { err ->
            if (activeBaseUrl != reqBaseUrl || activeSlot != reqSlot) return@onFailure
            val permHint = when {
                !platformHasLocalNetworkPermission() ->
                    "Chybí povolení Místní síť v Androidu • klepni níže na Povolit přístup k místní síti"
                wakeCountdownSec > 0 ->
                    "⚡ Magic Packet odeslán • čekám na spojení s notebookem (${wakeCountdownSec} s)..."
                else ->
                    "PC server nedostupný (${compactServerHost(reqBaseUrl)}) • zkontroluj Wi-Fi / VPN a běžící PmCbDispecer (${err.message ?: "offline"})"
            }
            status = status.copy(online = false, engineNote = permHint)
        }
    }

    fun sendAction(jsonPayload: String, feedbackMsg: String = "") {
        if (isPreview) return
        if (feedbackMsg.isNotEmpty()) setFeedback(feedbackMsg)
        scope.launch {
            platformHttpPostJson("$activeBaseUrl/api/action", jsonPayload)
                .onSuccess { fetchNow() }
                .onFailure { err -> setFeedback("Chyba spojení se serverem: ${err.message ?: "nedostupný"}") }
        }
    }

    fun triggerWakeOnLan() {
        if (isPreview || wolBusy) return
        val effMac = normalizeMacAddress(savedWolMac)
        if (effMac.isEmpty()) return
        val sender = wolSender ?: return
        val targets = collectWolTargetHosts(
            primaryUrl = activeBaseUrl,
            secondaryUrl = if (activeSlot == 1) serverUrl2 else serverUrl1,
            rememberedLanIp = savedWolLanIp
        )
        wolBusy = true
        setFeedback("⚡ Odesílám Wake-on-LAN Magic Packet ($effMac)...")
        scope.launch {
            sender.sendWakePacket(macAddress = effMac, targetHosts = targets, port = savedWolPort)
                .onSuccess { res ->
                    wakeCountdownSec = 45
                    setFeedback("⚡ ${res.summary} • čekám na spojení...")
                }
                .onFailure { err ->
                    setFeedback("Chyba WoL: ${err.message ?: "paket se nepodařilo odeslat"}")
                }
            wolBusy = false
        }
    }

    if (!isPreview) {
        LaunchedEffect(activeBaseUrl, permRevision, selectedWorld, isAppInForeground) {
            if (!isAppInForeground) return@LaunchedEffect
            while (true) {
                fetchNow()
                delay(900L)
            }
        }
        LaunchedEffect(wakeCountdownSec, isAppInForeground) {
            if (isAppInForeground && wakeCountdownSec > 0) {
                delay(1000L)
                if (wakeCountdownSec > 0) wakeCountdownSec -= 1
            }
        }
        LaunchedEffect(activeBaseUrl, showPreviewImg, permRevision, isAppInForeground) {
            if (!isAppInForeground || !showPreviewImg) return@LaunchedEffect
            while (true) {
                refreshPreviewOnce()
                delay(1500L)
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
                                setFeedback("Neplatná MAC adresa • zadej 12 hex znaků (nebo nech pole prázdné)")
                                return@HeaderAndServerCard
                            }
                            serverUrl1 = normalizeServerUrl(urlDraft1)
                            serverUrl2 = if (urlDraft2.isBlank()) "" else normalizeServerUrl(urlDraft2)
                            savedWolMac = cleanMac
                            savedWolArmed = cleanMac.isNotEmpty()
                            macDraft = cleanMac
                            if (activeSlot == 2 && serverUrl2.isBlank()) activeSlot = 1
                            if (!isPreview) {
                                platformSavePref("server_url_1", serverUrl1)
                                platformSavePref("server_url_2", serverUrl2)
                                platformSavePref("active_slot", activeSlot.toString())
                                platformSavePref("wol_mac", savedWolMac)
                                platformSavePref("wol_armed", if (savedWolArmed) "1" else "0")
                            }
                            showServerCfg = false
                            worldSyncedFromServer = false
                            cbtSyncedOnce = false
                            cbtServerSigByWorld = emptyMap()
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
                        showWolWake = savedWolArmed && savedWolMac.isNotBlank(),
                        wakeCountdownSec = wakeCountdownSec,
                        wolBusy = wolBusy,
                        actionFeedback = actionFeedback,
                        onTriggerWol = ::triggerWakeOnLan,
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
                            val autoRunning = status.autoToggle || status.watchedWorlds.isNotEmpty()
                            val focusWin = !autoRunning
                            val msg = if (status.worlds[spec.letter]?.online == true) {
                                if (autoRunning) "Zobrazen ${spec.title} (F9 běží dál bez přerušení)" else "Přepnuto na ${spec.title} (${spec.czCode})"
                            } else {
                                "Vybrán ${spec.title} (${spec.czCode}) • klepni níže pro otevření v novém okně"
                            }
                            sendAction("{\"action\":\"select_world\",\"world\":\"${spec.letter}\",\"focusWindow\":$focusWin}", msg)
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

                    CbTrialSectionCard(
                        status = status,
                        selectedTrialWorld = cbtWorld,
                        trialInput = cbtTrialInput,
                        onSelectTrialWorld = { w ->
                            val cleanW = findWorldSpec(w).letter
                            cbtWorld = cleanW
                            cbtTrialInput = resolveEffectiveWorldTrialValue(status, cleanW).toString()
                        },
                        onTrialInputChange = { next -> cbtTrialInput = next },
                        onSaveTrial = { w, tr ->
                            sendAction(
                                "{\"action\":\"save_cb_trial\",\"world\":\"$w\",\"trial\":$tr}",
                                "💾 Uložena Zkouška $tr pro Svět $w"
                            )
                        },
                        onSetNextDayTrial = { w, tr ->
                            val wSpec = findWorldSpec(w)
                            sendAction(
                                "{\"action\":\"set_next_day_trial\",\"world\":\"$w\",\"trial\":$tr}",
                                "📅 ${wSpec.title}: Otevírám zkoušky v mapě CB (T) → Zkouška $tr na další den..."
                            )
                        },
                        onArmTrial = { w, tr ->
                            selectedWorld = w
                            worldSyncedFromServer = true
                            if (!isPreview) platformSavePref("selected_world", w)
                            sendAction(
                                "{\"action\":\"arm_cb_trial\",\"world\":\"$w\",\"trial\":$tr}",
                                "🎯 Zapnut automatický start CB (Svět $w • Zkouška $tr)"
                            )
                        },
                        onDisarmTrial = {
                            sendAction(
                                "{\"action\":\"disarm_cb_trial\"}",
                                "⏹ Automatický start CB zrušen"
                            )
                        }
                    )

                    KiControlsSectionCard(
                        status = status,
                        activeSpec = activeSpec,
                        onToggleKi = {
                            val nextKi = !status.ki.active
                            sendAction(
                                "{\"action\":\"toggle_ki\",\"world\":\"${activeSpec.letter}\"}",
                                if (nextKi) "⚡ Zapínám KI Automat (${activeSpec.title})..." else "⏸ Pozastavuji KI Automat..."
                            )
                        },
                        onEnterKi = {
                            sendAction(
                                "{\"action\":\"enter_ki\",\"world\":\"${activeSpec.letter}\"}",
                                "🌀 Srovnávám město na RT a otevírám portál KI (${status.ki.kiEntryX}, ${status.ki.kiEntryY})..."
                            )
                        }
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
                            activeWorldTitle = activeSpec.title,
                            onDisplayOff = {
                                sendAction("{\"action\":\"display_off\"}", "🌙 Displej notebooku zhasnut (Wi-Fi i server běží dál)")
                            },
                            onDisplayOn = {
                                sendAction("{\"action\":\"display_on\"}", "☀️ Displej notebooku rozsvícen")
                            },
                            onSelectWatchdogInterval = { mins ->
                                status = status.copy(
                                    watchdog = status.watchdog.copy(
                                        intervalMin = mins,
                                        remainingSec = if (mins > 0) mins * 60 else 0
                                    )
                                )
                                val msg = if (mins <= 0) {
                                    "♻️ Automatický restart Chrome vypnut"
                                } else {
                                    "♻️ Auto-restart Chrome nastaven na každých $mins min (při F9 a klidu)"
                                }
                                sendAction("{\"action\":\"set_watchdog_interval\",\"intervalMin\":$mins}", msg)
                            },
                            onRestartBrowserNow = {
                                sawWatchdogRestarting = true
                                status = status.copy(watchdog = status.watchdog.copy(restarting = true))
                                sendAction(
                                    "{\"action\":\"restart_browser_now\",\"world\":\"${activeSpec.letter}\"}",
                                    "🔄 Restartuji okno Chrome (${activeSpec.title}) a vracím se do CB..."
                                )
                            }
                        )
                    }

                    InteractivePreviewAndLogsCard(
                        showPreviewImg = showPreviewImg,
                        onTogglePreview = {
                            showPreviewImg = !showPreviewImg
                            if (!showPreviewImg) {
                                remoteClickArmed = false
                                lastClickInfo = ""
                            }
                        },
                        previewBitmap = previewBitmap,
                        remoteClickArmed = remoteClickArmed,
                        onToggleRemoteClick = {
                            remoteClickArmed = !remoteClickArmed
                            if (!remoteClickArmed) lastClickInfo = ""
                        },
                        lastClickInfo = lastClickInfo,
                        onRemoteClick = { nx, ny ->
                            val nxStr = formatNormCoord(nx)
                            val nyStr = formatNormCoord(ny)
                            val approxX = (nx * 1920f).roundToInt().coerceIn(0, 1919)
                            val approxY = (ny * 1080f).roundToInt().coerceIn(0, 1079)
                            lastClickInfo = "👆 Odesílám klik na PC (~$approxX, $approxY)..."
                            if (!isPreview) {
                                scope.launch {
                                    platformHttpPostJson(
                                        "$activeBaseUrl/api/action",
                                        "{\"action\":\"remote_click\",\"world\":\"${activeSpec.letter}\",\"nx\":$nxStr,\"ny\":$nyStr}"
                                    ).onSuccess {
                                        fetchNow()
                                        val fromLog = status.logs.lastOrNull {
                                            it.contains("Dálkový klik", ignoreCase = true) ||
                                                it.contains("Dalkovy klik", ignoreCase = true)
                                        }?.substringAfter("]")?.trim().orEmpty()
                                        lastClickInfo = fromLog.ifBlank { "👆 Klik odeslán na PC (~$approxX, $approxY)" }
                                        delay(280L)
                                        if (showPreviewImg) refreshPreviewOnce()
                                        delay(550L)
                                        if (showPreviewImg) refreshPreviewOnce()
                                    }.onFailure { err ->
                                        lastClickInfo = "Chyba kliku: ${err.message ?: "server nedostupný"}"
                                    }
                                }
                            }
                        },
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
            val dotCol = if (!status.online) {
                ErrRed
            } else if (status.autoToggle || status.ki.active || status.cbTrial.armed || status.cbTrial.nextDayBusy) {
                OkGreenBright
            } else {
                WarnAmber
            }
            Box(Modifier.size(11.dp).clip(CircleShape).background(dotCol))
            Shield3DLogo(Modifier.size(32.dp))
            Column(modifier = Modifier.weight(1f)) {
                val execTag = if (status.autoToggle && status.execWorld.isNotBlank() && status.watchedWorlds.size > 1) {
                    " (běží ${status.execWorld})"
                } else ""
                Text(
                    text = "CB & KI Dispečer • ${activeSpec.title}$execTag",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val hostLabel = compactServerHost(activeBaseUrl)
                val wdTag = if (status.online && status.watchdog.supported && status.watchdog.intervalMin > 0) {
                    " • ♻️ ${status.watchdog.intervalMin}m"
                } else ""
                Text(
                    text = if (status.online) "Online • $hostLabel$wdTag" else "Offline • $hostLabel",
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
                label = if (showServerCfg) "🔼 Skrýt nastavení IP" else "⚙️ Nastavení IP / VPN",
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
                label = { Text("Volitelná LAN MAC pro Wake-on-LAN") },
                placeholder = { Text("Nech prázdné při běhu na Wi-Fi bez spánku") },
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
    showWolWake: Boolean,
    wakeCountdownSec: Int,
    wolBusy: Boolean,
    actionFeedback: String,
    onTriggerWol: () -> Unit,
    onRequestPerm: () -> Unit,
    onRetryNow: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    DispecerCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val f9Col = if (status.autoToggle) OkGreenBright else WarnAmber
            val f9Txt = when {
                status.watchedWorlds.size > 1 -> "🟢 F9: ${status.watchedWorlds.joinToString(", ")}"
                status.watchedWorlds.size == 1 -> "🟢 F9: Svět ${status.watchedWorlds.first()}"
                status.autoToggle -> "🟢 F9: ZAPNUTO"
                else -> "⏸ F9: VYPNUTO"
            }
            StatusPill(f9Txt, f9Col, f9Col)
            if (status.cbTrial.nextDayBusy) {
                StatusPill(
                    "📅 Zkouška T: ${status.cbTrial.targetWorld} (Zk. ${status.cbTrial.trial})",
                    AccentCyanLight,
                    AccentCyanLight
                )
            } else if (status.cbTrial.armed) {
                StatusPill(
                    "🎯 Start CB: ${status.cbTrial.targetWorld} (Zk. ${status.cbTrial.trial})",
                    OkGreenBright,
                    OkGreenBright
                )
            }
            if (status.ki.active || status.ki.inKiMap || status.ki.sessionFights > 0) {
                val kiCol = if (status.ki.active) OkGreenBright else AccentCyanLight
                val kiTxt = if (status.ki.active) "🟢 KI: BĚŽÍ (${status.ki.sessionFights})" else "🌀 KI: ${status.ki.sessionFights}"
                StatusPill(kiTxt, kiCol, kiCol)
            }
            val attStr = if (telemetryMatchesWorld) (status.attrition?.toString() ?: "?") else "?"
            val limStr = if (status.ignoreLimits) "∞" else status.maxAttrition.toString()
            val attCol = if (telemetryMatchesWorld && !status.ignoreLimits && (status.attrition ?: 0) >= status.maxAttrition) ErrRed else OkGreenBright
            StatusPill("Oslabení: $attStr / $limStr", attCol, attCol)
            if (telemetryMatchesWorld && status.seasonRemainingTxt.isNotBlank()) {
                val seaCol = if (status.campCutoffActive) WarnAmber else OkGreenBright
                StatusPill("🏁 ${status.seasonRemainingTxt}", seaCol, seaCol)
            }
            val fightsVal = if (telemetryMatchesWorld) status.sessionFights else (status.worlds[activeSpec.letter]?.sessionFights ?: 0)
            val seasonVal = if (telemetryMatchesWorld) status.seasonFights else status.worlds[activeSpec.letter]?.seasonFights
            val seasonPart = if (seasonVal != null && seasonVal >= 0) " • Kolo: $seasonVal" else ""
            val campsPart = if (telemetryMatchesWorld && (status.sessionCampsBuilt > 0 || status.pendingCampsCount > 0)) {
                val pendSuffix = if (status.pendingCampsCount > 0) " (+${status.pendingCampsCount})" else ""
                " • 🏰 ${status.sessionCampsBuilt}$pendSuffix"
            } else ""
            StatusPill("CB dnes: $fightsVal$seasonPart$campsPart", MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.onSurface)
        }

        val headline = when {
            !status.online -> status.engineNote
            status.cbTrial.nextDayBusy -> status.cbTrial.note.ifBlank { "📅 Nastavuji zkoušku na další den v mapě CB (T)..." }
            status.cbTrial.armed -> status.cbTrial.note.ifBlank { "🎯 Čekám na start kola CB a nastavení zkoušky..." }
            status.ki.active -> status.ki.note.ifBlank { "⚡ KI Automat běží (Artilerie + 10/10 zdraví)" }
            !telemetryMatchesWorld -> "${activeSpec.title} (${activeSpec.czCode}) zatím neposílá data • otevři ho v novém okně"
            else -> status.statusText.ifBlank { status.engineNote.ifBlank { status.cmd } }
        }
        Text(headline, fontSize = 15.sp, fontWeight = FontWeight.Bold)

        val subLine = if (!telemetryMatchesWorld && status.online && !status.ki.active) {
            "Na PC teď běží ${findWorldSpec(status.telemetryWorld).title} • přepni nebo otevři vybraný svět výše"
        } else {
            val winInfo = when {
                !status.online -> "PC server nedostupný"
                !status.foeWindowFound -> "Okno FoE neběží"
                status.foeForeground -> "Okno FoE v popředí"
                else -> "Okno FoE na pozadí"
            }
            val mapState = when {
                status.ki.inKiMap -> "Mapa KI aktivní"
                status.inCbMap -> "Mapa CB aktivní"
                else -> "Mimo CB/KI (město)"
            }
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
            if (showWolWake) {
                val wolLabel = when {
                    wolBusy -> "⚡ Odesílám Magic Packet..."
                    wakeCountdownSec > 0 -> "⚡ Probouzím přes LAN (${wakeCountdownSec} s) • Poslat znovu"
                    else -> "⚡ Probudit PC přes LAN (WoL)"
                }
                ActionTileButton(
                    label = wolLabel,
                    containerColor = if (wakeCountdownSec > 0) WarnAmber else OkGreen,
                    contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onTriggerWol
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
    val thisWatched = status.worldWatched ||
        activeSpec.letter in status.watchedWorlds ||
        (status.autoToggle && status.watchedWorlds.isEmpty())
    val f9BtnLabel = when {
        thisWatched && status.watchedWorlds.size > 1 -> "⏸ Odebrat F9 (${activeSpec.letter})"
        thisWatched -> "⏸ Pozastavit F9 (${activeSpec.letter})"
        status.autoToggle -> "▶ Přidat do F9 (${activeSpec.letter})"
        else -> "▶ Zapnout F9 (${activeSpec.letter})"
    }
    DispecerCard {
        EqualHeightRow {
            ActionTileButton(
                label = f9BtnLabel,
                containerColor = if (thisWatched) WarnAmber else OkGreen,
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
