package eu.komars.forgescanner.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import eu.komars.forgescanner.ui.ScannerAppearance as S

/**
 * The step-by-step tutorial video in Help (user decision 2026-12-05): a YouTube video embedded in the app, with a button
 * that opens it in the YouTube app. Hidden until [VIDEO_ID] is set, so the tutorial and Help can ship before it exists.
 */
object HelpVideo {
    /** YouTube video id (the part after `v=` or `youtu.be/`); empty until the video is published. */
    const val VIDEO_ID = "GVuSkPZ4xYY"

    val available get() = VIDEO_ID.isNotBlank()

    fun watchUrl() = "https://www.youtube.com/watch?v=$VIDEO_ID"

    fun openInYouTube(context: Context) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(watchUrl()))) }
    }

    /**
     * A 16:9 player. The page is loaded with an https base URL so YouTube receives a referrer (embeds in a WebView
     * without one fail with "Error 153"). Links leaving the player open outside the app.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun player(context: Context): Player = Player(context).apply {
        val web = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setBackgroundColor(S.BACKGROUND)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (url.startsWith("https://www.youtube-nocookie.com/embed/")) return false
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                    return true
                }
            }
            val html = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>html,body{margin:0;height:100%;background:#000}iframe{border:0;width:100%;height:100%}</style></head>
                <body><iframe src="https://www.youtube-nocookie.com/embed/$VIDEO_ID?rel=0&playsinline=1"
                referrerpolicy="strict-origin-when-cross-origin" allow="autoplay; encrypted-media; picture-in-picture"
                allowfullscreen></iframe></body></html>"""
            loadDataWithBaseURL("https://komars.eu/botyslaw-skaner/", html, "text/html", "utf-8", null)
        }
        this.web = web
        addView(web, FrameLayout.LayoutParams(-1, -1))
    }

    /** Keeps a 16:9 shape at any width. Call [release] when the screen leaves, so the sound stops. */
    class Player(context: Context) : FrameLayout(context) {
        var web: WebView? = null
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY))
        }
        fun pause() { web?.onPause() }
        fun resume() { web?.onResume() }
        fun release() {
            web?.let { removeView(it); it.stopLoading(); it.loadUrl("about:blank"); it.destroy() }
            web = null
        }
    }
}
