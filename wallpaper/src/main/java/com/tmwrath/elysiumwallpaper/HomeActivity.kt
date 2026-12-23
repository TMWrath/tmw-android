package com.tmwrath.tmw

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

internal enum class Section(val label: String, val screen: Class<out Activity>) {
    HOME("Home", HomeActivity::class.java),
    PROJECTS("Projects", ProjectsActivity::class.java),
    WALLPAPERS("Wallpapers", WallpaperSettingsActivity::class.java),
    WRITINGS("Writings", WritingsActivity::class.java),
    UPDATES("App updates", AppUpdatesActivity::class.java)
}

private const val PAPER = 0xff0b0b0d.toInt()
private const val SILVER = 0xffeeedef.toInt()
private const val MUTED = 0xffb9b9c0.toInt()
private fun Activity.px(n: Int) = (resources.displayMetrics.density * n).toInt()
private fun Activity.line() = View(this).apply { setBackgroundColor(0xff39393e.toInt()) }
private fun Activity.copy(value: String, size: Int, ink: Int = SILVER) = TextView(this).apply {
    text = value
    textSize = size.toFloat()
    setTextColor(ink)
    typeface = Typeface.createFromAsset(assets, "fonts/Tinos-Regular.ttf")
    setLineSpacing(0f, 1.13f)
}
private fun Activity.visit(next: Section) {
    startActivity(Intent(this, next.screen).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    if (this !is HomeActivity) finish()
}
private fun Activity.link(next: Section) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = px(64)
    isFocusable = true
    setBackgroundResource(android.R.drawable.list_selector_background)
    addView(copy(next.label, 22), LinearLayout.LayoutParams(0, -2, 1f))
    addView(copy("›", 27, MUTED).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
    setOnClickListener { visit(next) }
}
internal fun Activity.menuButton(current: Section, ink: Int) = ImageButton(this).apply {
    contentDescription = "Open navigation menu"
    setImageResource(R.drawable.ic_navigation)
    setColorFilter(ink)
    setBackgroundResource(android.R.drawable.list_selector_background)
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
    setBackgroundResource(android.R.drawable.list_selector_background)
    setOnClickListener { action() }
    layoutParams = LinearLayout.LayoutParams(-1,-2)
}

class ReadingActivity : PortfolioActivity()
class WritingsActivity : PortfolioActivity() {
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

abstract class PortfolioActivity : UpdateHost() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val home = this is HomeActivity
        val section = when (this) {
            is HomeActivity -> Section.HOME
            is WritingsActivity, is ReadingActivity -> Section.WRITINGS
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
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val margin = px(maxOf(26, (resources.configuration.screenWidthDp - 520)/2))
            setPadding(margin,px(32),margin,px(36))
        }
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
            for (item in listOf(Section.PROJECTS, Section.WALLPAPERS, Section.WRITINGS)) {
                page.addView(line(),-1,1)
                page.addView(link(item))
            }
        } else if (this is WritingsActivity) {
            page.addView(ImageView(this).apply {
                setImageResource(R.drawable.words_cover)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, -1, px(252))
            page.addView(copy("is just words...", 32).apply { setPadding(0,px(24),0,px(6)) })
            page.addView(copy("Tyler Melton", 18, MUTED).apply { setPadding(0,0,0,px(26)) })
            page.addView(line(), -1, 1)
            page.addView(bookAction("Read") { startActivity(Intent(this, ReadingActivity::class.java)) })
            page.addView(line(), -1, 1)
            page.addView(bookAction("Download PDF") { saveBook() })
        } else if (this is ReadingActivity) {
            page.gravity = Gravity.START
            page.addView(bookAction("‹  Writings") { finish() })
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
            page.addView(bookAction("‹  Writings") { finish() })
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
        root.addView(ScrollView(this).apply {
            id = android.R.id.list
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(page)
        }, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
    }
}