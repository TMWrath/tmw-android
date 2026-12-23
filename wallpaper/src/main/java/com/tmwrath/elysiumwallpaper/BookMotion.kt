package com.tmwrath.tmw

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import kotlin.math.max
import kotlin.math.roundToInt

internal data class BookPose(val angle: Float, val growth: Float, val shelf: Float, val text: Float)
internal fun bookPose(t: Float): BookPose {
    fun ease(start: Float, end: Float): Float {
        val x = ((t - start) / (end - start)).coerceIn(0f, 1f)
        return x*x*(3f - 2f*x)
    }
    return BookPose(180f*ease(0f,.83f), ease(.09f,1f), 1f-ease(0f,.4f), ease(.19f,.76f))
}

internal fun pageZoom(w: Int, h: Int, cw: Float, ch: Float) = max(cw/w, ch/h)

/** Keep both scroll positions mounted. Only the temporary jacket turns in 3D. */
internal class BookStage(
    activity: Activity, private val shelf: ScrollView, private val cover: ImageView,
    private val reader: ScrollView, restored: Boolean
) : FrameLayout(activity) {
    var reading = restored
        private set
    private var motion: ValueAnimator? = null
    private val jacket = ImageView(activity).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        pivotX = 0f
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val lining = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(0xff0b0b0d.toInt(), 0xff39393e.toInt(), 0xff202024.toInt()))
    private val paper = android.graphics.drawable.ColorDrawable(0xff303034.toInt())
    private val fold = View(activity).apply {
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xdd000000.toInt(), 0x44000000, Color.TRANSPARENT))
    }
    init {
        addView(shelf)
        reader.background = paper
        addView(reader)
        addView(fold, activity.px(46), LayoutParams.MATCH_PARENT)
        addView(jacket, 1, 1)
        settle()
    }

    override fun dispatchTouchEvent(ev: MotionEvent) = motion != null || super.dispatchTouchEvent(ev)

    private fun settle() {
        shelf.visibility = if (reading) INVISIBLE else VISIBLE
        reader.visibility = if (reading) VISIBLE else INVISIBLE
        shelf.alpha = 1f
        paper.alpha = 0
        reader.getChildAt(0).alpha = 1f
        cover.visibility = VISIBLE
        reader.scaleX = 1f
        reader.scaleY = 1f
        reader.translationX = 0f
        reader.translationY = 0f
        reader.clipBounds = null
        jacket.visibility = INVISIBLE
        fold.visibility = INVISIBLE
        motion = null
    }

    fun turn(open: Boolean) {
        if (reading == open) return
        reading = open
        motion?.let { it.reverse(); return }
        if (open) reader.scrollTo(0, 0)
        val art = RectF(cover.drawable.bounds)
        cover.imageMatrix.mapRect(art)
        val point = IntArray(2)
        getLocationInWindow(point)
        val source = IntArray(2)
        cover.getLocationInWindow(source)
        art.offset((source[0]-point[0]).toFloat(), (source[1]-point[1]).toFloat())
        if (art.isEmpty || width == 0 || height == 0 ||
            (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) {
            settle(); return
        }
        if (!RectF.intersects(art, RectF(0f,0f,width.toFloat(),height.toFloat()))) {
            art.offsetTo((width-art.width())/2, (height-art.height())/2)
        }
        shelf.visibility = VISIBLE
        reader.visibility = VISIBLE
        cover.visibility = INVISIBLE
        fold.visibility = VISIBLE
        jacket.visibility = VISIBLE
        jacket.layoutParams = LayoutParams(art.width().roundToInt(), art.height().roundToInt())
        jacket.pivotY = art.height()/2
        jacket.cameraDistance = max(width,height)*5f
        reader.pivotX = 0f
        reader.pivotY = 0f
        var face: Boolean? = null
        fun pose(t: Float) {
            val p = bookPose(t)
            val x = art.left*(1f-p.growth)
            val y = art.top*(1f-p.growth)
            val w = art.width() + (width-art.width())*p.growth
            val h = art.height() + (height-art.height())*p.growth
            shelf.alpha = p.shelf
            val zoom = pageZoom(width, height, w, h)
            reader.scaleX = zoom
            reader.scaleY = zoom
            reader.translationX = x
            reader.translationY = y
            reader.clipBounds = Rect(0,0,(w/zoom).roundToInt(),(h/zoom).roundToInt())
            paper.alpha = (255*(1f-p.growth)).roundToInt()
            reader.getChildAt(0).alpha = p.text
            fold.translationX = x
            fold.translationY = y
            fold.clipBounds = Rect(0,0,fold.width,h.roundToInt())
            fold.alpha = 1f-p.growth
            val front = p.angle < 90f
            if (face != front) {
                if (front) jacket.setImageResource(R.drawable.words_cover) else jacket.setImageDrawable(lining)
                face = front
            }
            jacket.translationX = x
            jacket.translationY = y + (h-art.height())/2
            jacket.scaleX = h/art.height()
            jacket.scaleY = jacket.scaleX
            jacket.rotationY = -p.angle
            jacket.alpha = if (front) 1f else 1f-p.growth
        }
        pose(if (open) 0f else 1f)
        motion = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 720L
            interpolator = LinearInterpolator()
            addUpdateListener { pose(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { settle() }
            })
        }
        if (open) motion?.start() else motion?.reverse()
    }

    override fun onDetachedFromWindow() {
        motion?.cancel()
        super.onDetachedFromWindow()
    }
}