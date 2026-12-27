package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R

enum class AppTab(val index: Int, val label: String, val iconRes: Int, val desc: String) {
    HOME(0, "Trang chủ", R.drawable.ic_home, "Tab Home"),
    MUSIC(1, "YT Music", R.drawable.ic_music, "Tab Music"),
    RIDER(2, "Xe máy", R.drawable.ic_motorbike, "Tab Rider"),
    LIBRARY(3, "Thư viện", R.drawable.ic_library, "Tab Library"),
    SETTINGS(4, "Cài đặt", R.drawable.ic_settings, "Tab Settings")
}

/**
 * 64dp Material 3 OLED Bottom Navigation Bar with 5 dedicated app tabs & SVG icons.
 */
class BottomNavBar(
    context: Context,
    private val onTabSelected: (AppTab) -> Unit
) : LinearLayout(context) {

    private data class TabView(
        val container: LinearLayout,
        val pill: LinearLayout,
        val icon: ImageView,
        val label: TextView
    )

    private val tabViews = mutableMapOf<AppTab, TabView>()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
        setPadding(UiKit.dp(context, 4), UiKit.dp(context, 6), UiKit.dp(context, 4), UiKit.dp(context, 6))
        elevation = UiKit.dp(context, 10).toFloat()

        for (tab in AppTab.entries) {
            val col = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                contentDescription = tab.desc
                setOnClickListener {
                    selectTab(tab)
                    onTabSelected(tab)
                }
            }
            val pill = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(UiKit.dp(context, 14), UiKit.dp(context, 4), UiKit.dp(context, 14), UiKit.dp(context, 4))
            }
            val icon = UiKit.iconView(context, tab.iconRes, 21, UiKit.COLOR_TEXT_SECONDARY)
            pill.addView(icon)

            val label = TextView(context).apply {
                text = tab.label
                textSize = 11f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                gravity = Gravity.CENTER
                setPadding(0, UiKit.dp(context, 2), 0, 0)
            }

            col.addView(pill, LayoutParams(UiKit.dp(context, 62), UiKit.dp(context, 30)))
            col.addView(label)
            addView(col, LayoutParams(0, UiKit.dp(context, 52), 1f))
            tabViews[tab] = TabView(col, pill, icon, label)
        }

        selectTab(AppTab.HOME)
    }

    fun selectTab(active: AppTab) {
        for ((tab, view) in tabViews) {
            val isSel = tab == active
            if (isSel) {
                view.pill.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 15)
                view.icon.setColorFilter(android.graphics.Color.WHITE)
                view.label.setTextColor(android.graphics.Color.WHITE)
                view.label.setTypeface(null, Typeface.BOLD)
            } else {
                view.pill.background = null
                view.icon.setColorFilter(UiKit.COLOR_TEXT_SECONDARY)
                view.label.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                view.label.setTypeface(null, Typeface.NORMAL)
            }
        }
    }
}
