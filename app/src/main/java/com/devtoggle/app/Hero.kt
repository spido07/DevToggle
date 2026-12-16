package com.devtoggle.app

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView

/**
 * The 3D shield at the top of the screen. Every picture is an animated WebP rendered
 * in Blender (see tools/). One-shot clips fall back to the idle loop of the current
 * state. Android 8 cannot play animated WebP, so it shows the first frame.
 */
class Hero(private val view: ImageView) {

    private var unlocked: Boolean? = null

    private val idle: Int
        get() = if (unlocked == true) R.raw.hero_open else R.raw.hero_locked

    /** Call on every screen refresh: animates only when locked/unlocked actually changes. */
    fun show(nowUnlocked: Boolean) {
        val before = unlocked
        if (before == nowUnlocked) return
        unlocked = nowUnlocked
        if (before == null) start(idle, loop = true)
        else start(if (nowUnlocked) R.raw.hero_unlock else R.raw.hero_lock, loop = false)
    }

    /** Plays a one-shot clip, then returns to the idle loop. */
    fun play(clip: Int) = start(clip, loop = false)

    private fun start(clip: Int, loop: Boolean) {
        if (Build.VERSION.SDK_INT < 28) {
            view.setImageBitmap(view.resources.openRawResource(idle).use { BitmapFactory.decodeStream(it) })
            return
        }
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(view.resources, clip))
        view.setImageDrawable(drawable)
        if (drawable !is AnimatedImageDrawable) return
        drawable.repeatCount = if (loop) AnimatedImageDrawable.REPEAT_INFINITE else 0
        if (!loop) {
            drawable.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                override fun onAnimationEnd(ended: Drawable) {
                    // A newer clip may already be on screen.
                    if (view.drawable === ended) start(idle, loop = true)
                }
            })
        }
        drawable.start()
    }
}
