package com.focuslock.app

import android.content.Context
import org.json.*
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*

object StudyBackup {
    const val MAX=4*1024*1024
    private val marker="FOCUS01".toByteArray()
    private fun cipher(pass:CharArray,salt:ByteArray,iv:ByteArray,mode:Int):Cipher{
        val spec=PBEKeySpec(pass,salt,600000,256)
        val raw=try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
        return try{
            Cipher.getInstance("AES/GCM/NoPadding").apply{
                init(mode,SecretKeySpec(raw,"AES"),GCMParameterSpec(128,iv))
                updateAAD(marker)
            }
        }finally{raw.fill(0)}
    }
    fun seal(content:ByteArray,pass:CharArray):ByteArray{
        require(pass.size>=10 && content.size<=MAX-64)
        val r=SecureRandom()
        val salt=ByteArray(16).also{r.nextBytes(it)}
        val iv=ByteArray(12).also{r.nextBytes(it)}
        return marker+salt+iv+cipher(pass,salt,iv,Cipher.ENCRYPT_MODE).doFinal(content)
    }
    fun open(bytes:ByteArray,pass:CharArray):ByteArray{
        require(bytes.size in 51..MAX && bytes.copyOfRange(0,7).contentEquals(marker))
        return cipher(pass,bytes.copyOfRange(7,23),bytes.copyOfRange(23,35),Cipher.DECRYPT_MODE).doFinal(bytes,35,bytes.size-35)
    }
    fun snapshot(c:Context):JSONObject{
        val db=CalendarStore(c)
        val p=db.prefs
        val root=JSONObject().put("format",1)
        for(group in listOf("cards","units")){
            val rows=JSONArray()
            for(id in p.getStringSet(group,emptySet()).orEmpty()){
                val row=JSONObject().put("id",id)
                val names=if(group=="cards")listOf("q","a") else listOf("course","chapter","tip")
                names.forEach{row.put(it,p.getString(it+id,""))}
                if(group=="cards"){
                    row.put("due",p.getLong("due"+id,0)).put("step",p.getInt("step"+id,0))
                    row.put("mistake",p.getLong("mistake"+id,0)).put("errors",p.getInt("errors"+id,0))
                }else listOf("pages","read","master").forEach{row.put(it,p.getInt(it+id,0))}
                rows.put(row)
            }
            root.put(group,rows)
        }
        val events=JSONArray()
        db.records().filterNot{it.id.startsWith("test")}.forEach{
            events.put(JSONObject().put("id",it.id).put("name",it.name).put("at",it.at)
                .put("duration",it.duration).put("before",it.before).put("trip",it.trip)
                .put("points",JSONArray((0..2).map{n->p.getString(it.id+"point"+n,"")}))
                .put("online",p.getBoolean(it.id+"online",false)).put("where",p.getString(it.id+"where",""))
                .put("support",p.getString(it.id+"support",""))
                .put("alerts",JSONArray(it.alerts.toList())).put("topic",p.getString("topic"+it.id,""))
                .put("need",p.getInt("need"+it.id,60)).put("diff",p.getInt("diff"+it.id,3)))
        }
        root.put("events",events)
        root.put("later",JSONArray(Signals.prefs(c).getStringSet("later",emptySet()).orEmpty().toList()))
        return root
    }
    fun merge(c:Context,root:JSONObject):Int{
        require(root.getInt("format")==1)
        val db=CalendarStore(c)
        val p=db.prefs
        val edit=p.edit()
        var n=0
        fun idOf(o:JSONObject)=o.getString("id").also{require(java.util.UUID.fromString(it).toString()==it)}
        fun rows(name:String,limit:Int,applyRow:(JSONObject)->Unit){
            val arr=root.getJSONArray(name)
            require(arr.length()<=limit)
            for(i in 0 until arr.length())applyRow(arr.getJSONObject(i))
        }
        for(group in listOf("cards","units")){
            val keys=p.getStringSet(group,emptySet()).orEmpty().toMutableSet()
            rows(group,if(group=="cards")3000 else 500){row->
                val id=idOf(row)
                if(keys.add(id)){
                    if(group=="cards"){
                        for(k in listOf("q","a"))edit.putString(k+id,row.getString(k))
                        for(k in listOf("due","mistake"))edit.putLong(k+id,row.getLong(k))
                        for(k in listOf("errors","step"))edit.putInt(k+id,row.getInt(k))
                    }else{
                        for(k in listOf("course","chapter","tip"))edit.putString(k+id,row.getString(k))
                        val total=row.getInt("pages")
                        require(total in 1..9999 && row.getInt("read") in 0..total && row.getInt("master") in 0..5)
                        for(k in listOf("pages","read","master"))edit.putInt(k+id,row.getInt(k))
                    }
                    n++
                }
            }
            edit.putStringSet(group,keys)
        }
        val events=db.records().toMutableList()
        val ids=events.map{it.id}.toMutableSet()
        rows("events",500){o->
            val id=idOf(o)
            if(ids.add(id)){
                val a=o.getJSONArray("alerts")
                require(a.length()<=8)
                val alerts=(0 until a.length()).map{a.getInt(it)}.toSet()
                require(alerts.all{it in 1..10080})
                val e=Exam(id,o.getString("name"),o.getLong("at"),o.getInt("duration"),o.getInt("before"),o.getInt("trip"),emptySet(),alerts,true)
                require(e.duration in 1..720 && e.trip in 0..300 && e.before in 1..168 && e.at in 0..4102444800000L)
                events.add(e)
                for(k in 0..2)edit.putString(id+"point"+k,o.optJSONArray("points")?.optString(k,"").orEmpty())
                edit.putBoolean(id+"online",o.optBoolean("online",false)).putString(id+"where",o.optString("where","")).putString(id+"support",o.optString("support",""))
                edit.putInt("need"+id,o.getInt("need").coerceIn(0,9999)).putInt("diff"+id,o.getInt("diff").coerceIn(1,5))
                    .putString("topic"+id,o.getString("topic"))
                n++
            }
        }
        val notes=Signals.prefs(c).getStringSet("later",emptySet()).orEmpty().toMutableSet()
        val a=root.getJSONArray("later")
        require(a.length()<=3000)
        for(i in 0 until a.length())if(notes.add(a.getString(i)))n++
        edit.apply()
        Signals.prefs(c).edit().putStringSet("later",notes).apply()
        if(events.size!=db.records().size)db.save(events)
        return n
    }
}