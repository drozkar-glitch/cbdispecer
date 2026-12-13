package cz.mares.cbdispecer

data class SectorTargetItem(
    val shortName: String,
    val penalty: Int,
    val label: String,
    val isFocus: Boolean
)

data class DispecerStatus(
    val online: Boolean = false,
    val autoToggle: Boolean = false,
    val bridgeOnline: Boolean = false,
    val inCbMap: Boolean = false,
    val foeWindowFound: Boolean = false,
    val foeForeground: Boolean = false,
    val cmd: String = "IDLE",
    val engineNote: String = "Připojování k PC serveru...",
    val worldLabel: String = "",
    val statusText: String = "",
    val attrition: Int? = null,
    val maxAttrition: Int = 110,
    val maxPenalty: Int = 20,
    val stopMargin: Int = 0,
    val ignoreLimits: Boolean = false,
    val fightUnmarked: Boolean = false,
    val autoBuildCamps: Boolean = false,
    val campCutoffActive: Boolean = false,
    val seasonRemainingTxt: String = "",
    val sessionFights: Int = 0,
    val sessionCampsBuilt: Int = 0,
    val cbEntryX: Int = 1155,
    val cbEntryY: Int = 505,
    val targets: List<SectorTargetItem> = emptyList(),
    val logs: List<String> = emptyList(),
    val lanUrls: List<String> = emptyList()
)

fun normalizeServerUrl(raw: String): String {
    var s = raw.trim().removeSuffix("/")
    if (s.isEmpty()) return "http://192.168.100.27:17580"
    if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
        s = "http://$s"
    }
    val hostPort = s.substringAfter("://").substringBefore("/")
    val finalHostPort = if (":" in hostPort) hostPort else "$hostPort:17580"
    return "${s.substringBefore("://").lowercase()}://$finalHostPort"
}

fun buildSamplePreviewStatus(): DispecerStatus = DispecerStatus(
    online = true,
    autoToggle = true,
    bridgeOnline = true,
    inCbMap = true,
    foeWindowFound = true,
    foeForeground = true,
    cmd = "WAIT:E2A_913s",
    engineNote = "CB Autopilot ZAPNUT (F9) • hlídám mapu i na pozadí",
    worldLabel = "Svět H",
    statusText = "⏳ Čekám na 🎯 E2A: 15:13 (20% OK)",
    attrition = 84,
    maxAttrition = 110,
    maxPenalty = 20,
    stopMargin = 0,
    fightUnmarked = true,
    autoBuildCamps = true,
    seasonRemainingTxt = "9h 22m",
    sessionFights = 426,
    sessionCampsBuilt = 4,
    targets = listOf(
        SectorTargetItem("E2A", 20, "🔒 15:13", true),
        SectorTargetItem("D1B", 20, "142 / 220", false),
        SectorTargetItem("B2A", 40, "🔒 01:48:10", true)
    ),
    logs = listOf(
        "[22:14:02] Server i klavesove zkratky aktivni (F9 / F8 / F7 / Ctrl+Esc)",
        "[22:15:18] Vstup do Cechovnich bitev uspesny • mapa CB aktivni",
        "[22:18:44] CB Autopilot ZAPNUT (F9) • hlidam mapu i na pozadi"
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
    val tel = root.obj("telemetry")
    val cfg = root.obj("config")
    val cmd = root.str("cmd", "IDLE")
    val targets = tel?.arr("targets")?.mapNotNull { item ->
        val o = item as? JsonVal.Obj ?: return@mapNotNull null
        val sh = o.str("short", "")
        if (sh.isEmpty()) null else SectorTargetItem(sh, o.int("penalty", 0), o.str("label", ""), o.bool("isFocus", false))
    } ?: emptyList()

    val inCb = if ((root as? JsonVal.Obj)?.fields?.containsKey("inCbMap") == true) {
        root.bool("inCbMap", false)
    } else {
        (tel?.str("activeMap", "") == "gg") || (cmd != "WAIT:MIMO_CB" && cmd != "IDLE")
    }

    return DispecerStatus(
        online = true,
        autoToggle = root.bool("autoToggle", false),
        bridgeOnline = root.bool("bridgeOnline", false),
        inCbMap = inCb,
        foeWindowFound = root.bool("foeWindowFound", false),
        foeForeground = root.bool("foeForeground", false),
        cmd = cmd,
        engineNote = root.str("engineNote", ""),
        worldLabel = tel?.str("worldLabel", "").orEmpty(),
        statusText = tel?.str("statusText", "").orEmpty(),
        attrition = tel?.intOrNull("attrition"),
        maxAttrition = tel?.int("maxAttrition", 110) ?: 110,
        maxPenalty = tel?.int("maxPenalty", 20) ?: 20,
        stopMargin = tel?.int("stopMargin", 0) ?: 0,
        ignoreLimits = tel?.bool("ignoreLimits", false) ?: false,
        fightUnmarked = tel?.bool("fightUnmarked", false) ?: false,
        autoBuildCamps = tel?.bool("autoBuildCamps", false) ?: false,
        campCutoffActive = tel?.bool("campCutoffActive", false) ?: false,
        seasonRemainingTxt = tel?.str("seasonRemainingTxt", "").orEmpty(),
        sessionFights = tel?.int("sessionFights", 0) ?: 0,
        sessionCampsBuilt = tel?.int("sessionCampsBuilt", 0) ?: 0,
        cbEntryX = cfg?.int("cb_entry_x", 1155) ?: 1155,
        cbEntryY = cfg?.int("cb_entry_y", 505) ?: 505,
        targets = targets,
        logs = root.arr("logs").mapNotNull { (it as? JsonVal.Str)?.value },
        lanUrls = root.arr("lanUrls").mapNotNull { (it as? JsonVal.Str)?.value }
    )
}
