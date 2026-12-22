package com.focuslock.app

import android.graphics.*
import android.content.Context
import android.view.View
import android.os.SystemClock
import kotlin.math.*

class Orbit(ctx:Context,val accent:Int,val secondary:Int,val motion:Boolean):View(ctx) {
    var progress=1f
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val start=SystemClock.uptimeMillis()
    private val stars=java.util.Random(43).let { r->FloatArray(216){r.nextFloat()} }
    private val wave=Path()
    private val sweep=SweepGradient(0f,0f,intArrayOf(accent,secondary,accent),null)
    private var glow:Shader?=null
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        val x=w/2f;val y=h/2f;val r=min(x,y)*.82f
        glow=if(r>0)RadialGradient(x,y,r*1.52f,intArrayOf(0xff11162c.toInt(),0xff1a2440.toInt(),(accent and 0xffffff) or 0x32000000,0),floatArrayOf(0f,.59f,.69f,1f),Shader.TileMode.CLAMP) else null
    }
    override fun onWindowFocusChanged(hasWindowFocus:Boolean){super.onWindowFocusChanged(hasWindowFocus);if(hasWindowFocus)invalidate()}
    override fun onDraw(c:Canvas){
        val x=width/2f
        val y=height/2f
        val r=min(x,y)*0.82f
        if(r<1)return
        val t=if(motion)(SystemClock.uptimeMillis()-start)/1000f else 2f
        val a=pen
        a.style=Paint.Style.FILL
        a.shader=glow
        c.drawRect(0f,0f,width.toFloat(),height.toFloat(),a)
        a.shader=null
        for(i in stars.indices step 3){
            val u=stars[i]*width; val v=stars[i+1]*height
            if(hypot(u-x,v-y)<r*.86f) continue
            a.color=Color.WHITE;a.alpha=(110+75*sin(t*1.4f+i)).toInt()
            c.drawCircle(u,v,(.003f+.009f*stars[i+2])*r,a)
        }
        for(k in 0..2) {
            val path=wave;path.rewind()
            path.moveTo(0f,height.toFloat())
            for(j in 0..80){
                val u=j/80f
                val v=.84f+.066f*k-.24f*abs(u-.5f)+.037f*sin(14*u+k+t*.3f)+.021f*cos(26*u+3*k-t*.18f)
                path.lineTo(u*width,v*height)
            }
            path.lineTo(width.toFloat(),height.toFloat());path.close()
            a.color=if(k==0)secondary else accent;a.alpha=27+k*8
            c.drawPath(path,a)
        }
        a.color=0xff121a31.toInt();c.drawCircle(x,y,.93f*r,a)
        c.save();c.translate(x,y)
        for(i in 0..59){
            a.color=if(i%5==0)Color.WHITE else accent;a.alpha=if(i%5==0)145 else 65
            a.strokeWidth=r*.009f
            c.drawLine(0f,-.89f*r,0f,-r*(if(i%5==0).84f else .865f),a);c.rotate(6f)
        }
        a.style=Paint.Style.STROKE;a.strokeWidth=r*.052f;a.strokeCap=Paint.Cap.ROUND
        a.color=0xff344161.toInt();c.drawCircle(0f,0f,r,a)
        c.rotate(-90f)
        a.shader=sweep
        val deg=360f*progress*(1f-(1f-min(1f,t*1.45f)).pow(3))
        c.drawArc(-r,-r,r,r,0f,deg,false,a);a.shader=null
        a.style=Paint.Style.FILL;c.rotate(deg)
        a.color=accent;a.alpha=60;c.drawCircle(r,0f,r*(.105f+.018f*sin(t*3)),a)
        a.color=Color.WHITE;c.drawCircle(r,0f,r*.045f,a)
        c.rotate(t*12f);a.color=secondary;c.drawCircle(0f,r*1.12f,r*.025f,a)
        c.restore()
        if(motion && isShown && windowVisibility==VISIBLE && hasWindowFocus())postInvalidateDelayed(66)
    }
}
