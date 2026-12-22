package com.focuslock.app

import android.content.Context
import java.net.URI
import java.util.Locale

object Social {
    const val IG="com.instagram.android"
    const val YT="com.google.android.youtube"
    const val TG="org.telegram.messenger"
    val apps=linkedMapOf(IG to "اینستاگرام",YT to "یوتیوب",TG to "تلگرام","org.telegram.messenger.web" to "تلگرام مستقیم",
        "com.zhiliaoapp.musically" to "تیک‌تاک","com.twitter.android" to "ایکس","com.snapchat.android" to "اسنپ‌چت",
        "com.facebook.katana" to "فیسبوک","com.instagram.barcelona" to "تردز","com.reddit.frontpage" to "ردیت","com.discord" to "دیسکورد")
    val sections=linkedMapOf("reels" to "ریلز","explore" to "اکسپلور","stories" to "استوری","igHome" to "خانه اینستاگرام",
        "shorts" to "شورتس","ytHome" to "خانه یوتیوب","comments" to "نظرات یوتیوب")
    fun prefs(c:Context)=c.getSharedPreferences("social76",0)
    fun key(pkg:String,day:String)=day+"_"+pkg
    fun section(pkg:String,id:String,selected:Boolean):String?{
        if(!id.startsWith(pkg+":id/"))return null
        val name=id.substringAfter(":id/")
        return when(pkg){
            IG->when(name){
                "clips_viewer_view_pager","clips_viewer_pager","clips_viewer_container","clips_viewer_root","clips_viewer_video_layout","clips_viewer_video_container","clips_viewer_reel_view"->"reels"
                "clips_tab","reels_tab"->if(selected)"reels" else null
                "explore_tab","search_tab"->if(selected)"explore" else null
                "explore_grid","explore_feed_grid"->"explore"
                "reel_viewer_container","reel_viewer_root","story_viewer_container","reel_viewer_view_pager"->"stories"
                "feed_tab","home_tab"->if(selected)"igHome" else null
                else->null
            }
            YT->when(name){
                "reel_watch_player","reel_player_page_container","reel_watch_fragment_container","shorts_player","reel_recycler","reel_watch_player_overlay"->"shorts"
                "shorts_tab"->if(selected)"shorts" else null
                "home_tab","tab_home"->if(selected)"ytHome" else null
                "comments_section","comments_header","comments_entry_point_header","comments_panel"->if(name=="comments_entry_point_header")null else "comments"
                else->null
            }
            else->null
        }
    }
    fun reached(seconds:Long,minutes:Int)=minutes>0 && seconds>=minutes*60L
    fun destination(url:String):Pair<String,String>?=runCatching{
        val link=URI(url.trim())
        require(link.scheme=="https" && link.rawUserInfo==null && link.port==-1)
        val path=link.rawPath
        val host=link.host.lowercase(Locale.ROOT)
        when(host){
            "www.youtube.com","m.youtube.com","youtube.com","youtu.be"->{
                val code=if(host=="youtu.be")path.removePrefix("/") else{
                    require(path=="/watch")
                    link.rawQuery.orEmpty().split("&").single{it.startsWith("v=")}.drop(2)
                }
                require(Regex("[a-zA-Z0-9_-]{11}").matches(code))
                YT to "https://www.youtube.com/watch?v="+code
            }
            "www.instagram.com","instagram.com"->{
                require(Regex("/p/[A-Za-z0-9_-]{3,48}/?").matches(path))
                IG to "https://www.instagram.com"+path.trimEnd('/')+"/"
            }
            "t.me"->{
                require(Regex("/[a-zA-Z][a-zA-Z0-9_]{3,31}/[0-9]{1,12}/?").matches(path))
                TG to "https://t.me"+path.trimEnd('/')
            }
            else->null
        }
    }.getOrNull()
}