package org.telegram.messenger

import android.app.Activity
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.*
import org.telegram.messenger.browser.Browser
import org.telegram.ui.TelegyouPluginsFragment
import org.telegram.ui.TelegyouUi
import java.io.File
import java.util.concurrent.Executors

object PluginScreens {
    private val io=Executors.newSingleThreadExecutor()
    private const val EXTERA="https://github.com/exteraSquad/exteraGram"
    private const val STORE="https://git.kangel.xyz/KangelPlugins/Plugins-Store"

    @JvmStatic fun home(host:TelegyouPluginsFragment,list:LinearLayout,root:FrameLayout) {
        val activity=host.parentActivity ?: return
        with(PluginViews(activity)) {
            val safe=TelegyouPlugins.safeMode()
            val accent=if(safe) 0xff99dfd4.toInt() else LILAC
            val surface=if(safe) 0xff243036.toInt() else TILE
            root.setBackgroundColor(if(safe)0xff11191d.toInt() else BG)
            list.pad(16,14)
            val tag="plugins-heading"
            root.findViewWithTag<View>(tag)?.let { root.removeView(it) }
            val heading=box(row=true).apply {
                this.tag=tag
                put(text("Плагины",22,FG,true),0,1f)
                put(pill("‹ ›  "+TelegyouPlugins.engine().ifEmpty { if(TelegyouPlugins.isLoading()) "Загрузка…" else "Python" },GREEN,0xff1b3324.toInt()))
            }
            root.addView(heading,FrameLayout.LayoutParams(-1,px(48)).apply {
                topMargin=AndroidUtilities.statusBarHeight+px(10); leftMargin=px(74); rightMargin=px(16)
            })
            fun control(title:String,subtitle:String,enabled:Boolean,change:(Boolean)->Unit):View {
                val row=box(row=true).apply { pad(16) }
                row.put(box().apply { put(text(title,16,FG,true)); put(text(subtitle,13,DIM),4) },0,1f)
                val thumb=text("✓",15,accent,true).apply { gravity=Gravity.CENTER }
                val track=FrameLayout(a).apply {
                    addView(thumb,FrameLayout.LayoutParams(px(24),px(24),Gravity.CENTER_VERTICAL))
                }
                row.addView(track,LinearLayout.LayoutParams(px(52),px(32)).apply { leftMargin=px(12) })
                fun draw(on:Boolean) {
                    track.background=round(if(on) accent else HIGH,18).apply { if(!on)setStroke(px(2),0xff796f89.toInt()) }
                    thumb.background=round(if(on) DARK else DIM,16)
                    thumb.text=if(on)"✓" else ""
                    row.isSelected=on
                    row.contentDescription=title+", "+if(on)"включено" else "выключено"
                }
                draw(enabled)
                thumb.translationX=px(if(enabled)24 else 4).toFloat()
                thumb.scaleX=if(enabled)1f else .75f; thumb.scaleY=thumb.scaleX
                row.setOnClickListener {
                    row.isEnabled=false
                    draw(!enabled)
                    val scale=if(enabled).75f else 1f
                    thumb.animate().translationX(px(if(enabled)4 else 24).toFloat()).scaleX(scale).scaleY(scale)
                        .setDuration(230).setInterpolator(OvershootInterpolator(1.3f)).start()
                    change(!enabled)
                    PluginJournal.record("Система",row.contentDescription.toString(),4)
                    TelegyouPlugins.reloadAsync(null)
                }
                return row
            }
            list.put(box(surface,22).apply {
                put(control("Плагины включены","Выключите, чтобы остановить все плагины",TelegyouPlugins.masterOn()) {
                    TelegyouPlugins.setMaster(it)
                    if(it && !TelegyouPlugins.warned()) host.showDesignWarning(a)
                })
                put(View(a).apply { setBackgroundColor(0x22ffffff) },height=px(1))
                put(control("Безопасный режим",if(safe)"Плагины остановлены. Настройки сохранены." else "При сбое движка плагины остановятся до ручного выхода.",safe) {
                    TelegyouPlugins.setSafeMode(it)
                })
            })
            fun section(label:String,n:Int?=null) {
                list.put(box(row=true).apply {
                    put(text(label,14,DIM,true))
                    if(n!=null) put(pill(n.toString(),DIM,surface),8)
                },20)
            }
            fun tile(path:String,title:String,sub:String,action:()->Unit):View {
                val image=TelegyouUi.Icon(a,path,accent)
                return box(surface,18,14).apply {
                    addView(image,LinearLayout.LayoutParams(px(23),px(23)))
                    put(text(title,14,FG,true),10)
                    put(text(sub,12,DIM),4)
                    tap {
                        if(title=="Перезапуск") image.animate().rotationBy(360f).setDuration(650).start()
                        action()
                    }
                }
            }
            fun pair(first:View,second:View) {
                list.put(box(row=true).apply { put(first,0,1f,-1); put(second,10,1f,-1) },10)
            }
            section("Быстрые действия")
            pair(tile(TelegyouUi.DASH,"Каталог плагинов","Kangel Plugins-Store") { TelegyouKangelCatalog.open(a) },
                 tile(TelegyouUi.PLUGIN,"Из файла",".plugin, .py, .elyx, .eaf, .zip") { host.pickFile() })
            val plugins=TelegyouPlugins.getList()
            section("Установленные",plugins.size)
            if(plugins.isEmpty()) list.put(box(surface,22,18).apply {
                gravity=Gravity.CENTER_HORIZONTAL
                addView(TelegyouUi.Icon(a,TelegyouUi.PLUGIN,accent),LinearLayout.LayoutParams(px(36),px(36)))
                put(text("Пока пусто",17,FG,true).apply { gravity=Gravity.CENTER },12)
                put(text("Выберите плагин в каталоге или откройте файл с устройства.",13,DIM).apply { gravity=Gravity.CENTER },8)
            },10)
            fun contrast(v:View) {
                if(v is TextView && androidx.core.graphics.ColorUtils.calculateContrast(v.currentTextColor,surface)<3.0)
                    v.setTextColor(DIM)
                if(v is ViewGroup) for(i in 0 until v.childCount) contrast(v.getChildAt(i))
            }
            plugins.forEach { list.put(host.pluginCard(a,it).also(::contrast),10) }
            list.put(text("Устанавливайте плагины только от тех, кому доверяете. Плагин может читать ваши чаты.",12,DIM).apply {
                gravity=Gravity.CENTER; pad(12); background=round(HIGH,14)
            },10)
            section("Инструменты")
            pair(tile("M17.65 6.35A8 8 0 1 0 20 14h-2.1a6 6 0 1 1-1.66-6.24L13 11h8V3z","Перезапуск","Движок Python") {
                if(!TelegyouPlugins.isLoading()) TelegyouPlugins.reloadAsync(null)
            },tile(TelegyouUi.CHART,"Журнал","События и ошибки") { journal(a) })
            pair(tile(TelegyouUi.PALETTE,"Интерфейс","Обновить экраны") { host.updateInterface() },
                tile(TelegyouUi.KEY,"exteraHook","Проверить Java") { host.probe() })
            TelegyouPlugins.lastError().takeIf { it.isNotEmpty() }?.let { list.put(text(it,13,RED),10) }
            fun link(label:String,url:String) = list.put(button(label,0,accent) { Browser.openUrl(a,url) },4)
            link("На основе exteraGram · exteraSquad ↗",EXTERA)
            link("GPLv3+ · Дополнительные условия ↗","$EXTERA/blob/main/ADDITIONAL_TERMS.md")
            link("Каталог Kangel Plugins-Store · GPLv3 ↗",STORE)
            link("Лицензия GNU GPLv3 ↗","https://www.gnu.org/licenses/gpl-3.0.html")
        }
    }

    private fun journal(activity:Activity) = with(PluginList(activity,"Журнал плагинов","Плагин, ошибка или путь")) {
        val labels=listOf("Все","Ошибки","Предупреждения","Информация","Система")
        val colors=listOf(FG,RED,GOLD,GREEN,LILAC)
        val fills=listOf(TILE,0xff3d1f25.toInt(),0xff362c1f.toInt(),0xff1f3626.toInt(),0xff2a2538.toInt())
        val time=java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT)
        val expanded=mutableSetOf<PluginJournal.Event>()
        var level=0
        var events=PluginJournal.snapshot()
        fun stamp(e:PluginJournal.Event)=time.format(java.util.Date(e.time))
        fun full(e:PluginJournal.Event)="${stamp(e)} · ${labels[e.level]} · ${e.plugin} ×${e.count}\n${e.message}"
        fun code(msg:String)=text(SpannableString(msg).apply {
            Regex("""(?m)File "[^"]+"|line \d+|^.*(?:Error|Exception):.*$""").findAll(msg).forEach {
                val color=when { it.value.startsWith("File ") -> LILAC; it.value.startsWith("line ") -> GOLD; else -> RED }
                setSpan(ForegroundColorSpan(color),it.range.first,it.range.last+1,33)
            }
        },12).apply { typeface=Typeface.MONOSPACE; background=round(BG,14); pad(12); setTextIsSelectable(true) }
        fun render() {
            val q=search.text.toString().trim()
            val filtered=events.filter { (level==0 || level==it.level) && (it.plugin.contains(q,true)||it.message.contains(q,true)) }
            subtitle.text="Записей · ${filtered.size} из ${events.size}"
            if(events.isEmpty()) {
                rows(1) { put(text("Журнал пуст",17,FG,true)); put(text("Здесь появятся события и ошибки плагинов.",13,DIM),8) }
                return
            }
            rows(filtered.size) { i ->
                val e=filtered[i]
                put(box(row=true).apply {
                    put(pill(listOf("","ERR","WARN","INFO","SYS")[e.level],colors[e.level],fills[e.level]))
                    put(text(e.plugin,12,FG,true).apply { maxLines=2; ellipsize=android.text.TextUtils.TruncateAt.END },6,1f)
                    if(e.count>1) put(pill("×${e.count}"),4)
                    put(text(stamp(e),11,DIM),6)
                })
                put(text(e.message.substringAfterLast('\n').take(400),14,FG,true),10)
                e.message.lineSequence().lastOrNull { "File \"" in it }?.let { put(text(it.trim(),12,DIM),6) }
                val stack=box()
                put(stack,6)
                if(e in expanded) stack.put(code(e.message))
                if('\n' in e.message || e.message.length>400) {
                    val toggle=button(if(e in expanded)"Свернуть" else "Показать стек",TILE,LILAC) {}
                    toggle.tap {
                        android.transition.TransitionManager.beginDelayedTransition(this,android.transition.AutoTransition().apply { duration=100 })
                        if(expanded.add(e)) { stack.put(code(e.message)); toggle.text="Свернуть" }
                        else { expanded.remove(e); stack.removeAllViews(); toggle.text="Показать стек" }
                    }
                    put(toggle,4)
                }
                put(box(row=true).apply {
                    put(button("Подробнее",TILE) {
                        sheet(e.plugin) { d ->
                            put(text("${labels[e.level]} · ${stamp(e)} · Повторов — ${e.count}",13,colors[e.level]),10)
                            put(code(e.message),10)
                            put(button("Копировать",LILAC,DARK) { copy(full(e)); d.dismiss() },12)
                        }
                    },0,1f)
                    put(button("Копировать",LILAC,DARK) { copy(full(e)) },8,1f)
                },8)
            }
        }
        bar.put(icon("M4 2H16V4H4V16H2V4Q2 2 4 2ZM7 7H22V22H7ZM9 9V20H20V9Z","Копировать весь журнал") {
            copy(events.joinToString("\n\n",transform=::full))
        },4)
        bar.put(icon(TelegyouUi.TRASH,"Очистить журнал") {
            sheet("Очистить журнал?") { d ->
                put(text("Записи будут удалены без возможности восстановления.",14,DIM),12)
                put(box(row=true).apply {
                    put(button("Отмена") { d.dismiss() },0,1f)
                    put(button("Очистить",fills[1],RED) {
                        PluginJournal.clear(); expanded.clear(); events=emptyList(); d.dismiss(); render()
                    },8,1f)
                },12)
            }
        },4)
        header.put(tabs(labels) { level=it; render() })
        onQuery=::render
        dialog.show()
        render()
    }

    @JvmStatic fun review(a:Activity,file:File?,uri:Uri?,name:String?,source:String) {
        io.execute {
            val result=runCatching {
                val title=name ?: requireNotNull(uri).let {
                    a.contentResolver.query(it,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { c ->
                        if(c.moveToFirst()) c.getString(0) else null
                    } ?: it.lastPathSegment
                } ?: error("name")
                require(TelegyouPlugins.isSupported(title))
                val input=file?.inputStream() ?: a.contentResolver.openInputStream(requireNotNull(uri))
                val bytes=requireNotNull(input).use { PluginAnalysis.read(it) }
                Triple(title,bytes,PluginAnalysis.inspect(bytes,TelegyouPlugins.isArchive(title)))
            }
            a.runOnUiThread {
                if(a.isFinishing || a.isDestroyed) return@runOnUiThread
                result.onSuccess { (title,bytes,report) -> verdict(a,title,bytes,source,report) }
                    .onFailure { Toast.makeText(a,"Не удалось проверить файл. Проверьте формат и размер до 8 МБ.",1).show() }
            }
        }
    }

    internal fun verdict(activity:Activity,name:String,bytes:ByteArray,source:String,r:PluginAnalysis.Report) {
        with(PluginViews(activity)) {
            val ink=listOf(GREEN,GOLD,RED)[r.risk]
            val fill=listOf(0xff1f3626.toInt(),0xff3a2f1b.toInt(),0xff3d1f24.toInt())[r.risk]
            sheet(name.take(100)) { dialog ->
                val title=listOf("Явных угроз не найдено","Есть риски","Высокий риск")[r.risk]
                put(box(fill,22,14).apply {
                    gravity=Gravity.CENTER_HORIZONTAL
                    addView(TelegyouUi.Icon(a,"M12 2L3 6V12Q4 20 12 23Q20 20 21 12V6ZM12 5L18 8V12Q18 17 12 20Q6 17 6 12V8Z",ink),LinearLayout.LayoutParams(px(38),px(38)))
                    put(text(title,18,ink,true).apply { gravity=Gravity.CENTER },6)
                    put(text("$source · ${(bytes.size+1023)/1024} КБ",12,DIM).apply { gravity=Gravity.CENTER },4)
                },10)
                val body=box()
                fun tab(i:Int) {
                    body.removeAllViews()
                    if(i==0) {
                        if(!TelegyouPlugins.masterOn()) body.put(text("Плагины выключены. Установка не включит движок.",13,GOLD),8)
                        r.notes.forEach { body.put(text("•  $it",14,ink),6) }
                        body.put(text("Локальный анализ не гарантирует безопасность. Плагин может получить доступ к чатам. Доверяйте только знакомым авторам.",13,DIM),10)
                    } else {
                        body.put(button("Копировать SHA-256") { copy(r.hash) })
                        body.put(text(r.hash,12).apply { typeface=Typeface.MONOSPACE },8)
                        body.put(text("Импорты · "+r.imports.joinToString().ifBlank { "не найдены" },13,LILAC),10)
                        r.calls.forEach { body.put(text(it,13,ink),6) }
                    }
                    body.enter()
                }
                put(tabs(listOf("Обзор","Код и импорты"),onChange=::tab),10)
                put(body,8)
                tab(0)
                val highRisk = r.risk == 2
                val label = if (r.risk == 0) "Установить" else "Принять риски и установить"
                val install = button(label,fill,ink) {
                    if (!dialog.isShowing) return@button
                    dialog.dismiss()
                    io.execute {
                        val installed=TelegyouPlugins.installReviewed(bytes,source,name)
                        a.runOnUiThread {
                            if(installed==null) Toast.makeText(a,"Не удалось установить",1).show()
                            else {
                                PluginJournal.record("Система","Установлен $installed",4)
                                TelegyouPlugins.reloadAsync { TelegyouPlugins.showInstallResult(a.applicationContext,installed) }
                            }
                        }
                    }
                }
                if (highRisk) {
                    install.isEnabled = false
                    install.alpha = .5f
                    put(CheckBox(a).apply {
                        text = "Я понимаю, что плагин может прочитать переписку или получить доступ к аккаунту"
                        textSize = 14f
                        setTextColor(RED)
                        buttonTintList = android.content.res.ColorStateList.valueOf(RED)
                        minimumHeight = px(48)
                        setOnCheckedChangeListener { _, accepted ->
                            install.isEnabled = accepted
                            install.alpha = if (accepted) 1f else .5f
                        }
                    },12)
                }
                val weight = if (r.risk == 0) 1f else 0f
                put(box(row=r.risk==0).apply {
                    put(button("Отмена") { dialog.dismiss() },0,weight)
                    put(install,8,weight)
                },12)
            }
        }
    }
}
