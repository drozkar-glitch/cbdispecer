package cz.mares.cbdispecer

data class FoeWorldSpec(
    val letter: String,
    val czCode: String,
    val title: String,
    val worldName: String,
    val isPrimary: Boolean
) {
    val gameUrl: String get() = "https://$czCode.forgeofempires.com/game/index"
}

val ALL_FOE_WORLDS: List<FoeWorldSpec> = listOf(
    FoeWorldSpec("A", "cz1", "Svět A", "Arvahall", isPrimary = true),
    FoeWorldSpec("B", "cz2", "Svět B", "Brisgard", isPrimary = true),
    FoeWorldSpec("H", "cz8", "Svět H", "Houndsmoor", isPrimary = true),
    FoeWorldSpec("C", "cz3", "Svět C", "Cirgard", isPrimary = false),
    FoeWorldSpec("D", "cz4", "Svět D", "Dinegu", isPrimary = false),
    FoeWorldSpec("E", "cz5", "Svět E", "East-Nagach", isPrimary = false),
    FoeWorldSpec("F", "cz6", "Svět F", "Fel Dranghyr", isPrimary = false),
    FoeWorldSpec("G", "cz7", "Svět G", "Greifental", isPrimary = false)
)

fun findWorldSpec(letterOrCode: String): FoeWorldSpec {
    val clean = letterOrCode.trim().uppercase()
    ALL_FOE_WORLDS.firstOrNull { it.letter == clean || it.czCode.uppercase() == clean }?.let { return it }
    if (clean.startsWith("SVĚT ") || clean.startsWith("SVET ")) {
        val tail = clean.substringAfter(" ").trim().take(1)
        ALL_FOE_WORLDS.firstOrNull { it.letter == tail }?.let { return it }
    }
    return ALL_FOE_WORLDS.first { it.letter == "H" }
}

val CBT_ORDERED_WORLDS: List<FoeWorldSpec> = listOf(
    findWorldSpec("H"),
    findWorldSpec("A"),
    findWorldSpec("B"),
    findWorldSpec("C"),
    findWorldSpec("D"),
    findWorldSpec("E"),
    findWorldSpec("F"),
    findWorldSpec("G")
)

fun detectWorldLetterFromUrl(url: String): String? {
    val low = url.lowercase()
    return ALL_FOE_WORLDS.firstOrNull { low.contains("${it.czCode}.forgeofempires.com") }?.letter
}

data class WolServerInfo(
    val mac: String = "",
    val ip: String = "",
    val port: Int = 9,
    val adapter: String = "",
    val isWifi: Boolean = true,
    val wakeArmed: Boolean = false,
    val magicPacket: String = "",
    val note: String = ""
)

data class BrowserWatchdogInfo(
    val supported: Boolean = false,
    val intervalMin: Int = 60,
    val remainingSec: Int = 3600,
    val restarting: Boolean = false,
    val restartCount: Int = 0,
    val lastRestartTxt: String = "",
    val idleSec: Int = 0,
    val note: String = ""
)

data class KiRuntimeInfo(
    val supported: Boolean = false,
    val active: Boolean = false,
    val inKiMap: Boolean = false,
    val state: String = "NONE",
    val sessionFights: Int = 0,
    val kiEntryX: Int = 1486,
    val kiEntryY: Int = 379,
    val note: String = ""
)

data class CbTrialInfo(
    val supported: Boolean = false,
    val nextDaySupported: Boolean = false,
    val armed: Boolean = false,
    val busy: Boolean = false,
    val nextDayBusy: Boolean = false,
    val phase: String = "IDLE",
    val targetWorld: String = "H",
    val trial: Int = 50,
    val trialsByWorld: kotlin.collections.Map<String, Int> = emptyMap(),
    val nextDayTrialsByWorld: kotlin.collections.Map<String, Int> = emptyMap(),
    val lastDoneTxt: String = "",
    val note: String = ""
)

data class WorldRuntimeInfo(
    val letter: String,
    val online: Boolean = false,
    val windowOpen: Boolean = false,
    val inCbMap: Boolean = false,
    val f9Armed: Boolean = false,
    val pendingCamps: Int = 0,
    val attrition: Int? = null,
    val activeTrial: Int? = null,
    val selectedTrial: Int? = null,
    val sessionFights: Int = 0,
    val seasonFights: Int? = null,
    val maxAttrition: Int = 110,
    val ignoreLimits: Boolean = false,
    val statusText: String = "",
    val cmd: String = "IDLE",
    val cbEntryX: Int = 1353,
    val cbEntryY: Int = 342
)

data class SectorTargetItem(
    val shortName: String,
    val penalty: Int,
    val label: String,
    val isFocus: Boolean
)

data class DispecerStatus(
    val online: Boolean = false,
    val multiWorldServer: Boolean = false,
    val autoToggle: Boolean = false,
    val bridgeOnline: Boolean = false,
    val inCbMap: Boolean = false,
    val foeWindowFound: Boolean = false,
    val foeForeground: Boolean = false,
    val activeWorld: String = "",
    val viewWorld: String = "",
    val execWorld: String = "",
    val watchedWorlds: List<String> = emptyList(),
    val worldWatched: Boolean = false,
    val telemetryWorld: String = "",
    val cmd: String = "IDLE",
    val engineNote: String = "Připojování k PC serveru...",
    val worldLabel: String = "",
    val statusText: String = "",
    val attrition: Int? = null,
    val activeTrial: Int? = null,
    val selectedTrial: Int? = null,
    val maxAttrition: Int = 110,
    val maxPenalty: Int = 20,
    val stopMargin: Int = 0,
    val ignoreLimits: Boolean = false,
    val fightUnmarked: Boolean = false,
    val autoBuildCamps: Boolean = false,
    val campCutoffActive: Boolean = false,
    val seasonRemainingTxt: String = "",
    val sessionFights: Int = 0,
    val seasonFights: Int? = null,
    val playerRank: Int? = null,
    val sessionCampsBuilt: Int = 0,
    val pendingCampsCount: Int = 0,
    val cbEntryX: Int = 1353,
    val cbEntryY: Int = 342,
    val wol: WolServerInfo = WolServerInfo(),
    val watchdog: BrowserWatchdogInfo = BrowserWatchdogInfo(),
    val ki: KiRuntimeInfo = KiRuntimeInfo(),
    val cbTrial: CbTrialInfo = CbTrialInfo(),
    val targets: List<SectorTargetItem> = emptyList(),
    val worlds: kotlin.collections.Map<String, WorldRuntimeInfo> = emptyMap(),
    val logs: List<String> = emptyList(),
    val lanUrls: List<String> = emptyList()
)

fun normalizeServerUrl(raw: String): String {
    var s = raw.trim().removeSuffix("/")
    if (s.isEmpty()) return "http://192.168.100.27:17580"
    if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
        s = "http://$s"
    }
    val scheme = s.substringBefore("://").lowercase()
    val afterScheme = s.substringAfter("://")
    val hostPort = afterScheme.substringBefore("/")
    val pathSuffix = if ("/" in afterScheme) "/" + afterScheme.substringAfter("/") else ""
    val hasExplicitPort = if (hostPort.startsWith("[")) {
        "]:" in hostPort
    } else {
        ":" in hostPort
    }
    val finalHostPort = if (hasExplicitPort || scheme == "https") hostPort else "$hostPort:17580"
    return "$scheme://$finalHostPort$pathSuffix".removeSuffix("/")
}

fun compactServerHost(url: String): String =
    url.substringAfter("://").removeSuffix("/")

fun buildSamplePreviewStatus(): DispecerStatus = DispecerStatus(
    online = true,
    multiWorldServer = true,
    autoToggle = true,
    bridgeOnline = true,
    inCbMap = true,
    foeWindowFound = true,
    foeForeground = true,
    activeWorld = "H",
    viewWorld = "H",
    execWorld = "H",
    watchedWorlds = listOf("H", "B"),
    worldWatched = true,
    telemetryWorld = "H",
    cmd = "WAIT:E3A_913s",
    engineNote = "CB Hlídač ZAPNUT pro Svět H • hlídané světy: H, B (Svět H má prioritu)",
    worldLabel = "Svět H",
    statusText = "⏳ Čekám na 🎯 E3A: 15:13 (20% OK)",
    attrition = 84,
    activeTrial = 50,
    maxAttrition = 110,
    maxPenalty = 20,
    stopMargin = 0,
    fightUnmarked = true,
    autoBuildCamps = true,
    seasonRemainingTxt = "7d 14h",
    sessionFights = 451,
    sessionCampsBuilt = 4,
    pendingCampsCount = 0,
    watchdog = BrowserWatchdogInfo(
        supported = true,
        intervalMin = 60,
        remainingSec = 2840,
        restarting = false,
        restartCount = 2,
        lastRestartTxt = "21:15",
        idleSec = 140
    ),
    ki = KiRuntimeInfo(
        supported = true,
        active = false,
        inKiMap = false,
        sessionFights = 18,
        kiEntryX = 1486,
        kiEntryY = 379,
        note = "Připraveno • otevři bojový uzel v KI a zapni F6"
    ),
    cbTrial = CbTrialInfo(
        supported = true,
        nextDaySupported = true,
        armed = false,
        targetWorld = "H",
        trial = 50,
        trialsByWorld = mapOf("H" to 50, "A" to 30, "B" to 23),
        nextDayTrialsByWorld = mapOf("H" to 50),
        note = "U zapnutého světa změní zkoušku na další den v mapě CB (T), nebo před 8:00 automaticky spustí nové kolo CB."
    ),
    targets = listOf(
        SectorTargetItem("E3A", 20, "🔒 15:13", true),
        SectorTargetItem("F5C", 20, "119 / 120", true)
    ),
    worlds = mapOf(
        "A" to WorldRuntimeInfo("A", online = true, windowOpen = true, inCbMap = false, f9Armed = false, attrition = 25, statusText = "Město"),
        "B" to WorldRuntimeInfo("B", online = true, windowOpen = true, inCbMap = true, f9Armed = true, attrition = 38, activeTrial = 23, statusText = "CB aktivní"),
        "H" to WorldRuntimeInfo("H", online = true, windowOpen = true, inCbMap = true, f9Armed = true, attrition = 84, activeTrial = 50, statusText = "CB aktivní")
    ),
    logs = listOf(
        "[09:30:02] Server i zkratky aktivni (F9 zapne/vypne aktualni svet • priorita H)",
        "[09:31:18] CB Hlidac ZAPNUT pro Svet H • hlidane svety: H, B"
    )
)

sealed class JsonVal {
    data class Obj(val fields: kotlin.collections.Map<String, JsonVal>) : JsonVal()
    data class Arr(val items: List<JsonVal>) : JsonVal()
    data class Str(val value: String) : JsonVal()
    data class Num(val raw: String) : JsonVal()
    data class Bool(val value: Boolean) : JsonVal()
    data object Null : JsonVal()

    fun obj(key: String): Obj? = (this as? Obj)?.fields?.get(key) as? Obj
    fun arr(key: String): List<JsonVal> = ((this as? Obj)?.fields?.get(key) as? Arr)?.items ?: emptyList()
    fun str(key: String, def: String = ""): String = ((this as? Obj)?.fields?.get(key) as? Str)?.value ?: def
    fun bool(key: String, def: Boolean = false): Boolean = ((this as? Obj)?.fields?.get(key) as? Bool)?.value ?: def
    fun intOrNull(key: String): Int? = when (val v = (this as? Obj)?.fields?.get(key)) {
        is Num -> v.raw.toDoubleOrNull()?.toInt()
        is Str -> v.value.toIntOrNull()
        else -> null
    }
    fun int(key: String, def: Int = 0): Int = intOrNull(key) ?: def
}

private class SimpleJsonReader(private val src: String) {
    private var pos = 0
    private fun skipWs() { while (pos < src.length && src[pos].isWhitespace()) pos++ }

    fun parseValue(): JsonVal {
        skipWs()
        if (pos >= src.length) return JsonVal.Null
        return when (src[pos]) {
            '{' -> parseObj()
            '[' -> parseArr()
            '"' -> JsonVal.Str(parseString())
            't', 'f' -> parseBool()
            'n' -> { pos = (pos + 4).coerceAtMost(src.length); JsonVal.Null }
            else -> parseNum()
        }
    }

    private fun parseObj(): JsonVal.Obj {
        val map = LinkedHashMap<String, JsonVal>()
        pos++; skipWs()
        if (pos < src.length && src[pos] == '}') { pos++; return JsonVal.Obj(map) }
        while (pos < src.length) {
            skipWs()
            if (pos >= src.length || src[pos] != '"') break
            val k = parseString()
            skipWs()
            if (pos < src.length && src[pos] == ':') pos++
            map[k] = parseValue()
            skipWs()
            if (pos < src.length && src[pos] == ',') pos++
            else if (pos < src.length && src[pos] == '}') { pos++; break }
            else break
        }
        return JsonVal.Obj(map)
    }

    private fun parseArr(): JsonVal.Arr {
        val list = ArrayList<JsonVal>()
        pos++; skipWs()
        if (pos < src.length && src[pos] == ']') { pos++; return JsonVal.Arr(list) }
        while (pos < src.length) {
            list.add(parseValue())
            skipWs()
            if (pos < src.length && src[pos] == ',') pos++
            else if (pos < src.length && src[pos] == ']') { pos++; break }
            else break
        }
        return JsonVal.Arr(list)
    }

    private fun parseString(): String {
        if (pos < src.length && src[pos] == '"') pos++
        val sb = StringBuilder()
        while (pos < src.length) {
            val c = src[pos++]
            if (c == '"') break
            if (c == '\\' && pos < src.length) {
                when (val esc = src[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> if (pos + 4 <= src.length) {
                        src.substring(pos, pos + 4).toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        pos += 4
                    }
                    else -> sb.append(esc)
                }
            } else sb.append(c)
        }
        return sb.toString()
    }

    private fun parseBool(): JsonVal.Bool = if (src.startsWith("true", pos)) {
        pos += 4; JsonVal.Bool(true)
    } else {
        pos = (pos + 5).coerceAtMost(src.length); JsonVal.Bool(false)
    }

    private fun parseNum(): JsonVal.Num {
        val start = pos
        while (pos < src.length && src[pos] in "-+0123456789.eE") pos++
        if (pos == start) pos++
        return JsonVal.Num(src.substring(start, pos))
    }
}

fun parseDispecerStatusJson(rawJson: String): DispecerStatus {
    val root = runCatching { SimpleJsonReader(rawJson).parseValue() }.getOrNull() ?: return DispecerStatus()
    val rootFields = (root as? JsonVal.Obj)?.fields.orEmpty()
    val hasMultiWorld = rootFields.containsKey("worlds") || rootFields.containsKey("activeWorld")
    val tel = root.obj("telemetry")
    val cfg = root.obj("config")
    val wolObj = root.obj("wol")
    val wdObj = root.obj("watchdog")
    val kiObj = root.obj("ki")
    val cbtObj = root.obj("cbTrial")
    val cmd = root.str("cmd", "IDLE")
    val targets = tel?.arr("targets")?.mapNotNull { item ->
        val o = item as? JsonVal.Obj ?: return@mapNotNull null
        val sh = o.str("short", "")
        if (sh.isEmpty()) null else SectorTargetItem(sh, o.int("penalty", 0), o.str("label", ""), o.bool("isFocus", false))
    } ?: emptyList()

    val inCb = if (rootFields.containsKey("inCbMap")) {
        root.bool("inCbMap", false)
    } else {
        (tel?.str("activeMap", "") == "gg") || (cmd != "WAIT:MIMO_CB" && cmd != "IDLE")
    }

    val bridgeOn = root.bool("bridgeOnline", false)
    val foeWin = root.bool("foeWindowFound", false)
    val defEntryX = cfg?.int("cb_entry_x", 1353) ?: 1353
    val defEntryY = cfg?.int("cb_entry_y", 342) ?: 342

    val rawMac = wolObj?.str("mac", "").orEmpty().ifBlank { cfg?.str("wol_mac", "").orEmpty() }
    val wolInfo = WolServerInfo(
        mac = normalizeMacAddress(rawMac),
        ip = wolObj?.str("ip", "").orEmpty(),
        port = wolObj?.int("port", 9) ?: 9,
        adapter = wolObj?.str("adapter", "").orEmpty(),
        isWifi = wolObj?.bool("isWifi", true) ?: true,
        wakeArmed = wolObj?.bool("wakeArmed", false) ?: false,
        magicPacket = wolObj?.str("magicPacket", "").orEmpty(),
        note = wolObj?.str("note", "").orEmpty()
    )

    val watchdogInfo = if (wdObj != null) {
        BrowserWatchdogInfo(
            supported = wdObj.bool("supported", true),
            intervalMin = wdObj.int("intervalMin", 60),
            remainingSec = wdObj.int("remainingSec", 0),
            restarting = wdObj.bool("restarting", false),
            restartCount = wdObj.int("restartCount", 0),
            lastRestartTxt = wdObj.str("lastRestartTxt", ""),
            idleSec = wdObj.int("idleSec", 0),
            note = wdObj.str("note", "")
        )
    } else {
        BrowserWatchdogInfo(
            supported = false,
            intervalMin = cfg?.int("watchdog_interval_min", 0) ?: 0,
            remainingSec = 0
        )
    }

    val kiInfo = if (kiObj != null) {
        KiRuntimeInfo(
            supported = kiObj.bool("supported", true),
            active = kiObj.bool("active", false),
            inKiMap = kiObj.bool("inKiMap", false),
            state = kiObj.str("state", "NONE"),
            sessionFights = kiObj.int("sessionFights", 0),
            kiEntryX = kiObj.int("kiEntryX", defEntryX + 133),
            kiEntryY = kiObj.int("kiEntryY", defEntryY + 37),
            note = kiObj.str("note", "")
        )
    } else {
        KiRuntimeInfo(
            supported = false,
            kiEntryX = defEntryX + 133,
            kiEntryY = defEntryY + 37
        )
    }

    val cbTrialInfo = if (cbtObj != null) {
        val byWMap = LinkedHashMap<String, Int>()
        val byWObj = cbtObj.obj("trialsByWorld")
        if (byWObj != null) {
            for (k in byWObj.fields.keys) {
                val cleanK = k.trim().uppercase()
                val v = byWObj.intOrNull(k)
                if (cleanK.isNotEmpty() && v != null) {
                    byWMap[cleanK] = v.coerceIn(1, 50)
                }
            }
        }
        val ndByWMap = LinkedHashMap<String, Int>()
        val ndByWObj = cbtObj.obj("nextDayTrialsByWorld")
        if (ndByWObj != null) {
            for (k in ndByWObj.fields.keys) {
                val cleanK = k.trim().uppercase()
                val v = ndByWObj.intOrNull(k)
                if (cleanK.isNotEmpty() && v != null) {
                    ndByWMap[cleanK] = v.coerceIn(1, 50)
                }
            }
        }
        val tgtW = findWorldSpec(cbtObj.str("targetWorld", "H")).letter
        val trVal = cbtObj.int("trial", 50).coerceIn(1, 50)
        if (!byWMap.containsKey(tgtW)) byWMap[tgtW] = trVal
        CbTrialInfo(
            supported = cbtObj.bool("supported", true),
            nextDaySupported = cbtObj.bool("nextDaySupported", false),
            armed = cbtObj.bool("armed", false),
            busy = cbtObj.bool("busy", false),
            nextDayBusy = cbtObj.bool("nextDayBusy", false),
            phase = cbtObj.str("phase", "IDLE"),
            targetWorld = tgtW,
            trial = trVal,
            trialsByWorld = byWMap,
            nextDayTrialsByWorld = ndByWMap,
            lastDoneTxt = cbtObj.str("lastDoneTxt", ""),
            note = cbtObj.str("note", "")
        )
    } else {
        CbTrialInfo(supported = false)
    }

    val rawTelLetter = tel?.str("worldLetter", "")?.trim()?.uppercase().orEmpty()
    val telUrlLetter = detectWorldLetterFromUrl(tel?.str("worldUrl", "").orEmpty()).orEmpty()
    val cfgUrlLetter = detectWorldLetterFromUrl(cfg?.str("default_foe_url", "").orEmpty()).orEmpty()
    val liveTelWorld = rawTelLetter.ifEmpty { telUrlLetter }
    val detectedActive = root.str("activeWorld", "").trim().uppercase()
        .ifEmpty { liveTelWorld }
        .ifEmpty { cfgUrlLetter }
        .ifEmpty { "H" }
    val detectedView = root.str("viewWorld", "").trim().uppercase().ifEmpty { detectedActive }
    val autoOn = root.bool("autoToggle", false)

    val parsedWatched = if (rootFields.containsKey("watchedWorlds")) {
        root.arr("watchedWorlds").mapNotNull { (it as? JsonVal.Str)?.value?.trim()?.uppercase() }.filter { it.isNotEmpty() }
    } else {
        if (autoOn && detectedActive.isNotEmpty()) listOf(detectedActive) else emptyList()
    }
    val watchedSet = parsedWatched.toSet()
    val detectedExec = root.str("execWorld", "").trim().uppercase()
        .ifEmpty { parsedWatched.firstOrNull().orEmpty() }
    val isViewWatched = if (rootFields.containsKey("worldWatched")) {
        root.bool("worldWatched", false)
    } else if (rootFields.containsKey("watchedWorlds")) {
        detectedView in watchedSet
    } else {
        autoOn
    }

    val worldsMap = LinkedHashMap<String, WorldRuntimeInfo>()
    for (wItem in root.arr("worlds")) {
        val wo = wItem as? JsonVal.Obj ?: continue
        val ltr = wo.str("letter", "").trim().uppercase()
        if (ltr.isEmpty()) continue
        worldsMap[ltr] = WorldRuntimeInfo(
            letter = ltr,
            online = wo.bool("online", false),
            windowOpen = wo.bool("windowOpen", wo.bool("online", false)),
            inCbMap = wo.bool("inCbMap", false),
            f9Armed = wo.bool("f9Armed", ltr in watchedSet),
            pendingCamps = wo.int("pendingCamps", 0),
            attrition = wo.intOrNull("attrition"),
            activeTrial = wo.intOrNull("activeTrial"),
            selectedTrial = wo.intOrNull("selectedTrial"),
            sessionFights = wo.int("sessionFights", 0),
            seasonFights = wo.intOrNull("seasonFights"),
            maxAttrition = wo.int("maxAttrition", 110),
            ignoreLimits = wo.bool("ignoreLimits", false),
            statusText = wo.str("statusText", ""),
            cmd = wo.str("cmd", "IDLE"),
            cbEntryX = wo.int("cbEntryX", defEntryX),
            cbEntryY = wo.int("cbEntryY", defEntryY)
        )
    }

    if (worldsMap.isEmpty() && liveTelWorld.isNotEmpty() && bridgeOn) {
        worldsMap[liveTelWorld] = WorldRuntimeInfo(
            letter = liveTelWorld,
            online = true,
            windowOpen = foeWin || bridgeOn,
            inCbMap = inCb,
            f9Armed = autoOn,
            pendingCamps = tel?.int("pendingCampsCount", 0) ?: 0,
            attrition = tel?.intOrNull("attrition"),
            activeTrial = tel?.intOrNull("activeTrial"),
            selectedTrial = tel?.intOrNull("selectedTrial"),
            sessionFights = tel?.int("sessionFights", 0) ?: 0,
            seasonFights = tel?.intOrNull("seasonFights"),
            maxAttrition = tel?.int("maxAttrition", 110) ?: 110,
            ignoreLimits = tel?.bool("ignoreLimits", false) ?: false,
            statusText = tel?.str("statusText", "").orEmpty(),
            cmd = cmd,
            cbEntryX = defEntryX,
            cbEntryY = defEntryY
        )
    }

    val viewEntry = worldsMap[detectedView] ?: worldsMap[detectedActive]
    val effEntryX = viewEntry?.cbEntryX ?: defEntryX
    val effEntryY = viewEntry?.cbEntryY ?: defEntryY
    val effWorldLabel = tel?.str("worldLabel", "").orEmpty().ifBlank { findWorldSpec(detectedView).title }

    return DispecerStatus(
        online = true,
        multiWorldServer = hasMultiWorld,
        autoToggle = autoOn || parsedWatched.isNotEmpty(),
        bridgeOnline = bridgeOn,
        inCbMap = inCb,
        foeWindowFound = foeWin,
        foeForeground = root.bool("foeForeground", false),
        activeWorld = detectedActive,
        viewWorld = detectedView,
        execWorld = detectedExec,
        watchedWorlds = parsedWatched,
        worldWatched = isViewWatched,
        telemetryWorld = liveTelWorld,
        cmd = cmd,
        engineNote = root.str("engineNote", ""),
        worldLabel = effWorldLabel,
        statusText = tel?.str("statusText", "").orEmpty(),
        attrition = tel?.intOrNull("attrition"),
        activeTrial = tel?.intOrNull("activeTrial"),
        selectedTrial = tel?.intOrNull("selectedTrial"),
        maxAttrition = tel?.int("maxAttrition", 110) ?: 110,
        maxPenalty = tel?.int("maxPenalty", 20) ?: 20,
        stopMargin = tel?.int("stopMargin", 0) ?: 0,
        ignoreLimits = tel?.bool("ignoreLimits", false) ?: false,
        fightUnmarked = tel?.bool("fightUnmarked", false) ?: false,
        autoBuildCamps = tel?.bool("autoBuildCamps", false) ?: false,
        campCutoffActive = tel?.bool("campCutoffActive", false) ?: false,
        seasonRemainingTxt = tel?.str("seasonRemainingTxt", "").orEmpty(),
        sessionFights = tel?.int("sessionFights", 0) ?: 0,
        seasonFights = tel?.intOrNull("seasonFights"),
        playerRank = tel?.intOrNull("playerRank"),
        sessionCampsBuilt = tel?.int("sessionCampsBuilt", 0) ?: 0,
        pendingCampsCount = tel?.int("pendingCampsCount", 0) ?: 0,
        cbEntryX = effEntryX,
        cbEntryY = effEntryY,
        wol = wolInfo,
        watchdog = watchdogInfo,
        ki = kiInfo,
        cbTrial = cbTrialInfo,
        targets = targets,
        worlds = worldsMap,
        logs = root.arr("logs").mapNotNull { (it as? JsonVal.Str)?.value },
        lanUrls = root.arr("lanUrls").mapNotNull { (it as? JsonVal.Str)?.value }
    )
}
