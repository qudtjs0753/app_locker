package com.kbs.applocker.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.children
import androidx.core.view.updatePadding
import androidx.viewpager2.widget.ViewPager2
import com.kbs.applocker.R

/**
 * Pill-style segmented control. Sits on a colored header and pairs with a ViewPager2.
 * White rounded thumb glides under the selected label.
 *
 * Usage:
 *   segmented.setTabs(listOf("앱 차단", "사이트 차단"))
 *   segmented.attachTo(viewPager)
 */
class SegmentedTabs @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val track = View(context).apply {
        background = ContextCompat.getDrawable(context, R.drawable.segmented_track)
    }
    private val thumb = View(context).apply {
        background = ContextCompat.getDrawable(context, R.drawable.segmented_thumb)
        elevation = dp(2f)
    }
    private val labelRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
    }
    private var selected = 0
    private var pager: ViewPager2? = null
    private var pagerCb: ViewPager2.OnPageChangeCallback? = null

    init {
        val padH = dp(4f).toInt()
        val padV = dp(4f).toInt()
        addView(track, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(thumb, LayoutParams(0, 0))
        addView(labelRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        labelRow.updatePadding(left = padH, top = padV, right = padH, bottom = padV)
        minimumHeight = dp(44f).toInt()
    }

    fun setTabs(titles: List<CharSequence>) {
        labelRow.removeAllViews()
        titles.forEachIndexed { idx, t ->
            val tv = TextView(context).apply {
                text = t
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColorStateList(context, R.color.segmented_text))
                textSize = 14f
                isAllCaps = false
                typeface = ResourcesCompat.getFont(context, R.font.pretendard_medium)
                setOnClickListener { selectTab(idx, animate = true, fromUser = true) }
            }
            labelRow.addView(tv, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        post { applyAt(selected.toFloat()) }
    }

    fun attachTo(viewPager: ViewPager2) {
        pagerCb?.let { pager?.unregisterOnPageChangeCallback(it) }
        pager = viewPager
        val cb = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, offsetPx: Int) {
                applyAt(position + offset)
            }
            override fun onPageSelected(position: Int) {
                selected = position
            }
        }
        viewPager.registerOnPageChangeCallback(cb)
        pagerCb = cb
    }

    private fun selectTab(idx: Int, animate: Boolean, fromUser: Boolean) {
        if (idx !in 0 until labelRow.childCount) return
        if (fromUser && pager != null) {
            pager?.setCurrentItem(idx, true)
            return
        }
        if (animate) {
            ValueAnimator.ofFloat(selected.toFloat(), idx.toFloat()).apply {
                duration = 220
                addUpdateListener { applyAt(it.animatedValue as Float) }
                start()
            }
        } else {
            applyAt(idx.toFloat())
        }
        selected = idx
    }

    private fun applyAt(position: Float) {
        if (labelRow.childCount == 0 || labelRow.width == 0) return
        val first = labelRow.getChildAt(0) ?: return
        val tabW = first.width.toFloat()
        val tabH = first.height.toFloat()
        val left = labelRow.paddingLeft + tabW * position
        val top = labelRow.paddingTop.toFloat()
        thumb.layout(left.toInt(), top.toInt(), (left + tabW).toInt(), (top + tabH).toInt())
        val nearest = Math.round(position)
        labelRow.children.forEachIndexed { i, v -> v.isSelected = (i == nearest) }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed) applyAt(selected.toFloat())
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
}
