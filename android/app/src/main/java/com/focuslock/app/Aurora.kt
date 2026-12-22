package com.focuslock.app

import android.app.*
import android.content.*
import android.graphics.*
import android.os.*
import android.view.*
import android.widget.*
import kotlin.math.*

class Aurora(c:Context,val title:String,val line:String,val color:Int,val moving:Boolean,val style:Int):View(c){
    private val began=SystemClock.uptimeMillis()
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect=RectF()
    private val wave=Path()
    private val d=resources.displayMetrics.density
    private var shade:Shader?=null
    private val strong=Typeface.create("sans-serif",Typeface.BOLD)
    init{contentDescription=title+" • "+line;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES}
    override fun onSizeChanged(w:Int,h:Int,ow:Int,oh:Int){
        if(w>0)shade=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),0xff10152a.toInt(),Color.rgb(Color.red(color)/5,Color.green(color)/5,Color.blue(color)/5),Shader.TileMode.CLAMP)
    }
    override fun onDraw(canvas:Canvas){
        val t=if(moving)(SystemClock.uptimeMillis()-began)/1000f else 1.2f
        val w=width.toFloat();val h=height.toFloat();val mid=h*.5f
        p.style=Paint.Style.FILL;p.shader=shade;p.alpha=255
        rect.set(1f,1f,w-1,h-1)
        canvas.drawRoundRect(rect,mid,mid,p);p.shader=null
        p.style=Paint.Style.STROKE;p.strokeWidth=d;p.color=color;p.alpha=112
        canvas.drawRoundRect(rect,mid,mid,p)
        val x=w-mid
        canvas.save()
        canvas.translate(x,mid)
        val r=h*.272f
        p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=2.2f*d
        rect.set(-r,-r,r,r)
        p.color=color
        val reveal=1-(1-(t*1.6f).coerceIn(0f,1f)).pow(3)
        canvas.drawArc(rect,-90f+t*46,295f*reveal,false,p)
        p.style=Paint.Style.FILL
        for(i in 0..15){
            val theta=i*.3926991f+t*1.15f
            val radius=r*(1.29f+.12f*sin(t*4+i))
            p.alpha=80+i*9
            canvas.drawCircle(radius*cos(theta),radius*sin(theta),d*(.65f+.45f*sin(i+t*4)),p)
        }
        p.alpha=255
        if(style==1){
            for(i in -2..2){
                val k=r*(.19f+.32f*abs(sin(t*4+i)))
                canvas.drawLine(i*r*.24f,-k,i*r*.24f,k,p)
            }
        }else if(style==2){
            p.style=Paint.Style.STROKE
            wave.reset();wave.moveTo(-r*.45f,0f);wave.lineTo(-r*.12f,r*.32f);wave.lineTo(r*.48f,-r*.32f)
            canvas.drawPath(wave,p)
        }else{
            for(i in 0..1){
                canvas.rotate(180f)
                canvas.drawCircle(r*.36f*(1-reveal),0f,r*(.38f+.1f*sin(t*5)),p)
            }
        }
        canvas.restore()
        p.style=Paint.Style.FILL;p.textAlign=Paint.Align.RIGHT
        val right=w-h+3*d
        fun caption(s:String,size:Float,y:Float,bold:Boolean){
            p.typeface=if(bold)strong else Typeface.DEFAULT
            p.textSize=size*resources.displayMetrics.scaledDensity
            p.color=if(bold)Color.WHITE else color
            val space=(right-22*d).coerceAtLeast(1f)
            p.textSize*=min(1f,space/p.measureText(s).coerceAtLeast(1f))
            canvas.drawText(s,right,y,p)
        }
        caption(title,15f,h*.43f,true)
        caption(line,12f,h*.73f,false)
        if(moving && t<4f && isShown)postInvalidateDelayed(33)
    }
}
object MotionNotice{
    private var current:View?=null
    private val h=Handler(Looper.getMainLooper())
    private var foreground:java.lang.ref.WeakReference<Activity>?=null
    private var remove:(()->Unit)?=null
    fun enter(a:Activity){foreground=java.lang.ref.WeakReference(a)}
    fun exit(a:Activity){if(foreground?.get()===a){foreground=null;clear()}}
    private fun clear(){h.removeCallbacksAndMessages(null);remove?.invoke();remove=null;current=null}
    fun play(c:Context,key:String,title:String,line:String,preview:Boolean=false):Boolean{
        val ctx=c.applicationContext
        val prefs=Signals.prefs(ctx)
        if(!preview && (!prefs.getBoolean("events",true)||key=="block"&&!prefs.getBoolean("flash",true)))return false
        val a=foreground?.get()?.takeUnless{it.isFinishing||it.isDestroyed}
        val overlay=a==null
        if(overlay && (!android.provider.Settings.canDrawOverlays(ctx)||ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked!=false||ctx.getSystemService(PowerManager::class.java)?.isInteractive!=true))return false
        val motion=Session(ctx).opt("still")==0 && android.animation.ValueAnimator.areAnimatorsEnabled() && !ctx.getSystemService(PowerManager::class.java)!!.isPowerSaveMode
        val color=when(key){"block"->0xffffb774.toInt();"goal"->0xffffdc7e.toInt();"break"->0xffc7b1ff.toInt();"pass"->0xff89d4ff.toInt();else->0xff76efd2.toInt()}
        val badge=Aurora(ctx,title,line,color,motion,when(key){"block","break"->1;"goal"->2;else->0})
        val d=ctx.resources.displayMetrics.density
        val w=minOf((340*d).toInt(),ctx.resources.displayMetrics.widthPixels-(20*d).toInt()).coerceAtLeast(1)
        val height=(76*d).toInt()
        val ms=prefs.getInt("seconds",3)*1000L
        clear()
        return runCatching{
            if(a!=null){
                val root=a.window.decorView as ViewGroup
                root.addView(badge,FrameLayout.LayoutParams(w,height,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply{topMargin=(54*d).toInt()})
                remove={root.removeView(badge)}
            }else{
                Capsule.suspendFor(ms+400)
                val wm=ctx.getSystemService(WindowManager::class.java)!!
                val lp=WindowManager.LayoutParams(w,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT)
                lp.gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;lp.alpha=.76f;lp.y=(prefs.getInt("offset",14)*d).toInt()
                wm.addView(badge,lp)
                remove={runCatching{wm.removeViewImmediate(badge)};Unit}
            }
            current=badge
            if(motion){
                badge.alpha=0f;badge.scaleX=.22f;badge.scaleY=.45f;badge.translationY=-42*d
                badge.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(510).setInterpolator(android.view.animation.OvershootInterpolator(1.05f)).start()
            }
            h.postDelayed({if(motion)badge.animate().alpha(0f).scaleX(.55f).scaleY(.5f).translationY(-36*d).setDuration(290).start()},ms)
            h.postDelayed({clear()},ms+310)
            true
        }.getOrElse{clear();false}
    }
    fun decorate(c:Context,key:String,title:String,text:String,b:Notification.Builder){
        val tips=when(key){
            "block"->"یک نفس آرام بکش" to "به همان سؤال برگرد"
            "pass"->"فقط منبع مورد نیازت را باز کن" to "قبل از خروج نکته‌ات را ذخیره کن"
            "break"->"شانه‌ها را رها کن" to "چند لحظه به دوردست نگاه کن"
            "goal"->"پیشرفت امروزت را ببین" to "یک قدم دیگر تا هدف بعدی"
            else->"منابع درسی دم دستت هستند" to "هر بار روی یک کار تمرکز کن"
        }
        if(Session(c).opt("still")==0 && Signals.prefs(c).getBoolean("flip",true) && android.animation.ValueAnimator.areAnimatorsEnabled() && !c.getSystemService(PowerManager::class.java)!!.isPowerSaveMode){
            val custom=RemoteViews(c.packageName,R.layout.notice_motion)
            custom.setTextViewText(R.id.signal_title,title)
            custom.setTextViewText(R.id.signal_text,text)
            custom.setTextViewText(R.id.signal_first,tips.first)
            custom.setTextViewText(R.id.signal_second,tips.second)
            b.setStyle(Notification.DecoratedCustomViewStyle()).setCustomBigContentView(custom)
        }
        val destination=when(key){"goal"->"stats";"break"->"calm";else->"sources"}
        b.addAction(action(c,destination,when(destination){"stats"->"آمار";"calm"->"تنفس";else->"منابع"}))
        b.addAction(action(c,"later","برای بعد"))
    }
    fun action(c:Context,dest:String,label:String):Notification.Action{
        val i=Intent(c,MainActivity::class.java).putExtra("screen",dest).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return Notification.Action.Builder(null as android.graphics.drawable.Icon?,label,PendingIntent.getActivity(c,dest.hashCode(),i,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
    }
}