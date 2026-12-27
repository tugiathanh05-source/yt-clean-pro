package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R

/**
 * Dedicated 56dp Native Top Bar for YT Clean Pro v2.0.0:
 * Brand Shield -> Rounded Search Input + Voice Mic SVG -> Ad Counter -> Sleep Timer -> Account.
 */
class TopBarView(
    context: Context,
    private val onBackClick: () -> Unit = {},
    private val onHomeClick: () -> Unit,
    private val onSearchSubmit: (String) -> Unit,
    private val onVoiceClick: () -> Unit,
    private val onShieldClick: () -> Unit,
    private val onTimerClick: () -> Unit,
    private val onAccountClick: () -> Unit
) : LinearLayout(context) {

    private val searchInput: EditText
    private val adCountText: TextView
    private val timerText: TextView
    private val accountIcon: ImageView
    private val accountDot: View

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
        setPadding(UiKit.dp(context, 10), UiKit.dp(context, 6), UiKit.dp(context, 10), UiKit.dp(context, 6))
        elevation = UiKit.dp(context, 4).toFloat()

        // Back Button (1-tap WebView / Tab Back)
        val backBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Quay lại"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 19, UiKit.COLOR_BORDER, 1)
            setOnClickListener { onBackClick() }
        }
        backBtn.addView(UiKit.iconView(context, R.drawable.ic_arrow_back, 19, UiKit.COLOR_TEXT_PRIMARY))
        addView(backBtn, LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)).apply {
            rightMargin = UiKit.dp(context, 6)
        })

        // YouTube Premium Brand Crest Home Button (42dp)
        val logoBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "YT Clean Pro Home"
            background = UiKit.premiumGradientBg(context, 12)
            setOnClickListener { onHomeClick() }
        }
        logoBtn.addView(UiKit.iconView(context, R.drawable.ic_play, 20, android.graphics.Color.WHITE))
        addView(logoBtn, LayoutParams(UiKit.dp(context, 42), UiKit.dp(context, 36)).apply {
            rightMargin = UiKit.dp(context, 8)
        })

        // Rounded Search Pill
        val searchPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(UiKit.COLOR_SURFACE_CARD)
                cornerRadius = UiKit.dp(context, 22).toFloat()
                setStroke(UiKit.dp(context, 1), UiKit.COLOR_BORDER)
            }
            setPadding(UiKit.dp(context, 10), 0, UiKit.dp(context, 4), 0)
        }

        searchPill.addView(UiKit.iconView(context, R.drawable.ic_search, 18, UiKit.COLOR_TEXT_SECONDARY))

        searchInput = EditText(context).apply {
            hint = "Tìm video, nhạc, podcast..."
            setHintTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 13f
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            contentDescription = "Search YouTube"
            setPadding(UiKit.dp(context, 8), 0, UiKit.dp(context, 4), 0)
            setOnEditorActionListener { v, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                ) {
                    val q = text.toString().trim()
                    if (q.isNotEmpty()) {
                        hideKeyboard(v)
                        onSearchSubmit(q)
                    }
                    true
                } else {
                    false
                }
            }
        }
        searchPill.addView(searchInput, LayoutParams(0, UiKit.dp(context, 40), 1f))

        // Voice Mic SVG inside Search Pill
        val micBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Voice Search"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 18)
            setOnClickListener { onVoiceClick() }
        }
        micBtn.addView(UiKit.iconView(context, R.drawable.ic_mic, 18, UiKit.COLOR_TEXT_PRIMARY))
        searchPill.addView(micBtn, LayoutParams(UiKit.dp(context, 34), UiKit.dp(context, 34)))

        addView(searchPill, LayoutParams(0, UiKit.dp(context, 42), 1f).apply {
            rightMargin = UiKit.dp(context, 6)
        })

        // Ad-Block Counter Chip
        val shieldChip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "AdBlock Counter"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 7), 0, UiKit.dp(context, 7), 0)
            setOnClickListener { onShieldClick() }
        }
        adCountText = TextView(context).apply {
            text = "0"
            textSize = 11f
            setTextColor(UiKit.COLOR_ACCENT_GREEN)
            setTypeface(null, Typeface.BOLD)
        }
        shieldChip.addView(adCountText)
        addView(shieldChip, LayoutParams(LayoutParams.WRAP_CONTENT, UiKit.dp(context, 38)).apply {
            rightMargin = UiKit.dp(context, 5)
        })

        // Sleep Timer Button
        val timerBtn = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "Sleep Timer"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 12)
            setPadding(UiKit.dp(context, 7), 0, UiKit.dp(context, 7), 0)
            setOnClickListener { onTimerClick() }
        }
        timerBtn.addView(UiKit.iconView(context, R.drawable.ic_timer, 18, UiKit.COLOR_ACCENT_AMBER))
        timerText = TextView(context).apply {
            textSize = 11f
            setTextColor(UiKit.COLOR_ACCENT_AMBER)
            setTypeface(null, Typeface.BOLD)
            visibility = View.GONE
            setPadding(UiKit.dp(context, 4), 0, 0, 0)
        }
        timerBtn.addView(timerText)
        addView(timerBtn, LayoutParams(LayoutParams.WRAP_CONTENT, UiKit.dp(context, 38)).apply {
            rightMargin = UiKit.dp(context, 5)
        })

        // Google Account Button (with logged-in indicator dot)
        val accountWrap = android.widget.FrameLayout(context).apply {
            contentDescription = "Google Account"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 19)
            setOnClickListener { onAccountClick() }
        }
        accountIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_account)
            setColorFilter(UiKit.COLOR_TEXT_PRIMARY)
            setPadding(UiKit.dp(context, 7), UiKit.dp(context, 7), UiKit.dp(context, 7), UiKit.dp(context, 7))
        }
        accountWrap.addView(accountIcon, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
        ))
        accountDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(UiKit.COLOR_ACCENT_GREEN)
            }
            visibility = View.GONE
        }
        accountWrap.addView(accountDot, android.widget.FrameLayout.LayoutParams(
            UiKit.dp(context, 9), UiKit.dp(context, 9), Gravity.TOP or Gravity.END
        ).apply {
            topMargin = UiKit.dp(context, 4)
            rightMargin = UiKit.dp(context, 4)
        })
        addView(accountWrap, LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)))
    }

    fun updateAdCount(count: Long) {
        adCountText.text = if (count >= 1000) "${count / 1000}k" else count.toString()
    }

    fun updateTimer(formatted: String?) {
        if (formatted.isNullOrBlank() || formatted == "Tắt") {
            timerText.visibility = View.GONE
        } else {
            timerText.text = formatted
            timerText.visibility = View.VISIBLE
        }
    }

    fun updateAccountLoggedIn(loggedIn: Boolean) {
        accountDot.visibility = if (loggedIn) View.VISIBLE else View.GONE
        accountIcon.setColorFilter(if (loggedIn) UiKit.COLOR_ACCENT_GREEN else UiKit.COLOR_TEXT_PRIMARY)
    }

    fun clearSearchFocus() {
        searchInput.clearFocus()
        hideKeyboard(searchInput)
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
