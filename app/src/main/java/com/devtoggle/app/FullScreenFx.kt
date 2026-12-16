package com.devtoggle.app

import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.widget.ImageView
import android.widget.TextView

/**
 * A full-screen clip (animated WebP rendered in Blender, see tools/) laid over the
 * app when something is switched. It goes away by itself; a tap skips it.
 * Android 8 cannot play animated WebP, so there it does nothing.
 */
class FullScreenFx(
    private val layer: View,
    private val image: ImageView,
    private val label: TextView
) {
    var playing = false
        private set

    init {
        layer.setOnClickListener { close() }
    }

    fun play(clip: Int, text: String) {
        if (Build.VERSION.SDK_INT < 28) return
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(image.resources, clip))
        if (drawable !is AnimatedImageDrawable) return
        playing = true
        label.text = text
        image.setImageDrawable(drawable)
        layer.animate().cancel()
        layer.alpha = 1f
        layer.visibility = View.VISIBLE
        drawable.repeatCount = 0
        drawable.registerAnimationCallback(object : Animatable2.AnimationCallback() {
            override fun onAnimationEnd(ended: Drawable) {
                // A newer clip may already be on screen.
                if (image.drawable === ended) close()
            }
        })
        drawable.start()
    }

    private fun close() {
        playing = false
        layer.animate().alpha(0f).setStartDelay(150).setDuration(260).withEndAction {
            layer.visibility = View.GONE
            image.setImageDrawable(null)
        }
    }
}
