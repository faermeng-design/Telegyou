package org.telegram.messenger

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.math.ln
import kotlin.math.sqrt

/** Bounded, offline inspection. Never import or execute the candidate. */
internal object PluginAnalysis {
    const val LIMIT = 8 * 1024 * 1024
    fun read(input: InputStream, limit: Int = LIMIT): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            require(n > 0 && n <= limit - out.size())
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    data class Report(val hash: String, val risk: Int, val notes: List<String>, val imports: Set<String>, val calls: Set<String>)
    private val rules = listOf(
        "Внешние соединения" to Regex("""\b(requests|urllib|socket|httpx|aiohttp|OkHttpClient|URLConnection|websocket|https?://)"""),
        "Чтение или отправка сообщений" to Regex("""\b(send_message|sendMessage|on_send_message_hook|on_update_hook|MessagesStorage|getMessagesController)"""),
        "Доступ к файлам или буферу обмена" to Regex("""\b(open|FileInputStream|ClipboardManager|getPrimaryClip|get_clipboard|read_bytes|read_text)\b"""),
        "Динамическое выполнение кода" to Regex("""\b(exec|eval|compile|__import__|loadLibrary|DexClassLoader|pickle\.loads|marshal\.loads)\s*\("""),
        "Запуск команд" to Regex("""\b(subprocess|os\.system|Runtime\.getRuntime|ProcessBuilder|os\.popen)\b"""),
        "Данные сеанса" to Regex("""(?i)\b(auth_key|authkey|getAuthKey|tgnet\.dat|userconfing\.xml|session_string)\b"""),
        "Закодированные данные" to Regex("""\b(b64decode|urlsafe_b64decode|fromhex|decompress)\b""")
    )
    private val imports = Regex("""(?m)^[ \t]*(?:from|import)[ \t]+([\w.]{1,100})""")
    fun inspect(bytes: ByteArray, archive: Boolean): Report {
        require(bytes.size in 1..LIMIT)
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val modules = linkedSetOf<String>()
        val hits = linkedSetOf<Int>()
        val calls = linkedSetOf<String>()
        var opaque = false
        var scripts = 0
        fun scan(data: ByteArray) {
            scripts++
            val text = data.toString(Charsets.UTF_8)
            if ('\u0000' in text || '\uFFFD' in text) opaque = true
            for (m in imports.findAll(text).take(64)) if (modules.size < 64) modules.add(m.groupValues[1])
            rules.forEachIndexed { i, rule ->
                val match = rule.second.find(text) ?: return@forEachIndexed
                hits.add(i)
                calls.add(match.groupValues[1] + " · " + rule.first)
            }
        }
        if (!archive) scan(bytes) else ZipInputStream(bytes.inputStream()).use { zip ->
            val names = hashSetOf<String>()
            var budget = 16 * 1024 * 1024
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name
                require(names.size < 2000 && names.add(path) && !path.startsWith('/') && '\\' !in path && ".." !in path.split('/'))
                val data = read(zip, minOf(LIMIT, budget))
                budget -= data.size
                if (entry.isDirectory) continue
                when (path.substringAfterLast('.').lowercase()) {
                    "plugin", "py" -> scan(data)
                    "pyc" -> { scripts++; opaque = true }
                    "png", "jpg", "webp", "txt", "json", "md", "svg" -> Unit
                    else -> opaque = true
                }
            }
        }
        require(scripts > 0)
        val notes = hits.map { rules[it].first }.toMutableList()
        if (opaque) notes.add("Есть двоичные или нечитаемые данные")
        val danger = 4 in hits || (5 in hits && 0 in hits) || (3 in hits && 6 in hits)
        return Report(hash, if (danger) 2 else if (notes.isEmpty()) 0 else 1, notes, modules, calls)
    }
}

/** Fit a sparse TF-IDF model to the current catalog, then find nearest neighbours by cosine. */
internal class TaskIndex(texts: List<String>) {
    private val words = Regex("[a-zа-я0-9]{2,}")
    private val aliases = listOf(
        "реклам спам ads advert adblock промо spam", "чист убра удал скры заблок hide block remov clean filter",
        "игр game play поигр развлеч", "анима anim плавн", "ввод печат набира набор typing type input", "текст text",
        "сообщ message смс", "перевод перевест transl", "музык аудио music audio песн",
        "скач сохран download save", "голос voice войс", "видео video кружоч",
        "фот photo image картин", "оформ дизайн theme тем интерфейс appearance",
        "невидим призрак ghost приват privacy", "уведом notification", "стикер sticker",
        "эмод emoji смайл", "чат chat переписк", "шрифт font", "удален deleted"
    ).map { it.split(' ') }
    private val stop = "хочу мне нужен нужна чтобы для как плагин который можно найти the for and plugin with this".split(' ').toSet()
    private fun counts(text: String): Map<String,Int> {
        val result = mutableMapOf<String,Int>()
        for (m in words.findAll(text.lowercase().replace('ё','е')).take(512)) {
            val w = m.value
            if (w in stop) continue
            val concept = aliases.indexOfFirst { group -> group.any { if(it=="play") w==it else w.startsWith(it) } }
            val key = if (concept >= 0) "#$concept" else w.take(6)
            result[key] = (result[key] ?: 0) + 1
        }
        return result
    }
    private val df = mutableMapOf<String,Int>()
    private val documents = texts.map(::counts).also { docs ->
        docs.forEach { doc -> doc.keys.forEach { df[it] = (df[it] ?: 0) + 1 } }
    }.map { vector(it, texts.size) }
    private fun vector(counts: Map<String,Int>, n: Int): Map<String,Double> {
        val weights = counts.mapValues { (k,v) -> (1 + ln(v.toDouble())) * (1 + ln((n+1.0)/((df[k] ?: 0)+1))) }
        val norm = sqrt(weights.values.sumOf { it*it }).coerceAtLeast(1.0)
        return weights.mapValues { it.value / norm }
    }
    fun rank(query: String): List<Int> {
        val q = vector(counts(query),documents.size)
        return documents.mapIndexed { i,d ->
            val overlap = q.keys.count { it in d }
            val cosine = q.entries.sumOf { (k,v) -> v * (d[k] ?: 0.0) }
            i to cosine * overlap * overlap
        }
            .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
}

object PluginJournal {
    data class Event(val time: Long, val plugin: String, val message: String, val level: Int, val count: Int)
    private val entries = java.util.ArrayDeque<Event>()
    private var size = 0
    @JvmStatic @Synchronized fun record(tag: String, text: String, priority: Int) {
        val msg = text.takeLast(24000).trim()
        if (msg.isEmpty()) return
        val plugin = if (msg.startsWith("[")) msg.substringBefore(']', "").drop(1).take(80).ifBlank { tag } else tag.take(80)
        val level = when {
            priority >= 6 || "Traceback (" in msg || msg.contains("error",true) || msg.contains("exception",true) -> 1
            priority == 5 || msg.contains("warning",true) -> 2
            plugin == "Система" -> 4
            else -> 3
        }
        val last = entries.peekLast()
        var count = 1
        if (last != null && last.plugin == plugin && last.message == msg && last.level == level) {
            count += entries.removeLast().count
            size -= msg.length
        }
        size += msg.length
        entries.addLast(Event(System.currentTimeMillis(),plugin,msg,level,count))
        while (entries.size > 300 || size > 180000) size -= entries.removeFirst().message.length
    }
    @JvmStatic @Synchronized fun dump() = entries.joinToString("\n") { it.message }
    @Synchronized fun snapshot() = entries.toList().asReversed()
    @Synchronized fun clear() { entries.clear(); size = 0 }
}
