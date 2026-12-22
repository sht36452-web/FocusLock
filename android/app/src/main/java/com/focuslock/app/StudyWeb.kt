package com.focuslock.app

import android.app.Activity
import android.os.Bundle
import android.webkit.*
import android.widget.*

class StudyWeb:Activity(){
    private var browser:WebView?=null
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val link=intent.getStringExtra("link").orEmpty()
        if(!StudyLink.allows(link,link)){finish();return}
        val layout=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            fitsSystemWindows=true
        }
        layout.addView(Button(this).apply{text="بازگشت به مطالعه";setOnClickListener{finish()}})
        val web=WebView(this)
        browser=web
        web.settings.apply{
            javaScriptEnabled=false
            allowFileAccess=false
            allowContentAccess=false
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean{
                val block=!StudyLink.allows(link,request.url.toString())
                if(block)Toast.makeText(this@StudyWeb,"فقط همین صفحه مجاز است",Toast.LENGTH_SHORT).show()
                return block
            }
            override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest):WebResourceResponse?{
                return if(StudyLink.allows(link,request.url.toString(),!request.isForMainFrame))null
                else WebResourceResponse("text/plain","utf-8",java.io.ByteArrayInputStream(byteArrayOf()))
            }
            override fun onPageStarted(view:WebView,url:String,icon:android.graphics.Bitmap?){
                if(!StudyLink.allows(link,url)){view.stopLoading();finish()}
            }
        }
        layout.addView(web,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(layout)
        web.loadUrl(link)
    }
    override fun onDestroy(){browser?.destroy();super.onDestroy()}
}