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
     * A vertical 9:20 player. The page is loaded with an https base URL so YouTube receives a referrer (embeds in a WebView
     * without one fail with "Error 153"). Links leaving the player open outside the app.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun player(context: Context): Player = Player(context).apply {
        val web = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setBackgroundColor(S.BACKGROUND)
            webChromeClient = FullscreenClient(context)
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
        addView(web, FrameLayout.LayoutParams(-1, -1, android.view.Gravity.CENTER_HORIZONTAL))
    }

    /** True while the video fills the screen; Botysław stays away then. */
    @Volatile var fullscreen = false
        private set

    /**
     * The player's fullscreen button (user report 2026-12-06: it did nothing, a WebView needs the app to show the
     * fullscreen view). The video covers the activity in black, the system bars hide, Back or the player's button exits.
     */
    private class FullscreenClient(private val context: Context) : WebChromeClient() {
        private var box: FrameLayout? = null
        private var callback: CustomViewCallback? = null

        override fun onShowCustomView(view: android.view.View, callback: CustomViewCallback) {
            val activity = context as? android.app.Activity
            val decor = activity?.window?.decorView as? android.view.ViewGroup
            if (decor == null || box != null) { callback.onCustomViewHidden(); return }
            val full = FrameLayout(context).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                isFocusable = true; isFocusableInTouchMode = true
                addView(view, FrameLayout.LayoutParams(-1, -1, android.view.Gravity.CENTER))
                setOnKeyListener { _, code, event ->
                    if (code != android.view.KeyEvent.KEYCODE_BACK) return@setOnKeyListener false
                    if (event.action == android.view.KeyEvent.ACTION_UP) this@FullscreenClient.callback?.onCustomViewHidden()
                    true
                }
            }
            decor.addView(full, FrameLayout.LayoutParams(-1, -1))
            full.requestFocus()
            box = full; this.callback = callback; fullscreen = true
            systemBars(activity, show = false)
        }

        override fun onHideCustomView() {
            box?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
            box = null; callback = null; fullscreen = false
            (context as? android.app.Activity)?.let { systemBars(it, show = true) }
        }

        private fun systemBars(activity: android.app.Activity, show: Boolean) {
            if (android.os.Build.VERSION.SDK_INT < 30) return
            val controller = activity.window.insetsController ?: return
            val bars = android.view.WindowInsets.Type.systemBars()
            if (show) controller.show(bars) else {
                controller.hide(bars)
                controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        fun exit() { if (box != null) callback?.onCustomViewHidden() ?: onHideCustomView() }
    }

    /**
     * The tutorial is a vertical video (user decision 2026-12-06), so the player is a centred 9:20 box (a phone screen recording), at most 75 % of
     * the screen height so the text and buttons around it stay reachable. Call [release] when the screen leaves, so the
     * sound stops.
     */
    class Player(context: Context) : FrameLayout(context) {
        var web: WebView? = null
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val height = minOf(width * 20 / 9, resources.displayMetrics.heightPixels * 3 / 4)
            web?.layoutParams?.let { it.width = height * 9 / 20 }
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
        fun pause() { web?.onPause() }
        fun resume() { web?.onResume() }
        fun release() {
            (web?.webChromeClient as? FullscreenClient)?.exit()
            web?.let { removeView(it); it.stopLoading(); it.loadUrl("about:blank"); it.destroy() }
            web = null
        }
    }
}
