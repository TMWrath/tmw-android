package com.tmwrath.tmw

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import androidx.core.view.doOnPreDraw
import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.widget.*
import org.json.JSONObject

/** The single editor, reachable from any launcher and Android's live-wallpaper settings. */
class WallpaperSettingsActivity : Activity() {
    private lateinit var store: WallpaperSettingsStore
    private lateinit var list: LinearLayout
    private var selected: BuiltInWallpaper? = null
    private var draft = mutableMapOf<String, Any>()
    private var draftPreview: WallpaperDraftPreview? = null
    private var galleryTab = "static"
    private var generation = 0
    private lateinit var stage: FrameLayout
    private var gallery: LinearLayout? = null
    private var galleryScroll: ScrollView? = null
    private var origin: ImageView? = null
    private var moving = false
    private var backQueued = false
    private var animator: ValueAnimator? = null
    private var staleGallery = false
    private var savedOffset = 0
    private var uiTheme = WallpaperUiTheme()
    private var settingsScroll: ScrollView? = null
    private val themeWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val themeHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var themeRequest = 0
    private var observingTheme = false
    private val themeObserver = object : android.database.ContentObserver(themeHandler) {
        override fun onChange(selfChange: Boolean) { refreshTheme() }
    }
    private var wallpaperColorListener: WallpaperManager.OnColorsChangedListener? = null
    private fun refreshTheme() {
        if (!observingTheme) return
        val request = ++themeRequest
        themeWorker.execute {
            val resolved = WallpaperUiTheme.load(this)
            runOnUiThread {
                if (observingTheme && request == themeRequest && resolved != uiTheme) {
                    if (moving) { themeHandler.postDelayed({ refreshTheme() }, 500); return@runOnUiThread }
                    if (selected != null) staleGallery = true
                    uiTheme = resolved
                    val y = settingsScroll?.scrollY ?: 0
                    selected?.let { showDesign(it, false) } ?: showGallery()
                    settingsScroll?.post { settingsScroll?.scrollTo(0, y) }
                }
            }
        }
    }
    override fun onStart() {
        super.onStart()
        observingTheme = true
        runCatching { contentResolver.registerContentObserver(WallpaperUiTheme.URI, true, themeObserver) }
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            wallpaperColorListener = WallpaperManager.OnColorsChangedListener { _, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) refreshTheme()
            }.also { WallpaperManager.getInstance(this).addOnColorsChangedListener(it, themeHandler) }
        }
        refreshTheme()
    }
    override fun onStop() {
        observingTheme = false
        themeRequest++
        contentResolver.unregisterContentObserver(themeObserver)
        if (android.os.Build.VERSION.SDK_INT >= 27) wallpaperColorListener?.let {
            WallpaperManager.getInstance(this).removeOnColorsChangedListener(it)
        }
        wallpaperColorListener = null
        super.onStop()
    }
    private val previews = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val pending by lazy { getSharedPreferences("wallpaper_pending",MODE_PRIVATE) }
    private val picking get() = intent.action == android.content.Intent.ACTION_GET_CONTENT
    private fun returnArtwork(item: BuiltInWallpaper) {
        moving = true
        Thread {
            val uri = runCatching {
                val id = resources.getIdentifier(item.drawableName, "drawable", packageName)
                val info = android.util.TypedValue()
                resources.getValue(id, info, true)
                val ext = info.string.toString().substringAfterLast('.').lowercase()
                require(ext in setOf("jpg", "jpeg", "png", "webp"))
                val dir = java.io.File(cacheDir, "picked-art").apply { mkdirs() }
                val file = java.io.File(dir, "${item.drawableName}-$id.$ext")
                if (!file.isFile) {
                    val tmp = java.io.File.createTempFile("img", ".part", dir)
                    try {
                        resources.openRawResource(id).use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }
                        check(tmp.renameTo(file))
                    } finally { tmp.delete() }
                }
                androidx.core.content.FileProvider.getUriForFile(this, "$packageName.updates", file)
            }.getOrNull()
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    moving = false
                    if (uri == null) android.widget.Toast.makeText(this, "Could not share artwork", android.widget.Toast.LENGTH_SHORT).show()
                    else {
                        setResult(RESULT_OK, android.content.Intent().apply {
                            setDataAndType(uri, contentResolver.getType(uri))
                            clipData = android.content.ClipData.newRawUri("Artwork", uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                        finish()
                    }
                }
            }
        }.start()
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        stage = object : FrameLayout(this) {
            override fun dispatchTouchEvent(event: android.view.MotionEvent) = moving || super.dispatchTouchEvent(event)
        }
        setContentView(stage)
        savedOffset = state?.getInt("gallery_offset") ?: 0
        store = WallpaperSettingsStore(this)
        if (!picking) store.ensureDefault()
        galleryTab = state?.getString("gallery_tab") ?: "static"
        val restored = state?.getString("design")?.let { id -> store.designs.firstOrNull { it.drawableName == id } }
        if (restored != null) {
            val json = JSONObject(state.getString("draft") ?: "{}")
            draft = json.keys().asSequence().associateWith { json.get(it) }.toMutableMap()
            showDesign(restored, false)
        } else showGallery()
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("gallery_tab", galleryTab)
        out.putInt("gallery_offset", galleryScroll?.scrollY ?: savedOffset)
        selected?.let { out.putString("design",it.drawableName); out.putString("draft",JSONObject(draft).toString()) }
    }
    override fun onDestroy() { animator?.removeAllListeners(); animator?.cancel(); generation++; previews.shutdownNow(); themeWorker.shutdownNow(); super.onDestroy() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private val regular by lazy { android.graphics.Typeface.createFromAsset(assets, "fonts/Tinos-Regular.ttf") }
    private fun copyView() = TextView(this).apply { typeface = regular }
    private fun panel(color: Int = uiTheme.softPanel, radius: Int = 2) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), uiTheme.stroke)
    }
    private fun page(title: String) {
        if (selected == null) generation++
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18),dp(12),dp(18),dp(18))
            stage.setBackgroundColor(uiTheme.overlay)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0,0,0,dp(8))
        }
        if (selected == null) header.addView(menuButton(Section.WALLPAPERS, uiTheme.text), dp(48), dp(48))
        else header.addView(ImageView(this).apply {
            setImageResource(R.drawable.beast)
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(27), dp(38)))
        header.addView(copyView().apply {
            text = "T.M. WRATH"
            setTextColor(uiTheme.text)
            textSize = if (resources.configuration.screenWidthDp < 360) 16f else 19f
            letterSpacing = 0.17f
            setPadding(dp(12), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(copyView().apply {
            text = if (selected == null) "Done" else "Back"
            textSize = 16f
            setTextColor(uiTheme.text)
            gravity = android.view.Gravity.CENTER
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22ffffff), panel(), null)
            isFocusable = true
            setOnClickListener { if (selected == null) finish() else returnToGallery() }
        }, LinearLayout.LayoutParams(dp(68), dp(48)))
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0,dp(4),0,dp(8))
        }
        val scroll = ScrollView(this).apply { addView(list); isVerticalScrollBarEnabled = false }
        settingsScroll = scroll
        root.addView(header,LinearLayout.LayoutParams(-1,-2))
        root.addView(android.view.View(this).apply { setBackgroundColor(uiTheme.stroke) }, -1, dp(1))
        root.addView(copyView().apply {
            text = title
            textSize = if (selected == null) 32f else 26f
            setTextColor(uiTheme.text)
            setPadding(0, dp(14), 0, dp(8))
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        if (selected == null) {
            val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("static" to "Static", "animated" to "Animated", "tiles" to "Tiles", "auto" to "Auto").filterNot { picking && it.first in listOf("animated","auto") }.forEach { (key, title) ->
                tabs.addView(copyView().apply {
                    text = title
                    textSize = 16f
                    gravity = android.view.Gravity.CENTER
                    isSelected = galleryTab == key
                    setTextColor(if (isSelected) uiTheme.accent else uiTheme.muted)
                    val activeTab = isSelected
                    background = android.graphics.drawable.LayerDrawable(arrayOf(
                        android.graphics.drawable.ColorDrawable(if (activeTab) uiTheme.accent else uiTheme.stroke)
                    )).apply {
                        setLayerHeight(0, dp(if (activeTab) 2 else 1))
                        setLayerGravity(0, android.view.Gravity.BOTTOM or android.view.Gravity.FILL_HORIZONTAL)
                    }
                    isClickable = true; isFocusable = true
                    setOnClickListener { if (galleryTab != key) { galleryTab = key; showGallery() } }
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    bottomMargin = dp(6)
                })
            }
            root.addView(tabs, LinearLayout.LayoutParams(-1, -2))
        }
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        if (selected == null) {
            stage.removeAllViews()
            gallery = root
            galleryScroll = scroll
            staleGallery = false
            origin = null
            draftPreview = null
            if (savedOffset > 0) {
                val offset = savedOffset
                scroll.doOnPreDraw { scroll.scrollTo(0, offset) }
                savedOffset = 0
            }
        } else if (stage.childCount > 0 && stage.getChildAt(stage.childCount - 1) !== gallery) {
            stage.removeViewAt(stage.childCount - 1)
        }
        stage.addView(root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            v.setPadding(dp(18)+bars.left,dp(12)+bars.top,dp(18)+bars.right,dp(18)+bars.bottom)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(root)
    }
    private fun label(value: String, size: Float = 15f) {
        val section = size >= 20f
        list.addView(copyView().apply {
            text = value; textSize = if(section) size else 14f
            setTextColor(if(section) uiTheme.accent else uiTheme.muted)
            if(section) letterSpacing = 0.025f
            setPadding(0,dp(if(section) 8 else 4),0,dp(if(section) 10 else 4))
        })
    }
    private fun button(value: CharSequence, action: () -> Unit) {
        list.addView(copyView().apply {
            text = value; textSize = 16f; setTextColor(uiTheme.text)
            minHeight = dp(52); gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(14),dp(12),dp(14),dp(12))
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22ffffff),panel(),null)
            isClickable = true; isFocusable = true
            setOnClickListener { action() }
        },LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(8) })
    }
    private fun toast(value: String) = Toast.makeText(this,value,Toast.LENGTH_LONG).show()
    private fun android.view.View.labelPreview(item: BuiltInWallpaper, label: String) {
        contentDescription = if (item.madeWithAi) "$label, made with AI" else label
        if (item.madeWithAi) {
            foregroundGravity = android.view.Gravity.LEFT or android.view.Gravity.BOTTOM
            foreground = context.getDrawable(R.drawable.ai_preview_badge)
        }
    }
    private fun gridCell(item: BuiltInWallpaper): android.view.View {
        val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val image = when {
            item.animatedRenderer == BeastLava.ID -> LiveGalleryImage(this,
                store.values(item)["theme_accent"] as? Int ?: BeastLava.COLOR, lava = true)
            item.animatedRenderer == "eden_aura" -> LiveGalleryImage(this,
                store.values(item)["theme_accent"] as? Int ?: EdenAuraContract.ACCENT)
            item.lockedDrawableName != null -> LiveGalleryImage(this, null)
            else -> ImageView(this)
        }.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            labelPreview(item, item.title)
            background = panel()
            clipToOutline = true
            isClickable = true; isFocusable = true
            setOnClickListener { openDesign(item, this) }
        }
        cell.addView(image, LinearLayout.LayoutParams(-1, dp(184)))
        cell.addView(copyView().apply {
            text = item.title + if(store.active.getString("design_id",null) == item.drawableName) " · Selected" else ""
            textSize = 15f; setTextColor(uiTheme.text)
            gravity = android.view.Gravity.CENTER
            setPadding(dp(6),dp(8),dp(6),dp(8))
            isClickable = true; isFocusable = true
            setOnClickListener { openDesign(item, image) }
        }, LinearLayout.LayoutParams(-1, -2))
        if (item.animatedRenderer == null) {
            val ticket = generation
            previews.execute {
                fun decode(name: String): android.graphics.Bitmap? {
                    val id = resources.getIdentifier(name, "drawable", packageName)
                    if (id == 0) return null
                    return BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply {
                        inSampleSize = if (item.lockedDrawableName == null) 4 else 2
                    })
                }
                val home = decode(item.drawableName)
                val lock = item.lockedDrawableName?.let { decode(it) }
                runOnUiThread {
                    if (ticket == generation && !isDestroyed) {
                        image.setImageBitmap(home)
                        if (image is LiveGalleryImage) image.lockFrame = lock
                    } else {
                        home?.recycle()
                        lock?.recycle()
                    }
                }
            }
        }
        if (!picking) {
            val id = item.drawableName
            cell.addView(copyView().apply {
                fun refresh() { text = if (id in playlist.ids) "✓ In playlist" else "+ Playlist" }
                refresh(); textSize = 14f; gravity = android.view.Gravity.CENTER
                minHeight = dp(46); background = panel(); setTextColor(uiTheme.accent); isFocusable = true
                setOnClickListener {
                    val items = playlist.ids
                    playlist.update(if (id in items) items-id else items+id)
                    refresh()
                }
            },LinearLayout.LayoutParams(-1,-2))
        }
        return cell
    }
    private fun openDesign(item: BuiltInWallpaper, image: ImageView) {
        if (moving || selected != null) return
        if (picking) { returnArtwork(item); return }
        moving = true
        origin = image
        gallery?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        showDesign(item)
        val editor = stage.getChildAt(stage.childCount - 1)
        editor.alpha = 0f
        editor.doOnPreDraw {
            if (!isDestroyed) animateDesign(true)
        }
    }

    private fun returnToGallery() {
        if (moving) { backQueued = true; return }
        if (gallery == null || origin == null) { showGallery(); return }
        moving = true
        animateDesign(false)
    }

    @Deprecated("Activity back dispatch")
    override fun onBackPressed() {
        if (selected != null) returnToGallery() else super.onBackPressed()
    }

    private fun animateDesign(opening: Boolean) {
        val grid = requireNotNull(gallery)
        val tile = requireNotNull(origin)
        val preview = requireNotNull(draftPreview)
        val editor = stage.getChildAt(stage.childCount - 1) as LinearLayout
        grid.visibility = View.VISIBLE
        editor.alpha = 1f
        val visible = opening || preview.getGlobalVisibleRect(android.graphics.Rect())
        val flight = if (visible) WallpaperFlight(stage, tile, preview) else null
        if (flight != null) {
            tile.visibility = View.INVISIBLE
            preview.visibility = View.INVISIBLE
            stage.overlay.add(flight)
            flight.layout(0, 0, stage.width, stage.height)
        }
        val drop = dp(22)
        fun pose(t: Float) {
            val frame = coverFrame(t)
            grid.alpha = frame.grid
            flight?.travel = frame.travel
            for (i in 0 until editor.childCount - 1) editor.getChildAt(i).alpha = frame.panel
            if (!visible) preview.alpha = frame.panel
            for (i in 1 until list.childCount) {
                val reveal = if (i <= 2) frame.panel else frame.words
                list.getChildAt(i).apply {
                    alpha = reveal
                    translationY = -drop * (1f - reveal)
                }
            }
        }
        fun finishMotion() {
            if (flight != null) stage.overlay.remove(flight)
            tile.visibility = View.VISIBLE
            preview.visibility = View.VISIBLE
            moving = false
            animator = null
            val queued = backQueued
            backQueued = false
            if (opening) {
                grid.visibility = View.INVISIBLE
                if (queued) returnToGallery()
            } else {
                stage.removeView(editor)
                grid.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                settingsScroll = galleryScroll
                list = requireNotNull(galleryScroll).getChildAt(0) as LinearLayout
                selected = null
                draftPreview = null
                origin = null
                if (staleGallery) {
                    savedOffset = galleryScroll?.scrollY ?: 0
                    showGallery()
                }
            }
        }
        val start = if (opening) 0f else 1f
        val end = 1f - start
        if (android.os.Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
            pose(end); finishMotion(); return
        }
        pose(start)
        animator = ValueAnimator.ofFloat(start, end).apply {
            duration = if (opening) 480L else 360L
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { pose(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finishMotion()
            })
        }
        animator?.start()
    }

    private val playlist by lazy { WallpaperPlaylist(applicationContext) }
    private fun showAuto(active: Boolean) {
        val ids = playlist.ids
        val running = active && playlist.enabled
        label("Auto wallpaper", 23f)
        label("Add your photos or tap + Playlist under any T.M. Wrath design. Choose at least two wallpapers. Photos stay on this device.")
        button("+  Add photos from device") {
            try {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE)
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }, 42)
            } catch (_: android.content.ActivityNotFoundException) { toast("No image picker available") }
        }
        button(if (playlist.shuffle) "Order  ·  Shuffle" else "Order  ·  In sequence") {
            playlist.prefs.edit().putBoolean("shuffle",!playlist.shuffle).apply()
            showGallery()
        }
        val options = linkedMapOf(1 to "1 minute",5 to "5 minutes",15 to "15 minutes",30 to "30 minutes",
            60 to "1 hour", 180 to "3 hours",360 to "6 hours",720 to "12 hours",1440 to "1 day")
        button("Change every  ·  ${options[playlist.minutes]}") {
            android.app.AlertDialog.Builder(this).setTitle("Change every")
                .setSingleChoiceItems(options.values.toTypedArray(), options.keys.indexOf(playlist.minutes)) { dialog, index ->
                    playlist.setInterval(options.keys.elementAt(index)); dialog.dismiss(); showGallery()
                }.show()
        }
        if (running) {
            button("Pause rotation") { playlist.enable(false); showGallery() }
            button("Next wallpaper") { playlist.advance(); showGallery() }
        } else if (ids.size >= 2) {
            button(if (active) "Start rotation" else "Preview and start rotation") {
                val first = playlist.current?.takeIf { it in ids } ?: ids.first()
                if (active) {
                    playlist.select(first); playlist.enable(true); showGallery()
                } else {
                    draft = playlist.values(first).toMutableMap(); beginPreview(43)
                }
            }
        }
        label("Playlist  ·  ${ids.size}",22f)
        if (ids.isEmpty()) label("Your playlist is empty.")
        ids.forEachIndexed { index,id ->
            val item = playlist.design(id)
            val title = item?.title ?: "My photo"
            val row = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            val thumb = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = panel(); clipToOutline = true }
            row.addView(thumb,dp(54),dp(68))
            val ticket = generation
            previews.execute {
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8; inScaled = false }
                val bitmap = if (item == null) android.graphics.BitmapFactory.decodeFile(playlist.photo(id).path,opts)
                    else android.graphics.BitmapFactory.decodeResource(resources,resources.getIdentifier(id,"drawable",packageName),opts)
                runOnUiThread { if (generation == ticket) thumb.setImageBitmap(bitmap) else bitmap?.recycle() }
            }
            row.addView(copyView().apply {
                text = "${index+1}.  $title" + if (active && playlist.current == id) "\nCurrent" else ""
                setTextColor(uiTheme.text); textSize = 15f; setPadding(dp(10),0,0,0)
            },LinearLayout.LayoutParams(0,-2,1f))
            fun control(symbol: String, description: String, action: () -> Unit) {
                row.addView(copyView().apply {
                    text = symbol; textSize = 22f; gravity = android.view.Gravity.CENTER
                    contentDescription = "$description $title ${index+1}"; setTextColor(uiTheme.accent)
                    isFocusable = true
                    setOnClickListener {
                        savedOffset = galleryScroll?.scrollY ?: 0
                        action(); showGallery()
                    }
                },dp(46),dp(52))
            }
            fun move(to: Int) = playlist.update(ids.toMutableList().apply { removeAt(index); add(to,id) })
            if (index > 0) control("↑","Move up") { move(index-1) }
            if (index < ids.lastIndex) control("↓","Move down") { move(index+1) }
            control("×","Remove") { playlist.update(ids-id) }
            list.addView(row,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(10) })
        }
    }

    private fun importPhotos(data: Intent) {
        val uris = buildSet {
            data.data?.let { add(it) }
            data.clipData?.let { clips -> repeat(clips.itemCount) { clips.getItemAt(it).uri?.let { uri -> add(uri) } } }
        }
        if (uris.isEmpty()) return
        toast("Adding photos…")
        val queue = playlist
        Thread {
            val added = uris.mapNotNull(queue::importPhoto)
            runOnUiThread {
                queue.update(queue.ids + added)
                if (!isDestroyed && !isFinishing) {
                    toast("Added ${added.size} of ${uris.size} photos")
                    if (galleryTab == "auto") showGallery()
                }
            }
        }.start()
    }

    private fun showGallery() {
        selected = null
        page(if (picking) "Choose artwork" else "Wallpapers")
        val active = WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName
        val themeName = when {
            uiTheme.linked && uiTheme.colorMatch -> "Elysium Home · Color Match"
            uiTheme.linked -> "Elysium Home"
            else -> "Silver"
        }
        label(if (picking) "Tap an image to share a copy" else if (active) "Active on this device  /  $themeName" else "Preview only  /  $themeName")
        if (galleryTab == "auto") { showAuto(active); return }
        val sections = when (galleryTab) {
            "animated" -> listOf("Live designs" to WallpaperGalleryCatalog.animated.filter { it.animatedRenderer != BeastLava.ID || android.os.Build.VERSION.SDK_INT >= 33 })
            "tiles" -> listOf("Patterns" to WallpaperGalleryCatalog.tiles)
            else -> listOf("Artwork" to WallpaperGalleryCatalog.presets)
        }
        sections.forEach { (heading,items) ->
            label(heading,23f)
            var row: LinearLayout? = null
            items.forEachIndexed { index, item ->
                if (index % 2 == 0) {
                    row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                }
                row?.addView(gridCell(item), LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginEnd = if (index % 2 == 0) dp(12) else 0
                })
            }
        }
    }
    private fun showDesign(item: BuiltInWallpaper, reload: Boolean = true) {
        selected = item
        if(reload) draft = store.values(item).toMutableMap()
        page(item.title)
        draftPreview = WallpaperDraftPreview(this, item) { draft }.apply {
            labelPreview(item, "Wallpaper result preview")
            background = panel(); clipToOutline = true
        }
        val metrics = resources.displayMetrics
        val previewHeight = dp(300)
        val previewWidth = (previewHeight.toFloat() * metrics.widthPixels / metrics.heightPixels).toInt()
        list.addView(draftPreview, LinearLayout.LayoutParams(previewWidth, previewHeight).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; bottomMargin = dp(12)
        })
        item.description?.let { label(it) }
        label("Live result preview. Changes appear here without changing your applied wallpaper.")
        label("Appearance",22f)
        if(item.animatedRenderer != null) {
            label("Accent color")
            val colors = if (item.animatedRenderer == BeastLava.ID) listOf(BeastLava.COLOR) + ThemeAccentPalette.colors else ThemeAccentPalette.colors
            colors.forEach { color ->
                val hex = Integer.toHexString(color).takeLast(6).uppercase()
                val selected = draft["theme_accent"] == color
                val labelText = SpannableString("●  #$hex${if (selected) " · Selected" else ""}")
                labelText.setSpan(ForegroundColorSpan(color), 0, 1, 0)
                button(labelText) {
                    draft["theme_accent"] = color
                    showDesign(item, false)
                }
            }
        } else if(item.lockedDrawableName == null) {
            slider("Zoom", "wallpaper_zoom_percent",100,200)
            slider("Horizontal position", "wallpaper_horizontal_position",0,100)
            val tiled = draft["wallpaper_tile"] == true
            button(if(tiled) "Tiling: on" else "Tiling: off") { draft["wallpaper_tile"] = !tiled; showDesign(item,false) }
            if(tiled) {
                label("Portrait grid",20f)
                slider("Columns","wallpaper_tile_portrait_columns",1,8); slider("Rows","wallpaper_tile_portrait_rows",1,8)
                label("Landscape grid",20f)
                slider("Columns","wallpaper_tile_landscape_columns",1,8); slider("Rows","wallpaper_tile_landscape_rows",1,8)
            }
        } else label("Lock-aware design: illuminated at home, dark on the lock screen. Android controls which screens receive this wallpaper.")
        button("Reset this design's draft") { draft = store.defaults(item).toMutableMap(); showDesign(item,false) }
        button("Save design settings") {
            staleGallery = true
            store.save(item.drawableName,draft)
            if(store.active.getString("design_id",null) == item.drawableName) store.select(draft)
            toast("Settings saved" )
        }
        button("Preview and apply with Android") { beginPreview() }
    }
    private fun slider(title: String, key: String, min: Int, max: Int) {
        val value = (draft[key] as? Int ?: min).coerceIn(min,max)
        val text = copyView().apply { setTextColor(uiTheme.text); textSize = 16f; this.text = "$title: $value" }; list.addView(text)
        list.addView(SeekBar(this).apply {
            this.max = max-min; progress = value-min; contentDescription = title
            val tint = android.content.res.ColorStateList.valueOf(uiTheme.accent)
            progressTintList = tint; thumbTintList = tint
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.argb(60,255,255,255))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(v: SeekBar?, progress: Int, fromUser: Boolean) { if(fromUser) { draft[key]=progress+min; text.text="$title: ${progress+min}"; draftPreview?.invalidate() } }
                override fun onStartTrackingTouch(v: SeekBar?) {}
                override fun onStopTrackingTouch(v: SeekBar?) {}
            })
        })
    }
    private fun beginPreview(request: Int = 31) {
        WallpaperSettingsStore.replace(pending,draft)
        try { startActivityForResult(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,ComponentName(this,ElysiumWallpaperService::class.java)),request) }
        catch (_: Exception) { pending.edit().clear().commit(); toast("This device does not provide a live wallpaper preview.") }
    }
    @Deprecated("Legacy Activity result bridge")
    override fun onActivityResult(requestCode: Int,resultCode: Int,data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if (requestCode == 42) {
            if (resultCode == RESULT_OK && data != null) importPhotos(data)
            return
        }
        if(requestCode != 31 && requestCode != 43) return
        if(resultCode == RESULT_OK && pending.contains("wallpaper_source_kind")) {
            val values = pending.all.filterValues { it != null }.mapValues { it.value!! }
            playlist.enable(requestCode == 43)
            store.select(values)
            if (requestCode == 31) (values["design_id"] as? String)?.let { store.save(it,values) }
            else showGallery()
            toast("Wallpaper applied")
        }
        pending.edit().clear().commit()
    }
}