package com.focuslock.app

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.*
import android.view.*
import android.widget.*
import java.util.Locale

class MainActivity: Activity() {
    private val s by lazy { Session(this) }
    private val selected=linkedSetOf<String>()
    private val apps=linkedMapOf<String,String>()
    private val handler=Handler(Looper.getMainLooper())
    private var page=0
    private var length=50
    private var goal=""
    private var limit=5
    private var active=false
    private var refresh:()->Unit={}
    private val night=Color.rgb(14,19,36)
    private val panel=Color.rgb(26,34,57)
    private val mint=Color.rgb(98,234,197)
    private val lilac=Color.rgb(192,174,255)
    private val soft=Color.rgb(185,196,219)
    private lateinit var body:LinearLayout
    private fun dp(i:Int)=(i*resources.displayMetrics.density).toInt()
    private fun shape(c:Int,r:Int=18)=GradientDrawable().apply { setColor(c); cornerRadius=dp(r).toFloat() }
    private fun box(horizontal:Boolean=false)=LinearLayout(this).apply {
        orientation=if(horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity=Gravity.CENTER_VERTICAL
    }
    private fun label(t:String,n:Int=15,c:Int=Color.WHITE)=TextView(this).apply {
        text=t; textSize=n.toFloat(); setTextColor(c); setPadding(dp(6),dp(7),dp(6),dp(7))
        if(n>=18) typeface=Typeface.DEFAULT_BOLD
    }
    private fun button(t:String,c:Int=panel,click:()->Unit)=label(t,14,if(c==mint||c==lilac) night else Color.WHITE).apply {
        gravity=Gravity.CENTER; background=shape(c,15); minimumHeight=dp(49)
        typeface=Typeface.DEFAULT_BOLD
        setOnClickListener { click() }
    }
    private fun LinearLayout.part(v:View,w:Float=1f) {
        addView(v,LinearLayout.LayoutParams(0,-2,w).apply {setMargins(dp(2),dp(3),dp(2),dp(3))})
    }
    private fun put(v:View) {
        body.addView(v,LinearLayout.LayoutParams(-1,-2).apply { setMargins(0,dp(4),0,dp(4)) })
    }
    private fun card()=box().apply { background=shape(panel,24);setPadding(dp(12),dp(10),dp(12),dp(10));put(this) }
    private fun time(ms:Long):String {
        val n=(ms+999)/1000
        return String.format(Locale.US,"%02d:%02d:%02d",n/3600,n/60%60,n%60)
    }
    private fun enabled()=Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty().split(':').any { ComponentName.unflattenFromString(it)==ComponentName(this,FocusAccessibilityService::class.java) }
    private fun note(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
    private fun confirm(title:String,msg:String,ok:String,action:()->Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton(ok){_,_->action()}
            .setNegativeButton("بازگشت",null).show()
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val pm=packageManager
        val safe=mutableSetOf<String?>(packageName,"com.android.settings","com.android.systemui",
            getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            Intent(Settings.ACTION_SETTINGS).resolveActivity(pm)?.packageName,
            Intent(Intent.ACTION_DIAL).resolveActivity(pm)?.packageName)
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0)
            .forEach { safe.add(it.activityInfo.packageName) }
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
            .filter { it.activityInfo.packageName !in safe }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
            .forEach { apps[it.activityInfo.packageName]=it.loadLabel(pm).toString() }
        selected.addAll(if(s.p.contains("blocked")) s.set("blocked") else
            setOf("com.instagram.android","com.google.android.youtube","org.telegram.messenger","org.telegram.messenger.web"))
        selected.retainAll(apps.keys)
        length=(s.num("length")/60000).toInt().takeIf { it in 1..10080 } ?: 50
        goal=s.str("goal");limit=s.p.getInt("limit",5)
        if(state!=null) {
            page=state.getInt("page");length=state.getInt("length");limit=state.getInt("limit")
            goal=state.getString("goal").orEmpty()
            selected.clear();selected.addAll(state.getStringArrayList("selected").orEmpty())
        }
        show(page)
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("page",page);out.putInt("length",length);out.putInt("limit",limit)
        out.putString("goal",goal);out.putStringArrayList("selected",ArrayList(selected))
    }
    private val tick=object:Runnable {
        override fun run() {
            if(active!=(s.left()>0)) show(0) else refresh()
            handler.postDelayed(this,500)
        }
    }
    override fun onResume(){super.onResume();handler.post(tick)}
    override fun onPause(){handler.removeCallbacks(tick);super.onPause()}
    private fun show(index:Int) {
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
        header.addView(label(if(active)"●  در حال تمرکز" else "نسخه ۲",13,mint))
        root.addView(header)
        body=box().apply {setPadding(dp(16),0,dp(16),dp(18))}
        val scroll=ScrollView(this)
        scroll.addView(body)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val nav=box(true).apply { setPadding(dp(8),dp(4),dp(8),dp(6)) }
        listOf("تمرکز","برنامه‌ها","جزوه‌ها","گزارش").forEachIndexed { i,t ->
            nav.part(button(t,if(i==index) mint else panel){show(i)})
        }
        root.addView(nav)
        when(index) {
            0->home()
            1->catalog(false)
            2->catalog(true)
            else->stats()
        }
        setContentView(root)
        root.requestApplyInsets()
        body.alpha=0.25f;body.translationY=dp(9).toFloat()
        body.animate().translationY(0f).alpha(1f).setDuration(220).start()
    }
    private inner class Dial:View(this@MainActivity) {
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:Canvas) {
            val x=width/2f;val y=height/2f;val radius=minOf(x,y)-dp(14)
            if(radius<=0)return
            val rect=RectF(x-radius,y-radius,x+radius,y+radius)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=dp(10).toFloat();paint.strokeCap=Paint.Cap.ROUND
            paint.color=Color.rgb(49,62,90);canvas.drawOval(rect,paint)
            val fraction=if(active) (s.left().toFloat()/s.num("length").coerceAtLeast(1L)).coerceIn(0f,1f) else 1f
            paint.shader=SweepGradient(x,y,intArrayOf(mint,lilac,mint),null)
            canvas.drawArc(rect,-90f,360f*fraction,false,paint)
            paint.shader=null
        }
    }
    private fun home() {
        val dial=Dial()
        val clock=label("",31).apply { gravity=Gravity.CENTER;typeface=Typeface.MONOSPACE; textDirection=View.TEXT_DIRECTION_LTR }
        val hero=card()
        hero.background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(37,47,78),panel)).apply {cornerRadius=dp(26).toFloat()}
        hero.addView(label(if(active) s.str("goal").ifBlank{"مطالعه"} else "برای چه مدت تمرکز می‌کنی؟",18).apply {gravity=Gravity.CENTER})
        val face=FrameLayout(this)
        face.addView(dial,-1,-1)
        face.addView(clock,FrameLayout.LayoutParams(-1,-2,Gravity.CENTER))
        face.addView(label(if(active)"زمان باقی‌مانده" else "مدت جلسه",13,soft).apply {gravity=Gravity.CENTER},
            FrameLayout.LayoutParams(-1,-2,Gravity.CENTER).apply {topMargin=dp(37)})
        hero.addView(face,-1,dp(226))
        val permission=button("فعال‌سازی دسترس‌پذیری",lilac){
            confirm("اجازهٔ مسدودسازی","برای بازگرداندن تو به صفحه اصلی، نام بستهٔ برنامهٔ فعال بررسی می‌شود. محتوای پنجره‌ها خوانده نمی‌شود. در تنظیمات، FocusLock را فعال کن.","تنظیمات"){
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        put(permission)
        val detail=label("",14,soft)
        if(active) {
            put(button("دسترسی درسی به یک برنامه",mint){show(2)})
            put(detail)
            put(button("مشاهدهٔ برنامه‌های قفل‌شده"){ show(1) })
            put(label("تا پایان زمان، امکان لغو جلسه و تغییر فهرست در برنامه وجود ندارد. تماس و تنظیمات دستگاه در دسترس می‌مانند.",14,soft))
        } else {
            val row=box(true)
            listOf(25,50,90).forEach { n->row.part(button("$n دقیقه",if(length==n) mint else night){length=n;show(0)}) }
            row.part(button("دلخواه",night){
                val input=EditText(this).apply {inputType=2;setText(length.toString());selectAll()}
                AlertDialog.Builder(this).setTitle("مدت به دقیقه • ۱ تا ۱۰۰۸۰").setView(input)
                    .setPositiveButton("ثبت"){_,_->val n=input.text.toString().toIntOrNull()
                        if(n!=null && n in 1..10080){length=n;show(0)} else note("مدت نامعتبر است")}.show()
            })
            hero.addView(row)
            put(field("هدف امروز، مثلاً مرور فصل دوم",goal){goal=it})
            put(button("انتخاب برنامه‌ها   •   ${selected.size} مورد"){show(1)})
            put(label("مدت هر دسترسی درسی",15,soft))
            val options=box(true)
            listOf(2,5,10,15).forEach { n->options.part(button("$n دقیقه",if(limit==n) lilac else panel){limit=n;show(0)}) }
            put(options)
            put(button("شروع تمرکز",mint){
                when {
                    !enabled()->permission.performClick()
                    selected.isEmpty()->show(1)
                    else->confirm("شروع جلسهٔ سخت‌گیرانه؟","$length دقیقه با ${selected.size} برنامهٔ بسته. لغو درون برنامه ممکن نیست. برنامه‌های ضروری را بررسی کن. برای آزمون اول می‌توانی یک دقیقه انتخاب کنی.","شروع"){
                        if(enabled()){s.start(length,goal.trim(),selected,limit);show(0)}
                    }
                }
            })
            put(label("هر ۶۰ دقیقه دو نوبت مشترک برای همهٔ منابع، با ۱۰ دقیقه فاصله پس از هر نوبت. زمان از لحظهٔ تأیید حساب می‌شود.",13,soft))
        }
        refresh={
            val left=if(active)s.left() else length*60000L
            clock.text=time(left);dial.invalidate()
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
        s.passLeft()>0 -> "دسترسی به ${apps[s.str("pass")]}  •  ${time(s.passLeft())}"
        s.waitTime()>0 -> "تا نوبت بعدی  ${time(s.waitTime())}"
        else -> "دسترسی درسی آماده است  •  $limit دقیقه"
    }
    private fun catalog(study:Boolean) {
        put(label(if(study)"منابع درسی" else "برنامه‌های مزاحم",22))
        if(study) {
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
        fun draw() {
            rows.removeAllViews()
            val keys=if(active) fixed else selected
            fun update() { count.text=" ${keys.size} برنامهٔ انتخاب‌شده"+if(active)"  •  ثابت تا پایان جلسه" else "" }
            update()
            apps.filter { (pkg,name)->(!active || pkg in fixed) && (name.contains(query,true)||pkg.contains(query,true)) }
                .forEach { (pkg,name)->
                    val row=box(true).apply { setPadding(dp(10),dp(7),dp(10),dp(7));background=shape(panel,16) }
                    val icon=ImageView(this)
                    runCatching { icon.setImageDrawable(packageManager.getApplicationIcon(pkg)) }
                    row.addView(icon,dp(37),dp(37))
                    row.part(label(name,15).apply {maxLines=2;gravity=Gravity.RIGHT})
                    if(study) row.addView(button("  ورود  ",mint){open(pkg,name)})
                    else {
                        val check=Switch(this).apply {isChecked=pkg in keys;isEnabled=!active}
                        check.setOnCheckedChangeListener { _,yes->
                            if(yes)selected.add(pkg) else selected.remove(pkg)
                            s.p.edit().putStringSet("blocked",selected.toSet()).apply();update()
                        }
                        row.addView(check)
                        if(!active)row.setOnClickListener {check.toggle()}
                    }
                    rows.addView(row,LinearLayout.LayoutParams(-1,-2).apply {bottomMargin=dp(6)})
                }
            if(rows.childCount==0) rows.addView(label("برنامه‌ای پیدا نشد",15,soft))
        }
        if(!active) {
            put(label("قبل از شروع، پیام‌رسان ضروری، احراز هویت، نقشه و ابزارهای درسی را از فهرست قفل خارج کن.",14,soft))
            val all=box(true)
            all.part(button("انتخاب همه"){selected.addAll(apps.keys);s.p.edit().putStringSet("blocked",selected.toSet()).apply();draw()})
            all.part(button("پاک کردن انتخاب"){selected.clear();s.p.edit().putStringSet("blocked",emptySet<String>()).apply();draw()})
            put(all)
        }
        put(field("جست‌وجوی برنامه…",""){query=it.trim();draw()})
        put(count);put(rows);draw()
    }
    private fun open(pkg:String,name:String) {
        if(!enabled()){note("سرویس تمرکز را فعال کن");show(0);return}
        val launch=packageManager.getLaunchIntentForPackage(pkg) ?: return note("امکان اجرا وجود ندارد")
        fun go(){runCatching {startActivity(launch)}.onFailure {note("برنامه اجرا نشد")}}
        if(s.str("pass")==pkg && s.passLeft()>0){go();return}
        if(s.waitTime()>0){note(passStatus());return}
        confirm("باز کردن $name","حداکثر $limit دقیقه از زمان جلسه. با خروج از برنامه شمارش متوقف نمی‌شود. در این مدت فقط همین برنامه از فهرست قفل آزاد می‌شود.","استفاده از یک نوبت"){
            if(s.grant(pkg))go() else note("نوبت در دسترس نیست")
        }
    }
    private fun stats(){
        put(label("گزارش تمرکز",22))
        val header=card()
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
}
