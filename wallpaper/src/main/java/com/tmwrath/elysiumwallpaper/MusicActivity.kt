package com.tmwrath.tmw

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.*
import org.json.JSONArray

class MusicActivity : PortfolioActivity() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sound by lazy { getSystemService(AudioManager::class.java) }
    private val focus = AudioManager.OnAudioFocusChangeListener { if (it < 0) pauseSong() }
    private var toggle: Button? = null
    private var position = 0
    private fun textFile(name: String) = assets.open("music/$name").bufferedReader().use { it.readText() }
    private fun artwork(key: String) = ImageView(this).apply {
        adjustViewBounds = true
        setImageBitmap(assets.open("music/$key.jpg").use { BitmapFactory.decodeStream(it) })
    }
    private fun label(s: String, size: Int, centered: Boolean = true) = copy(s, size).apply {
        gravity = if (centered) Gravity.CENTER else Gravity.START
        setPadding(0, px(10), 0, px(16))
    }
    private fun action(s: String) = Button(this).apply {
        text = s
        isAllCaps = false
        minHeight = px(48)
        setTextColor(0xff0b0b0d.toInt())
        backgroundTintList = android.content.res.ColorStateList.valueOf(0xffeeedef.toInt())
    }
    private val songs by lazy { JSONArray(textFile("songs.json")) }
    private val covers = mutableListOf<ImageView>()
    private lateinit var canvas: FrameLayout
    private lateinit var library: ScrollView
    private var selected = -1
    private var motion: ValueAnimator? = null
    private var closeDetail: (() -> Unit)? = null
    private var busy = false
    private var pendingBack = false

    override fun onCreate(state: Bundle?) {
        position = state?.getInt("playhead") ?: 0
        super.onCreate(state)
        state?.getInt("song", -1)?.takeIf { it in covers.indices }?.let { openSong(it, true) }
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false
    }
    private val margin get() = px(maxOf(26, (resources.configuration.screenWidthDp - 520) / 2))
    private fun scroll(page: LinearLayout) = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        page.setPadding(margin, px(24), margin, px(36))
        addView(page, -1, -2)
    }
    fun musicCanvas(): FrameLayout {
        val page = column()
        populate(page)
        library = scroll(page).apply { id = android.R.id.list }
        canvas = object : FrameLayout(this) {
            override fun dispatchTouchEvent(event: android.view.MotionEvent) = busy || super.dispatchTouchEvent(event)
        }
        canvas.addView(library)
        return canvas
    }
    private fun populate(page: LinearLayout) {
        for (pair in (0 until songs.length()).chunked(2)) {
            val row = LinearLayout(this).apply { gravity = Gravity.TOP }
            fun spacer() = row.addView(Space(this), LinearLayout.LayoutParams(0, 1, .5f))
            if (pair.size == 1) spacer()
            for (index in pair) {
                val song = songs.getJSONObject(index)
                val title = song.getString("title")
                val cover = artwork(song.getString("key"))
                covers.add(cover)
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(px(6), 0, px(6), px(8))
                    addView(cover, -1, -2)
                    addView(label(title, 18))
                    isFocusable = true
                    setBackgroundResource(R.drawable.silver_press)
                    setOnClickListener { openSong(index) }
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f))
            }
            if (pair.size == 1) spacer()
            page.addView(row, -1, -2)
        }
        page.addView(label("Behind the Music", 26))
        page.addView(label(textFile("story.txt"), 18, false), -1, -2)
    }

    private fun openSong(index: Int, restore: Boolean = false) {
        if (selected >= 0 || busy) return
        selected = index
        busy = true
        val source = covers[index]
        val song = songs.getJSONObject(index)
        val key = song.getString("key")
        val page = column()
        val hero = ImageView(this).apply { setImageDrawable(source.drawable.constantState!!.newDrawable(resources)) }
        val size = minOf(px(320), (if (canvas.width > 0) canvas.width else px(resources.configuration.screenWidthDp)) - 2 * margin).coerceAtLeast(1)
        page.addView(hero, size, size)
        val panel = column().apply { addView(label(song.getString("title"), 26)) }
        controls(panel, key)
        page.addView(panel, -1, -2)
        val words = column().apply {
            addView(label(textFile("credits.txt"), 16))
            addView(label("Lyrics", 24))
            addView(label(textFile("$key.txt"), 18, false).apply { setTextIsSelectable(true) }, -1, -2)
            addView(action("‹  Music").apply { setOnClickListener { backToGrid() } })
        }
        page.addView(words, -1, -2)
        val detail = scroll(page).apply { id = android.R.id.custom; alpha = 0f }
        canvas.addView(detail)
        library.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        closeDetail = {
            busy = true
            pauseSong()
            animateCover(source, hero, panel, words, detail, false) {
                player?.release()
                player = null
                toggle = null
                position = 0
                canvas.removeView(detail)
                source.visibility = View.VISIBLE
                library.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                selected = -1
                pendingBack = false
                closeDetail = null
                busy = false
            }
        }
        detail.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                detail.viewTreeObserver.removeOnPreDrawListener(this)
                source.visibility = View.INVISIBLE
                detail.alpha = 1f
                animateCover(source, hero, panel, words, detail, true, restore) {
                    busy = false
                    if (pendingBack) { pendingBack = false; backToGrid() }
                }
                return true
            }
        })
    }

    // Measure in window coordinates so a scrolled grid still supplies the exact origin.
    private fun animateCover(source: View, hero: View, panel: View, words: View, detail: ScrollView,
                             opening: Boolean, restore: Boolean = false, done: () -> Unit) {
        val from = IntArray(2).also { source.getLocationInWindow(it) }
        val to = IntArray(2).also { hero.getLocationInWindow(it) }
        val dx = from[0] - to[0] + (source.width - hero.width) / 2f
        val dy = from[1] - to[1] + (source.height - hero.height) / 2f
        val scale = source.width.toFloat() / hero.width.coerceAtLeast(1)
        val visible = detail.scrollY < hero.bottom
        if (!visible && !opening) source.visibility = View.VISIBLE
        val drop = px(22)
        fun pose(time: Float) {
            val frame = coverFrame(time)
            library.alpha = frame.grid
            hero.alpha = if (visible) 1f else frame.panel
            if (!visible && !opening) source.alpha = frame.grid
            val remaining = 1f - frame.travel
            hero.translationX = dx * remaining
            hero.translationY = dy * remaining
            hero.scaleX = 1f + (scale - 1f) * remaining
            hero.scaleY = hero.scaleX
            panel.alpha = frame.panel
            panel.translationY = -drop * (1f - frame.panel)
            words.alpha = frame.words
            words.translationY = -drop * (1f - frame.words)
        }
        val start = if (opening) 0f else 1f
        val end = 1f - start
        if (restore || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) {
            pose(end); done(); return
        }
        pose(start)
        motion = ValueAnimator.ofFloat(start, end).apply {
            duration = if (opening) 480L else 360L
            interpolator = LinearInterpolator()
            addUpdateListener { pose(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { motion = null; done() }
            })
        }
        motion?.start()
    }
    private fun backToGrid() {
        if (busy) { pendingBack = true; return }
        pendingBack = false
        closeDetail?.invoke()
    }
    @Deprecated("Legacy Activity back dispatch")
    override fun onBackPressed() {
        if (selected >= 0) backToGrid() else super.onBackPressed()
    }
    private fun controls(page: LinearLayout, key: String) {
        val seek = SeekBar(this).apply { contentDescription = "Playback position" }
        val clock = label("", 15)
        val play = action("Play").apply { isEnabled = false }
        toggle = play
        page.addView(seek, -1, px(48))
        page.addView(clock)
        page.addView(play)
        seek.isEnabled = false
        val audio = MediaPlayer()
        player = audio
        fun failed() {
            handler.removeCallbacksAndMessages(null)
            play.isEnabled = false
            seek.isEnabled = false
            clock.text = "Unable to play this track."
            player = null
            audio.release()
            sound.abandonAudioFocus(focus)
        }
        audio.setOnErrorListener { _, _, _ -> failed(); true }
        audio.setOnPreparedListener { p ->
            fun stamp(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
            fun show(ms: Int) { clock.text = "${stamp(ms)} / ${stamp(p.duration)}" }
            seek.max = p.duration
            seek.isEnabled = true
            play.isEnabled = true
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) { bar.isPressed = true }
                override fun onStopTrackingTouch(bar: SeekBar) { bar.isPressed = false }
                override fun onProgressChanged(bar: SeekBar, ms: Int, user: Boolean) {
                    if (user) p.seekTo(ms)
                    show(ms)
                }
            })
            if (position > 0) p.seekTo(position)
            seek.progress = position
            show(position)
            val tick = object : Runnable {
                override fun run() {
                    if (!p.isPlaying) return
                    if (!seek.isPressed) seek.progress = p.currentPosition
                    handler.postDelayed(this, 400)
                }
            }
            play.setOnClickListener {
                if (p.isPlaying) pauseSong()
                else if (sound.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    p.start()
                    play.text = "Pause"
                    handler.post(tick)
                } else Toast.makeText(this, "Audio is in use", Toast.LENGTH_SHORT).show()
            }
            p.setOnCompletionListener { pauseSong(); p.seekTo(0); seek.progress = 0 }
        }
        try {
            assets.openFd("music/$key.mp3").use { audio.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            audio.prepareAsync()
        } catch (_: java.io.IOException) { failed() }
    }
    private fun pauseSong() {
        handler.removeCallbacksAndMessages(null)
        if (toggle?.isEnabled == true) {
            player?.let { if (it.isPlaying) it.pause() }
            toggle?.text = "Play"
            sound.abandonAudioFocus(focus)
        }
    }
    override fun onSaveInstanceState(out: Bundle) {
        if (toggle?.isEnabled == true) out.putInt("playhead", player?.currentPosition ?: 0)
        out.putInt("song", selected)
        super.onSaveInstanceState(out)
    }
    override fun onStop() { pauseSong(); super.onStop() }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        motion?.removeAllListeners()
        motion?.cancel()
        player?.release()
        player = null
        super.onDestroy()
    }
}