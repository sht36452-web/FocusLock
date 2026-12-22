package com.focuslock.app

import android.app.*
import android.content.*
import android.content.ClipboardManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.*
import android.view.*
import android.widget.*
import java.util.Locale
import android.net.Uri
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager

class MainActivity: Activity() {
    private val s by lazy { Session(this) }
    private val selected=linkedSetOf<String>()
    private val worker=java.util.concurrent.Executors.newSingleThreadExecutor()
    private var loaded=false
    private val games=mutableSetOf<String>()
    private val apps=linkedMapOf<String,String>()
    private val handler=Handler(Looper.getMainLooper())
    private var page=0
    private var position=0
    private var viewport:ScrollView?=null
    private var length=50
    private var goal=""
    private var limit=5
    private var active=false
    private var refresh:()->Unit={}
    private val night get()=if(s.opt("black")==1) Color.BLACK else 0xff0c1020.toInt()
    private val panel get()=if(s.opt("black")==1) 0xff18191e.toInt() else 0xff1a223b.toInt()
    private val tones=listOf("#67EAD0","#FFB781","#BDA6FF","#93D4FF","#FF9DB9","#D1ED86")
    private val mint get()=Color.parseColor(tones[s.opt("tone")])
    private val lilac get()=Color.parseColor(tones[(s.opt("tone")+2)%tones.size])
    private val motion get()=s.opt("still")==0 && android.animation.ValueAnimator.areAnimatorsEnabled()
    private var sheet:Dialog?=null
    private val soft=Color.rgb(185,196,219)
    private lateinit var body:LinearLayout
    private fun dp(i:Int)=(i*resources.displayMetrics.density).toInt()
    private fun shape(c:Int,r:Int=18)=GradientDrawable().apply { setColor(c); cornerRadius=dp(r).toFloat() }
    private fun box(horizontal:Boolean=false)=LinearLayout(this).apply {
        orientation=if(horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity=Gravity.CENTER_VERTICAL
    }
    private fun label(t:String,n:Int=15,c:Int=Color.WHITE)=TextView(this).apply {
        text=t; textSize=n.toFloat()+s.opt("textPlus"); setTextColor(c); setPadding(dp(6),dp(7),dp(6),dp(7))
        if(n>=18) typeface=Typeface.DEFAULT_BOLD
    }
    private fun button(t:String,c:Int=panel,click:()->Unit)=label(t,14,if(c==mint||c==lilac) night else Color.WHITE).apply {
        gravity=Gravity.CENTER; background=RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(c,s.opt("round",16)),null); minimumHeight=dp(49)
        typeface=Typeface.DEFAULT_BOLD
        isFocusable=true
        setOnClickListener {
            if(s.opt("quiet")==0)performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            if(motion){scaleX=.95f;scaleY=.95f;animate().scaleX(1f).scaleY(1f).setDuration(s.opt("speed",140).toLong()).start()}
            click()
        }
    }
    private fun LinearLayout.part(v:View,w:Float=1f) {
        addView(v,LinearLayout.LayoutParams(0,-2,w).apply {setMargins(dp(2),dp(3),dp(2),dp(3))})
    }
    private fun put(v:View) {
        body.addView(v,LinearLayout.LayoutParams(-1,-2).apply { setMargins(0,dp(4),0,dp(4)) })
    }
    private fun card()=box().apply { background=shape(panel,24);setPadding(dp(12),dp(10),dp(12),dp(10)) }
    private fun time(ms:Long):String {
        val n=(ms+999)/1000
        return String.format(Locale.US,"%02d:%02d:%02d",n/3600,n/60%60,n%60)
    }
    private fun enabled()=FocusAccessibilityService.connected && Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty().split(':').any { ComponentName.unflattenFromString(it)==ComponentName(this,FocusAccessibilityService::class.java) }
    private fun note(t:String) {
        val pop=label(t,15,night).apply { background=shape(mint);gravity=Gravity.CENTER;setPadding(dp(18),dp(13),dp(18),dp(13)) }
        val host=(sheet?.window ?: window).decorView as ViewGroup
        val frame=FrameLayout(this)
        frame.addView(pop,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {topMargin=dp(68)})
        host.addView(frame,-1,-1)
        handler.postDelayed({host.removeView(frame)},2400)
    }
    private fun modal(title:String,build:(LinearLayout,Dialog)->Unit) {
        sheet?.dismiss()
        val d=Dialog(this,android.R.style.Theme_Material_NoActionBar)
        sheet=d
        val col=box().apply {
            layoutDirection=View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18),dp(14),dp(18),dp(32));background=shape(panel,28)
        }
        col.addView(View(this).apply {background=shape(soft)},LinearLayout.LayoutParams(dp(42),dp(4)).apply {gravity=Gravity.CENTER_HORIZONTAL})
        val head=box(true);head.part(label(title,19));head.addView(button("  ×  ",night){d.dismiss()},dp(48),dp(48));col.addView(head)
        build(col,d)
        d.setContentView(ScrollView(this).apply {
            addView(col)
            setOnApplyWindowInsetsListener { view,insets->
                view.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
                insets
            }
        })
        d.setOnDismissListener {if(sheet===d)sheet=null}
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));setGravity(Gravity.BOTTOM)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);setDimAmount(.65f)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        d.show()
        d.window?.setLayout(-1,-2)
        if(motion){col.translationY=dp(180).toFloat();col.animate().translationY(0f).setDuration(s.opt("speed",270).toLong()).start()}
    }
    private fun confirm(title:String,msg:String,ok:String,action:()->Unit) {
        modal(title){v,d->
            v.addView(label(msg,15,soft))
            val r=box(true);r.part(button(ok,mint){d.dismiss();action()},2f)
            r.part(button("بازگشت",night){d.dismiss()});v.addView(r)
        }
    }
    private fun digits(title:String,low:Int,high:Int,pin:Boolean=false,done:(String)->Unit) {
        modal(title){v,d->
            if(pin)d.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            var value=""
            val readout=label("—",30,mint).apply {gravity=Gravity.CENTER;textDirection=View.TEXT_DIRECTION_LTR}
            v.addView(readout)
            val hint=label(if(pin)"رمز شش‌رقمی" else "از $low تا $high",14,soft).apply {gravity=Gravity.CENTER}
            v.addView(hint)
            listOf("123","456","789","C0⌫").forEach { line->
                val r=box(true).apply {layoutDirection=View.LAYOUT_DIRECTION_LTR}
                line.forEach { ch->r.part(button(ch.toString(),night){
                    value=when(ch){
                        'C'->""
                        '⌫'->value.dropLast(1)
                        else->if(value.length<(if(pin)6 else high.toString().length))value+ch else value
                    }
                    readout.text=(if(pin)"●".repeat(value.length) else value).ifBlank{"—"}
                }) }
                v.addView(r)
            }
            v.addView(button("تأیید",mint){
                if(if(pin)value.length==6 else (value.toIntOrNull() ?: -1) in low..high){
                    d.dismiss();done(value)
                }else hint.text=if(pin)"۶ رقم وارد کن" else "عددی بین $low و $high لازم است"
            })
        }
    }
    private fun permissions(){
        modal("فعال کردن قفل"){v,d->
            v.addView(label("FocusLock نام بستهٔ برنامهٔ فعال را بررسی می‌کند و موقع ورود به برنامهٔ بسته، تو را به خانه برمی‌گرداند. دسترسی به محتوای پنجره‌ها درخواست نمی‌شود. فقط اگر به این نسخه اعتماد داری ادامه بده.",14,soft))
            v.addView(label("۱   اگر گزینه خاکستری است",17,mint))
            v.addView(label("در اطلاعات برنامه، از منوی سه‌نقطه «اجازه دادن به تنظیمات محدودشده» را در صورت وجود انتخاب کن. نام گزینه در بعضی گوشی‌ها فرق دارد.",14))
            v.addView(button("اطلاعات FocusLock",night){startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+packageName)))})
            v.addView(label("۲   دسترس‌پذیری ← برنامه‌های دانلودشده ← FocusLock",15))
            v.addView(button("باز کردن دسترس‌پذیری",mint){d.dismiss();startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))})
        }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);Signals.setup(this);exams.sync(true)
        selected.addAll(if(s.p.contains("blocked")) s.set("blocked") else
            setOf("com.instagram.android","com.google.android.youtube","org.telegram.messenger","org.telegram.messenger.web"))
        length=(s.num("length")/60000).toInt().takeIf { it in 1..10080 } ?: 50
        goal=s.str("goal");limit=s.p.getInt("limit",5)
        if(state!=null) {
            page=state.getInt("page");length=state.getInt("length");limit=state.getInt("limit")
            goal=state.getString("goal").orEmpty()
            selected.clear();selected.addAll(state.getStringArrayList("selected").orEmpty())
        }
        setContentView(label("در حال آماده‌سازی فهرست برنامه‌ها…",16,mint).apply{
            setBackgroundColor(night);gravity=Gravity.CENTER
        })
        worker.execute{
            val entries=runCatching{
                val pm=packageManager
                val safe=mutableSetOf<String?>(packageName,"com.android.settings","com.android.systemui","com.focuslock.app","com.focuslock.app.preview7","com.focuslock.app.preview71","com.focuslock.app.preview72","com.focuslock.app.preview73","com.focuslock.app.preview74","com.focuslock.app.preview75",
                    runCatching{getSystemService(TelecomManager::class.java)?.defaultDialerPackage}.getOrNull(),
                    Intent(Settings.ACTION_SETTINGS).resolveActivity(pm)?.packageName,
                    Intent(Intent.ACTION_DIAL).resolveActivity(pm)?.packageName)
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0)
                    .forEach { safe.add(it.activityInfo.packageName) }
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
                    .filter { it.activityInfo.packageName !in safe }.distinctBy { it.activityInfo.packageName }
                    .map { r->
                        val pkg=r.activityInfo.packageName
                        Triple(pkg,runCatching{r.loadLabel(pm).toString()}.getOrDefault(pkg),
                            r.activityInfo.applicationInfo.category==android.content.pm.ApplicationInfo.CATEGORY_GAME)
                    }.sortedBy{it.second.lowercase()}
            }
            handler.post{
                if(isFinishing||isDestroyed)return@post
                entries.getOrDefault(emptyList()).forEach{(pkg,name,game)->apps[pkg]=name;if(game)games.add(pkg)}
                selected.retainAll(apps.keys)
                loaded=true
                show(page)
                if(intent.hasExtra("screen"))route(intent)
                else if(state==null && motion && page==0)welcome()
                if(entries.isFailure)note("فهرست برنامه‌ها در دسترس نیست. دوباره برنامه را باز کن.")
            }
        }
    }
    override fun onDestroy(){
        sheet?.dismiss()
        worker.shutdownNow()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("page",page);out.putInt("length",length);out.putInt("limit",limit)
        out.putString("goal",goal);out.putStringArrayList("selected",ArrayList(selected))
    }
    private val tick=object:Runnable {
        override fun run() {
            if(loaded){if(active!=(s.left()>0)) show(0) else refresh()}
            handler.postDelayed(this,1000)
        }
    }
    override fun onResume(){super.onResume();MotionNotice.enter(this);SessionMonitor.refresh(this);handler.post(tick)}
    override fun onPause(){MotionNotice.exit(this);FocusWidget.refresh(this);calmDialog?.dismiss();handler.removeCallbacks(tick);super.onPause()}
    override fun onNewIntent(incoming:Intent){
        super.onNewIntent(incoming)
        setIntent(incoming)
        if(loaded)route(incoming)
    }
    private fun route(i:Intent){
        val dest=i.getStringExtra("screen");i.removeExtra("screen")
        sheet?.dismiss()
        when(dest){
            "home"->show(0)
            "cards"->cards()
            "exam"->examHub()
            "stats"->show(3)
            "sources"->show(2)
            "later"->later()
            "calm"->if(!Signals.muted(this))calm()
        }
    }
    private fun later(){
        modal("برای بعد از مطالعه"){v,_->
            val prefs=Signals.prefs(this)
            val notes=prefs.getStringSet("later",emptySet()).orEmpty().toSet()
            var txt=""
            v.addView(field("الان چه چیزی ذهنت را مشغول کرد؟",""){txt=it.trim().take(240)})
            v.addView(button("ثبت و برگشت به درس",mint){
                if(txt.isEmpty())note("یک یادداشت کوتاه بنویس")
                else{prefs.edit().putStringSet("later",notes+(System.currentTimeMillis().toString()+"|"+txt)).apply();show(0)}
            })
            notes.sortedDescending().forEach{item->
                val row=box(true)
                row.part(label(item.substringAfter("|"),14),3f)
                row.part(button("انجام شد",night){prefs.edit().putStringSet("later",notes-item).apply();later()})
                v.addView(row)
            }
        }
    }
    private fun show(index:Int) {
        sheet?.dismiss()
        currentFocus?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken,0) }
        position=if(page==index && index==4)viewport?.scrollY ?: 0 else 0
        val direction=if(index<page)1 else -1
        page=index; active=s.left()>0; refresh={}
        val root=box().apply {
            layoutDirection=View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(night)
            setOnApplyWindowInsetsListener { v,i ->
                v.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom)
                i
            }
        }
        val header=box(true)
        header.setPadding(dp(12),0,dp(12),0)
        header.addView(ImageView(this).apply { setImageResource(R.drawable.mark) },dp(58),dp(58))
        header.part(label("FocusLock",21).apply {gravity=Gravity.RIGHT})
        header.addView(label(if(active)"●  در حال تمرکز" else "نسخه ۷٫۶",13,mint))
        root.addView(header)
        body=box().apply {setPadding(dp(16),0,dp(16),dp(18))}
        val scroll=ScrollView(this);viewport=scroll
        scroll.addView(body)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val nav=box(true).apply { setPadding(dp(8),dp(4),dp(8),dp(6)) }
        listOf("تمرکز","قفل‌ها","منابع","آمار","بیشتر").forEachIndexed { i,t ->
            val icon=listOf(R.drawable.tab0,R.drawable.tab1,R.drawable.tab2,R.drawable.tab3,R.drawable.tab4)[i]
            nav.part(button(t,if(i==index) mint else night){show(i)}.apply {
                val glyph=getDrawable(icon)?.mutate()
                glyph?.setTint(if(i==index) night else soft)
                setCompoundDrawablesWithIntrinsicBounds(null,glyph,null,null)
                compoundDrawablePadding=dp(3);textSize=12f
                setPadding(0,dp(9),0,dp(8))
            })
        }
        root.addView(nav)
        when(index) {
            0->home()
            1->catalog(false)
            2->catalog(true)
            3->stats()
            else->settings()
        }
        setContentView(root)
        root.requestApplyInsets()
        if(position>0)scroll.post {scroll.scrollTo(0,position)}
        if(!motion || getSystemService(PowerManager::class.java)?.isPowerSaveMode==true)return
        for(i in 0 until minOf(body.childCount,7)){
            val item=body.getChildAt(i)
            item.alpha=.1f;item.translationX=direction*dp(22).toFloat()
            item.animate().alpha(1f).translationX(0f).setStartDelay(i*32L).setDuration(s.opt("speed",260).toLong()).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
        body.alpha=0.25f;body.translationY=dp(9).toFloat()
        body.animate().translationY(0f).alpha(1f).setDuration(s.opt("speed",220).toLong()).start()
    }
    private val exams by lazy { CalendarStore(this) }
    private fun date(ms:Long)=android.icu.text.SimpleDateFormat("yyyy/MM/dd  HH:mm",Locale("fa","IR","")).apply {
        calendar=android.icu.util.Calendar.getInstance(android.icu.util.ULocale("fa_IR@calendar=persian"))
    }.format(java.util.Date(ms))

    private fun plan(){
        modal("برنامه مطالعه امروز"){v,_->
            val p=exams.prefs
            val now=System.currentTimeMillis()
            val work=exams.all().filter{it.end>now}.map{Work(it,p.getInt("need"+it.id,60),p.getInt("diff"+it.id,3))}
            val free=p.getInt("free",120)
            fun setting(key:String,title:String,value:Int,low:Int,high:Int){
                v.addView(button(title+"  •  "+value,night){digits(title,low,high){p.edit().putInt(key,it.toInt()).apply();plan()}})
            }
            v.addView(label("تا زمان استراحت یا خواب چقدر وقت داری؟ زمان‌های مسیر و آزمون کنار گذاشته می‌شوند. هر ۲۵ دقیقه، ۵ دقیقه وقفه لحاظ شده است.",14,soft))
            setting("free","فرصت پیش رو به دقیقه",free,1,720)
            if(work.isEmpty())v.addView(label("ابتدا یک امتحان آینده ثبت کن"))
            work.forEach{w->
                val e=w.exam
                v.addView(label(e.name+" • "+date(e.at),16,mint))
                setting("need"+e.id,"دقیقه باقی‌مانده با مرور",w.minutes,0,9999)
                setting("diff"+e.id,"سختی از پنج",w.difficulty,1,5)
                val k="topic"+e.id
                v.addView(field("فصل‌ها و صفحات باقی‌مانده",p.getString(k,"").orEmpty()){p.edit().putString(k,it).apply()})
            }
            val bed=p.getInt("sleepAt",1380)
            val wake=p.getInt("wakeAt",420)
            val sleep=p.getBoolean("sleep",false)
            fun clock(t:Int)=String.format(Locale.US,"%02d:%02d",t/60,t%60)
            v.addView(button(if(sleep)"حفظ ساعت خواب • روشن" else "حفظ ساعت خواب • خاموش",night){
                p.edit().putBoolean("sleep",!sleep).apply();plan()
            })
            fun choose(k:String,title:String,t:Int,other:Int){
                v.addView(button(title+"  "+clock(t),night){
                    digits("ساعت",0,23){hr->digits("دقیقه",0,59){m->
                        val n=hr.toInt()*60+m.toInt()
                        if(n==other)note("زمان خواب و بیداری یکسان نباشند") else p.edit().putInt(k,n).apply()
                        plan()
                    }}
                })
            }
            if(sleep){
                choose("sleepAt","خواب",bed,wake)
                choose("wakeAt","بیداری",wake,bed)
            }
            val available=if(sleep)ExamDay.budget(java.util.Calendar.getInstance(),free,bed,wake) else free
            if(available<free)v.addView(label("برای حفظ زمان خواب، ظرفیت به "+available+" دقیقه کاهش یافت.",14,lilac))
            if(work.size>1)work.sortedBy{it.exam.at}.zipWithNext().forEach{(one,two)->
                if(one.exam.end>two.exam.at-two.exam.trip*60000L)v.addView(label("تداخل آزمون یا مسیر • "+one.exam.name+" و "+two.exam.name,15,lilac))
            }
            val blocks=Planner.blocks(work,now,available)
            val shortage=work.sumOf{it.minutes}-blocks.sumOf{it.minutes}
            v.addView(label("زمان‌بندی پیشنهادی • "+blocks.sumOf{it.minutes}+" دقیقه",17,mint))
            if(shortage>0)v.addView(label("خارج از ظرفیت فعلی • "+shortage+" دقیقه",15,lilac))
            blocks.forEach{b->
                v.addView(label(date(b.start)+"  •  "+b.exam.name+"  •  "+b.minutes+" دقیقه"))
            }
            blocks.firstOrNull()?.let{b->
                if(b.start==now && !active)v.addView(button("آماده‌سازی تایمر اولین بخش",mint){length=b.minutes;goal=b.exam.name;show(0)})
            }
            v.addView(button("محاسبه دوباره از الان",night){plan()})
            v.addView(button("بازگشت"){examHub()})
        }
    }
    private fun prep(e:Exam){
        modal("آمادگی • "+e.name){v,_->
            val prefs=exams.prefs
            fun item(key:String,text:String){
                val k=e.id+key
                val on=prefs.getBoolean(k,false)
                v.addView(button((if(on)"✓   " else "○   ")+text,if(on)mint else night){
                    prefs.edit().putBoolean(k,!on).apply();prep(e)
                })
            }
            item("online","آزمون آنلاین")
            val online=prefs.getBoolean(e.id+"online",false)
            val k=e.id+"where"
            v.addView(field(if(online)"نشانی https سامانه آزمون" else "محل برگزاری",prefs.getString(k,"").orEmpty()){
                prefs.edit().putString(k,it.trim()).apply()
            })
            if(online){
                v.addView(button("آزمایش لینک در مرورگر • بدون لغو قفل",night){
                    val uri=Uri.parse(prefs.getString(k,"").orEmpty())
                    if(uri.scheme=="https"&&!uri.host.isNullOrBlank())runCatching{startActivity(Intent(Intent.ACTION_VIEW,uri))}.onFailure{note("مرورگر در دسترس نیست")}
                    else note("لینک کامل https وارد کن")
                })
                v.addView(label("مرورگر و پیامک لازم را پیش از شروع از فهرست قفل خارج کن.",13,soft))
            }
            val tasks=ExamDay.tasks(online)
            val leave=e.at-e.trip*60000L
            v.addView(label("حرکت یا ورود • "+date(leave),16,mint))
            val countdown=label("",15,lilac)
            v.addView(countdown)
            countdown.post(object:Runnable{
                override fun run(){
                    if(!countdown.isAttachedToWindow)return
                    val now=System.currentTimeMillis()
                    countdown.text=when{
                        now<leave->"تا حرکت  "+time(leave-now)
                        now<e.at->"تا شروع  "+time(e.at-now)
                        now<e.end->"تا پایان  "+time(e.end-now)
                        else->"آزمون تمام شده"
                    }
                    if(now<e.end)countdown.postDelayed(this,1000)
                }
            })
            if(!online)v.addView(button("کپی نشانی محل آزمون",night){
                val address=prefs.getString(k,"").orEmpty()
                if(address.isBlank())note("نشانی را بنویس")
                else{
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Exam",address))
                    note("نشانی کپی شد")
                }
            })
            if(online){
                val support=e.id+"support"
                v.addView(field("شماره پشتیبانی آزمون",prefs.getString(support,"").orEmpty()){prefs.edit().putString(support,it.trim()).apply()})
                v.addView(button("باز کردن شماره پشتیبانی در تلفن",night){
                    val number=prefs.getString(support,"").orEmpty().filter{it.isDigit()||it=='+'}
                    if(number.isNotEmpty())runCatching{startActivity(Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",number,null)))}.onFailure{note("شماره‌گیر پیدا نشد")}
                    else note("شماره پشتیبانی را وارد کن")
                })
            }
            val battery=getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?:-1
            if(battery in 0..100)v.addView(label("باتری "+battery+"٪ • فضای آزاد "+filesDir.usableSpace/1048576+" مگابایت",14,if(battery<20)lilac else soft))
            val missing=ExamDay.missing(prefs,e.id)
            v.addView(label(if(missing.isEmpty())"چک‌لیست کامل است" else "مانده • "+missing.joinToString("، "),14,mint))
            if(System.currentTimeMillis() in (e.at-86400000L) until e.at)item("arrived",if(online)"وارد شدم • توقف هشدارهای بعد از زمان ورود" else "رسیدم • توقف هشدارهای بعد از زمان حرکت")
            v.addView(label("سه نکته مرور آخر",16,mint))
            repeat(3){n->
                val key=e.id+"point"+n
                v.addView(field("نکته "+(n+1),prefs.getString(key,"").orEmpty()){prefs.edit().putString(key,it).apply()})
            }
            tasks.forEachIndexed{i,t->item("task"+online+i,t)}
            item("doc","جزوه را آفلاین باز کردم")
            item("review","اشتباهاتم را مرور کردم")
            v.addView(button("منابع و جزوه‌ها",lilac){show(2)})
            v.addView(button("بازگشت"){examHub()})
        }
    }
    private fun studyExam(e:Exam){
        modal("دسترسی درسی"){v,_->
            val used=exams.prefs.getInt("used"+e.id,0)
            v.addView(label("دو نوبت تا ۵ دقیقه • مصرف شده "+used+" از ۲. کل برنامه باز می‌شود. در شروع آزمون دسترسی پایان می‌یابد."))
            v.addView(button("رفتن به جزوه‌های داخلی",mint){show(2)})
            e.apps.forEach{pkg->
                val launch=packageManager.getLaunchIntentForPackage(pkg)?:return@forEach
                val left=exams.remaining(e,pkg)
                if(left>0){
                    v.addView(button("ادامه "+apps[pkg]+" • "+time(left),mint){runCatching{startActivity(launch)}})
                    v.addView(button("اتمام مجوز",night){exams.closePass();studyExam(e)})
                }else if(used<2)v.addView(button(apps[pkg]?:pkg,night){
                    if(Social.denied(this,pkg,s.day()))note("بودجه یا ساعت ممنوع شبکه فعال است")
                    else if(!enabled() || s.left()>0 && pkg in s.set("session_blocked"))note("سرویس خاموش است یا جلسه عادی هم این برنامه را بسته است")
                    else digits("چند دقیقه؟ کل برنامه باز می‌شود",1,5){
                        if(exams.grant(e,pkg,it.toInt()))runCatching{startActivity(launch)}.onFailure{exams.closePass();note("اجرا نشد")}
                        else note("زمان یا سهمیه تمام شده یا محدودیت هم‌زمان وجود دارد")
                    }
                })
            }
        }
    }
    private fun exchange(){
        modal("مطالعه مشترک و تقویم"){v,_->
            val now=System.currentTimeMillis()
            val next=exams.all().filter{it.at>now}
            v.addView(label("تقویم قابل انتقال • "+next.size+" آزمون آینده",17,mint))
            v.addView(label("خروجی شامل زمان‌ها با عنوان عمومی «امتحان» است. در تقویم کامپیوتر یا گوشی دیگر وارد کن. تغییر بعدی خودکار منتقل نمی‌شود.",14,soft))
            if(next.isNotEmpty())v.addView(button("ذخیره فایل تقویم ICS",mint){
                runCatching{startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                    addCategory(Intent.CATEGORY_OPENABLE);type="text/calendar";putExtra(Intent.EXTRA_TITLE,"FocusLock.ics")
                },74)}.onFailure{note("انتخابگر فایل در دسترس نیست")}
            })
            v.addView(label("دعوت به مطالعه • بدون حساب",17,mint))
            v.addView(label("شروع پیشنهادی جلسه ۲۵ دقیقه‌ای را کپی کن و خودت برای دوستانت بفرست. دعوت قفل را خودکار فعال نمی‌کند.",14,soft))
            val start=((now/60000L)+6)*60000L
            v.addView(button("کپی دعوت • "+date(start),night){
                val zone=java.util.TimeZone.getDefault().id
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("FocusLock","مطالعه گروهی ۲۵ دقیقه‌ای • "+date(start)+" ("+zone+") • FL25-"+start))
                note("کپی شد")
            })
            var invite=""
            v.addView(field("متن دعوت دریافتی را اینجا بچسبان",""){invite=it})
            v.addView(button("بررسی زمان دعوت",night){
                val at=invite.substringAfterLast("FL25-","").takeWhile{it.isDigit()}.toLongOrNull()?:0L
                val timeNow=System.currentTimeMillis()
                when{
                    at !in (timeNow-1500000L)..(timeNow+86400000L)->note("زمان دعوت معتبر نیست")
                    exams.all().any{at<it.end && at+1500000L>it.from}->note("تداخل با بازه امتحان")
                    s.left()>0->note("جلسه فعال داری")
                    else->{
                        modal("شروع مشترک • "+date(at)){col,_->
                            val timer=label("",19,mint)
                            col.addView(timer)
                            val launch=button("آماده‌سازی تایمر تا پایان مشترک",night){
                                val left=at+1500000L-System.currentTimeMillis()
                                if(left in 1..1500000L){
                                    length=((left+59999L)/60000L).toInt()
                                    goal="مطالعه گروهی";show(0)
                                }else note("خارج از زمان جلسه")
                            }
                            col.addView(launch)
                            timer.post(object:Runnable{
                                override fun run(){
                                    if(!timer.isAttachedToWindow)return
                                    val t=System.currentTimeMillis()
                                    timer.text=when{
                                        t<at->"تا شروع "+time(at-t)
                                        t<at+1500000L->"تا پایان "+time(at+1500000L-t)
                                        else->"جلسه پایان یافت"
                                    }
                                    launch.isEnabled=t in at until at+1500000L
                                    if(t<at+1500000L)timer.postDelayed(this,500)
                                }
                            })
                        }
                    }
                }
            })
            v.addView(button("کپی آمار بدون نام برنامه‌ها",night){
                val minutes=s.num("done"+s.day())/60000
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("FocusLock","تمرکز ثبت‌شده امروز • "+minutes+" دقیقه"))
                note("کپی شد")
            })
        }
    }
    private fun coach(){
        modal("مربی آفلاین"){v,_->
            val prefs=exams.prefs
            val now=System.currentTimeMillis()
            val next=exams.all().firstOrNull{it.end>now}
            val budget=prefs.getInt("budget",50)
            val free=minOf(budget, next?.let{((it.at-it.trip*60000L-now)/60000L).toInt()}?:budget)
            val wins=Coach.options.associateWith{prefs.getInt("wins"+it,0)}
            val trials=Coach.options.associateWith{prefs.getInt("tries"+it,0)}
            val n=Coach.suggest(free,wins,trials)
            v.addView(label("پیشنهاد بر اساس ارزیابی‌های خودت و زمان تا حرکت است. داده‌ها فقط روی گوشی می‌مانند.",14,soft))
            v.addView(button("وقت آزاد • "+budget+" دقیقه",night){digits("زمان تا استراحت",1,180){prefs.edit().putInt("budget",it.toInt()).apply();coach()}})
            if(n!=null){
                v.addView(label((next?.name?:"تمرکز")+" • "+n+" دقیقه",20,mint))
                if(!active)v.addView(button("تنظیم تایمر بدون شروع",mint){length=n;goal=next?.name?:"تمرکز";show(0)})
            }else v.addView(label("فرصت مطالعه تمام شده. زمان حرکت یا آزمون است.",16,lilac))
            v.addView(label("جلسه قبلی را ارزیابی کن",17))
            Coach.options.forEach{m->
                val row=box(true)
                row.part(label(m.toString()+" دقیقه • "+wins[m]+"/"+trials[m],13))
                fun rate(ok:Boolean){
                    prefs.edit().putInt("tries"+m,trials.getValue(m)+1).putInt("wins"+m,wins.getValue(m)+(if(ok)1 else 0)).apply()
                    coach()
                }
                row.part(button("مناسب",night){rate(true)})
                row.part(button("سخت",night){rate(false)})
                v.addView(row)
            }
            if(prefs.getInt("wrong",0)>prefs.getInt("correct",0))v.addView(button("پیشنهاد • مرور کارت‌ها",lilac){cards()})
            v.addView(button("برنامه جبرانی"){plan()})
            v.addView(button("پاک کردن ارزیابی‌ها"){
                confirm("شروع دوباره؟","ارزیابی مدت جلسات حذف می‌شود.","پاک کردن"){
                    val editor=prefs.edit()
                    Coach.options.forEach{editor.remove("tries"+it).remove("wins"+it)}
                    editor.apply();coach()
                }
            })
        }
    }
    private fun garden(){
        modal("باغ مطالعه"){v,_->
            val minutes=s.num("total")/60000L
            val trees=minutes/60
            val tokens=minutes/30-exams.prefs.getInt("spent",0)
            v.addView(label("درخت‌ها  "+trees+"    •    سکه‌ها  "+tokens,19,mint))
            v.addView(label("هر ۶۰ دقیقه یک درخت و هر ۳۰ دقیقه یک سکه از جلسات تکمیل شده. هر صفحه از باغ ۱۲ درخت دارد.",14,soft))
            val golden=exams.prefs.getBoolean("gold",false)
            val art=object:View(this@MainActivity){
                override fun onDraw(canvas:Canvas){
                    val p=Paint(Paint.ANTI_ALIAS_FLAG)
                    val w=width/4f
                    val h=height/3f
                    for(i in 0..11){
                        val x=w*(i%4+.5f);val y=h*(i/4+.68f)
                        val size=minOf(w,h)
                        val full=i<trees%12
                        val fraction=if(full)1f else if(i.toLong()==trees%12).26f+(minutes%60)/85f else 0f
                        p.color=Color.rgb(52,73,91)
                        canvas.drawOval(x-size*.32f,y-size*.07f,x+size*.32f,y+size*.07f,p)
                        if(fraction>0){
                            p.color=Color.rgb(220,162,100)
                            canvas.drawRect(x-size*.033f,y-size*.3f*fraction,x+size*.033f,y,p)
                            p.color=if(golden)Color.rgb(249,194,81) else Color.rgb(64,194,145)
                            canvas.drawCircle(x,y-size*.34f*fraction,size*.245f*fraction,p)
                            p.color=if(golden)Color.rgb(255,224,145) else Color.rgb(122,237,196)
                            canvas.drawCircle(x-size*.08f*fraction,y-size*.4f*fraction,size*.12f*fraction,p)
                        }
                    }
                }
            }
            v.addView(art,-1,dp(253))
            v.addView(label("باغ "+(1+trees/12)+"  •  تا درخت بعد "+(60-minutes%60)+" دقیقه"))
            val medals=listOf(1,10,100,1000).joinToString("    "){(if(trees>=it)"✓ " else "○ ")+it+" ساعت"}
            v.addView(label(medals,14,lilac))
            if(!golden)v.addView(button("رنگ طلایی باغ • ۵ سکه",night){
                if(tokens<5)note("هنوز سکه کافی نداری")
                else{
                    exams.prefs.edit().putBoolean("gold",true).putInt("spent",5).apply()
                    garden()
                }
            })
            v.addView(label("پیشنهاد استراحت امروز • "+(s.num("done"+s.day())/1800000L*5)+" دقیقه. این پیشنهاد قفل امتحان را باز نمی‌کند.",14,soft))
        }
    }
    private var calmDialog:Dialog?=null
    private fun calm(){
        modal("تنفس و صدای محیط"){v,d->
            calmDialog=d
            val phase=label("تنفس آرام",24,mint).apply{gravity=Gravity.CENTER}
            v.addView(phase)
            v.addView(label("۴ ثانیه دم و ۶ ثانیه بازدم، تا جایی که راحتی. با خروج از این صفحه صدا قطع می‌شود.",14,soft))
            val started=SystemClock.elapsedRealtime()
            val scheduled=Handler(Looper.getMainLooper())
            val thread=java.util.concurrent.Executors.newSingleThreadExecutor()
            val generation=java.util.concurrent.atomic.AtomicInteger()
            fun stopSound(){generation.incrementAndGet()}
            val cycle=object:Runnable{
                override fun run(){
                    val elapsed=SystemClock.elapsedRealtime()-started
                    val sec=(elapsed/1000)%10
                    phase.text=if(sec<4)"دم   "+(4-sec) else "بازدم   "+(10-sec)
                    if(motion){
                        val z=if(sec<4)1f+sec.toFloat()*.06f else 1.18f-(sec-4).toFloat()*.036f
                        phase.animate().scaleX(z).scaleY(z).setDuration(850).start()
                    }
                    val now=System.currentTimeMillis()
                    if(exams.all().any{now>=it.at && now<it.end} || elapsed>=300000L){d.dismiss();return}
                    scheduled.postDelayed(this,1000)
                }
            }
            fun noise(brown:Boolean){
                val token=generation.incrementAndGet()
                thread.execute{
                    runCatching{
                        val size=android.media.AudioTrack.getMinBufferSize(22050,4,2).coerceAtLeast(4096)
                        val audio=android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC,22050,4,2,size,android.media.AudioTrack.MODE_STREAM)
                        try{
                            val buf=ShortArray(1024)
                            val rand=java.util.Random()
                            var sum=0.0
                            audio.play()
                            while(token==generation.get()){
                                for(i in buf.indices){
                                    val sample=rand.nextDouble()*2-1
                                    sum=.975*sum+.025*sample
                                    buf[i]=(if(brown)sum*4500 else sample*650).toInt().toShort()
                                }
                                if(audio.write(buf,0,buf.size)<0)break
                            }
                        }finally{audio.release()}
                    }
                }
            }
            v.addView(button("نویز قهوه‌ای",night){noise(true)})
            v.addView(button("نویز سفید",night){noise(false)})
            v.addView(button("قطع صدا",mint){stopSound()})
            v.addView(button("پایان استراحت"){d.dismiss()})
            d.setOnDismissListener{scheduled.removeCallbacksAndMessages(null);stopSound();thread.shutdownNow();calmDialog=null;if(sheet===d)sheet=null}
            scheduled.post(cycle)
        }
    }
    private fun socialLocked()=s.left()>0 || exams.all().any{it.live(System.currentTimeMillis())}
    private fun socialHub(){
        modal("شبکه‌های اجتماعی"){v,d->
            val p=Social.prefs(this)
            val fixed=socialLocked()
            val status=label("",15,mint)
            v.addView(status)
            status.post(object:Runnable{
                override fun run(){
                    if(!status.isAttachedToWindow)return
                    status.text=(if(enabled())"قفل برنامه متصل" else "قفل برنامه قطع")+"  •  "+if(SocialFilter.connected)"فیلتر متصل" else "فیلتر قطع"
                    status.postDelayed(this,1500)
                }
            })
            v.addView(button("لینک‌های درسی و دسترسی کوتاه",mint){socialLinks()})
            v.addView(button("بودجه و مصرف هر برنامه",lilac){socialBudget()})
            v.addView(label("قفل کامل همیشه اولویت دارد. برای مثال، اگر اینستاگرام در قفل‌ها باشد، تا دریافت مجوز درسی کل آن بسته است.",14,soft))
            v.addView(button("تمرکز فوری فقط روی شبکه‌ها",mint){
                val social=Social.apps.keys.intersect(apps.keys)
                if(!enabled() || socialLocked() || social.isEmpty())note("سرویس اصلی، فهرست شبکه‌ها یا جلسه فعال را بررسی کن")
                else digits("چند دقیقه؟",1,720){m->
                    confirm("تمرکز روی شبکه‌ها",social.joinToString("، "){Social.apps[it].orEmpty()}+"\nروش خروج "+modeName()+" • "+m+" دقیقه","شروع"){
                        if(enabled() && !socialLocked()){
                            s.start(m.toInt(),"تمرکز بدون شبکه‌ها",social,limit,keepList=true)
                            show(0)
                        }
                    }
                }
            })
            v.addView(button("انتخاب یکجای شبکه‌ها برای قفل کامل",night){
                if(socialLocked())note("بازه فعال است")
                else{
                    selected.addAll(Social.apps.keys.intersect(apps.keys))
                    s.p.edit().putStringSet("blocked",selected.toSet()).apply()
                    show(1)
                }
            })
            v.addView(label("فیلتر آزمایشی داخل برنامه‌ها",18,mint))
            v.addView(label("سرویس دوم برای دو برنامه رسمی به ساختار صفحه دسترسی دارد. فقط شناسه‌های رابط و انتخاب تب بررسی می‌شود. متن، عکس و پیام گرفته نمی‌شود. به نسخه و چیدمان برنامه وابسته است. هنگام امتحان مهم، قفل کامل مطمئن‌تر است.",14,soft))
            v.addView(button("تنظیمات دسترس‌پذیری • Reels / Shorts",night){
                d.dismiss();startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
            fun toggleSocial(key:String,title:String,default:Boolean){
                val on=p.getBoolean(key,default)
                v.addView(button((if(on)"✓   " else "○   ")+title,if(on)panel else night){
                    if(socialLocked() && on && key!="filter")note("در جلسه امکان کاهش محدودیت وجود ندارد")
                    else{p.edit().putBoolean(key,!on).apply();socialHub()}
                })
            }
            toggleSocial("filter","بررسی بخش‌ها روی همین گوشی",false)
            toggleSocial("always","خارج از جلسه هم فعال بماند",false)
            toggleSocial("home","خروج به خانه به جای برگشت یک مرحله",false)
            toggleSocial("scroll","یادآور اسکرول زیاد",false)
            v.addView(label("اینستاگرام",17,mint))
            Social.sections.forEach{(key,title)->
                if(key=="shorts")v.addView(label("یوتیوب",17,mint))
                toggleSocial(key,title+"   •   "+p.getInt("hits_"+key,0)+" تشخیص",key=="shorts"||key=="reels")
            }
            val hit=p.getLong("lastHit",0)
            if(hit>0)v.addView(label("آخرین تشخیص • "+Social.sections[p.getString("lastSection","").orEmpty()]+" • "+date(hit),13,soft))
            if(fixed)v.addView(label("برای توقف بررسی ساختار، کلید بررسی بخش‌ها را خاموش کن.",13,soft))
            v.addView(button("پاک کردن آمار تشخیص بخش‌ها",night){
                val ed=p.edit().remove("lastSection").remove("lastHit")
                Social.sections.keys.forEach{ed.remove("hits_"+it)}
                ed.apply();socialHub()
            })
        }
    }
    private fun socialWindow(pkg:String){
        val p=Social.prefs(this)
        val days=p.getStringSet("days_"+pkg,(1..7).map{it.toString()}.toSet()).orEmpty().toMutableSet()
        var start=p.getInt("from_"+pkg,1320)
        var end=p.getInt("to_"+pkg,420)
        fun fmt(m:Int)=String.format(Locale.US,"%02d:%02d",m/60,m%60)
        fun draw(){
            modal("ساعت ممنوع • "+Social.apps[pkg]){v,_->
                v.addView(label("روز شروع بازه را انتخاب کن. اگر پایان زودتر باشد محدودیت تا صبح روز بعد ادامه دارد. این قانون به ثبت مصرف و سرویس اصلی نیاز دارد.",14,soft))
                val row=box(true)
                listOf("ش","ی","د","س","چ","پ","ج").forEachIndexed{i,t->
                    val id=if(i==0)"7" else i.toString()
                    row.part(button(t,if(id in days)mint else night){if(!days.remove(id))days.add(id);draw()})
                }
                v.addView(row)
                fun timeButton(label:String,value:Int,update:(Int)->Unit){
                    v.addView(button(label+"  "+fmt(value),night){
                        digits("ساعت",0,23){hr->digits("دقیقه",0,59){m->update(hr.toInt()*60+m.toInt());draw()}}
                    })
                }
                timeButton("از",start){start=it}
                timeButton("تا",end){end=it}
                v.addView(button("شب تا صبح • ۲۲ تا ۷",night){start=1320;end=420;draw()})
                v.addView(button("بعد از مدرسه • ۱۵ تا ۱۹",night){start=900;end=1140;draw()})
                v.addView(button("ثبت و فعال‌سازی",mint){
                    if(socialLocked()||start==end||days.isEmpty())note("روزها، ساعت‌ها و وضعیت جلسه را بررسی کن")
                    else{
                        p.edit().putStringSet("days_"+pkg,days.toSet()).putInt("from_"+pkg,start)
                            .putInt("to_"+pkg,end).putBoolean("quiet_"+pkg,true).putBoolean("meter",true).apply()
                        socialBudget()
                    }
                })
                v.addView(button("خاموش کردن بازه",night){
                    if(!socialLocked()){p.edit().putBoolean("quiet_"+pkg,false).apply();socialBudget()}
                })
            }
        }
        draw()
    }
    private fun socialBudget(){
        modal("بودجه روزانه"){v,_->
            val p=Social.prefs(this)
            val on=p.getBoolean("meter",false)
            v.addView(label("با سرویس اصلی، زمان و تعداد ورود برنامه‌های این فهرست به صورت تقریبی روی گوشی ثبت می‌شود. صفر یعنی نامحدود. پس از رسیدن به هر سقف، کل برنامه حتی با مجوز درسی تا روز بعد بسته می‌شود.",14,soft))
            v.addView(button(if(on)"ثبت و محدودیت روزانه روشن است" else "فعال کردن ثبت و محدودیت روزانه",mint){
                p.edit().putBoolean("meter",!on).apply();socialBudget()
            })
            if(!enabled())v.addView(button("فعال کردن سرویس اصلی",night){permissions()})
            val sw=p.getBoolean("switch",true)
            v.addView(button((if(sw)"✓ " else "○ ")+"هشدار جابه‌جایی سریع",night){
                p.edit().putBoolean("switch",!sw).apply();socialBudget()
            })
            val day=s.day()
            v.addView(label("تنظیم سقف یا ساعت ممنوع، ثبت محلی مصرف شبکه‌ها را فعال می‌کند. فقط آمار روزانه ۳۰ روز اخیر نگه داشته می‌شود.",13,soft))
            val list=Social.apps.keys.filter{it in apps}.sortedByDescending{p.getLong(Social.key(it,day),0)}
            if(list.isEmpty())v.addView(label("هیچ برنامه پشتیبانی‌شده در فهرست پیدا نشد"))
            var today=0L
            var week=0L
            val days=(0..6).map{s.day(-it)}
            list.forEach{pkg->
                val key=Social.key(pkg,day)
                val ms=p.getLong(key,0)
                today+=ms
                val total=days.sumOf{p.getLong(Social.key(pkg,it),0)}
                week+=total
                val box=card()
                box.addView(label(Social.apps.getValue(pkg)+"  •  "+time(ms),17,mint))
                box.addView(label("امروز "+p.getInt("opens_"+key,0)+" بار • ۷ روز اخیر "+total/60000+" دقیقه",14,soft))
                fun setting(k:String,title:String,max:Int){
                    val old=p.getInt(k+pkg,0)
                    box.addView(button(title+"  •  "+if(old==0)"نامحدود" else old.toString(),night){
                        if(socialLocked())note("بعد از بازه تمرکز تغییر بده")
                        else digits(title,0,max){
                            if(!socialLocked())p.edit().putInt(k+pkg,it.toInt()).putBoolean("meter",true).remove("warn_"+key).apply()
                            socialBudget()
                        }
                    })
                }
                setting("mins_","سقف دقیقه در روز",1440)
                setting("cap_","سقف تعداد ورود",999)
                val hasRule=p.getBoolean("quiet_"+pkg,false)
                box.addView(button("ساعت ممنوع • "+if(hasRule)"فعال" else "خاموش",night){
                    if(!socialLocked())socialWindow(pkg)else note("بعد از تمرکز قابل ویرایش است")
                })
                if(!socialLocked())box.addView(button("قانون پیشنهادی • ۲۰ دقیقه و ۵ ورود",night){
                    if(!socialLocked())p.edit().putInt("mins_"+pkg,20).putInt("cap_"+pkg,5).putBoolean("meter",true).apply()
                    socialBudget()
                })
                v.addView(box)
            }
            val prev=(7..13).map{s.day(-it)}
            val prior=list.sumOf{pkg->prev.sumOf{p.getLong(Social.key(pkg,it),0)}}
            if(prior>0){
                val delta=(week-prior)/60000
                v.addView(label("تغییر نسبت به هفت روز قبل • "+delta+" دقیقه",15,lilac))
            }
            v.addView(label("جمع امروز "+today/60000+" دقیقه • هفته اخیر "+week/60000+" دقیقه",16,mint))
            if(!socialLocked())v.addView(button("پاک کردن سابقه مصرف و شمارنده‌ها",night){
                confirm("پاک کردن آمار؟","شمارنده‌های امروز هم صفر می‌شوند. سقف‌های انتخابی باقی می‌مانند.","پاک کردن"){
                    if(!socialLocked()){
                        val edit=p.edit()
                        p.all.keys.filter{it.firstOrNull()?.isDigit()==true||it.startsWith("opens_")||it.startsWith("warn_")}.forEach{edit.remove(it)}
                        edit.apply()
                    }
                    socialBudget()
                }
            })
            v.addView(button("بازگشت"){socialHub()})
        }
    }
    private fun socialLinks(){
        modal("منابع شبکه‌های اجتماعی"){v,_->
            val p=Social.prefs(this)
            val links=p.getStringSet("lessons",emptySet()).orEmpty().toSet()
            v.addView(label("لینک ویدیوی معمولی یوتیوب، پست اینستاگرام یا پیام عمومی تلگرام. در برنامه اصلی باز می‌شود. محدودیت به یک پست تضمین نمی‌شود. ریلز و شورتس به عنوان لینک آموزشی ثبت نمی‌شوند.",14,soft))
            if(!socialLocked()){
                var url="";var title=""
                v.addView(field("عنوان درس",""){title=it.trim().take(60)})
                v.addView(field("https://…",""){url=it.trim()})
                v.addView(button("ذخیره در گوشی",mint){
                    val dest=Social.destination(url)
                    if(socialLocked())note("بازه فعال است")
                    else if(dest==null)note("لینک پشتیبانی نمی‌شود. نشانی اصلی ویدیو یا پست را وارد کن.")
                    else{
                        p.edit().putStringSet("lessons",links+dest.second).putString("name_"+dest.second,title).apply()
                        socialLinks()
                    }
                })
            }
            links.sorted().forEach{url->
                val dest=Social.destination(url)?:return@forEach
                val title=p.getString("name_"+url,"").orEmpty().ifBlank{url}
                v.addView(button(Social.apps[dest.first]+" • "+title,night){launchLesson(dest.first,dest.second)})
                if(!socialLocked())v.addView(button("حذف از فهرست"){
                    if(!socialLocked())p.edit().putStringSet("lessons",links-url).remove("name_"+url).apply()
                    socialLinks()
                })
            }
            v.addView(button("جزوه‌های آفلاین",lilac){show(2)})
        }
    }
    private fun launchLesson(target:String,url:String){
        val pkg=if(target==Social.TG && target !in apps && "org.telegram.messenger.web" in apps)"org.telegram.messenger.web" else target
        if(Social.denied(this,pkg,s.day())){note("محدودیت روزانه یا ساعت ممنوع فعال است. سهمیه درسی مصرف نشد.");return}
        val launch=Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage(pkg)
        if(pkg !in apps || launch.resolveActivity(packageManager)==null){note("برنامه سازگار با لینک پیدا نشد");return}
        fun openLink(){runCatching{startActivity(launch)}.onFailure{note("باز کردن لینک ممکن نشد")}}
        val now=System.currentTimeMillis()
        val rules=Exams.blocked(exams.all(),now,pkg)
        val basic=s.left()>0 && pkg in s.set("session_blocked")
        val study=s.str("pass")==pkg && s.passLeft()>0
        if((basic||rules.isNotEmpty())&&!enabled()){note("سرویس اصلی قطع است");return}
        if(rules.size>1 || rules.any{now>=it.at}){note("به دلیل هم‌پوشانی یا شروع آزمون در دسترس نیست");return}
        val e=rules.singleOrNull()
        if(e!=null && exams.remaining(e,pkg)<=0){
            if(basic&&!study){note("قفل جلسه و امتحان هم‌زمان است. از جزوه آفلاین استفاده کن.");return}
            confirm("مجوز امتحان؟","یک نوبت تا ۵ دقیقه برای کل برنامه مصرف می‌شود.","ادامه"){
                if(exams.grant(e,pkg,5))openLink() else note("مجوز در دسترس نیست")
            }
        }else if(basic&&!study){
            if(s.opt("closed")==1){note("مجوزهای درسی بسته‌اند");return}
            confirm("باز کردن درس؟","یک نوبت از سهمیه برای کل برنامه استفاده می‌شود.","ادامه"){
                if(s.grant(pkg))openLink() else note("سهمیه یا فاصله زمانی را بررسی کن")
            }
        }else openLink()
    }
    private fun links(){
        modal("صفحه‌خوان محدود"){v,_->
            val urls=exams.prefs.getStringSet("pages",emptySet()).orEmpty().toSet()
            val fixed=active || exams.all().any{it.live(System.currentTimeMillis())}
            v.addView(label("پیش از شروع، لینک دقیق صفحه متنی را ثبت کن. فقط همان صفحه و منابع همان میزبان درخواست می‌شوند. هنگام باز کردن، سایت به اینترنت وصل می‌شود. ورود، ویدیو و سایت‌های نیازمند اسکریپت پشتیبانی نمی‌شوند.",14,soft))
            if(!fixed){
                var url=""
                v.addView(field("https://…",""){url=it.trim()})
                v.addView(button("ثبت نشانی",mint){
                    if(!StudyLink.allows(url,url))note("یک لینک معتبر https وارد کن")
                    else if(s.left()>0 || exams.all().any{it.live(System.currentTimeMillis())})note("بازه فعال است")
                    else{exams.prefs.edit().putStringSet("pages",urls+url).apply();links()}
                })
            }
            urls.forEach{url->
                v.addView(button(url,night){startActivity(Intent(this,StudyWeb::class.java).putExtra("link",url))})
                if(!fixed)v.addView(button("حذف"){exams.prefs.edit().putStringSet("pages",urls-url).apply();links()})
            }
        }
    }
    private fun triangle(){
        modal("آزمایشگاه مثلثات"){v,_->
            val result=label("",16,mint).apply{gravity=Gravity.CENTER;textDirection=View.TEXT_DIRECTION_LTR}
            val help=label("",14,soft).apply{gravity=Gravity.CENTER}
            var deg=45
            fun clean(n:Double)=String.format(Locale.US,"%.3f",if(kotlin.math.abs(n)<.00001)0.0 else n)
            val circle=object:View(this@MainActivity){
                val p=Paint(Paint.ANTI_ALIAS_FLAG)
                fun setAngle(n:Int){
                    deg=((n%360)+360)%360
                    val angle=Math.toRadians(deg.toDouble())
                    val co=Math.cos(angle);val si=Math.sin(angle)
                    result.text=deg.toString()+"°    sin = "+clean(si)+"    cos = "+clean(co)+"\ntan = "+(if(deg%180==90)"تعریف‌نشده" else clean(si/co))
                    help.text=(if(deg%90==0)"روی محور" else "ناحیه "+(1+deg/90))+"  •  افقی کسینوس، عمودی سینوس"
                    contentDescription=result.text
                    invalidate()
                }
                override fun onTouchEvent(event:MotionEvent):Boolean{
                    if(event.action==MotionEvent.ACTION_DOWN || event.action==MotionEvent.ACTION_MOVE){
                        parent.requestDisallowInterceptTouchEvent(true)
                        setAngle(Math.round(Math.toDegrees(Math.atan2(height*.5-event.y,event.x-width*.5))).toInt())
                    }else{
                        parent.requestDisallowInterceptTouchEvent(false)
                        if(event.action==MotionEvent.ACTION_UP)performClick()
                    }
                    return true
                }
                override fun performClick():Boolean{super.performClick();return true}
                override fun onDraw(canvas:Canvas){
                    val r=minOf(width,height)*.409f
                    val x=width*.5f;val y=height*.5f
                    val t=Math.toRadians(deg.toDouble())
                    val a=x+r*Math.cos(t).toFloat();val b=y-r*Math.sin(t).toFloat()
                    p.color=soft;p.style=Paint.Style.STROKE;p.strokeWidth=dp(1).toFloat()
                    canvas.drawCircle(x,y,r,p);canvas.drawLine(x-r,y,x+r,y,p);canvas.drawLine(x,y-r,x,y+r,p)
                    p.color=Color.WHITE;p.strokeWidth=dp(2).toFloat();canvas.drawLine(x,y,a,b,p)
                    canvas.drawArc(x-r*.22f,y-r*.22f,x+r*.22f,y+r*.22f,0f,-deg.toFloat(),false,p)
                    p.strokeWidth=dp(4).toFloat();p.color=mint;canvas.drawLine(x,y,a,y,p)
                    p.color=lilac;canvas.drawLine(a,y,a,b,p)
                    p.style=Paint.Style.FILL;p.color=Color.WHITE;canvas.drawCircle(a,b,dp(6).toFloat(),p)
                }
            }
            v.addView(label("نقطه را روی دایره بکش یا یکی از زاویه‌ها را انتخاب کن.",14,soft))
            v.addView(circle,-1,dp(238));v.addView(result);v.addView(help)
            circle.setAngle(deg)
            val angles=box(true)
            listOf(0,30,45,60,90).forEach{n->angles.part(button(n.toString()+"°",night){circle.setAngle(n)})}
            v.addView(angles)
            val step=box(true)
            step.part(button("ربع بعدی",night){circle.setAngle(deg+90)})
            step.part(button("زاویه دلخواه",night){digits("زاویه به درجه",0,360){angle->
                Signals.prefs(this).edit().putInt("angle",angle.toInt()).apply();triangle()
            }})
            v.addView(step)
            circle.setAngle(Signals.prefs(this).getInt("angle",45))
            v.addView(button("کارت این زاویه را بساز",mint){
                val p=exams.prefs
                val id=java.util.UUID.randomUUID().toString()
                p.edit().putStringSet("cards",p.getStringSet("cards",emptySet()).orEmpty()+id)
                    .putString("q"+id,"سینوس، کسینوس و تانژانت زاویه "+deg+" درجه؟").putString("a"+id,result.text.toString()).apply()
                cards()
            })
        }
    }
    private fun courseBook(){
        val p=exams.prefs
        val ids=p.getStringSet("units",emptySet()).orEmpty().toSet()
        fun total(id:String)=p.getInt("pages"+id,1)
        fun read(id:String)=p.getInt("read"+id,0)
        fun pct(id:String)=100*read(id)/total(id)
        modal("درس‌ها و پیشرفت فصل‌ها"){v,_->
            v.addView(field("پایه تحصیلی",p.getString("grade","").orEmpty()){p.edit().putString("grade",it).apply()})
            v.addView(field("رشته",p.getString("major","").orEmpty()){p.edit().putString("major",it).apply()})
            v.addView(button("＋ افزودن فصل",mint){
                modal("فصل جدید"){col,_->
                    var course="";var chapter=""
                    col.addView(field("نام درس",""){course=it.trim()})
                    col.addView(field("فصل یا مبحث",""){chapter=it.trim()})
                    col.addView(button("تعداد صفحه و ثبت",lilac){
                        if(course.isBlank()||chapter.isBlank())note("هر دو قسمت را بنویس")
                        else digits("تعداد صفحات",1,9999){
                            val id=java.util.UUID.randomUUID().toString()
                            p.edit().putStringSet("units",ids+id).putInt("pages"+id,it.toInt())
                                .putString("course"+id,course).putString("chapter"+id,chapter).apply()
                            courseBook()
                        }
                    })
                }
            })
            val completed=ids.count{pct(it)==100}
            v.addView(label("تکمیل "+completed+" فصل از "+ids.size+" • مانده "+ids.sumOf{total(it)-read(it)}+" صفحه",15,mint))
            ids.groupBy{p.getString("course"+it,"").orEmpty()}.toSortedMap().forEach{(course,units)->
                val progress=units.sumOf{read(it)}*100/units.sumOf{total(it)}
                v.addView(label(course+"  •  "+progress+"٪ خوانده شده",18,lilac))
                units.sortedBy{pct(it)}.forEach{id->
                    val c=card()
                    val level=p.getInt("master"+id,0)
                    c.addView(label(p.getString("chapter"+id,"").orEmpty()+"  •  "+pct(id)+"٪",16))
                    val bar=ProgressBar(this, null,android.R.attr.progressBarStyleHorizontal).apply{
                        max=100;progressTintList=ColorStateList.valueOf(mint)
                        setProgress(pct(id),motion)
                    }
                    c.addView(bar)
                    c.addView(button("خوانده‌شده  "+read(id)+" از "+total(id)+" صفحه",night){
                        digits("تا کدام صفحه خواندی؟",0,total(id)){n->
                            p.edit().putInt("read"+id,n.toInt()).apply();courseBook()
                        }
                    })
                    c.addView(button("تسلط خودم  "+level+" از ۵",night){digits("میزان تسلط",0,5){p.edit().putInt("master"+id,it.toInt()).apply();courseBook()}})
                    c.addView(field("نکته یا فرمول مهم",p.getString("tip"+id,"").orEmpty()){p.edit().putString("tip"+id,it).apply()})
                    if(read(id)>0 && level<3)c.addView(label("پیشنهاد مرور • تسلط کمتر از سه",13,lilac))
                    c.addView(button("حذف فصل"){confirm("حذف این فصل؟","نکته و پیشرفت فصل پاک می‌شوند.","حذف"){
                        val ed=p.edit().putStringSet("units",ids-id)
                        listOf("pages","course","chapter","tip","read","master").forEach{ed.remove(it+id)}
                        ed.apply();courseBook()
                    }})
                    v.addView(c)
                }
            }
        }
    }
    private fun quiz(ids:List<String>,seconds:Int,reverse:Boolean=false){
        if(ids.isEmpty()){note("اول یک کارت بساز");return}
        val p=exams.prefs
        val deck=ids.shuffled()
        val limit=seconds*1000L
        val start=SystemClock.elapsedRealtime()
        var i=0;var correct=0;var certain=0;var wrongSure=0
        modal("آزمون خودسنجی"){v,d->
            val info=label("",16,mint);v.addView(info)
            val slot=box();v.addView(slot)
            var done=false
            fun end(){
                if(done)return
                done=true
                val elapsed=(SystemClock.elapsedRealtime()-start).coerceIn(0L,limit)
                slot.removeAllViews()
                info.text="صحیح "+correct+"  •  غلط "+(i-correct)+"  •  سفید "+(deck.size-i)
                val result="امتیاز "+(100*correct/deck.size)+"٪  •  "+(if(i>0)"میانگین "+elapsed/1000/i+" ثانیه" else "بدون پاسخ")
                slot.addView(label(result,16,lilac))
                slot.addView(label("از "+certain+" پاسخ مطمئن، "+wrongSure+" پاسخ اشتباه بود."))
                val summary=date(System.currentTimeMillis())+"  •  "+result
                p.edit().putInt("answered",p.getInt("answered",0)+i)
                    .putInt("quizRight",p.getInt("quizRight",0)+correct)
                    .putString("scores",(listOf(summary)+p.getString("scores","").orEmpty().lines()).take(10).joinToString("\n")).apply()
                slot.addView(button("برگشت به دفتر",mint){cards()})
            }
            fun draw(){
                if(i==deck.size || SystemClock.elapsedRealtime()-start>=limit){end();return}
                val id=deck[i]
                val flip=reverse && kotlin.random.Random.nextBoolean()
                slot.removeAllViews()
                slot.addView(label("سؤال "+(i+1)+" از "+deck.size,14,lilac))
                slot.addView(label(p.getString((if(flip)"a" else "q")+id,"").orEmpty(),18))
                val buttons=box(true)
                fun reveal(sure:Boolean){
                    buttons.removeAllViews()
                    slot.addView(label(p.getString((if(flip)"q" else "a")+id,"").orEmpty(),16,mint))
                    fun answer(ok:Boolean){
                        if(done || SystemClock.elapsedRealtime()-start>=limit){end();return}
                        if(sure){certain++;if(!ok)wrongSure++}
                        if(ok)correct++ else p.edit().putInt("errors"+id,p.getInt("errors"+id,0)+1)
                            .putLong("mistake"+id,System.currentTimeMillis()).putLong("due"+id,0).apply()
                        i++;draw()
                    }
                    slot.addView(button("درست بود",mint){answer(true)})
                    slot.addView(button("اشتباه بود • ثبت برای مرور",night){answer(false)})
                }
                buttons.part(button("مطمئنم",night){reveal(true)})
                buttons.part(button("شک دارم",night){reveal(false)})
                slot.addView(buttons)
                if(motion){slot.alpha=.15f;slot.translationY=dp(12).toFloat();slot.animate().alpha(1f).translationY(0f).setDuration(220).start()}
            }
            draw()
            info.post(object:Runnable{
                override fun run(){
                    if(done || !info.isAttachedToWindow)return
                    val remaining=limit-(SystemClock.elapsedRealtime()-start)
                    if(remaining<=0){end();return}
                    info.text="زمان باقی‌مانده  "+time(remaining)
                    info.postDelayed(this,250L)
                }
            })
        }
    }
    private fun cards(){
        modal("مرور فاصله‌دار"){v,_->
            val prefs=exams.prefs
            val keys=prefs.getStringSet("cards",emptySet()).orEmpty().toSet()
            val now=System.currentTimeMillis()
            val due=keys.filter{prefs.getLong("due"+it,0)<=now}
            v.addView(label("مرور امروز "+due.size+"  •  کل کارت‌ها "+keys.size,16,mint))
            v.addView(button("＋ سؤال یا اشتباه جدید",lilac){
                modal("کارت جدید"){col,_->
                    var q="";var a=""
                    col.addView(field("درس و سؤال",""){q=it})
                    col.addView(field("پاسخ یا نکته",""){a=it})
                    col.addView(button("ذخیره",mint){
                        if(q.isBlank() || a.isBlank())note("هر دو قسمت را بنویس")
                        else{
                            val id=java.util.UUID.randomUUID().toString()
                            prefs.edit().putString("q"+id,q).putString("a"+id,a).putStringSet("cards",keys+id).apply()
                            cards()
                        }
                    })
                }
            })
            if(keys.isNotEmpty()){
                v.addView(button("آزمون زمان‌دار",mint){digits("دقیقه برای کل آزمون",1,180){quiz(keys.toList(),it.toInt()*60)}})
                v.addView(button("مرور سه کارت • ۹۰ ثانیه",night){quiz(keys.shuffled().take(3),90)})
                v.addView(button("پرسش دوطرفه • ۵ دقیقه",night){quiz(keys.toList(),300,true)})
                val errors=keys.filter{prefs.getInt("errors"+it,0)>0}.sortedByDescending{prefs.getInt("errors"+it,0)}
                if(errors.isNotEmpty())v.addView(button("تمرین اشتباهات پرتکرار",night){quiz(errors.take(5),300)})
                val yesterday=java.util.Calendar.getInstance().apply{set(11,0);set(12,0);set(13,0);set(14,0)}
                val today=yesterday.timeInMillis
                yesterday.add(5,-1)
                val previous=errors.filter{prefs.getLong("mistake"+it,0) in yesterday.timeInMillis until today}
                if(previous.isNotEmpty())v.addView(button("فقط اشتباهات دیروز",night){quiz(previous,300)})
            }
            val answered=prefs.getInt("answered",0)
            if(answered>0){
                val right=prefs.getInt("quizRight",0)
                v.addView(label("کل پاسخ‌ها "+answered+"  •  درست "+right+"  •  غلط "+(answered-right),14,mint))
                v.addView(label(prefs.getString("scores","").orEmpty(),13,soft))
            }
            keys.sortedBy{prefs.getLong("due"+it,0)}.forEach{id->
                val c=card()
                val next=prefs.getLong("due"+id,0)
                c.addView(label(prefs.getString("q"+id,"").orEmpty(),16))
                if(next>now)c.addView(label("مرور بعدی "+date(next),13,soft))
                c.addView(button("پاسخ و ارزیابی",night){
                    modal("پاسخ"){col,_->
                        col.addView(label(prefs.getString("a"+id,"").orEmpty()))
                        fun grade(ok:Boolean){
                            val step=if(ok)prefs.getInt("step"+id,0).coerceIn(0,3) else 0
                            val days=listOf(1,3,7,30)[step]
                            val key=if(ok)"correct" else "wrong"
                            prefs.edit().putLong("due"+id,System.currentTimeMillis()+days*86400000L)
                                .putInt("step"+id,if(ok)step+1 else 0).putInt(key,prefs.getInt(key,0)+1).apply()
                            cards()
                        }
                        if(next<=now){
                            col.addView(button("بلد بودم",mint){grade(true)})
                            col.addView(button("مرور دوباره فردا",night){grade(false)})
                        }
                        col.addView(button("حذف کارت",night){
                            confirm("حذف کارت؟","سؤال و پاسخ پاک می‌شوند.","حذف"){
                                prefs.edit().putStringSet("cards",keys-id).remove("q"+id).remove("a"+id).remove("due"+id).remove("step"+id).apply();cards()
                            }
                        })
                        col.addView(button("بازگشت"){cards()})
                    }
                })
                v.addView(c)
            }
        }
    }
    private fun connectionText()=when{
        enabled()->"● دسترس‌پذیری متصل"
        SessionMonitor.configured(this)->"مجوز روشن است اما سرویس وصل نیست"
        else->"دسترس‌پذیری خاموش است"
    }
    private fun welcome(){
        val p=Signals.prefs(this)
        if(p.getBoolean("daily",false)&&p.getString("introDay","")==s.day())return
        p.edit().putString("introDay",s.day()).apply()
        val left=s.left()
        val upcoming=exams.all().firstOrNull{it.at>System.currentTimeMillis()}
        val title=when{left>0->"ادامه تمرکز";upcoming!=null->"آزمون بعدی نزدیک است";else->"وقت یک قدم تازه است"}
        val text=when{left>0->time(left);upcoming!=null->"تا آزمون  "+time(upcoming.at-System.currentTimeMillis());else->"مطالعه امروز  "+s.num("done"+s.day())/60000+" دقیقه"}
        MotionNotice.play(this,"study",title,text,true)
    }
    private fun effects(){
        val prefs=Signals.prefs(this)
        val nm=getSystemService(NotificationManager::class.java)!!
        modal("اعلان و کپسول شناور"){v,d->
            val allowed=Settings.canDrawOverlays(this)
            fun channels(id:String?){
                val i=Intent(if(id==null)Settings.ACTION_APP_NOTIFICATION_SETTINGS else Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                i.putExtra(Settings.EXTRA_APP_PACKAGE,packageName)
                if(id!=null)i.putExtra(Settings.EXTRA_CHANNEL_ID,id)
                runCatching{startActivity(i)}.onFailure{note("از اطلاعات برنامه وارد اعلان‌ها شو")}
            }
            v.addView(button(if(nm.areNotificationsEnabled())"تنظیمات اعلان اندروید" else "اجازه اعلان‌ها",mint){
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !exams.prefs.getBoolean("asked",false)){
                    exams.prefs.edit().putBoolean("asked",true).apply()
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),41)
                }else channels(null)
            })
            v.addView(label("هنگام خود امتحان، پیام‌های انگیزشی ساکت‌اند. تمرین یک دقیقه‌ای برای آزمایش مجاز است. برای بنر شیائومی، اعلان شناور را در تنظیمات گوشی فعال کن.",13,soft))
            fun switch(key:String,title:String,default:Boolean){
                val enabled=prefs.getBoolean(key,default)
                v.addView(button(title+(if(enabled)"   ✓" else "   خاموش"),if(enabled)panel else night){
                    prefs.edit().putBoolean(key,!enabled).apply()
                    Capsule.hide()
                    SessionMonitor.refresh(this)
                    effects()
                })
            }
            v.addView(label("کپسول زیر نوار وضعیت",17,mint))
            v.addView(label("نمایش اختیاری روی برنامه‌های دیگر، بدون دریافت لمس. شمارش معکوس به پیگیری زنده نیاز دارد.",13,soft))
            v.addView(button(if(allowed)"مجوز شناور داده شده • تنظیمات" else "اجازه نمایش روی برنامه‌ها",night){
                d.dismiss()
                runCatching{startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+packageName)))}.onFailure{note("مجوز را در تنظیمات گوشی بررسی کن")}
            })
            switch("events","بنرهای متحرک رویدادها",true)
            switch("flip","پیام چرخشی در اعلان بازشده",true)
            switch("daily","خوشامد فقط بار اول هر روز",false)
            switch("expire","پاکسازی سابقه پس از ۲۴ ساعت بی‌فعالیتی",true)
            val sides=listOf("وسط","چپ","راست")
            v.addView(button("جای تایمر • "+sides[prefs.getInt("side",0)],night){
                prefs.edit().putInt("side",(prefs.getInt("side",0)+1)%3).apply()
                Capsule.hide();SessionMonitor.refresh(this);effects()
            })
            fun tune(key:String,title:String,start:Int,low:Int,high:Int){
                v.addView(button(title+" • "+prefs.getInt(key,start),night){digits(title,low,high){
                    prefs.edit().putInt(key,it.toInt()).apply();Capsule.hide();SessionMonitor.refresh(this);effects()
                }})
            }
            tune("seconds","مدت بنر به ثانیه",3,1,8)
            tune("landscape","فاصله در حالت افقی",14,0,180)
            tune("opacity","کدری تایمر به درصد",76,25,76)
            switch("live","تایمر شناور جلسه",false)
            switch("flash","انیمیشن ورود ممنوع",true)
            switch("violet","تم بنفش تایمر",false)
            v.addView(button("فاصله از بالا • "+prefs.getInt("offset",14),night){
                digits("فاصله از بالا",0,250){prefs.edit().putInt("offset",it.toInt()).apply();Capsule.hide();SessionMonitor.refresh(this);effects()}
            })
            v.addView(button("پیش‌نمایش ورود ممنوع",lilac){
                d.dismiss()
                MotionNotice.play(this,"block","برگردیم به درس","فقط یک تمرین دیگر",true)
            })
            v.addView(label("رویدادها • تغییر و بررسی مسیر ارسال",16,mint))
            Signals.channels.forEach{(key,title)->
                switch(key,title,true)
                val id="fx_"+key
                val importance=nm.getNotificationChannel(id)?.importance?:0
                val row=box(true)
                row.part(button(when{importance==0->"مسدود در گوشی";importance<4->"اهمیت پایین";else->"تنظیم صدا و بنر"},night){channels(id)})
                row.part(button("آزمایش",night){note(if(Signals.send(this,key,title,"نمونه اعلان این دسته",true))"ارسال به اندروید" else "مسیر اعلان خاموش است")})
                v.addView(row)
            }
            v.addView(label("آخرین رویدادها • ارسال به معنی دیده‌شدن نیست",15,mint))
            v.addView(label(Signals.history(this).joinToString("\n").ifBlank{"هنوز رویدادی ثبت نشده"},13,soft))
            v.addView(button("پاک کردن تاریخچه",night){prefs.edit().remove("log").apply();effects()})
        }
    }
    private fun diagnostics(){
        modal("بررسی پیش از شروع"){v,_->
            val power=getSystemService(PowerManager::class.java)!!
            val ready=power.isIgnoringBatteryOptimizations(packageName)
            val monitor=SessionMonitor.prefs(this)
            val on=monitor.getBoolean("monitor",true)
            val status=label("",15,mint)
            v.addView(status)
            status.post(object:Runnable{
                override fun run(){
                    if(!status.isAttachedToWindow)return
                    val state=when{
                        SessionMonitor.running()->"پیگیری جلسه روشن"
                        !on->"پیگیری خاموش"
                        SessionMonitor.remaining(this@MainActivity)<=0L->"در انتظار جلسه یا بازه امتحان"
                        else->"پیگیری متوقف • تلاش دوباره را بزن"
                    }
                    status.text=connectionText()+"\n"+state
                    status.postDelayed(this,1500)
                }
            })
            v.addView(label("پیگیری با اعلان زنده فقط هنگام جلسه یا امتحان فعال است. خاموش کردن آن، خود جلسه را لغو نمی‌کند.",13,soft))
            v.addView(button(if(on)"خاموش کردن پیگیری زنده" else "روشن کردن پیگیری زنده",night){
                monitor.edit().putBoolean("monitor",!on).apply()
                SessionMonitor.refresh(this);diagnostics()
            })
            v.addView(button("بررسی دوباره و ادامه جلسه",mint){
                SessionMonitor.refresh(this);FocusAccessibilityService.recheck?.invoke()
                if(!enabled())permissions() else diagnostics()
            })
            v.addView(button("تنظیمات دسترس‌پذیری",night){permissions()})
            v.addView(label("اگر مجوز روشن است ولی وصل نمی‌شود، سرویس نسخه ۷٫۶ را در تنظیمات یک بار خاموش و روشن کن.",13,soft))
            val events=listOf("connected" to "آخرین اتصال","lost" to "آخرین قطع مشاهده‌شده","removed" to "آخرین حذف از برنامه‌های اخیر","failed" to "آخرین خطای پیگیری")
            events.forEach{(key,name)->val stamp=monitor.getLong(key,0);if(stamp>0)v.addView(label(name+" • "+date(stamp),13,soft))}
            v.addView(button("تنظیم اعلان زنده",night){
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !exams.prefs.getBoolean("asked",false)){
                    exams.prefs.edit().putBoolean("asked",true).apply()
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),41)
                }else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
            })
            v.addView(label(if(exams.ready())"✓ اعلان مجاز" else "× اعلان غیرفعال"))
            v.addView(label(if(ready)"معاف از بهینه‌سازی باتری" else "احتمال تأخیر در پس‌زمینه"))
            v.addView(label("شیائومی و پوکو • در برنامه امنیت ← تنظیمات ← افزایش سرعت ← قفل برنامه‌ها، نسخه ۷٫۶ را انتخاب کن. شروع خودکار پس‌زمینه را در تنظیمات برنامه‌ها بررسی کن و در صورت نیاز باتری را روی بدون محدودیت بگذار.",14,soft))
            v.addView(button("اطلاعات برنامه و مجوزها",night){
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+packageName)))
            })
            v.addView(button("بازسازی یادآورها",mint){exams.sync(false);note("زمان‌های آینده بازسازی شدند")})
            v.addView(button("تمرین واقعی یک دقیقه‌ای",night){
                if(!enabled() || selected.isEmpty() || s.left()>0 || exams.all().any{it.live(System.currentTimeMillis())})note("سرویس و انتخاب‌ها را بررسی کن و منتظر پایان جلسه بمان")
                else confirm("تمرین محدودیت","این برنامه‌ها برای یک دقیقه محدود می‌شوند.\n"+selected.joinToString("، "){apps[it]?:it},"شروع"){
                    val now=System.currentTimeMillis()
                    exams.save(exams.records()+Exam("test"+now,"تمرین",now,1,0,0,selected.toSet()))
                    show(0)
                }
            })
            v.addView(button("بازگشت"){examHub()})
        }
    }
    private fun allowsPrivacyReset()=exams.all().none{it.live(System.currentTimeMillis())}
    private fun examHub(){
        modal("محافظ امتحان"){v,d->
            val now=System.currentTimeMillis()
            v.addView(label(if(enabled())"● سرویس متصل است" else "سرویس قطع است • محدودیت اجرا نمی‌شود",15,mint))
            if(!enabled())v.addView(button("فعال کردن دسترس‌پذیری",night){permissions()})
            v.addView(button(if(exams.ready())"ارسال اعلان آزمایشی" else "اعلان خاموش است • فعال‌سازی",night){
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !exams.prefs.getBoolean("asked",false)){
                    exams.prefs.edit().putBoolean("asked",true).apply()
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),41)
                }
                else if(!exams.ready()) startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
                else note(if(exams.alert("آزمایش یادآور امتحان"))"دریافت اعلان را بررسی کن" else "ارسال ناموفق")
            })
            v.addView(label("برنامه‌های انتخاب‌شده در «قفل‌ها» هنگام ثبت ذخیره می‌شوند. هشدارها ممکن است در حالت صرفه‌جویی باتری دیر برسند.",13,soft))
            v.addView(button("آزمون یک دقیقه‌ای و بررسی باتری",night){diagnostics()})
            v.addView(button("＋  ثبت امتحان",mint){editExam()})
            if(allowsPrivacyReset())v.addView(button("پاک کردن داده‌های بخش امتحانات",night){
                confirm("پاک کردن همه داده‌های امتحان؟","امتحان‌ها، کارت‌ها، آدرس‌ها، ارزیابی مربی و تنظیمات باغ پاک می‌شوند. فایل‌های PDF و آمار جلسات عادی حفظ می‌شوند.","حذف همه"){
                    if(allowsPrivacyReset()){
                        exams.prefs.edit().clear().apply()
                        exams.save(emptyList())
                        show(0)
                    }
                }
            })
            v.addView(button("درس‌ها و پیشرفت فصل‌ها",night){courseBook()})
            v.addView(button("مربی آفلاین",night){coach()})
            v.addView(button("مرور اشتباهات",night){cards()})
            v.addView(button("برنامه جبرانی • از همین لحظه",lilac){plan()})
            v.addView(button("انتخاب برنامه‌ها • "+selected.size,night){show(1)})
            v.addView(button("باز کردن کتابخانه جزوه‌ها",night){show(2)})
            val privacy=exams.prefs.getBoolean("privateAlerts",false)
            v.addView(button(if(privacy)"نام درس در اعلان‌ها پنهان است" else "پنهان کردن نام درس در اعلان‌ها",night){
                exams.prefs.edit().putBoolean("privateAlerts",!privacy).apply();examHub()
            })
            val all=exams.records()
            all.forEach{e->
                val live=e.live(now)
                val c=card()
                if(e.paused){
                    c.addView(label(e.name+" • به تعویق افتاده",17,lilac))
                    c.addView(button("ثبت زمان جدید",night){editExam(e)})
                    c.addView(button("حذف",night){confirm("حذف آزمون؟",e.name,"حذف"){exams.remove(e);examHub()}})
                    v.addView(c)
                    return@forEach
                }
                c.addView(label(e.name+"  •  "+when{live->"بازه فعال";now>=e.end->"تمام شده";else->"پیش رو"},17,mint))
                c.addView(label(date(e.at)+"  •  "+e.duration+" دقیقه"))
                if(now<e.at){
                    val left=e.at-now
                    val missing=ExamDay.missing(exams.prefs,e.id).size
                    c.addView(label("تا آزمون "+time(left)+" • "+missing+" مورد چک‌لیست مانده",14,soft))
                }
                c.addView(label("محدودیت از "+date(e.from)+" تا "+date(e.end),13,soft))
                c.addView(label(e.apps.joinToString("، "){apps[it]?:it},13))
                c.addView(label("تلاش ورود  "+exams.prefs.getInt("hits_"+e.id,0),13,soft))
                c.addView(button("چک‌لیست و محل آزمون",night){prep(e)})
                if(live && now<e.at)c.addView(button("مجوز کوتاه درسی",mint){studyExam(e)})
                if(now<e.end && !e.id.startsWith("test"))c.addView(button("تعویق تا اعلام تاریخ جدید",night){
                    confirm("تعویق "+e.name+"؟","هشدار و قفل همین آزمون متوقف می‌شود. درس و چک‌لیست محفوظ می‌مانند.","تعویق"){
                        exams.closePass()
                        exams.save(exams.records().map{if(it.id==e.id)it.copy(paused=true) else it})
                        examHub()
                    }
                })
                if(now<e.from)c.addView(button("ویرایش زمان و درس",night){editExam(e)})
                c.addView(button(if(live)"خروج ضروری از این محدودیت" else "حذف امتحان",night){
                    confirm("حذف "+e.name+"؟","هشدارها و محدودیت همین امتحان حذف می‌شوند. جلسه‌های دیگر ادامه دارند.","تأیید حذف"){
                        exams.remove(e);examHub()
                    }
                })
                v.addView(c)
            }
        }
    }
    private fun editExam(old:Exam?=null){
        val whenAt=java.util.Calendar.getInstance().apply{
            if(old==null || old.paused){add(5,1);set(11,9);set(12,0);set(13,0);set(14,0)}else timeInMillis=old.at
        }
        var name=old?.name?:""
        var duration=old?.duration?:90
        var hours=old?.before?:12
        var trip=old?.trip?:45
        val alerts=(old?.alerts?:setOf(1440,120,30)).toMutableSet()
        var chosen=old?.apps?.takeIf{it.isNotEmpty()}?:selected.toSet()
        fun form(){
            modal("زمان امتحان • شمسی"){v,d->
                if(old!=null)v.addView(button("جایگزینی فهرست قبلی با انتخاب فعلی قفل‌ها",night){chosen=selected.toSet();note("در بازبینی بررسی کن")})
                v.addView(field("نام درس",name){name=it.take(60)})
                val read=label(date(whenAt.timeInMillis),21,mint)
                v.addView(read)
                val line=box(true)
                for(n in listOf(-7,-1,1,7))line.part(button((if(n>0)"+" else "")+n+" روز",night){whenAt.add(5,n);read.text=date(whenAt.timeInMillis)})
                v.addView(line)
                fun number(title:String,current:Int,min:Int,max:Int,change:(Int)->Unit){
                    v.addView(button(title+"   •   "+current,night){digits(title,min,max){change(it.toInt());form()}})
                }
                number("ساعت",whenAt.get(11),0,23){whenAt.set(11,it)}
                number("دقیقه",whenAt.get(12),0,59){whenAt.set(12,it)}
                number("مدت امتحان به دقیقه",duration,1,720){duration=it}
                number("چند ساعت قبل محدود شود؟",hours,1,168){hours=it}
                number("زمان مسیر به دقیقه",trip,0,300){trip=it}
                v.addView(label("یادآورها به دقیقه پیش از آزمون • برای حذف لمس کن. زمان حرکت و شروع قفل جداست.",13,soft))
                alerts.sortedDescending().forEach{m->
                    v.addView(button("حذف یادآور "+m+" دقیقه قبل",night){alerts.remove(m);form()})
                }
                if(alerts.size<8)v.addView(button("＋ یادآور دلخواه",night){digits("چند دقیقه قبل از امتحان؟",1,10080){alerts.add(it.toInt());form()}})
                v.addView(button("بازبینی و ثبت",mint){
                    val e=Exam(old?.id?:java.util.UUID.randomUUID().toString(),name.trim(),whenAt.timeInMillis,duration,hours,trip,chosen,alerts.toSet())
                    val now=System.currentTimeMillis()
                    when{
                        name.isBlank()->note("نام درس را بنویس")
                        e.at<=now->note("زمان آینده را انتخاب کن")
                        chosen.isEmpty()->note("اول از قفل‌ها برنامه انتخاب کن")
                        old!=null && !old.paused && now>=old.from->note("زمان ویرایش تمام شده")
                        else->confirm("ثبت "+e.name+"؟","آزمون "+date(e.at)+"\nمحدودیت از "+date(e.from)+" تا "+date(e.end)+"\n"+chosen.joinToString("، "){apps[it]?:it}+"\nمجوز عادی جلسه این محدودیت را لغو نمی‌کند. برنامه‌های ضروری را بررسی کن."+if(enabled())"" else "\nهشدار • سرویس خاموش است","ثبت"){
                            exams.prefs.edit().remove(e.id+"arrived").apply()
                            exams.save(exams.records().filterNot{it.id==e.id}+e)
                            examHub()
                        }
                    }
                })
            }
        }
        form()
    }
    private fun home() {
        val examCard=button("محافظ امتحان",lilac){examHub()}
        put(examCard)
        put(button("شبکه‌های اجتماعی   •   ریلز و شورتس",mint){socialHub()})
        val health=button("وضعیت پس‌زمینه",panel){diagnostics()}
        put(health)
        val lastDoc=s.str("lastDoc")
        if(lastDoc.isNotEmpty() && java.io.File(filesDir,lastDoc).isFile)put(button("ادامه آخرین جزوه",mint){
            startActivity(Intent(this,Reader::class.java).putExtra("doc",lastDoc))
        })
        put(button(if(exams.ready())"اعلان‌ها و کپسول شناور" else "فعال‌سازی اعلان‌ها و کپسول",panel){effects()})
        if(s.opt("shortcuts")==1){
            val quick=box(true)
            quick.part(button("مرور",panel){cards()})
            quick.part(button("برنامه",panel){plan()})
            quick.part(button("جزوه",panel){show(2)})
            put(quick)
        }
        var previousSecond=-1L
        val dial=Orbit(this,mint,lilac,motion)
        val clock=label("",29).apply { gravity=Gravity.CENTER;typeface=Typeface.MONOSPACE; textDirection=View.TEXT_DIRECTION_LTR }
        val hero=card().also { put(it) }
        hero.background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(37,47,78),panel)).apply {cornerRadius=dp(26).toFloat()}
        hero.addView(label(if(active) s.str("goal").ifBlank{"مطالعه"} else "برای چه مدت تمرکز می‌کنی؟",18).apply {gravity=Gravity.CENTER})
        val face=FrameLayout(this)
        face.addView(dial,-1,-1)
        face.addView(clock,FrameLayout.LayoutParams(-1,-2,Gravity.CENTER))
        face.addView(label(if(active)"زمان باقی‌مانده" else "مدت جلسه",13,soft).apply {gravity=Gravity.CENTER},
            FrameLayout.LayoutParams(-1,-2,Gravity.CENTER).apply {topMargin=dp(37)})
        hero.addView(face,-1,dp(248))
        val phase=label("",14,mint).apply {gravity=Gravity.CENTER}
        hero.addView(phase)
        val permission=button("راهنمای دسترسی و رفع گزینهٔ خاکستری",lilac){permissions()}
        put(permission)
        val detail=label("",14,soft)
        if(active) {
            put(button("دسترسی درسی به یک برنامه",mint){show(2)})
            put(detail)
            put(button("مشاهدهٔ برنامه‌های قفل‌شده"){ show(1) })
            put(label("تماس و تنظیمات دستگاه آزاد می‌مانند. استراحت، برنامه‌های مسدود را باز نمی‌کند.",14,soft))
            exitOptions()
        } else {
            val row=box(true)
            listOf(25,50,90).forEach { n->row.part(button("$n دقیقه",if(length==n) mint else night){length=n;show(0)}) }
            row.part(button("دلخواه",night){
                digits("مدت جلسه به دقیقه",1,10080){length=it.toInt();show(0)}
            })
            hero.addView(row)
            put(field("هدف امروز، مثلاً مرور فصل دوم",goal){goal=it})
            put(button("انتخاب برنامه‌ها   •   ${selected.size} مورد"){show(1)})
            if(s.opt("closed")==0){
            put(label("مدت هر دسترسی درسی",15,soft))
            val options=box(true)
            listOf(2,5,10,15).forEach { n->options.part(button("$n دقیقه",if(limit==n) lilac else panel){limit=n;show(0)}) }
            put(options) } else put(label("دسترسی موقت خاموش است",14,lilac))
            put(button("شروع تمرکز",mint){
                when {
                    !enabled()->permission.performClick()
                    selected.isEmpty()->show(1)
                    else->confirm("شروع جلسهٔ سخت‌گیرانه؟","$length دقیقه با ${selected.size} برنامهٔ بسته. روش خروج: ${modeName()}. برنامه‌های ضروری را بررسی کن. برای آزمون اول می‌توانی یک دقیقه انتخاب کنی.","شروع"){
                        if(enabled()){s.start(length,goal.trim(),selected,limit);show(0)}
                    }
                }
            })
            if(s.opt("closed")==0)put(label("هر ۶۰ دقیقه دو نوبت مشترک برای همهٔ منابع، با ۱۰ دقیقه فاصله پس از هر نوبت. زمان از لحظهٔ تأیید حساب می‌شود.",13,soft))
        }
        refresh={
            val current=System.currentTimeMillis()
            if(current/1000!=previousSecond){
                previousSecond=current/1000
                val statusLine=connectionText()+"  •  "+if(SessionMonitor.running())"پیگیری روشن" else "بررسی پس‌زمینه"
                if(health.text!=statusLine)health.text=statusLine
                val e=exams.all().firstOrNull{it.end>current}
                examCard.text=if(e==null)"محافظ امتحان    ＋    ثبت آزمون" else e.name+"  •  "+(if(current>=e.at)"در حال برگزاری" else time(e.at-current))+"\n"+(if(!enabled())"سرویس خاموش" else if(e.live(current))"محدودیت فعال" else "شروع محدودیت "+date(e.from))+(if(exams.ready())"" else " • اعلان خاموش")
            }
            val left=if(active)s.left() else length*60000L
            clock.text=time(left)
            dial.progress=if(active)(left.toFloat()/s.num("length").coerceAtLeast(1)).coerceIn(0f,1f) else 1f
            if(!motion)dial.invalidate()
            val work=s.opt("work");val rest=s.opt("rest",5)
            val elapsed=(s.num("length")-left).coerceAtLeast(0)
            phase.text=if(work==0)modeName()+"   /   تمرکز پیوسته" else if(!active)"$work دقیقه مطالعه  +  $rest دقیقه استراحت" else {
                val pause=Plan.pause(elapsed,work,rest)
                val cycle=(work+rest)*60000L
                val next=(if(pause)cycle else work*60000L)-elapsed%cycle
                (if(pause)"استراحت" else "مطالعه")+"   •   دور ${elapsed/cycle+1}   /   "+time(minOf(next,left))
            }
            permission.visibility=if(enabled()) View.GONE else View.VISIBLE
            detail.text="${s.set("session_blocked").size} برنامهٔ بسته   •   ${s.num("tries")} تلاش مسدودشده\n"+passStatus()
        }
        refresh()
    }
    private fun field(h:String,value:String,changed:(String)->Unit)=EditText(this).apply {
        hint=h;setHintTextColor(soft);setTextColor(Color.WHITE);textSize=15f
        setSingleLine();setText(value);background=shape(panel);setPadding(dp(16),dp(14),dp(16),dp(14))
        addTextChangedListener(object:TextWatcher {
            override fun afterTextChanged(t:Editable?) { changed(t.toString()) }
            override fun beforeTextChanged(t:CharSequence?,a:Int,b:Int,c:Int){}
            override fun onTextChanged(t:CharSequence?,a:Int,b:Int,c:Int){}
        })
    }
    private fun passStatus()=when {
        s.opt("closed")==1 -> "دسترسی موقت خاموش است"
        s.passLeft()>0 -> "دسترسی به ${apps[s.str("pass")]}  •  ${time(s.passLeft())}"
        s.waitTime()>0 -> "تا نوبت بعدی  ${time(s.waitTime())}"
        else -> "دسترسی درسی آماده است  •  $limit دقیقه"
    }
    private fun catalog(study:Boolean) {
        put(label(if(study)"منابع درسی" else "برنامه‌های مزاحم",22))
        if(study) {
            put(button("دایره مثلثاتی تعاملی",lilac){triangle()})
            put(button("لینک‌های درسی شبکه‌های اجتماعی",mint){socialLinks()})
            put(button("درس‌ها و پیشرفت فصل‌ها",mint){courseBook()})
            put(button("صفحات درسی ذخیره‌شده",lilac){links()})
            put(button("فلش‌کارت و دفتر اشتباهات",mint){cards()})
            put(button("یادداشت‌های برای بعد",lilac){later()})
            library()
            if(s.opt("closed")==1){put(label("دسترسی موقت خاموش است"));return}
            put(label("برای دیدن جزوه، هر برنامهٔ بسته را همین‌جا انتخاب کن. در این مدت تمام بخش‌های همان برنامه باز می‌شوند. برنامه‌های آزاد نیاز به سهمیه ندارند.",14,soft))
            if(!active){put(button("ابتدا یک جلسه شروع کن",mint){show(0)});return}
            val counter=label("",16,mint);put(counter)
            val close=button("بستن زودتر دسترسی"){
                s.p.edit().remove("until").remove("pass").apply();show(2)
            }
            put(close)
            refresh={counter.text=passStatus();close.visibility=if(s.passLeft()>0) View.VISIBLE else View.GONE}
            refresh()
        }
        val fixed=s.set("session_blocked")
        val count=label("",14,soft)
        val rows=box()
        var query=""
        var offset=0
        val icons=android.util.LruCache<String,android.graphics.drawable.Drawable>(36)
        fun draw() {
            if(isDestroyed||isFinishing||worker.isShutdown)return
            rows.removeAllViews()
            val keys=if(active) fixed else selected
            fun update() { count.text=" ${keys.size} برنامهٔ انتخاب‌شده"+if(active)"  •  ثابت تا پایان جلسه" else "" }
            update()
            val matches=apps.filter { (pkg,name)->(!active || pkg in fixed) && (name.contains(query,true)||pkg.contains(query,true)) }
                .toList()
            if(offset>=matches.size)offset=0
            matches.drop(offset).take(18).forEach { (pkg,name)->
                    val row=box(true).apply { setPadding(dp(10),dp(7),dp(10),dp(7));background=shape(panel,16) }
                    val icon=ImageView(this)
                    val existing=icons.get(pkg)
                    if(existing!=null)icon.setImageDrawable(existing)
                    else worker.execute{
                        val art=runCatching{packageManager.getApplicationIcon(pkg)}.getOrNull()
                        if(art!=null)handler.post{
                            if(!isDestroyed && row.parent===rows && rows.isAttachedToWindow){
                                icons.put(pkg,art);icon.setImageDrawable(art)
                            }
                        }
                    }
                    row.addView(icon,dp(37),dp(37))
                    row.part(label(name,15).apply {maxLines=2;gravity=Gravity.RIGHT})
                    if(study) row.addView(button("  ورود  ",mint){open(pkg,name)})
                    else {
                        val check=label("",13).apply {gravity=Gravity.CENTER}
                        fun style(){
                            val on=pkg in selected || active
                            check.text=if(on)"✓  بسته" else "آزاد"
                            check.background=shape(if(on)mint else night,14)
                            check.setTextColor(if(on)night else soft)
                        }
                        style();row.addView(check,dp(72),dp(40))
                        if(!active)row.setOnClickListener {
                            if(!selected.remove(pkg))selected.add(pkg)
                            s.p.edit().putStringSet("blocked",selected.toSet()).apply();update();style()
                        }
                    }
                    rows.addView(row,LinearLayout.LayoutParams(-1,-2).apply {bottomMargin=dp(6)})
                }
            if(matches.size>18){
                val nav=box(true)
                if(offset>0)nav.part(button("قبلی",night){offset-=18;draw();viewport?.scrollTo(0,0)})
                nav.part(label((offset/18+1).toString()+" / "+((matches.size+17)/18),13,mint))
                if(offset+18<matches.size)nav.part(button("بعدی",night){offset+=18;draw();viewport?.scrollTo(0,0)})
                rows.addView(nav,0)
            }
            if(rows.childCount==0) rows.addView(label("برنامه‌ای پیدا نشد",15,soft))
        }
        if(!active) {
            put(label("قبل از شروع، پیام‌رسان ضروری، احراز هویت، نقشه و ابزارهای درسی را از فهرست قفل خارج کن.",14,soft))
            val all=box(true)
            all.part(button("انتخاب همه"){selected.addAll(apps.keys);s.p.edit().putStringSet("blocked",selected.toSet()).apply();draw()})
            all.part(button("پاک کردن انتخاب"){selected.clear();s.p.edit().putStringSet("blocked",emptySet<String>()).apply();draw()})
            put(all)
            put(button("معکوس کردن انتخاب‌ها"){val remaining=apps.keys-selected;selected.clear();selected.addAll(remaining);s.p.edit().putStringSet("blocked",selected.toSet()).apply();draw()})
            val group=box(true)
            group.part(button("مرورگرها +"){
                val found=packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW,Uri.parse("https://example.org/")).addCategory(Intent.CATEGORY_BROWSABLE),android.content.pm.PackageManager.MATCH_ALL)
                    .map { it.activityInfo.packageName }.filter {it in apps}
                selected.addAll(found)
                s.p.edit().putStringSet("blocked",selected.toSet()).apply();draw()
                note("${found.size} مرورگر شناسایی شد. کل مرورگر بسته می‌شود.")
            })
            group.part(button("بازی‌ها +"){

                selected.addAll(games)
                s.p.edit().putStringSet("blocked",selected.toSet()).apply();draw()
                note("${games.size} بازی شناسایی شد")
            })
            put(group)
            put(button("ذخیره یا بازیابی فهرست‌ها",lilac){profiles()})
        }
        val search=Runnable{if(rows.isAttachedToWindow)draw()}
        put(field("جست‌وجوی برنامه…",""){query=it.trim();offset=0;handler.removeCallbacks(search);handler.postDelayed(search,220)})
        put(count);put(rows);draw()
    }
    private fun open(pkg:String,name:String) {
        if(!enabled()){note("سرویس تمرکز را فعال کن");show(0);return}
        val launch=packageManager.getLaunchIntentForPackage(pkg) ?: return note("امکان اجرا وجود ندارد")
        if(Social.denied(this,pkg,s.day())){note("قانون شبکه اجتماعی فعال است");return}
        fun go(){runCatching {startActivity(launch)}.onFailure {note("برنامه اجرا نشد")}}
        if(s.str("pass")==pkg && s.passLeft()>0){go();return}
        if(s.waitTime()>0){note(passStatus());return}
        confirm("باز کردن $name","حداکثر $limit دقیقه از زمان جلسه. با خروج از برنامه شمارش متوقف نمی‌شود. در این مدت فقط همین برنامه از فهرست قفل آزاد می‌شود.","استفاده از یک نوبت"){
            if(s.grant(pkg))go() else note("نوبت در دسترس نیست")
        }
    }
    private fun stats(){
        put(label("گزارش تمرکز",22))
        put(button("باغ مطالعه و پاداش‌ها",mint){garden()})
        val data=exams.prefs
        val good=data.getInt("correct",0)
        val bad=data.getInt("wrong",0)
        val info=card()
        val finished=s.num("count")
        val early=s.num("cancelled")
        if(finished+early>0)info.addView(label("تکمیل "+(100*finished/(finished+early))+"٪ • پایان زودهنگام "+early+" جلسه",14,mint))
        if(finished>0)info.addView(label("میانگین زمان خالص هر جلسه کامل "+(s.num("total")/60000/finished)+" دقیقه",14))
        info.addView(label("مرور و امتحانات",17,mint))
        info.addView(label(if(good+bad==0)"هنوز کارتی ارزیابی نشده" else "درست "+good+" • نیاز به مرور "+bad+" • "+(100L*good/(good+bad))+"٪"))
        val allExams=exams.all()
        info.addView(label("ورود محدود شده در امتحانات • "+allExams.sumOf{data.getInt("hits_"+it.id,0)}))
        info.addView(label("نوبت درسی گرفته شده • "+allExams.sumOf{data.getInt("used"+it.id,0)}))
        fun minutes(days:IntRange)=days.sumOf{s.num("done"+s.day(-it))}/60000
        val week=minutes(0..6)
        val delta=week-minutes(7..13)
        info.addView(label("۷ روز اخیر "+week+" دقیقه • تغییر نسبت به ۷ روز قبلی "+(if(delta>0)"+" else "")+delta))
        info.addView(label("۳۰ روز اخیر "+minutes(0..29)+" دقیقه • بر مبنای جلسات ثبت‌شده، بدون سنجش توجه واقعی",13,soft))
        info.addView(button("ذخیره گزارش ۳۰ روزه CSV",night){
            runCatching{startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                addCategory(Intent.CATEGORY_OPENABLE);type="text/csv";putExtra(Intent.EXTRA_TITLE,"FocusLock-30.csv")
            },73)}.onFailure{note("انتخابگر فایل در دسترس نیست")}
        })
        put(info)
        val sum=s.num("total")/60000
        val today=s.num("done"+s.day())/60000
        val target=s.opt("target",120)
        val heat=card().also{put(it)}
        heat.addView(label("۸ هفته اخیر • هر خانه یک روز",16,mint))
        val days=(55 downTo 0).map{s.day(-it)}
        val values56=days.map{s.num("done"+it)/60000}
        val tip=label("امروز سمت چپ ردیف آخر • یک خانه را بزن",13,soft)
        repeat(8){weekIndex->
            val strip=box(true)
            repeat(7){dayIndex->
                val idx=weekIndex*7+dayIndex
                val n=values56[idx]
                val strength=(n.toFloat()/target.coerceAtLeast(1)).coerceIn(0f,1f)
                strip.part(View(this).apply{
                    minimumHeight=dp(22)
                    background=shape(if(n==0L)night else Color.argb((80+175*strength).toInt(),Color.red(mint),Color.green(mint),Color.blue(mint)),6)
                    contentDescription=days[idx]+" • "+n+" دقیقه"
                    setOnClickListener{tip.text=contentDescription}
                    if(motion){alpha=0f;animate().alpha(1f).setStartDelay(idx*9L).setDuration(220).start()}
                })
            }
            heat.addView(strip)
        }
        heat.addView(tip)
        heat.addView(label("بهترین روز  "+values56.maxOrNull()+" دقیقه • روزهای مطالعه "+values56.count{it>0},14))
        val goalCard=card().also { put(it) }
        goalCard.addView(label("امروز   •   $today از $target دقیقه",18,mint))
        val strip=box(true)
        repeat(12){i->strip.part(View(this).apply {minimumHeight=dp(12);background=shape(if(today*12>i*target)mint else night)})}
        goalCard.addView(strip)
        goalCard.addView(label("سطح ${1+sum/300}   /   $sum امتیاز   •   هر دقیقه یک امتیاز",14,soft))
        goalCard.addView(label("${s.num("attempts")} ورود مسدود   •   ${s.num("cancelled")} خروج زودهنگام",14,soft))
        val streak=(0..364).takeWhile {s.num("done"+s.day(-it))>0}.size
        goalCard.addView(label("$streak روز متوالی تا امروز",15,lilac))
        val header=card().also { put(it) }
        header.addView(label("${s.num("count")} جلسهٔ کامل",21,mint))
        header.addView(label("${s.num("passes")} نوبت دسترسی درسی از ابتدا",15,soft))
        put(label("زمان جلسات کامل در هفت روز اخیر",17))
        val values=(-6..0).map {s.num("done"+s.day(it))/60000}
        val peak=values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        values.forEachIndexed { i,v ->
            val row=box(true)
            row.part(label(if(i==6)"امروز" else "${6-i} روز قبل",13,soft))
            val bar=FrameLayout(this).apply {background=shape(panel)}
            bar.addView(View(this).apply {background=shape(if(i==6)mint else lilac)},(dp(112)*v/peak).toInt(),dp(12))
            row.addView(bar,dp(112),dp(12))
            row.part(label("$v دقیقه",13));put(row)
        }
        put(label("زمان بر اساس طول جلسه در روز ثبت پایان آن محاسبه می‌شود و میزان مطالعه واقعی را اندازه نمی‌گیرد.",13,soft))
    }
    private fun profiles(){
        modal("فهرست‌های من"){col,d->
            col.addView(label("هر فهرست را با برنامه‌های انتخاب‌شده ذخیره کن. بازیابی جایگزین انتخاب فعلی می‌شود.",14,soft))
            listOf("درس","امتحان","شب").forEachIndexed {i,title->
                val key="profile"+i
                val items=s.set(key).intersect(apps.keys)
                col.addView(label(title+"   •   "+items.size,16,mint))
                val r=box(true)
                r.part(button("ذخیره",night){
                    confirm("ذخیره در "+title,"فهرست قبلی این بخش جایگزین می‌شود.","ذخیره"){
                        if(s.left()==0L)s.p.edit().putStringSet(key,selected.toSet()).apply()
                        profiles()
                    }
                })
                if(s.p.contains(key))r.part(button("بازیابی",mint){
                    if(s.left()==0L){
                        selected.clear();selected.addAll(items)
                        s.p.edit().putStringSet("blocked",selected.toSet()).apply()
                        d.dismiss();show(1)
                    }
                })
                col.addView(r)
            }
        }
    }
    private fun modeName()=listOf("بدون لغو","با تأخیر","رمز همراه")[s.opt("mode")]
    private fun digest(pin:String,salt:String):String {
        val spec=javax.crypto.spec.PBEKeySpec(pin.toCharArray(),salt.toByteArray(),120000,256)
        val hash=javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        spec.clearPassword()
        return android.util.Base64.encodeToString(hash.encoded,android.util.Base64.NO_WRAP)
    }
    private fun mode(n:Int){
        if(s.left()>0)return
        if(n!=2){save("mode",n);return}
        digits("رمز را همراهت وارد کند",0,0,true){first->
            digits("تکرار رمز همراه",0,0,true){second->
                if(first!=second)note("رمزها یکی نیستند")
                else if(s.left()==0L) {
                    val salt=java.util.UUID.randomUUID().toString()
                    s.p.edit().putString("salt",salt).putString("hash",digest(second,salt)).apply()
                    save("mode",2)
                }
            }
        }
    }
    private fun exitOptions(){
        val origin=s.num("wall")
        when(s.opt("mode")){
            0->put(label("خروج تا پایان زمان بسته است",14,lilac))
            1->{
                val delay=s.opt("delay",15)
                val unlock=s.num("exit")
                put(button(if(unlock==0L)"درخواست خروج با $delay دقیقه تأخیر" else "بررسی زمان خروج"){
                    if(unlock==0L)confirm("درخواست خروج","قفل تا تأیید نهایی برقرار می‌ماند.","ثبت درخواست"){
                        if(s.num("wall")==origin){s.p.edit().putLong("exit",s.now()+delay*60000L).apply();show(0)}
                    } else if(s.now()<unlock)note("تا امکان خروج   "+time(unlock-s.now()))
                    else confirm("پایان زودهنگام","این جلسه امتیاز ندارد.","پایان"){if(s.num("wall")==origin){s.cancel();show(0)}}
                })
                if(unlock>0)put(button("پس گرفتن درخواست",lilac){s.p.edit().remove("exit").apply();show(0)})
            }
            2->put(button("خروج با رمز همراه"){
                if(s.now()<s.num("pinWait"))note("کمی صبر کن   "+time(s.num("pinWait")-s.now()))
                else digits("رمز همراه",0,0,true){pin->
                    if(s.num("wall")==origin && s.left()>0){
                        if(digest(pin,s.str("salt"))==s.str("hash")){s.cancel();show(0)}
                        else {s.p.edit().putLong("pinWait",s.now()+30000).apply();note("رمز نادرست • ۳۰ ثانیه مکث")}
                    }
                }
            })
        }
    }
    private fun save(k:String,value:Int){
        if(s.left()>0 && k !in setOf("tone","black","still","quiet","target"))return
        s.p.edit().putInt(k,value).apply();show(page)
    }
    private fun toggle(k:String,title:String){
        val on=s.opt(k)==1
        put(button(title+"    •    "+if(on)"روشن" else "خاموش",if(on)lilac else panel){save(k,if(on)0 else 1)})
    }
    private var transferring=false
    private fun backupMenu(){
        modal("انتقال داده‌های درسی"){v,_->
            v.addView(label("فصل‌ها، کارت‌ها، سابقه مرور هر کارت، زمان، نشانی، شماره پشتیبانی و نکات امتحان و یادداشت‌های «برای بعد» در فایل رمزگذاری می‌شوند. PDF، رمز همراه، برنامه‌های مسدود، مجوزها، آمار کلی و جلسه فعال منتقل نمی‌شوند.",14))
            v.addView(label("رمز را جداگانه نگه دار. اطلاعات هم‌شناسه در مقصد تغییر نمی‌کنند. امتحان واردشده غیرفعال است تا دوباره زمان و قفل‌هایش را تأیید کنی.",14,soft))
            fun pick(write:Boolean){
                if(transferring){note("انتقال در حال انجام است");return}
                val i=Intent(if(write)Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType(if(write)"application/octet-stream" else "*/*")
                if(write)i.putExtra(Intent.EXTRA_TITLE,"FocusLock-"+s.day()+".flb")
                runCatching{startActivityForResult(i,if(write)75 else 76)}.onFailure{note("انتخابگر فایل در دسترس نیست")}
            }
            v.addView(button("انتخاب محل ذخیره",mint){pick(true)})
            v.addView(button("انتخاب فایل برای بازیابی",night){pick(false)})
        }
    }
    private fun backupPassword(dest:Uri,write:Boolean){
        modal(if(write)"رمز فایل جدید" else "رمز فایل قبلی"){v,d->
            d.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            fun secret(title:String)=field(title,""){}.apply{
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
                v.addView(this)
            }
            val first=secret("رمز • حداقل ۱۰ نویسه")
            val second=if(write)secret("تکرار رمز") else null
            v.addView(button(if(write)"ساخت پشتیبان" else "بررسی فایل",mint){
                if(transferring || first.length()<10 || (second!=null && second.text.toString()!=first.text.toString())){
                    note("طول یا تکرار رمز را بررسی کن")
                }else{
                    val pass=first.text.toString().toCharArray()
                    first.text.clear();second?.text?.clear()
                    d.dismiss();transferring=true
                    note("در حال پردازش…")
                    val snapshot=if(write)StudyBackup.snapshot(this) else null
                    Thread{
                        val result=runCatching{
                            if(snapshot!=null){
                                require(snapshot.getJSONArray("events").length()<=500 && snapshot.getJSONArray("units").length()<=500 && snapshot.getJSONArray("cards").length()<=3000 && snapshot.getJSONArray("later").length()<=3000)
                                val payload=StudyBackup.seal(snapshot.toString().toByteArray(),pass)
                                requireNotNull(contentResolver.openOutputStream(dest,"wt")).use{it.write(payload)}
                                null
                            }else{
                                val bytes=java.io.ByteArrayOutputStream()
                                requireNotNull(contentResolver.openInputStream(dest)).use{stream->
                                    val buf=ByteArray(8192)
                                    while(true){
                                        val size=stream.read(buf)
                                        if(size<0)break
                                        require(bytes.size()+size<=StudyBackup.MAX)
                                        bytes.write(buf,0,size)
                                    }
                                }
                                org.json.JSONObject(String(StudyBackup.open(bytes.toByteArray(),pass),Charsets.UTF_8))
                            }
                        }
                        pass.fill('0')
                        runOnUiThread{
                            transferring=false
                            if(!isFinishing && !isDestroyed){
                                val root=result.getOrNull()
                                if(result.isFailure)note(if(write)"ذخیره نشد. محل فایل و حجم داده را بررسی کن." else "رمز یا فایل معتبر نیست")
                                else if(root==null)note("فایل پشتیبان ذخیره شد")
                                else confirm("افزودن اطلاعات تازه؟","کارت‌ها "+root.optJSONArray("cards")?.length()+"  •  فصل‌ها "+root.optJSONArray("units")?.length()+"  •  آزمون‌ها "+root.optJSONArray("events")?.length(),"افزودن"){
                                    runCatching{StudyBackup.merge(this,root)}.onSuccess{note("تعداد موارد افزوده شده "+it)}.onFailure{note("ساختار فایل قابل بازیابی نیست")}
                                }
                            }
                        }
                    }.start()
                }
            })
        }
    }
    private fun settings(){
        put(label("استودیوی تمرکز",23))
        put(button("پشتیبان و انتقال داده‌های درسی",mint){backupMenu()})
        put(button("اعلان‌ها و کپسول شناور",mint){effects()})
        put(button("دعوت گروهی و انتقال تقویم",lilac){exchange()})
        put(button("استراحت پنج دقیقه‌ای • تنفس و صدا",mint){calm()})
        put(label(if(enabled())"●   سرویس متصل است" else "○   سرویس متصل نیست",15,if(enabled())mint else lilac))
        put(button("مجوزها و رفع مشکل دسترس‌پذیری"){permissions()})
        put(label("نمایش و حرکت",17,mint))
        put(button("اندازه متن   +"+s.opt("textPlus")){digits("افزایش اندازه متن",0,6){save("textPlus",it.toInt())}})
        put(button("گردی دکمه‌ها   "+s.opt("round",16)){digits("شعاع گوشه‌ها",0,32){save("round",it.toInt())}})
        put(button("مدت حرکت   "+s.opt("speed",220)+" میلی‌ثانیه"){digits("زمان انیمیشن",80,600){save("speed",it.toInt())}})
        toggle("shortcuts","دسترسی سریع مطالعه در خانه")
        put(label("رنگ اصلی",16,soft))
        val palette=box(true)
        tones.forEachIndexed { i,c->
            palette.part(button(if(s.opt("tone")==i)"✓" else "",Color.parseColor(c)){save("tone",i)}.apply {setTextColor(night)})
        }
        put(palette)
        toggle("black","پس‌زمینهٔ مشکی")
        toggle("still","کاهش حرکت")
        toggle("quiet","خاموش کردن بازخورد لمسی")
        put(button("هدف روزانه   •   ${s.opt("target",120)} دقیقه"){digits("هدف روزانه به دقیقه",1,1440){save("target",it.toInt())}})
        if(active){put(label("تنظیمات قفل و برنامه‌ریزی تا پایان جلسه ثابت می‌مانند.",15,lilac));return}
        put(label("خروج از جلسه",19))
        val modes=box(true)
        listOf("بدون لغو","با تأخیر","رمز همراه").forEachIndexed {i,t->modes.part(button(t,if(i==s.opt("mode"))mint else panel){mode(i)})}
        put(modes)
        if(s.opt("mode")==1)put(button("تأخیر خروج   •   ${s.opt("delay",15)} دقیقه"){digits("زمان انتظار به دقیقه",1,120){save("delay",it.toInt())}})
        if(s.opt("mode")==2)put(label("برای تغییر رمز قبل از شروع دوباره «رمز همراه» را بزن. اگر رمز فراموش شود، در پایان زمان قفل باز می‌شود.",14,soft))
        toggle("closed","بستن همهٔ نوبت‌های درسی")
        put(label("چرخهٔ مطالعه",19))
        val work=s.opt("work")
        val opts=box(true)
        opts.part(button("پیوسته",if(work==0)mint else panel){save("work",0)})
        opts.part(button("۲۵ + ۵"){if(s.left()==0L){s.p.edit().putInt("rest",5).apply();save("work",25)}})
        opts.part(button("دلخواه"){digits("دقایق مطالعه",1,240){a->digits("دقایق استراحت",1,60){b->
            if(s.left()==0L){s.p.edit().putInt("rest",b.toInt()).apply();save("work",a.toInt())}
        }}})
        put(opts)
        if(work>0)put(label("$work دقیقه مطالعه و ${s.opt("rest",5)} دقیقه استراحت در زمان کل جلسه. محدودیت در استراحت ادامه دارد.",14,soft))
        put(label("تقویم هفتگی",19))
        val days=s.set("days").toMutableSet()
        val week=box(true)
        listOf("ش","ی","د","س","چ","پ","ج").forEachIndexed { i,t->
            val id=if(i==0)"7" else i.toString()
            week.part(button(t,if(id in days)mint else panel){
                if(s.left()==0L){
                    if(!days.remove(id))days.add(id)
                    s.p.edit().putStringSet("days",days.toSet()).putInt("auto",0).apply();show(4)
                }
            })
        }
        put(week)
        val at=s.opt("at",480)
        put(button("ساعت شروع   •   "+String.format(Locale.US,"%02d:%02d",at/60,at%60)){
            digits("ساعت شروع",0,23){h->digits("دقیقه",0,59){m->
                if(s.left()==0L){s.p.edit().putInt("auto",0).apply();save("at",h.toInt()*60+m.toInt())}
            }}
        })
        val armed=s.opt("auto")==1
        put(label(if(armed)"فعال   •   ${s.opt("duration")} دقیقه با ${s.set("scheduledApps").size} برنامه" else "غیرفعال   •   با ثبت، زمان و فهرست فعلی ذخیره می‌شوند.",14,soft))
        put(button(if(armed)"خاموش کردن زمان‌بندی" else "ثبت برنامهٔ هفتگی",mint){
            if(armed)save("auto",0)
            else if(days.isEmpty() || selected.isEmpty() || !enabled() || length>1440-at)
                note("روز، برنامه و دسترسی را بررسی کن. جلسه باید تا نیمه‌شب تمام شود.")
            else confirm("فعال‌سازی هفتگی","$length دقیقه با ${selected.size} برنامه. اگر در بازه باشی ممکن است همین حالا شروع شود.","ثبت"){
                if(s.left()==0L){
                    s.p.edit().putStringSet("scheduledApps",selected.toSet()).putInt("duration",length)
                        .putInt("scheduledLimit",limit).putInt("auto",1).apply()
                    s.schedule();show(0)
                }
            }
        })
        put(label("شروع خودکار به اجرای سرویس وابسته است. پس از خواب گوشی ممکن است با اولین استفاده، فقط برای زمان باقیمانده فعال شود.",13,soft))
    }
    private fun library(){
        put(button("＋   ذخیرهٔ PDF برای مطالعهٔ آفلاین",lilac){
            runCatching {startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {type="application/pdf";addCategory(Intent.CATEGORY_OPENABLE)},72)}
                .onFailure {note("انتخابگر فایل در دسترس نیست")}
        })
        filesDir.listFiles()?.filter {it.extension=="pdf"}?.sortedByDescending {it.lastModified()}?.forEach {file->
            val row=box(true)
            row.part(button(s.str(file.name).ifBlank{"جزوه"}){
                s.p.edit().putString("lastDoc",file.name).apply()
                startActivity(Intent(this,Reader::class.java).putExtra("doc",file.name))
            },3f)
            row.part(button("حذف"){confirm("حذف کپی داخلی؟","اصل فایل باقی می‌ماند.","حذف"){
                file.delete();s.p.edit().remove(file.name).remove("pg"+file.name).apply();show(2)
            }})
            put(row)
        }
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode in 75..76 && resultCode==RESULT_OK){
            data?.data?.let{backupPassword(it,requestCode==75)}
            return
        }
        if(requestCode==74 && resultCode==RESULT_OK){
            val dest=data?.data?:return
            val body=CalendarExport.write(exams.all(),System.currentTimeMillis())
            Thread{
                val ok=runCatching{requireNotNull(contentResolver.openOutputStream(dest)).bufferedWriter().use{it.write(body)}}.isSuccess
                runOnUiThread{if(!isDestroyed)note(if(ok)"تقویم ذخیره شد" else "ذخیره نشد")}
            }.start()
            return
        }
        if(requestCode==73 && resultCode==RESULT_OK){
            val dest=data?.data?:return
            val rows=(29 downTo 0).joinToString("\n"){s.day(-it)+","+s.num("done"+s.day(-it))/60000}
            Thread{
                val ok=runCatching{requireNotNull(contentResolver.openOutputStream(dest)).bufferedWriter().use{it.write("\uFEFFروز,دقیقه\n"+rows)}}.isSuccess
                runOnUiThread{if(!isDestroyed)note(if(ok)"گزارش ذخیره شد" else "ذخیره نشد")}
            }.start()
            return
        }
        if(requestCode!=72 || resultCode!=RESULT_OK)return
        val uri=data?.data ?: return
        val file=java.io.File(filesDir,java.util.UUID.randomUUID().toString()+".pdf")
        val resolver=contentResolver
        note("در حال ذخیرهٔ جزوه…")
        Thread {
            val result=runCatching {
                val name=resolver.query(uri,arrayOf("_display_name"),null,null,null)?.use {if(it.moveToFirst())it.getString(0) else null} ?: "جزوه"
                requireNotNull(resolver.openInputStream(uri)).use {input->
                    file.outputStream().use {out->
                        val buf=ByteArray(32768)
                        var total=0
                        while(true){
                            val n=input.read(buf);if(n<0)break
                            total+=n;require(total<=64*1024*1024);out.write(buf,0,n)
                        }
                    }
                }
                android.graphics.pdf.PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use {require(it.pageCount>0)}
                s.p.edit().putString(file.name,name).apply()
            }
            if(result.isFailure)file.delete()
            runOnUiThread {if(!isDestroyed && !isFinishing){if(page==2)show(2);if(result.isFailure)note("PDF بدون رمز و تا ۶۴ مگابایت انتخاب کن")}}
        }.start()
    }
}
