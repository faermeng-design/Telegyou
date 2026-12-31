package org.telegram.messenger

import android.app.Activity
import android.app.Dialog
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.*
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.telegram.ui.TelegyouUi

internal const val BG = 0xff141218.toInt()
internal const val CARD = 0xff1d1a22.toInt()
internal const val TILE = 0xff24212e.toInt()
internal const val HIGH = 0xff2e2a3a.toInt()
internal const val FG = 0xffe6e1e5.toInt()
internal const val DIM = 0xffb6b0c4.toInt()
internal const val LILAC = 0xffd0bcff.toInt()
internal const val DARK = 0xff381e72.toInt()
internal const val GREEN = 0xff8ce0a4.toInt()
internal const val RED = 0xffffb4ab.toInt()
internal const val GOLD = 0xfff5c874.toInt()
internal fun px(n:Int) = AndroidUtilities.dp(n.toFloat())
internal fun round(color:Int,r:Int) = GradientDrawable().apply { setColor(color); cornerRadius=px(r).toFloat() }
internal fun View.pad(x:Int,y:Int=x) = setPadding(px(x),px(y),px(x),px(y))
internal fun LinearLayout.put(v:View, gap:Int=0, weight:Float=0f, height:Int=-2) {
    val row = orientation==LinearLayout.HORIZONTAL
    addView(v,LinearLayout.LayoutParams(if(row) { if(weight>0) 0 else -2 } else -1,height,weight).apply {
        if(row) leftMargin=px(gap) else topMargin=px(gap)
    })
}
internal fun View.tap(action:()->Unit) {
    setOnClickListener { action() }
    setOnTouchListener { v,e ->
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                val down = e.actionMasked==MotionEvent.ACTION_DOWN
                val scale=if(down) .94f else 1f
                v.animate().scaleX(scale).scaleY(scale).setDuration(if(down) 95 else 230)
                    .setInterpolator(OvershootInterpolator(if(down) 0f else 1.5f)).start()
            }
        }
        false
    }
}
internal fun View.enter() {
    animate().cancel()
    alpha=0f; translationY=px(12).toFloat()
    animate().alpha(1f).translationY(0f).setDuration(280).setInterpolator(OvershootInterpolator(.85f)).start()
}

internal open class PluginViews(val a:Activity) {
    fun box(color:Int=0,r:Int=20,p:Int=0,row:Boolean=false) = LinearLayout(a).apply {
        orientation=if(row) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if(row) gravity=Gravity.CENTER_VERTICAL
        if(color!=0) background=round(color,r)
        pad(p)
    }
    fun text(value:CharSequence,size:Int=14,ink:Int=FG,bold:Boolean=false) = TextView(a).apply {
        text=value; textSize=size.toFloat(); setTextColor(ink)
        if(bold) setTypeface(Typeface.DEFAULT,Typeface.BOLD)
        includeFontPadding=false
        setLineSpacing(px(2).toFloat(),1f)
    }
    fun pill(label:String,ink:Int=LILAC,bg:Int=HIGH)=text(label,12,ink,true).apply {
        pad(10,5); background=round(bg,30); gravity=Gravity.CENTER
    }
    fun button(label:String,bg:Int=HIGH,ink:Int=FG,action:()->Unit)=text(label,14,ink,true).apply {
        gravity=Gravity.CENTER; minimumHeight=px(46); pad(10,10); background=round(bg,14); tap(action)
    }
    fun icon(path:String,label:String,action:()->Unit)=FrameLayout(a).apply {
        contentDescription=label
        background=round(TILE,15)
        minimumWidth=px(44); minimumHeight=px(44)
        addView(TelegyouUi.Icon(a,path,LILAC),FrameLayout.LayoutParams(px(22),px(22),Gravity.CENTER))
        tap(action)
    }
    fun input(prompt:String,multi:Boolean=false)=EditText(a).apply {
        hint=prompt; setHintTextColor(DIM); setTextColor(FG); textSize=14f
        setSingleLine(!multi); if(multi) { minLines=3; maxLines=5 }
        filters=arrayOf(InputFilter.LengthFilter(300))
        pad(12,10); minimumHeight=px(46)
        background=round(TILE,16)
        setOnFocusChangeListener { _,focus -> background=round(if(focus) HIGH else TILE,16).apply {
            if(focus) setStroke(px(1),0x66d0bcff)
        } }
    }
    fun copy(value:String) {
        if(value.isNotEmpty()) {
            AndroidUtilities.addToClipboard(value)
            Toast.makeText(a,"Скопировано",Toast.LENGTH_SHORT).show()
        }
    }
    fun tabs(labels:List<String>,selected:Int=0,onChange:(Int)->Unit): View {
        val group=box(row=true)
        var current=selected
        labels.forEachIndexed { i,label ->
            val active=i==selected
            val v=button(if(active) "✓  $label" else label,if(active) LILAC else TILE,if(active) DARK else DIM) {}
            v.isSelected=active
            v.background=round(if(active) LILAC else TILE,if(active) 24 else 8)
            v.pad(14,8)
            v.tap {
                if(i!=current) {
                    val old=current
                    current=i
                    for(index in listOf(old,i)) {
                        val t=group.getChildAt(index) as TextView
                        val on=index==i
                        t.isSelected=on
                        t.text=if(on) "✓  "+labels[index] else labels[index]
                        t.setTextColor(if(on) DARK else DIM)
                        val shape=t.background as GradientDrawable
                        (t.tag as? android.animation.ValueAnimator)?.cancel()
                        val from=shape.color?.defaultColor ?: TILE
                        val radius=shape.cornerRadius
                        t.tag=android.animation.ValueAnimator.ofFloat(0f,1f).apply {
                            duration=240
                            addUpdateListener {
                                val f=it.animatedFraction
                                shape.setColor(androidx.core.graphics.ColorUtils.blendARGB(from,if(on)LILAC else TILE,f))
                                shape.cornerRadius=radius+(px(if(on)24 else 8)-radius)*f
                            }
                            start()
                        }
                    }
                    onChange(i)
                }
            }
            group.put(v,if(i==0)0 else 3)
        }
        return HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled=false; addView(group) }
    }
    fun sheet(title:String,build:LinearLayout.(Dialog)->Unit):Dialog {
        val dialog=Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val panel=box(TILE,28,16)
        panel.addView(View(a).apply { background=round(0xff625c70.toInt(),3) },
            LinearLayout.LayoutParams(px(40),px(4)).apply { gravity=Gravity.CENTER_HORIZONTAL })
        panel.put(text(title,18,FG,true),14)
        panel.build(dialog)
        val scroll=object:ScrollView(a) {
            override fun onMeasure(w:Int,h:Int) {
                super.onMeasure(w,MeasureSpec.makeMeasureSpec((MeasureSpec.getSize(h)*.9f).toInt(),MeasureSpec.AT_MOST))
            }
        }
        scroll.addView(panel)
        dialog.setContentView(scroll)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0)); setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setLayout(minOf(a.resources.displayMetrics.widthPixels,px(560)),-2)
        }
        dialog.show()
        panel.enter()
        return dialog
    }
}

internal class PluginList(a:Activity,title:String,prompt:String):PluginViews(a) {
    val dialog=Dialog(a,android.R.style.Theme_Material_NoActionBar)
    private val page=box(p=12)
    val bar=box(row=true)
    val subtitle=text("",12,DIM)
    val search=input(prompt)
    val header=box()
    private val list=RecyclerView(a)
    private val fab=button("↓",HIGH,LILAC) {}
    private val layout=LinearLayoutManager(a)
    private var up=false
    private var count=0
    private var bind:LinearLayout.(Int)->Unit={}
    private class Holder(val card:LinearLayout):RecyclerView.ViewHolder(card)
    private val adapter=object:RecyclerView.Adapter<Holder>() {
        override fun getItemCount()=count
        override fun onCreateViewHolder(parent:ViewGroup,type:Int)=Holder(box(CARD,23,15).apply {
            layoutParams=RecyclerView.LayoutParams(-1,-2).apply { topMargin=px(10) }
        })
        override fun onBindViewHolder(holder:Holder,i:Int) {
            holder.card.removeAllViews()
            holder.card.bind(i)
        }
    }
    init {
        dialog.window?.apply { setBackgroundDrawable(ColorDrawable(BG)); statusBarColor=BG; navigationBarColor=BG }
        val root=FrameLayout(a)
        root.fitsSystemWindows=true
        root.addView(page,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER_HORIZONTAL))
        bar.put(icon(TelegyouUi.BACK,"Назад") { dialog.dismiss() })
        bar.put(box().apply {
            put(text(title,19,FG,true).apply { maxLines=2; ellipsize=TextUtils.TruncateAt.END })
            put(subtitle,3)
        },10,1f)
        page.put(bar)
        val clear=button("×",HIGH) { search.setText("") }.apply { visibility=View.GONE; contentDescription="Очистить поиск"; minimumWidth=px(44) }
        page.put(box(row=true).apply { put(search,0,1f); put(clear,4) },10)
        page.put(header,8)
        list.layoutManager=layout
        list.adapter=adapter
        list.itemAnimator=null
        list.setPadding(0,0,0,px(78)); list.clipToPadding=false
        page.put(list,0,1f,0)
        root.addView(fab,FrameLayout.LayoutParams(px(52),px(52),Gravity.RIGHT or Gravity.BOTTOM).apply {
            rightMargin=px(18); bottomMargin=px(20)
        })
        fab.textSize=22f
        fab.tap { if(count>0) list.scrollToPosition(if(up) 0 else count-1) }
        list.addOnScrollListener(object:RecyclerView.OnScrollListener(){
            override fun onScrolled(rv:RecyclerView,dx:Int,dy:Int) {
                val next=rv.canScrollVertically(-1)
                fab.visibility=if(next || rv.canScrollVertically(1)) View.VISIBLE else View.GONE
                if(next!=up) {
                    up=next
                    fab.animate().rotation(if(up)180f else 0f).setDuration(300).start()
                }
                fab.contentDescription=if(up)"В начало" else "В конец"
            }
        })
        dialog.setContentView(root)
        search.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
                clear.visibility=if(s.isNullOrEmpty())View.GONE else View.VISIBLE
                search.removeCallbacks(refresh)
                search.postDelayed(refresh,160)
            }
            override fun afterTextChanged(s:Editable?) {}
        })
    }
    var onQuery:()->Unit={}
    private val refresh=Runnable { if(dialog.isShowing) onQuery() }
    fun rows(n:Int,render:LinearLayout.(Int)->Unit) {
        count=maxOf(1,n)
        bind=if(n>0) render else { _ ->
            put(text("Ничего не найдено",17,FG,true))
            put(text("Измените запрос или выберите другую группу.",13,DIM),8)
        }
        adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
        if(list.isShown) list.enter()
    }
}
