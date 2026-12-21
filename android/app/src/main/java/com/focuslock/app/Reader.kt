package com.focuslock.app

import android.app.Activity
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfRenderer
import android.os.*
import android.view.*
import android.widget.*

class Reader:Activity(){
    private var pdf:PdfRenderer?=null
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val name=intent.getStringExtra("doc") ?: return finish()
        val file=java.io.File(filesDir,name)
        if(file.canonicalFile.parentFile!=filesDir.canonicalFile)return finish()
        val r=runCatching {PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY))}.getOrNull() ?: return finish()
        pdf=r
        val s=Session(this)
        var page=s.opt("pg"+name).coerceIn(0,r.pageCount-1)
        var zoom=1f
        val root=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff0c1020.toInt())
            setOnApplyWindowInsetsListener {v,i->v.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom);i}
        }
        val row=LinearLayout(this)
        val count=TextView(this).apply {gravity=Gravity.CENTER;textSize=16f;setTextColor(Color.WHITE)}
        val image=ImageView(this)
        val horizontal=HorizontalScrollView(this).apply {addView(image)}
        val vertical=ScrollView(this).apply {addView(horizontal)}
        fun render(){
            if(isDestroyed)return
            r.openPage(page).use {p->
                val w=(root.width.coerceAtLeast(1)*zoom).toInt()
                val h=(w.toDouble()*p.height/p.width).toInt().coerceIn(1,12000)
                val scale=minOf(1.0,kotlin.math.sqrt(4000000.0/(w.toDouble()*h)))
                val b=Bitmap.createBitmap((w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                b.eraseColor(Color.WHITE)
                p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                image.layoutParams=FrameLayout.LayoutParams(w,h)
                image.setImageBitmap(b)
            }
            vertical.scrollTo(0,0);horizontal.scrollTo(0,0)
            count.text="${page+1}  /  ${r.pageCount}    •    "+s.str(name)
            s.p.edit().putInt("pg"+name,page).apply()
        }
        fun key(t:String,action:()->Unit){
            row.addView(TextView(this).apply {
                text=t;gravity=Gravity.CENTER;setTextColor(0xff78f2da.toInt());textSize=16f
                background=GradientDrawable().apply {setColor(0xff1a223b.toInt());cornerRadius=32f}
                setOnClickListener{action()}
            },LinearLayout.LayoutParams(0,-1,1f).apply {setMargins(5,6,5,6)})
        }
        key("بستن"){finish()};key("قبلی"){if(page>0){page--;render()}}
        key("−"){zoom=maxOf(1f,zoom-.5f);render()}
        key("+"){zoom=minOf(3f,zoom+.5f);render()}
        key("بعدی"){if(page<r.pageCount-1){page++;render()}}
        val unit=resources.displayMetrics.density
        root.addView(count,-1,(52*unit).toInt());root.addView(vertical,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(row,-1,(62*unit).toInt());setContentView(root);root.post{render()}
    }
    override fun onDestroy(){pdf?.close();super.onDestroy()}
}
