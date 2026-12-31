package com.tmwrath.tmw
import android.text.Spannable
import android.text.style.BackgroundColorSpan
import android.widget.ScrollView
import android.widget.TextView

internal fun cueAt(starts: IntArray, position: Int): Int {
    val hit = starts.binarySearch(position)
    return if (hit >= 0) hit else -hit - 2
}
internal class ReadAlong(private val reader: ScrollView, passages: List<TextView>) {
    private val starts = reader.resources.assets.open("books/read-along.txt").bufferedReader().useLines { lines ->
        lines.map { it.toInt() }.toList().toIntArray()
    }
    private val words = passages.flatMap { view ->
        view.setText(view.text, TextView.BufferType.SPANNABLE)
        Regex("[A-Za-z0-9]+(?:['’][A-Za-z0-9]+)*").findAll(view.text).map { view to it.range }.toList()
    }
    private var active = -1
    private val mark = BackgroundColorSpan(0xff805420.toInt())
    fun clear() {
        (words.getOrNull(active)?.first?.text as? Spannable)?.removeSpan(mark)
        active = -1
    }
    fun show(ms: Int) {
        val index = cueAt(starts,ms)
        if (index == active || words.size != starts.size) return
        clear()
        val (view, range) = words.getOrNull(index) ?: return
        val layout = view.layout ?: return
        if (reader.height == 0) return
        active = index
        (view.text as? Spannable)?.setSpan(mark,range.first,range.last+1,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        val y = view.top + view.totalPaddingTop + layout.getLineTop(layout.getLineForOffset(range.first))
        val offset = y - reader.scrollY
        if (offset !in reader.height/5..reader.height*3/5) {
            val target = (y-reader.height/3).coerceAtLeast(0)
            if (kotlin.math.abs(offset) > reader.height) reader.scrollTo(0,target) else reader.smoothScrollTo(0,target)
        }
    }
}
