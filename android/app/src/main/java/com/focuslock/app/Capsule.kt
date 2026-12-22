package com.focuslock.app

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*

object Capsule {
    private val h=Handler(Looper.getMainLooper())
    private var view:LinearLayout?=null
    private var owner:WindowManager?=null
    private var transient=false
    private var until=0L
    fun suspendFor(ms:Long){hide();until=SystemClock.elapsedRealtime()+ms}
    private val close=Runnable{hide()}
    fun hide(){
        h.removeCallbacks(close)
        val old=view
        view=null;transient=false
        if(old!=null){
            (old.getChildAt(1) as? Chronometer)?.stop()
            old.animate().cancel()
            runCatching{owner?.removeViewImmediate(old)}
        }
        owner=null
    }
    fun clearLive(){if(!transient)hide()}
    private fun allowed(c:Context)=Settings.canDrawOverlays(c) &&
        c.getSystemService(PowerManager::class.java)?.isInteractive==true &&
        c.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked==false
    fun live(c:Context,left:Long,online:Boolean){
        if(transient || SystemClock.elapsedRealtime()<until)return
        if(!Signals.prefs(c).getBoolean("live",false)||!allowed(c)||Signals.muted(c)){hide();return}
        val row=view
        val s=Session(c)
        val grant=if(s.passLeft()>0) s.passLeft() else 0L
        val title=when{
            !online->"○  قطع اتصال"
            grant>0->"◷  فرصت درسی"
            left<60000L->"◉  دقیقه آخر"
            s.opt("work")>0 && s.left()>0 && Plan.pause(s.num("length")-s.left(),s.opt("work"),s.opt("rest",5))->"◎  استراحت"
            else->"●  تمرکز"
        }
        val visibleTime=if(grant>0)minOf(grant,left) else left
        if(row==null){display(c,title,visibleTime);return}
        (row.getChildAt(0) as TextView).text=title
        val clock=row.getChildAt(1) as Chronometer
        val end=SystemClock.elapsedRealtime()+visibleTime
        if(kotlin.math.abs(clock.base-end)>1200)clock.base=end
    }
    fun flash(c:Context,title:String,preview:Boolean=false):Boolean{
        if(!allowed(c)||(!preview&&!Signals.prefs(c).getBoolean("flash",true)))return false
        hide()
        val ok=display(c,title,0L)
        if(ok)h.postDelayed(close,2800)
        return ok
    }
    private fun display(context:Context,title:String,left:Long):Boolean{
        val c=context.applicationContext
        val prefs=Signals.prefs(c)
        val wm=c.getSystemService(WindowManager::class.java)?:return false
        fun dp(n:Int)=(n*c.resources.displayMetrics.density).toInt()
        val bright=if(left==0L)Color.rgb(255,182,117) else if(prefs.getBoolean("violet",false))Color.rgb(203,183,255) else Color.rgb(112,250,210)
        val pill=LinearLayout(c).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER
            setPadding(dp(18),dp(8),dp(18),dp(8))
            background=GradientDrawable().apply{setColor(Color.rgb(10,15,28));cornerRadius=dp(32).toFloat();setStroke(dp(1).coerceAtLeast(1),bright)}
        }
        pill.addView(TextView(c).apply{text=title;setTextColor(bright);textSize=14f;typeface=Typeface.DEFAULT_BOLD})
        if(left>0)pill.addView(Chronometer(c).apply{
            setPadding(dp(12),0,0,0);setTextColor(Color.WHITE);textSize=15f
            typeface=Typeface.MONOSPACE;isCountDown=true;base=SystemClock.elapsedRealtime()+left;start()
        })
        val lp=WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT).apply{
                gravity=Gravity.TOP or when(prefs.getInt("side",0)){1->Gravity.LEFT;2->Gravity.RIGHT;else->Gravity.CENTER_HORIZONTAL}
                y=dp(prefs.getInt(if(c.resources.configuration.orientation==2)"landscape" else "offset",14));alpha=prefs.getInt("opacity",76)/100f
            }
        view=pill;owner=wm;transient=left==0L
        return runCatching{
            wm.addView(pill,lp)
            if(Session(c).opt("still")==0 && android.animation.ValueAnimator.areAnimatorsEnabled()){
                pill.scaleX=.48f;pill.scaleY=.68f;pill.alpha=0f;pill.translationY=-dp(12).toFloat()
                pill.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).setDuration(380)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.15f)).start()
            }
            true
        }.getOrElse{hide();false}
    }
}