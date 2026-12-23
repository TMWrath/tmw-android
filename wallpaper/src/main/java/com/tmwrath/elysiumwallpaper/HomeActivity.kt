package com.tmwrath.tmw

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

internal enum class Section(val label: String, val screen: Class<out Activity>) {
    HOME("Home", HomeActivity::class.java),
    PROJECTS("Projects", ProjectsActivity::class.java),
    WALLPAPERS("Wallpapers", WallpaperSettingsActivity::class.java),
    WRITINGS("Writings", WritingsActivity::class.java),
    MUSIC("Music", MusicActivity::class.java),
    UPDATES("App updates", AppUpdatesActivity::class.java)
}

private const val PAPER = 0xff0b0b0d.toInt()
private const val SILVER = 0xffeeedef.toInt()
private const val MUTED = 0xffb9b9c0.toInt()
internal fun Activity.px(n: Int) = (resources.displayMetrics.density * n).toInt()
private fun Activity.line() = View(this).apply { setBackgroundColor(0xff39393e.toInt()) }
internal fun Activity.copy(value: String, size: Int, ink: Int = SILVER) = TextView(this).apply {
    text = value
    textSize = size.toFloat()
    setTextColor(ink)
    typeface = Typeface.createFromAsset(assets, "fonts/Tinos-Regular.ttf")
    setLineSpacing(0f, 1.13f)
}
// Use the theme's normal Writings launch pair even when replacing a section
// or bringing an existing Home instance forward via CLEAR_TOP.
private fun Activity.openPage(intent: Intent) {
    val style = window.attributes.windowAnimations.takeIf { it != 0 }
        ?: android.R.style.Animation_Activity
    val attrs = obtainStyledAttributes(style, R.styleable.PageMotion)
    val options = try {
        val enter = attrs.getResourceId(R.styleable.PageMotion_android_activityOpenEnterAnimation, 0)
        val exit = attrs.getResourceId(R.styleable.PageMotion_android_activityOpenExitAnimation, 0)
        if (enter == 0) null else android.app.ActivityOptions
            .makeCustomAnimation(this, enter, exit).toBundle()
    } finally {
        attrs.recycle()
    }
    startActivity(intent, options)
}

private fun Activity.visit(next: Section) {
    openPage(Intent(this, next.screen).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    if (this !is HomeActivity) finish()
}
private fun Activity.link(next: Section) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = px(64)
    isFocusable = true
    setBackgroundResource(R.drawable.silver_press)
    addView(copy(next.label, 22), LinearLayout.LayoutParams(0, -2, 1f))
    addView(copy("›", 27, MUTED).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
    setOnClickListener { visit(next) }
}
internal fun Activity.menuButton(current: Section, ink: Int) = ImageButton(this).apply {
    contentDescription = "Open navigation menu"
    setImageResource(R.drawable.ic_navigation)
    setColorFilter(ink)
    setBackgroundResource(R.drawable.silver_press)
    setOnClickListener { showMenu(current) }
}
private fun Activity.showMenu(current: Section) {
    val dialog = Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar)
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(24), px(36), px(24), px(24))
        addView(copy("T.M. WRATH", 18).apply { letterSpacing = .17f; setPadding(0,0,0,px(32)) })
        for (item in Section.values()) {
            addView(line(), -1, 1)
            addView(link(item).apply {
                isSelected = item == current
                if (isSelected) {
                    (getChildAt(1) as TextView).text = "•"
                    setBackgroundColor(0xff222226.toInt())
                }
                setPadding(px(12), 0, px(12), 0)
                setOnClickListener {
                    dialog.dismiss()
                    if (item != current) visit(item)
                }
            })
        }
        addView(line(), -1, 1)
    }
    dialog.setContentView(ScrollView(this).apply { addView(column) })
    dialog.setCanceledOnTouchOutside(true)
    dialog.window!!.apply {
        setBackgroundDrawableResource(android.R.color.transparent)
        decorView.setBackgroundColor(PAPER)
        setGravity(Gravity.START)
        setDimAmount(.62f)
        setWindowAnimations(R.style.SideMotion)
        setLayout(minOf(px(320), (resources.configuration.screenWidthDp * resources.displayMetrics.density * .84f).toInt()), -1)
    }
    dialog.show()
}

internal val githubProjects = listOf(
    "Elysium Home" to "I wanted my wallpaper to be the first thing I saw when I picked up my phone. Sideblade keeps my apps a swipe away, off the canvas.",
    "EvoKB" to "An Android keyboard built around privacy. Typing, dictation and proofreading stay on the device.",
    "Spire" to "A place to write, link notes and keep track of the work behind them. I can take my writing offline and keep it in Markdown.",
)

private fun Activity.bookAction(label: String, action: () -> Unit) = copy(label,21).apply {
    minimumHeight = px(60)
    gravity = Gravity.CENTER
    isFocusable = true
    setBackgroundResource(R.drawable.silver_press)
    setOnClickListener { action() }
    layoutParams = LinearLayout.LayoutParams(-1,-2)
}

class WritingsActivity : PortfolioActivity() {
    internal lateinit var book: BookStage
    internal lateinit var artwork: ImageView

    override fun onSaveInstanceState(out: Bundle) {
        out.putBoolean("book_open", book.reading)
        super.onSaveInstanceState(out)
    }

    @Deprecated("Activity back dispatch")
    override fun onBackPressed() {
        if (book.reading) book.turn(false) else super.onBackPressed()
    }

    internal fun readerCanvas(): ScrollView {
        val page = pageColumn()
        page.gravity = Gravity.START
        page.addView(bookAction("‹  Writings") { book.turn(false) })
        val chapters = assets.open("books/is-just-words.txt").bufferedReader().use { it.readText() }.split("\n\n\n")
        chapters.forEach { chapter ->
            val (title, subtitle, body) = chapter.split('\n', limit = 3)
            page.addView(line(),-1,1)
            page.addView(copy(title,28).apply { setPadding(0,px(36),0,px(6)) })
            page.addView(copy(subtitle,18,MUTED))
            page.addView(copy(body.trim(),20).apply {
                setPadding(0,px(26),0,px(42))
                setLineSpacing(0f,1.38f)
                setTextIsSelectable(true)
            })
        }
        page.addView(bookAction("‹  Writings") { book.turn(false) })
        page.addView(line(), -1, 1)
        return ScrollView(this).apply {
            id = R.id.book_reader
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(page)
        }
    }

    fun wordsActions(): LinearLayout {
        fun action(label: String, primary: Boolean, onTap: () -> Unit) =
            Button(this).apply {
                text = label
                isAllCaps = false
                typeface = Typeface.createFromAsset(assets, "fonts/Tinos-Regular.ttf")
                textSize = 17f
                setTextColor(if (primary) PAPER else SILVER)
                minimumWidth = px(96)
                minimumHeight = px(48)
                stateListAnimator = null
                backgroundTintList = null
                val face = GradientDrawable().apply {
                    setColor(if (primary) SILVER else PAPER)
                    setStroke(px(1), if (primary) SILVER else MUTED)
                    cornerRadius = px(5).toFloat()
                }
                background = RippleDrawable(ColorStateList.valueOf(0x55888888), face, null)
                setPadding(px(16), px(9), px(16), px(9))
                setOnClickListener { onTap() }
            }
        val read = action("Read", true) { book.turn(true) }
        val download = action("Download PDF", false) { saveBook() }
        read.measure(0, 0)
        download.measure(0, 0)
        val stacked = read.measuredWidth + download.measuredWidth + px(12) >
            px(minOf(520, resources.configuration.screenWidthDp - 52))
        return LinearLayout(this).apply {
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, px(34))
            addView(read, -2, -2)
            addView(Space(context), px(12), px(12))
            addView(download, -2, -2)
        }
    }

    fun saveBook() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_TITLE, "is-just-words.pdf")
        }
        try {
            startActivityForResult(intent, 412)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this,"No file picker available",Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 412 || resultCode != RESULT_OK) return
        val destination = data?.data ?: return
        val app = applicationContext
        kotlin.concurrent.thread {
            val saved = runCatching {
                app.assets.open("books/is-just-words.pdf").use { input ->
                    checkNotNull(app.contentResolver.openOutputStream(destination,"wt")).use { input.copyTo(it) }
                }
            }.isSuccess
            runOnUiThread {
                Toast.makeText(app, if (saved) "PDF saved" else "Could not save PDF. Try another location.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

class ProjectsActivity : PortfolioActivity()
class HomeActivity : PortfolioActivity()
class AppUpdatesActivity : PortfolioActivity()

private fun Activity.pageColumn() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val margin = px(maxOf(26, (resources.configuration.screenWidthDp - 520)/2))
        setPadding(margin,px(32),margin,px(36))
    }

abstract class PortfolioActivity : UpdateHost() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val home = this is HomeActivity
        val section = when (this) {
            is HomeActivity -> Section.HOME
            is WritingsActivity -> Section.WRITINGS
            is MusicActivity -> Section.MUSIC
            is AppUpdatesActivity -> Section.UPDATES
            else -> Section.PROJECTS
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(PAPER)
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(8),px(4),px(8),px(4))
            addView(menuButton(section, SILVER), px(48), px(48))
            addView(copy(section.label.uppercase(), 13, MUTED).apply {
                letterSpacing = .22f
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(0,-2,1f))
            addView(Space(context),px(48),1)
        })
        root.addView(line(), -1, 1)
        if (this is MusicActivity) {
            root.addView(musicCanvas(), LinearLayout.LayoutParams(-1, 0, 1f))
            setContentView(root)
            return
        }
        val page = pageColumn()
        if (home) {
            page.addView(ImageView(this).apply { setImageResource(R.drawable.beast) }, -1, px(132))
            page.addView(copy("T.M. WRATH", 27).apply {
                letterSpacing = .15f
                gravity = Gravity.CENTER
                setPadding(0,px(22),0,px(16))
            })
            page.addView(copy("I create as I speak", 18, MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(0,0,0,px(36))
            })
            for (item in listOf(Section.PROJECTS, Section.WALLPAPERS, Section.WRITINGS, Section.MUSIC)) {
                page.addView(line(),-1,1)
                page.addView(link(item))
            }
        } else if (this is WritingsActivity) {
            artwork = ImageView(this).apply {
                contentDescription = "Read is just words..."
                isFocusable = true
                setOnClickListener { book.turn(true) }
                setImageResource(R.drawable.words_cover)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            page.addView(artwork, -1, px(252))
            page.addView(copy("is just words...", 32).apply { setPadding(0,px(24),0,px(6)) })
            page.addView(copy("Tyler Melton", 18, MUTED).apply { setPadding(0,0,0,px(16)) })
            page.addView(wordsActions(), -2, -2)
            page.addView(line(), -1, 1)
            page.addView(copy("Coming Next", 22, SILVER).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(30), 0, px(24))
            })
            val upcoming = listOf(
                Triple(R.drawable.sunflower_cover, "The Sunflower Princess", ""),
                Triple(R.drawable.mirror_cover, "The Mirror", "and the Reflection Within")
            )
            for (books in upcoming.chunked(2)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                }
                fun centerGap() = row.addView(Space(this), LinearLayout.LayoutParams(0, 1, .5f))
                if (books.size == 1) centerGap()
                for ((cover, title, subtitle) in books) {
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(px(6), 0, px(6), px(28))
                    }
                    card.addView(ImageView(this).apply {
                        setImageResource(cover)
                        adjustViewBounds = true
                        maxWidth = px(168)
                        maxHeight = px(252)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }, -2, -2)
                    card.addView(copy(title, 19).apply {
                        gravity = Gravity.CENTER
                        setPadding(0, px(14), 0, px(4))
                    })
                    if (subtitle.isNotEmpty()) card.addView(copy(subtitle, 16, SILVER).apply {
                        gravity = Gravity.CENTER
                        setTypeface(typeface, android.graphics.Typeface.ITALIC)
                    })
                    card.addView(copy("Tyler Melton", 15, MUTED).apply {
                        gravity = Gravity.CENTER
                        setPadding(0, px(6), 0, 0)
                    })
                    row.addView(card, LinearLayout.LayoutParams(0, -2, 1f))
                }
                if (books.size == 1) centerGap()
                page.addView(row, -1, -2)
            }
        } else if (section == Section.UPDATES) {
            page.gravity = Gravity.START
            page.addView(copy(selfApp.name,32).apply { setPadding(0,0,0,px(16)) })
            addRelease(page,selfApp)
            page.addView(line(),-1,1)
            page.addView(copy("Update notifications",22).apply { setPadding(0,px(24),0,px(8)) })
            page.addView(copy("Check this app and your installed projects about every six hours. You choose when to install.",17,MUTED).apply { setPadding(0,0,0,px(16)) })
            addAlerts(page)
        } else {
            page.gravity = Gravity.START
            page.addView(copy("Selected projects", 32).apply { setPadding(0,0,0,px(24)) })
            addAlerts(page)
            githubProjects.forEach { (name, description) ->
                page.addView(line(),-1,1)
                page.addView(copy(name,24).apply { setPadding(0,px(20),0,px(7)) })
                page.addView(copy(description,17,MUTED).apply { setPadding(0,0,0,px(12)) })
                addRelease(page,catalog.single { it.name == name })
            }
        }
        page.addView(line(),-1,1)
        val shelf = ScrollView(this).apply {
            id = android.R.id.list
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(page)
        }
        val body = if (this is WritingsActivity) {
            book = BookStage(this, shelf, artwork, readerCanvas(), state?.getBoolean("book_open") == true)
            book
        } else shelf
        root.addView(body, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
    }
}