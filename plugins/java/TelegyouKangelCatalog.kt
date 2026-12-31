package org.telegram.messenger

import android.app.Activity
import org.telegram.ui.TelegyouCatalogControl
import android.os.Handler
import android.os.Looper
import android.widget.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Independent reader of the GPLv3 Kangel Plugins-Store index. */
object TelegyouKangelCatalog {
    private const val SOURCE = "https://git.kangel.xyz/KangelPlugins/Plugins-Store"
    private val mirrors = listOf(
        "$SOURCE/raw/branch/main/store.json",
        "https://raw.githubusercontent.com/Kangel-Plugins/Plugins-Store/main/store.json"
    )
    private const val LIMIT = 8 * 1024 * 1024
    private val worker = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean()
    private val main = Handler(Looper.getMainLooper())
    private var retryAfter = 0L
    private data class Entry(val id: String, val name: String, val version: String,
        val author: String, val description: String, val category: String, val url: String, val hash: String)
    private fun entries(raw: String): List<Entry> {
        val json = JSONObject(raw)
        require(json.length() in 1..20000)
        return json.keys().asSequence().mapNotNull { id ->
            val p = json.optJSONObject(id) ?: return@mapNotNull null
            val hash = p.optString("hash").lowercase()
            val url = p.optString("url")
            if (!hash.matches(Regex("[a-f0-9]{64}")) || !allowed(url)) return@mapNotNull null
            val file = URI(url).path.substringAfterLast('/')
            if (!TelegyouPlugins.isSupported(file)) return@mapNotNull null
            Entry(id, p.optString("name", id), p.optString("version"), p.optString("author"),
                android.text.Html.fromHtml(p.optString("description_ru").ifBlank { p.optString("description") }).toString().trim(), p.optString("status"), url, hash)
        }.sortedBy { it.name.lowercase() }.toList().also { require(it.isNotEmpty()) }
    }
    private fun allowed(value: String): Boolean = runCatching {
        val u = URI(value)
        u.scheme == "https" && u.userInfo == null && u.port in listOf(-1,443) &&
            when(u.host?.lowercase()) {
                "git.kangel.xyz" -> u.path.startsWith("/KangelPlugins/Plugins-Store/raw/branch/main/")
                "raw.githubusercontent.com" -> u.path.startsWith("/Kangel-Plugins/Plugins-Store/")
                else -> false
            }
    }.getOrDefault(false)

    // Bounded responses, HTTPS-only redirects and no credentials on catalog requests.
    private fun connection(url: String, etag: String? = null): HttpURLConnection {
        var current = url
        repeat(4) {
            check(!TelegyouCatalogControl.blocked)
            require(allowed(current))
            val c = URL(current).openConnection() as HttpURLConnection
            c.connectTimeout = 12000
            c.readTimeout = 20000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Telegyou-KangelCatalog/1.0")
            if (!etag.isNullOrEmpty()) c.setRequestProperty("If-None-Match", etag)
            val code = c.responseCode
            if (code in listOf(301,302,303,307,308)) {
                val location = c.getHeaderField("Location")
                c.disconnect()
                require(location != null)
                current = URL(URL(current), location).toString()
            } else return c
        }
        error("Too many redirects")
    }
    private fun read(c: HttpURLConnection): ByteArray {
        require(c.contentLengthLong <= LIMIT)
        return c.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while(true) {
                check(!TelegyouCatalogControl.blocked)
                val n = input.read(buffer)
                if(n < 0) break
                require(output.size() + n <= LIMIT)
                output.write(buffer,0,n)
            }
            output.toByteArray()
        }
    }
    private fun cache(a: Activity) = File(a.filesDir,"kangel-catalog-v1.json")
    private fun load(a: Activity): Pair<List<Entry>, Boolean> {
        val file = cache(a)
        val cached = runCatching {
            require(file.length() in 1..LIMIT.toLong())
            entries(file.readText())
        }.getOrNull()
        val prefs = a.getSharedPreferences("kangel_catalog",0)
        val now = System.currentTimeMillis()
        if(cached != null && now - prefs.getLong("checked",0) in 0..21600000L) return cached to false
        if(now < retryAfter) {
            if(cached != null) return cached to true
            error("Retry later")
        }
        for(url in mirrors) {
            try {
                val etag = if(prefs.getString("source","")==url && cached!=null) prefs.getString("etag",null) else null
                val c = connection(url,etag)
                try {
                    if(c.responseCode==304 && cached!=null) {
                        prefs.edit().putLong("checked",now).apply()
                        return cached to false
                    }
                    require(c.responseCode==200)
                    val bytes=read(c)
                    val list=entries(bytes.toString(Charsets.UTF_8))
                    val temp=File(file.path+".tmp")
                    temp.writeBytes(bytes)
                    check(temp.renameTo(file))
                    prefs.edit().putLong("checked",now).putString("source",url)
                        .putString("etag",c.getHeaderField("ETag")).apply()
                    return list to false
                } finally { c.disconnect() }
            } catch(_: Exception) { }
        }
        retryAfter=now+900000L
        if(cached!=null) return cached to true
        error("Catalog unavailable")
    }
    @JvmStatic fun open(a: Activity) {
        if(!busy.compareAndSet(false,true)) { toast(a,"Каталог уже загружается"); return }
        toast(a,"Загрузка каталога Kangel…")
        worker.execute {
            val result=runCatching { check(TelegyouCatalogControl.allowed()); load(a) }
            main.post {
                busy.set(false)
                if(a.isFinishing || a.isDestroyed) return@post
                result.onSuccess { (list,stale) -> show(a,list,stale) }
                    .onFailure { toast(a,"Каталог временно недоступен. Повторите позже.") }
            }
        }
    }
    private fun toast(a:Activity,text:String) { Toast.makeText(a,text,Toast.LENGTH_LONG).show() }
    private fun show(activity:Activity,all:List<Entry>,stale:Boolean) = with(PluginList(activity,"Каталог плагинов","Название, автор или описание")) {
        val categories=listOf("","utilities","customization","fun","informational","messages","library")
        val labels=listOf("Все","Утилиты","Оформление","Развлечения","Информация","Сообщения","Библиотеки")
        val filters=listOf("Все плагины","Установленные","Не установлены","Другая версия")
        val sorts=listOf("По названию А–Я","По названию Я–А","По автору")
        var category=0
        var filter=0
        var sort=0
        var task=""
        var generation=0
        var overlay:android.app.Dialog?=null
        val banner=box(0xff4f378b.toInt(),16,10,true)
        val query=text("",13,FG,true).apply { maxLines=2; ellipsize=android.text.TextUtils.TruncateAt.END }
        val installed=TelegyouPlugins.getList().associate { it.id to it.version }.toMutableMap()
        val index by lazy { TaskIndex(all.map { it.name+" "+it.name+" "+it.description+" "+it.category }) }
        var rankedTask=""
        var ranked=all
        fun render() {
            val token=++generation
            val term=search.text.toString().trim()
            val selected=categories[category]
            val mode=filter
            val order=sort
            val prompt=task
            val versions=installed.toMap()
            banner.visibility=if(prompt.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
            query.text="Подбор · $prompt"
            worker.execute {
                if(rankedTask!=prompt) {
                    ranked=if(prompt.isEmpty()) all else index.rank(prompt).map { all[it] }
                    rankedTask=prompt
                }
                val matches=ranked.filter { e ->
                    (selected.isEmpty() || e.category==selected) &&
                    (term.isBlank() || e.name.contains(term,true) || e.author.contains(term,true) || e.description.contains(term,true)) &&
                    when(mode) {
                        1 -> e.id in versions
                        2 -> e.id !in versions
                        3 -> e.id in versions && versions[e.id]!=e.version
                        else -> true
                    }
                }
                val shown=when {
                    prompt.isNotEmpty() -> matches
                    order==1 -> matches.asReversed()
                    order==2 -> matches.sortedBy { it.author.lowercase() }
                    else -> matches
                }
                main.post {
                    if(token!=generation || !dialog.isShowing) return@post
                    subtitle.text="Kangel Plugins · ${shown.size}/${all.size}"+if(stale)" · кеш" else ""
                    rows(shown.size) { i ->
                        val e=shown[i]
                        val same=versions[e.id]==e.version
                        put(box(row=true).apply {
                            put(text(e.name,16,FG,true),0,1f)
                            val label=labels.getOrNull(categories.indexOf(e.category)) ?: e.category
                            put(if(prompt.isNotEmpty() && i==0) pill("Лучшее совпадение",GREEN,0xff1f3626.toInt()) else pill(label),6)
                        })
                        put(text(e.author+" · "+e.version,12,DIM),4)
                        put(text(e.description,14).apply { maxLines=4; ellipsize=android.text.TextUtils.TruncateAt.END },10)
                        put(box(row=true).apply {
                            put(button("Подробнее",TILE) {
                                overlay=sheet(e.name) { d ->
                                    put(text(e.author+" · "+e.version,13,LILAC),8)
                                    put(text(e.description),12)
                                    put(button("Kangel Plugins-Store · GPLv3 ↗") { org.telegram.messenger.browser.Browser.openUrl(a,SOURCE) },12)
                                    put(button("Скачать и проверить",LILAC,DARK) { d.dismiss(); download(a,e) },8)
                                }
                            },0,1f)
                            put(if(same) pill("Установлен",GREEN,0xff1f3626.toInt()).apply { minimumHeight=px(46) }
                                else button("Установить",LILAC,DARK) { download(a,e) },8,1f)
                        },12)
                    }
                }
            }
        }
        subtitle.tap { org.telegram.messenger.browser.Browser.openUrl(a,SOURCE) }
        bar.put(button("✦",0xff4f378b.toInt()) {
            overlay=sheet("Подбор по задаче") { d ->
                put(text("Локальная модель ищет похожие описания. Запрос остаётся на устройстве.",13,DIM),8)
                val field=input("Например, хочу убрать рекламу или поиграть в чате",true).apply { setText(task) }
                put(field,12)
                put(button("Найти похожие",LILAC,DARK) {
                    task=field.text.toString().trim()
                    search.setText("")
                    d.dismiss(); render()
                },10)
            }
        }.apply { minimumWidth=px(44); contentDescription="Подбор по задаче" },4)
        bar.put(icon("M2 5H22V7H2ZM5 11H19V13H5ZM9 17H15V19H9Z","Фильтры и сортировка") {
            overlay=sheet("Сортировка и фильтры") { d ->
                filters.forEachIndexed { i,label ->
                    put(button(if(filter==i)"✓  $label" else label,if(filter==i)DARK else CARD) {
                        filter=i; d.dismiss(); render()
                    },6)
                }
                put(text(if(task.isEmpty()) "Сортировка" else "Сортировка отключит подбор",13,DIM),12)
                sorts.forEachIndexed { i,label ->
                    put(button(if(sort==i && task.isEmpty())"✓  $label" else label,if(sort==i && task.isEmpty())DARK else CARD) {
                        sort=i; task=""; d.dismiss(); render()
                    },6)
                }
            }
        },4)
        header.put(tabs(labels) { category=it; render() })
        banner.put(query,0,1f)
        banner.put(button("Сбросить",LILAC,DARK) { task=""; render() },6)
        header.put(banner,6)
        onQuery=::render
        val observer=NotificationCenter.NotificationCenterDelegate { _,_,_ ->
            installed.clear()
            TelegyouPlugins.getList().forEach { installed[it.id]=it.version }
            render()
        }
        dialog.show()
        NotificationCenter.getGlobalInstance().addObserver(observer,NotificationCenter.pluginsUpdated)
        val poll = object: Runnable {
            override fun run() {
                if(!dialog.isShowing || a.isFinishing || a.isDestroyed) return
                worker.execute {
                    val allowed=TelegyouCatalogControl.allowed()
                    main.post {
                        if(!dialog.isShowing) return@post
                        if(!allowed) { dialog.dismiss(); toast(a,"Каталог временно отключён владельцем или недоступен") }
                        else main.postDelayed(this,60000)
                    }
                }
            }
        }
        main.postDelayed(poll,60000)
        dialog.setOnDismissListener {
            main.removeCallbacks(poll)
            overlay?.dismiss()
            NotificationCenter.getGlobalInstance().removeObserver(observer,NotificationCenter.pluginsUpdated)
        }
        render()
    }
    private fun download(a:Activity,e:Entry) {
        if(!busy.compareAndSet(false,true)) { toast(a,"Дождитесь текущей загрузки"); return }
        toast(a,"Загрузка и проверка файла…")
        worker.execute {
            val result=runCatching {
                check(TelegyouCatalogControl.allowed())
                val fallback = if(e.url.startsWith("$SOURCE/raw/branch/main/"))
                    "https://raw.githubusercontent.com/Kangel-Plugins/Plugins-Store/main/" + e.url.substringAfter("$SOURCE/raw/branch/main/")
                    else e.url
                val bytes = listOf(e.url,fallback).distinct().firstNotNullOfOrNull { url ->
                    runCatching {
                        val c=connection(url)
                        val data=try { require(c.responseCode==200); read(c) } finally { c.disconnect() }
                        val hash=MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it.toInt() and 255) }
                        require(hash==e.hash)
                        data
                    }.getOrNull()
                } ?: error("Download failed")
                val ext=URI(e.url).path.substringAfterLast('.').lowercase()
                require(ext in listOf("plugin","py","elyx","eaf","zip"))
                check(TelegyouCatalogControl.allowed())
                val name=e.id.replace(Regex("[^a-zA-Z0-9_-]"),"_")+"."+ext
                Triple(name,bytes,PluginAnalysis.inspect(bytes,TelegyouPlugins.isArchive(name)))
            }
            main.post {
                busy.set(false)
                if(a.isFinishing || a.isDestroyed) return@post
                result.onSuccess { PluginScreens.verdict(a,it.first,it.second,"Kangel Plugins-Store",it.third) }
                    .onFailure { toast(a,"Не удалось загрузить файл или проверить SHA-256") }
            }
        }
    }
}
