package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.ytclean.pro.R
import com.ytclean.pro.audio.AudioEffectsManager
import com.ytclean.pro.data.AppPrefs

interface SettingsActions {
    fun onGoogleLogin()
    fun onGoogleLogout()
    fun onSyncConfig()
    fun onPickEq()
    fun onPickSleepTimer()
    fun onPickKeywords()
    fun onPickHelmetBluetooth()
    fun onToggleSpeedVolume(enabled: Boolean)
    fun onToggleShakeSkip(enabled: Boolean)
    fun onPickVoiceAnnouncer()
    fun onExportJson()
    fun onImportJson()
    fun onCheckUpdate()
}

/**
 * Dedicated Native Settings Tab (Tab 5):
 * Grouped OLED Material 3 Cards covering Google Account, Adblock, Audio/Background,
 * Motorbike Settings, and Backup/Updates.
 */
class SettingsTabView(
    context: Context,
    private val prefs: AppPrefs,
    private val actions: SettingsActions
) : ScrollView(context) {

    private val root: LinearLayout

    init {
        setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        isFillViewport = true
        root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 16), UiKit.dp(context, 14), UiKit.dp(context, 16), UiKit.dp(context, 28))
        }
        addView(root)
    }

    fun rebuild(isGoogleLoggedIn: Boolean, timerLabel: String) {
        root.removeAllViews()

        // CARD 1: GOOGLE ACCOUNT
        val accountCard = createCard(R.drawable.ic_account, "TÀI KHOẢN GOOGLE")
        accountCard.addView(actionRow(
            if (isGoogleLoggedIn) "Đã đăng nhập Google (Đổi / Quản lý tài khoản)" else "Đăng nhập tài khoản Google (Đã fix lỗi WebView)",
            if (isGoogleLoggedIn) "Trạng thái: Đã đồng bộ Cookie bền vững" else "Đăng nhập để đồng bộ Kênh đăng ký & Playlist",
            UiKit.COLOR_ACCENT_GREEN
        ) { actions.onGoogleLogin() })
        if (isGoogleLoggedIn) {
            accountCard.addView(actionRow(
                "Đăng xuất tài khoản Google",
                "Xóa sạch cookie phiên đăng nhập trên thiết bị này",
                UiKit.COLOR_ACCENT_RED
            ) { actions.onGoogleLogout() })
        }
        root.addView(accountCard, cardLp())

        // CARD 2: ADBLOCK & CLEAN UI
        val adCard = createCard(R.drawable.ic_shield, "CHẶN QUẢNG CÁO & GIAO DIỆN SẠCH")
        adCard.addView(switchRow("Chặn quảng cáo 3 lớp (Đã chặn: ${prefs.blockedCount})", prefs.adBlockEnabled) {
            prefs.adBlockEnabled = it; actions.onSyncConfig()
        })
        adCard.addView(switchRow("SponsorBlock (Tự tua tài trợ/intro/outro)", prefs.sponsorBlockEnabled) {
            prefs.sponsorBlockEnabled = it; actions.onSyncConfig()
        })
        adCard.addView(switchRow("Return YouTube Dislike (Hiện số Dislike)", prefs.rydEnabled) {
            prefs.rydEnabled = it; actions.onSyncConfig()
        })
        adCard.addView(switchRow("Giao diện Đen Tuyền AMOLED", prefs.amoledBlackEnabled) {
            prefs.amoledBlackEnabled = it; actions.onSyncConfig()
        })
        adCard.addView(switchRow("Ẩn YouTube Shorts", prefs.hideShorts) {
            prefs.hideShorts = it; actions.onSyncConfig()
        })
        adCard.addView(switchRow("Ẩn Bình luận", prefs.hideComments) {
            prefs.hideComments = it; actions.onSyncConfig()
        })
        adCard.addView(switchRow("Ẩn Thẻ đề xuất cuối video", prefs.hideEndCards) {
            prefs.hideEndCards = it; actions.onSyncConfig()
        })
        adCard.addView(actionRow(
            "Lọc Kênh / Từ khóa bị chặn",
            prefs.blockedKeywords.ifBlank { "Chưa thiết lập từ khóa lọc" }
        ) { actions.onPickKeywords() })
        root.addView(adCard, cardLp())

        // CARD 3: BACKGROUND, AUDIO & EQ
        val audioCard = createCard(R.drawable.ic_equalizer, "PHÁT NỀN · YOUTUBE PREMIUM · ÂM THANH PRO")
        audioCard.addView(switchRow("Tự chuyển video / bài tiếp theo (Auto-Next)", prefs.autoNextEnabled) {
            prefs.autoNextEnabled = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Phát nền khi tắt màn hình", prefs.backgroundPlayEnabled) {
            prefs.backgroundPlayEnabled = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Tiếp tục xem đúng giây đang dở (Continue Watching)", prefs.continueWatchingEnabled) {
            prefs.continueWatchingEnabled = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Ánh sáng xung quanh khung video (Ambient Mode)", prefs.ambientModeEnabled) {
            prefs.ambientModeEnabled = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Cân bằng âm lượng (Stable Volume)", prefs.stableVolumeEnabled) {
            prefs.stableVolumeEnabled = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Tự động PiP khi bấm nút Home", prefs.autoPipEnabled) {
            prefs.autoPipEnabled = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Chỉ nghe Audio (Tiết kiệm 70% 4G)", prefs.audioOnlyMode) {
            prefs.audioOnlyMode = it; actions.onSyncConfig()
        })
        val eqName = AudioEffectsManager.Preset.entries.find { it.id == prefs.eqPreset }?.label ?: "Mặc định"
        audioCard.addView(actionRow("Bộ lọc Equalizer & Chống Gió", "Đang chọn: $eqName") { actions.onPickEq() })
        audioCard.addView(actionRow("Hẹn giờ tắt mượt (Fade-out 10s)", "Trạng thái: $timerLabel") { actions.onPickSleepTimer() })
        audioCard.addView(switchRow("Chế độ Ẩn danh (Không lưu lịch sử cục bộ)", prefs.incognitoMode) {
            prefs.incognitoMode = it; actions.onSyncConfig()
        })
        audioCard.addView(switchRow("Lắc điện thoại để qua bài", prefs.shakeToSkipEnabled) {
            prefs.shakeToSkipEnabled = it; actions.onToggleShakeSkip(it)
        })
        root.addView(audioCard, cardLp())

        // CARD 4: MOTORBIKE RIDER SETTINGS
        val riderCard = createCard(R.drawable.ic_motorbike, "CÀI ĐẶT CHUYÊN DỤNG ĐI XE MÁY")
        riderCard.addView(switchRow("Nghe 1 Tai An Toàn (Gộp Mono L+R)", prefs.monoMixEnabled) {
            prefs.monoMixEnabled = it; actions.onSyncConfig()
        })
        riderCard.addView(switchRow("Phím cứng Vol+/Vol- (Nhấn giữ qua/lùi bài)", prefs.volumeLongPressTrackControl) {
            prefs.volumeLongPressTrackControl = it
        })
        riderCard.addView(switchRow("Tự phát/dừng theo Bluetooth Mũ Bảo Hiểm", prefs.autoResumeOnHelmetBt) {
            prefs.autoResumeOnHelmetBt = it
        })
        riderCard.addView(actionRow(
            "Chọn Tai nghe Bluetooth / Intercom Mũ",
            prefs.helmetBluetoothName.ifBlank { "Áp dụng cho mọi tai nghe Bluetooth" }
        ) { actions.onPickHelmetBluetooth() })
        riderCard.addView(switchRow("Tự tăng/giảm Âm lượng theo Tốc độ GPS", prefs.speedAdaptiveVolume) {
            prefs.speedAdaptiveVolume = it; actions.onToggleSpeedVolume(it)
        })
        riderCard.addView(actionRow(
            "Đọc Giờ & Cảnh Báo Pin (Giọng Tiếng Việt)",
            if (prefs.voiceTimeIntervalMin == 0) "Nhắc giờ: Tắt · Cảnh báo pin yếu: Bật" else "Nhắc giờ mỗi ${prefs.voiceTimeIntervalMin} phút"
        ) { actions.onPickVoiceAnnouncer() })
        root.addView(riderCard, cardLp())

        // CARD 5: BACKUP & UPDATES
        val sysCard = createCard(R.drawable.ic_settings, "SAO LƯU & CẬP NHẬT")
        sysCard.addView(actionRow("Sao lưu toàn bộ cài đặt (JSON)", "Xuất Bookmark, Hàng chờ, Playlist & cấu hình") { actions.onExportJson() })
        sysCard.addView(actionRow("Khôi phục cài đặt từ file JSON", "Nhập lại cấu hình đã lưu trước đó") { actions.onImportJson() })
        sysCard.addView(actionRow("Kiểm tra bản cập nhật GitHub Release", "Phiên bản hiện tại: YT Clean Pro v3.2.0") { actions.onCheckUpdate() })
        root.addView(sysCard, cardLp())
    }

    private fun createCard(iconRes: Int, title: String): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardBg(context, 16)
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 14), UiKit.dp(context, 14), UiKit.dp(context, 10))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiKit.dp(context, 8))
        }
        header.addView(UiKit.iconView(context, iconRes, 18, UiKit.COLOR_ACCENT_RED))
        header.addView(TextView(context).apply {
            text = title
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 8), 0, 0, 0)
        })
        card.addView(header)
        return card
    }

    private fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): Switch {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = android.content.res.ColorStateList(states, intArrayOf(UiKit.COLOR_ACCENT_GREEN, UiKit.COLOR_TEXT_SECONDARY))
        val trackColors = android.content.res.ColorStateList(states, intArrayOf(0x6622C55E, UiKit.COLOR_SURFACE_MUTED))
        return Switch(context).apply {
            text = label
            isChecked = checked
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            textSize = 14f
            thumbTintList = thumbColors
            trackTintList = trackColors
            setPadding(0, UiKit.dp(context, 10), 0, UiKit.dp(context, 10))
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        }
    }

    private fun actionRow(
        title: String,
        subtitle: String,
        titleColor: Int = UiKit.COLOR_TEXT_PRIMARY,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 12)
            setPadding(UiKit.dp(context, 12), UiKit.dp(context, 10), UiKit.dp(context, 12), UiKit.dp(context, 10))
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = title
                textSize = 14f
                setTextColor(titleColor)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                setPadding(0, UiKit.dp(context, 2), 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(context, 4)
                bottomMargin = UiKit.dp(context, 6)
            }
        }
    }

    private fun cardLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 14) }
    }
}
