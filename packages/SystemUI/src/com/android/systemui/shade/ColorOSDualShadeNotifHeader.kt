/*
 * Copyright (C) 2026 The Infinity X Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.shade

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.view.ViewTreeObserver
import android.view.WindowInsets
import com.android.systemui.statusbar.notification.row.ExpandableNotificationRow
import com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.systemui.res.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ColorOS 17 split notification panel header shown above notifications when Dual Shade + ColorOS
 * QS style are active. Displays date, ColorOS-accented clock, notification settings bell button,
 * compact status icons (Bluetooth, Wi-Fi, Battery %), section title, and circular clear-all (×)
 * button.
 */
class ColorOSDualShadeNotifHeader(
    context: Context,
    private val onNotificationSettingsClick: () -> Unit,
    private val onClearAllClick: () -> Unit,
    private val stack: NotificationStackScrollLayout,
) : FrameLayout(context) {

    private val density get() = resources.displayMetrics.density
    private val tablet = resources.configuration.smallestScreenWidthDp >= 600
    private val columnContainer: LinearLayout
    private val dateView: TextView
    private val clockView: TextView
    private val bellButton: ImageButton
    private val bluetoothIcon: ImageView
    private val wifiIcon: ImageView
    private val batteryText: TextView
    private val sectionTitle: TextView
    private val clearAllButton: ImageButton
    private val bottomClear: ImageButton
    private val stackPosition = IntArray(2)
    private val panelPosition = IntArray(2)
    private val layoutListener = ViewTreeObserver.OnGlobalLayoutListener { alignWithStack() }
    private var silentOnly = false

    private var receiverRegistered = false
    private val statusReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> updateTimeAndDate()
                    Intent.ACTION_BATTERY_CHANGED -> updateBattery(intent)
                    BluetoothAdapter.ACTION_STATE_CHANGED,
                    BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED -> updateConnectivity()
                    ConnectivityManager.CONNECTIVITY_ACTION -> updateConnectivity()
                }
            }
        }

    init {
        clipChildren = false
        clipToPadding = false

        columnContainer =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams =
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                    }
            }
        addView(columnContainer)

        val topRow =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
            }
        columnContainer.addView(topRow)

        val leftCol =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams =
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        topRow.addView(leftCol)

        dateView =
            TextView(context).apply {
                textSize = 13f
                setTextColor(Color.argb(215, 255, 255, 255))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
        leftCol.addView(dateView)

        clockView =
            TextView(context).apply {
                textSize = if (tablet) 39f else 36f
                if (tablet) letterSpacing = -0.035f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                includeFontPadding = false
                setPadding(0, dp(2), 0, 0)
            }
        leftCol.addView(clockView)

        val rightCol =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
            }
        topRow.addView(rightCol)

        bellButton =
            createGlassCircleButton(R.drawable.ic_notification_bell, dp(if (tablet) 48 else 36), dp(if (tablet) 22 else 18)).apply {
                contentDescription = context.getString(R.string.notification_settings_button_description)
                setOnClickListener { onNotificationSettingsClick() }
            }
        rightCol.addView(bellButton)

        val statusRow =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(8) }
            }
        rightCol.addView(statusRow)

        bluetoothIcon =
            ImageView(context).apply {
                setImageResource(R.drawable.ic_bluetooth_connected)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                layoutParams =
                    LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(6) }
            }
        statusRow.addView(bluetoothIcon)

        wifiIcon =
            ImageView(context).apply {
                setImageResource(R.drawable.ic_statusbar_wifi)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                layoutParams =
                    LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
            }
        statusRow.addView(wifiIcon)

        batteryText =
            TextView(context).apply {
                textSize = 13f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
        statusRow.addView(batteryText)

        val sectionRow =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        topMargin = dp(if (tablet) 14 else 18)
                        bottomMargin = dp(4)
                    }
            }
        columnContainer.addView(sectionRow)

        sectionTitle =
            TextView(context).apply {
                text = context.getString(R.string.notification_section_header_alerting)
                textSize = if (tablet) 24f else 20f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                layoutParams =
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        sectionRow.addView(sectionTitle)

        clearAllButton =
            createGlassCircleButton(R.drawable.ic_close, dp(if (tablet) 48 else 30), dp(if (tablet) 20 else 16)).apply {
                contentDescription = context.getString(R.string.accessibility_clear_all)
                setOnClickListener {
                    if (silentOnly) stack.clearSilentNotifications(false, false)
                    else onClearAllClick()
                }
            }
        sectionRow.addView(clearAllButton)

        bottomClear = ImageButton(context).apply {
            contentDescription = context.getString(R.string.accessibility_clear_all)
            setImageResource(R.drawable.ic_close)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0x8876B7FF.toInt(), 0x80968BAB.toInt()),
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), 0x88FFFFFF.toInt())
            }
            visibility = GONE
            setOnClickListener { onClearAllClick() }
        }
        addView(bottomClear, LayoutParams(dp(96), dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        updateLayoutDimensions()
    }

    private fun createGlassCircleButton(iconRes: Int, sizePx: Int, iconSizePx: Int): ImageButton {
        val pad = ((sizePx - iconSizePx) / 2).coerceAtLeast(0)
        return ImageButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(pad, pad, pad, pad)
            background =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(46, 255, 255, 255))
                    setStroke(dp(1).coerceAtLeast(1), Color.argb(76, 255, 255, 255))
                }
        }
    }

    fun updateLayoutDimensions() {
        columnContainer.setPaddingRelative(dp(8), 0, dp(8), 0)
        requestLayout()
    }

    // The stack can be centered or share the screen with QS. Anchor both controls
    // to its actual bounds, excluding the translation already applied during a swipe.
    private fun alignWithStack() {
        if (visibility != VISIBLE || !isShown || stack.width <= 0 || width <= 0) return
        stack.getLocationInWindow(stackPosition)
        getLocationInWindow(panelPosition)
        val left = stackPosition[0] - panelPosition[0] - stack.translationX + translationX
        val targetWidth = stack.width.coerceAtMost(width)
        val lp = columnContainer.layoutParams as LayoutParams
        if (lp.width != targetWidth) {
            lp.width = targetWidth
            columnContainer.layoutParams = lp
        }
        val offset = left + (targetWidth - width) / 2f
        columnContainer.translationX = offset
        bottomClear.translationX = offset
        val insets = rootWindowInsets?.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
        val top = maxOf(insets?.top ?: 0, stackPosition[1] - panelPosition[1] - stack.translationY.toInt())
        setPadding(0, top + dp(6), 0, (insets?.bottom ?: 0) + dp(16))

        var clearable = false
        var onlySilent = true
        var hasRows = false
        for (i in 0 until stack.childCount) {
            val row = stack.getChildAt(i) as? ExpandableNotificationRow ?: continue
            if (row.visibility == GONE) continue
            val entry = row.entryAdapter ?: continue
            hasRows = true
            if (!entry.isAmbient) onlySilent = false
            if (entry.isClearable) clearable = true
        }
        if (silentOnly != (hasRows && onlySilent)) {
            silentOnly = hasRows && onlySilent
            sectionTitle.setText(if (silentOnly) R.string.notification_section_header_gentle
                else R.string.notification_section_header_alerting)
        }
        clearAllButton.visibility = if (clearable) VISIBLE else INVISIBLE
        bottomClear.visibility = if (clearable && tablet) VISIBLE else GONE
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        if (!receiverRegistered) {
            val filter =
                IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_TICK)
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                    addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                    addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
                    addAction(ConnectivityManager.CONNECTIVITY_ACTION)
                }
            context.registerReceiver(statusReceiver, filter)
            receiverRegistered = true
        }
        updateTimeAndDate()
        updateConnectivity()
    }

    override fun onDetachedFromWindow() {
        if (receiverRegistered) {
            context.unregisterReceiver(statusReceiver)
            receiverRegistered = false
        }
        viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
        super.onDetachedFromWindow()
    }

    private fun updateTimeAndDate() {
        val now = Date()
        val locale = Locale.getDefault()
        dateView.text = SimpleDateFormat("EEE, d MMM", locale).format(now)
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        val timeStr = SimpleDateFormat(pattern, locale).format(now)
        val colonIdx = timeStr.indexOf(':')
        val spannable = SpannableStringBuilder(timeStr)
        if (colonIdx > 0) {
            spannable.setSpan(
                ForegroundColorSpan(COLOROS_CLOCK_RED),
                0,
                colonIdx,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            spannable.setSpan(
                ForegroundColorSpan(Color.WHITE),
                colonIdx,
                timeStr.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        } else {
            spannable.setSpan(
                ForegroundColorSpan(Color.WHITE),
                0,
                timeStr.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        clockView.text = spannable
    }

    private fun updateBattery(stickyIntent: Intent?) {
        val intent =
            stickyIntent
                ?: context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level >= 0 && scale > 0) {
            val pct = (level * 100) / scale
            batteryText.text = "$pct%"
        }
    }

    private fun updateConnectivity() {
        val btManager = context.getSystemService(BluetoothManager::class.java)
        val btEnabled = btManager?.adapter?.isEnabled == true
        bluetoothIcon.visibility = if (btEnabled) VISIBLE else GONE

        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        wifiIcon.visibility = if (hasWifi) VISIBLE else GONE
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    companion object {
        private const val COLOROS_CLOCK_RED = 0xFFF2453D.toInt()
    }
}
