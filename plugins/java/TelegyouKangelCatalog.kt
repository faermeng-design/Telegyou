package org.telegram.messenger

import android.app.Activity
import org.telegram.ui.TelegyouCatalogControl
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.*
import org.json.JSONObject
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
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
                p.optString("description_ru", p.optString("description")), p.optString("status"), url, hash)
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
    private fun dp(v:Int)=AndroidUtilities.dp(v.toFloat())
    private fun toast(a:Activity,text:String) { Toast.makeText(a,text,Toast.LENGTH_LONG).show() }
    private fun ink()=Theme.getColor(Theme.key_dialogTextBlack)
    private fun text(a:Activity,value:String,size:Float=14f)=TextView(a).apply {
        text=value; textSize=size; setTextColor(ink()); setPadding(dp(12),dp(8),dp(12),dp(8))
    }
    private fun button(a:Activity,value:String,click:()->Unit)=text(a,value).apply {
        gravity=Gravity.CENTER; minHeight=dp(48); setTypeface(null,Typeface.BOLD)
        val color=Theme.getColor(Theme.key_dialogTextBlue)
        setTextColor(color)
        background=Theme.createSimpleSelectorRoundRectDrawable(dp(24),
            (color and 0xffffff) or 0x18000000,(color and 0xffffff) or 0x30000000)
        setOnClickListener { click() }
    }
    private fun show(a:Activity,all:List<Entry>,stale:Boolean) {
        val panel=LinearLayout(a).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(8),dp(16),dp(8)) }
        panel.addView(text(a,"На основе Kangel Plugins-Store · GPLv3",13f).apply {
            setOnClickListener { org.telegram.messenger.browser.Browser.openUrl(a,SOURCE) }
            setTextColor(Theme.getColor(Theme.key_dialogTextBlue))
        })
        val search=EditText(a).apply {
            hint="Название, автор или описание"; setSingleLine(); setTextColor(ink())
            setPadding(dp(16),dp(12),dp(16),dp(12))
            background=Theme.createRoundRectDrawable(dp(24),Theme.getColor(Theme.key_dialogBackgroundGray))
        }
        panel.addView(search)
        val categories=listOf("Все","utilities","customization","fun","informational","messages","library")
        val category=Spinner(a)
        category.adapter=ArrayAdapter(a,android.R.layout.simple_spinner_dropdown_item,
            listOf("Все категории","Утилиты","Оформление","Развлечения","Информация","Сообщения","Библиотеки"))
        panel.addView(category)
        val status=text(a,if(stale) "Нет соединения · сохранённый каталог" else "Плагинов в каталоге · ${all.size}",12f)
        panel.addView(status)
        val rows=LinearLayout(a).apply { orientation=LinearLayout.VERTICAL }
        val scroll=ScrollView(a).apply { addView(rows) }
        panel.addView(scroll,LinearLayout.LayoutParams(-1,dp(340)))
        var page=40
        fun render() {
            rows.removeAllViews()
            val q=search.text.toString().trim().lowercase()
            val selected=category.selectedItemPosition
            val filtered=all.filter { (selected<=0 || it.category==categories[selected]) &&
                (q.isEmpty() || "${it.name} ${it.author} ${it.description}".lowercase().contains(q)) }
            if(filtered.isEmpty()) rows.addView(text(a,"Плагины не найдены"))
            filtered.take(page).forEach { e ->
                val card=LinearLayout(a).apply {
                    orientation=LinearLayout.VERTICAL; setPadding(dp(8),dp(8),dp(8),dp(8))
                    background=Theme.createRoundRectDrawable(dp(24),Theme.getColor(Theme.key_dialogBackgroundGray))
                }
                card.addView(text(a,e.name,17f).apply { setTypeface(null,Typeface.BOLD) })
                card.addView(text(a,"${e.version} · ${e.author}",12f))
                card.addView(text(a,android.text.Html.fromHtml(e.description,android.text.Html.FROM_HTML_MODE_LEGACY).toString()).apply { maxLines=3 })
                card.addView(button(a,"Подробнее") { detail(a,e) })
                rows.addView(card,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
            }
            if(filtered.size>page) rows.addView(button(a,"Показать ещё") { page+=40; render() })
        }
        search.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { page=40; render() }
            override fun afterTextChanged(s:Editable?) {}
        })
        category.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(p:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(p:android.widget.AdapterView<*>?,v:android.view.View?,pos:Int,id:Long) { page=40; render() }
        }
        val dialog = AlertDialog.Builder(a).setTitle("Каталог Kangel · Telegyou").setView(panel)
            .setPositiveButton("Закрыть",null).setNeutralButton("Другие каталоги") { _,_ -> TelegyouCatalog.openRepositories(a) }.show()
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
        dialog.setOnDismissListener { main.removeCallbacks(poll) }
        render()
    }
    private fun detail(a:Activity,e:Entry) {
        val details = AlertDialog.Builder(a).setTitle(e.name)
            .setMessage("${e.author} · ${e.version}\n\n"+android.text.Html.fromHtml(e.description,android.text.Html.FROM_HTML_MODE_LEGACY).toString()+
                "\n\nИсточник — Kangel Plugins-Store. Совместимость с Telegyou зависит от плагина. После установки включайте только плагины, которым доверяете.")
            .setPositiveButton("Скачать") { _,_ -> download(a,e) }
            .setNegativeButton("Отмена",null).show()
        val check = object:Runnable {
            override fun run() {
                if(!details.isShowing || a.isFinishing || a.isDestroyed)return
                if(TelegyouCatalogControl.blocked) { details.dismiss(); return }
                main.postDelayed(this,1000)
            }
        }
        main.postDelayed(check,1000)
        details.setOnDismissListener { main.removeCallbacks(check) }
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
                require(ext in listOf("plugin","py","elyx","eaf"))
                val folder=File(a.cacheDir,"kangel-download").apply { mkdirs() }
                folder.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000L }?.forEach { it.delete() }
                File(folder,"${e.hash}.$ext").apply { writeBytes(bytes) }
            }
            main.post {
                busy.set(false)
                if(a.isFinishing || a.isDestroyed) return@post
                result.onSuccess { TelegyouPlugins.offerInstall(a,it,e.name+"."+it.extension) }
                    .onFailure { toast(a,"Не удалось загрузить файл или проверить SHA-256") }
            }
        }
    }
}
