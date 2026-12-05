package eu.komars.forgescanner.ui.tutorial

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView

/**
 * Short silent clip in Botysław's speech bubble, looping: how setup and reading look in the game with the overlay
 * (user request 2026-12-05). Clips are cut from the author's own test recordings (res/raw/guide_*.mp4).
 * A TextureView, not a SurfaceView, so it draws inside the tutorial layer like any other view.
 */
@SuppressLint("ViewConstructor")
class GuideVideo(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var clip = 0
    /** Width / height of the clip, so the view keeps its shape. */
    private var aspect = 360f / 780f

    init { surfaceTextureListener = this; isOpaque = false }

    /** Plays [resource] in a loop; 0 stops. */
    fun play(resource: Int) {
        if (resource == clip) return
        clip = resource
        release()
        if (resource != 0 && surface != null) start()
    }

    private fun start() {
        val target = surface ?: return
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(context, Uri.parse("android.resource://${context.packageName}/$clip"))
                setSurface(target); isLooping = true; setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) { aspect = w / h.toFloat(); requestLayout() } }
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        }.getOrNull()
    }

    private fun release() { player?.runCatching { stop(); release() }; player = null }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Height comes from the layout (a share of the screen); width follows the clip's shape.
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val width = minOf(MeasureSpec.getSize(widthMeasureSpec), (height * aspect).toInt())
        setMeasuredDimension(width, (width / aspect).toInt())
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        surface = Surface(texture); if (clip != 0) start()
    }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        release(); surface?.release(); surface = null; return true
    }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onDetachedFromWindow() { release(); super.onDetachedFromWindow() }
}
