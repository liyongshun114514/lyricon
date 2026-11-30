/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.xposed.systemui.lyric

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import io.github.proify.common.android.extensions.crc32
import io.github.proify.common.android.extensions.dp
import io.github.proify.common.android.extensions.isLandScape
import io.github.proify.common.android.extensions.setColorAlpha
import io.github.proify.common.android.extensions.toBitmap
import io.github.proify.lyricon.colorextractor.palette.ColorExtractor
import io.github.proify.lyricon.colorextractor.palette.ColorPaletteResult
import io.github.proify.lyricon.common.util.ResourceMapper
import io.github.proify.lyricon.common.util.ScreenStateMonitor
import io.github.proify.lyricon.lyric.style.BasicStyle
import io.github.proify.lyricon.lyric.style.LyricStyle
import io.github.proify.lyricon.statusbarlyric.StatusBarLyric
import io.github.proify.lyricon.xposed.logger.YLog
import io.github.proify.lyricon.xposed.systemui.hook.ClockViewFinder
import io.github.proify.lyricon.xposed.systemui.hook.OplusCapsuleGeometry
import io.github.proify.lyricon.xposed.systemui.hook.StatusBarColorMonitor
import io.github.proify.lyricon.xposed.systemui.lyric.LyricViewController.isPlaying
import io.github.proify.lyricon.xposed.systemui.util.OnColorChangeListener
import io.github.proify.lyricon.xposed.systemui.util.ViewVisibilityController
import java.io.File

/**
 * 状态栏歌词视图控制器：负责歌词视图的注入、位置锚定及显隐逻辑
 */
@SuppressLint("DiscouragedApi")
class StatusBarViewController(
    val statusBarView: ViewGroup,
    var currentLyricStyle: LyricStyle
) : ScreenStateMonitor.ScreenStateListener {
    companion object {
        const val TAG = "StatusBarViewController"
    }

    val context: Context = statusBarView.context.applicationContext
    val visibilityController: ViewVisibilityController = ViewVisibilityController(statusBarView)
    val lyricView: StatusBarLyric by lazy { createLyricView(currentLyricStyle) }

    private var lastAnchor = ""
    private var lastInsertionOrder = -1
    private var internalRemoveLyricViewFlag = false
    private var lastHighlightView: View? = null
    private var colorMonitorView: View? = null
    private var coverColorPaletteResult: ColorPaletteResult? = null
    private var systemStatusBarColor: SystemStatusBarColor? = null

    private val colorChangeListener = object : OnColorChangeListener {

        private var colorFingerprint: String? = null
        override fun onColorChanged(color: Int, darkIntensity: Float) {
            val colorFingerprint = color.toString() + darkIntensity
            if (colorFingerprint == this.colorFingerprint) return
            this.colorFingerprint = colorFingerprint

            updateStatusColor(SystemStatusBarColor(color, darkIntensity))
        }
    }

    private val onGlobalLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
        applyVisibilityRulesNow()
//        // 无副作用复核:布局事件也是状态栏颜色可能的变更时机(补救观察点)
//        StatusBarColorMonitor.refresh()
    }

    // --- 生命周期与初始化 ---
    fun onCreate() {
        statusBarView.addOnAttachStateChangeListener(statusBarAttachListener)
        statusBarView.viewTreeObserver.addOnGlobalLayoutListener(onGlobalLayoutListener)
        lyricView.addOnAttachStateChangeListener(lyricAttachListener)
        ScreenStateMonitor.addListener(this)
        startObservingCapsule()

        StatusBarColorMonitor.bindStatusBar(statusBarView)
        colorMonitorView = getClockView()
        StatusBarColorMonitor.bindClockView(colorMonitorView)
        StatusBarColorMonitor.addListener(colorChangeListener)

        statusBarView.doOnAttach { checkLyricViewExists() }
        YLog.info(tag = TAG, "Lyric view created for $statusBarView")
    }

    fun onDestroy() {
        statusBarView.removeOnAttachStateChangeListener(statusBarAttachListener)
        statusBarView.viewTreeObserver.removeOnGlobalLayoutListener(onGlobalLayoutListener)
        lyricView.removeOnAttachStateChangeListener(lyricAttachListener)
        ScreenStateMonitor.removeListener(this)
        stopObservingCapsule()
        StatusBarColorMonitor.removeListener(colorChangeListener)
        colorMonitorView?.let { StatusBarColorMonitor.unbindClockView(it) }
        colorMonitorView = null
        YLog.info(tag = TAG, "Lyric view destroyed for $statusBarView")
    }

    // --- 核心业务逻辑 ---

    /**
     * 更新状态栏颜色，内部决定最终颜色
     */
    internal fun updateStatusColor(systemStatusBarColor: SystemStatusBarColor) {
        this.systemStatusBarColor = systemStatusBarColor

        val textStyle = currentLyricStyle.packageStyle.text
        val paletteResult = coverColorPaletteResult

        // 配色写入收敛到视图侧的单一入口：这里只负责决定"用什么颜色"
        lyricView.updateStatusColor {
            darkIntensity = systemStatusBarColor.darkIntensity

            when {
                paletteResult != null
                        && textStyle.enableExtractCoverTextColor
                        && textStyle.enableExtractCoverTextGradient -> {
                    val themeColors = if (isLightMode) {
                        paletteResult.lightModeColors
                    } else {
                        paletteResult.darkModeColors
                    }
                    val gradient = themeColors.swatches

                    color = gradient
                    translucentColor = gradient.map {
                        it.setColorAlpha(0.75f)
                    }.toIntArray()
                }

                paletteResult != null
                        && textStyle.enableExtractCoverTextColor -> {
                    val themeColors = if (isLightMode) {
                        paletteResult.lightModeColors
                    } else {
                        paletteResult.darkModeColors
                    }
                    val primary = themeColors.primary

                    color = intArrayOf(primary)
                    translucentColor = intArrayOf(primary.setColorAlpha(0.75f))
                }

                else -> {
                    color = intArrayOf(systemStatusBarColor.color)
                    translucentColor =
                        intArrayOf(systemStatusBarColor.color.setColorAlpha(0.5f))
                }
            }
        }
    }

    /**
     * 更新歌词样式及位置，若锚点或顺序变化则重新注入视图
     */
    fun updateLyricStyle(lyricStyle: LyricStyle) {
        this.currentLyricStyle = lyricStyle
        val basicStyle = lyricStyle.basicStyle
        capsuleGapDp = basicStyle.colorOsCapsuleGap

        val needUpdateLocation = lastAnchor != basicStyle.anchor
                || lastInsertionOrder != basicStyle.insertionOrder
                || !lyricView.isAttachedToWindow

        if (needUpdateLocation) {
            YLog.info(
                TAG,
                "Lyric location changed: ${basicStyle.anchor}, order ${basicStyle.insertionOrder}"
            )
            updateLocation(basicStyle)
        }
        lyricView.updateStyle(lyricStyle)

        systemStatusBarColor?.let { updateStatusColor(it) }
    }

    fun updateCoverThemeColors(coverFile: File?) {
        coverColorPaletteResult = null
        try {
            val bitmap = coverFile?.toBitmap() ?: return
            ColorExtractor.extractAsync(
                bitmap = bitmap,
                cacheKey = {
                    coverFile.crc32().toString()
                }) {
                coverColorPaletteResult = it
                systemStatusBarColor?.let { updateStatusColor(it) }
                bitmap.recycle()
            }
        } catch (e: Exception) {
            YLog.error(TAG, "Failed to extract cover theme colors", e)
        }
    }

    /**
     * 处理视图注入逻辑：根据 BasicStyle 寻找锚点并插入歌词视图
     */
    private fun updateLocation(baseStyle: BasicStyle) {
        val anchor = baseStyle.anchor
        val anchorId = context.resources.getIdentifier(anchor, "id", context.packageName)
        val anchorView = statusBarView.findViewById<View>(anchorId) ?: return run {
            YLog.error(TAG, "Lyric anchor view $anchor not found")
        }

        val anchorParent = anchorView.parent as? ViewGroup ?: return run {
            YLog.error(TAG, "Lyric anchor parent not found")
        }

        // 标记内部移除，避免触发冗余的 detach 逻辑
        internalRemoveLyricViewFlag = true

        (lyricView.parent as? ViewGroup)?.removeView(lyricView)

        val anchorIndex = anchorParent.indexOfChild(anchorView)

        val lp = lyricView.layoutParams ?: ViewGroup.LayoutParams(
            baseStyle.getWidth(statusBarView.context.isLandScape()).dp,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        // 执行插入：在前或在后
        val targetIndex =
            if (baseStyle.insertionOrder == BasicStyle.INSERTION_ORDER_AFTER) anchorIndex + 1
            else anchorIndex
        anchorParent.addView(lyricView, targetIndex, lp)

        lyricView.updateVisibility()
        lastAnchor = anchor
        lastInsertionOrder = baseStyle.insertionOrder
        internalRemoveLyricViewFlag = false

        YLog.info(TAG, "Lyric injected: anchor $anchor, index $targetIndex")
    }

    fun checkLyricViewExists() {
        if (lyricView.isAttachedToWindow) return
        lastAnchor = ""
        lastInsertionOrder = -1
        updateLyricStyle(currentLyricStyle)
    }

    // --- 辅助方法 ---

    private fun getClockView(): View? = ClockViewFinder.find(statusBarView)

    private var wasPlayingBeforeVisibilityUpdate: Boolean = false

    fun computeShouldApplyPlayingRules(): Boolean {
        return isPlaying && when {
            lyricView.isHiddenByDisabled -> !lyricView.isHideOnLockScreen()
            lyricView.isVisible -> true
            else -> false
        }
    }

    private fun applyVisibilityRulesNow() {
        val isPlaying = computeShouldApplyPlayingRules()
        fun apply() {
            visibilityController.applyVisibilityRules(
                rules = currentLyricStyle.basicStyle.visibilityRules,
                isPlaying = isPlaying
            )
        }

        if (!isPlaying) {
            // 仅在之前是播放状态时才更新（避免重复更新非播放状态的隐藏逻辑）
            if (wasPlayingBeforeVisibilityUpdate) {
                apply()
                wasPlayingBeforeVisibilityUpdate = false
            }
        } else {
            apply()
            wasPlayingBeforeVisibilityUpdate = true
        }
    }

    private fun createLyricView(style: LyricStyle) =
        StatusBarLyric(context, style, getClockView() as? TextView)

    fun highlightView(idName: String?) {
        YLog.info(TAG, "Highlighting view id:$idName")

        lastHighlightView?.background = null
        if (idName.isNullOrBlank()) return

        val id = ResourceMapper.getIdByName(context, idName)
        statusBarView.findViewById<View>(id)?.let { view ->
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor("#FF3582FF".toColorInt())
                cornerRadius = 20.dp.toFloat()
            }
            lastHighlightView = view
        } ?: YLog.error(TAG, "Highlight target $idName not found")
    }

    private val lyricAttachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            YLog.info(TAG, "LyricView attached")
        }

        override fun onViewDetachedFromWindow(v: View) {
            YLog.info(TAG, "LyricView detached")
            if (!internalRemoveLyricViewFlag) {
                checkLyricViewExists()
            } else {
                YLog.info(TAG, "LyricView detached by internal flag")
            }
        }
    }

    private var capsuleGapDp = currentLyricStyle.basicStyle.colorOsCapsuleGap
    private val capsuleGeometry by lazy { OplusCapsuleGeometry.forStatusBar(statusBarView) }
    private val capsuleBounds = RectF()
    private val lyricBounds = RectF()
    private val barBounds = RectF()
    private var capsuleObserver: ViewTreeObserver? = null
    private val capsulePreDraw = ViewTreeObserver.OnPreDrawListener {
        updateColorOsCapsuleLayout()
        true
    }

    private fun startObservingCapsule() {
        if (!statusBarView.isAttachedToWindow || capsuleGeometry == null || capsuleObserver != null) return
        capsuleObserver = statusBarView.viewTreeObserver.also { it.addOnPreDrawListener(capsulePreDraw) }
    }

    private fun stopObservingCapsule() {
        capsuleObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(capsulePreDraw)
        capsuleObserver = null
    }

    fun updateColorOsCapsuleGap(gapDp: Float) {
        if (capsuleGapDp == gapDp) return
        capsuleGapDp = gapDp
        // Schedule a draw even when the song/capsule is static; pre-draw uses the latest gap.
        if (capsuleGeometry != null) statusBarView.postInvalidateOnAnimation()
    }

    /** Status bar draws during capsule layout changes and drawable-only animations. */
    private fun updateColorOsCapsuleLayout() {
        val geometry = capsuleGeometry ?: return
        if (!statusBarView.isAttachedToWindow) return
        val parent = lyricView.parent as? ViewGroup ?: return
        if (!geometry.readInto(capsuleBounds)) {
            lyricView.setOplusCapsuleLayout(false, null)
            return
        }
        if (!lyricView.isLaidOut || !lyricView.isVisible) {
            lyricView.setOplusCapsuleLayout(true, null)
            return
        }
        barBounds.set(
            statusBarView.paddingLeft.toFloat(), 0f,
            (statusBarView.width - statusBarView.paddingRight).toFloat(), statusBarView.height.toFloat()
        )
        geometry.mapToWindow(statusBarView, barBounds)
        if (barBounds.isEmpty) return
        lyricBounds.set(0f, 0f, lyricView.width.toFloat(), lyricView.height.toFloat())
        geometry.mapToWindow(lyricView, lyricBounds)

        val gravity = when (parent) {
            is LinearLayout -> parent.gravity
            is FrameLayout -> (lyricView.layoutParams as? FrameLayout.LayoutParams)?.gravity
                ?.takeIf { it >= 0 } ?: Gravity.START
            else -> Gravity.START
        }
        val alignment = Gravity.getAbsoluteGravity(gravity, parent.layoutDirection) and
                Gravity.HORIZONTAL_GRAVITY_MASK
        val basic = currentLyricStyle.basicStyle
        val gapPx = BasicStyle.normalizeColorOsCapsuleGap(capsuleGapDp) *
                statusBarView.resources.displayMetrics.density
        val normalWidth = basic.getWidth(statusBarView.context.isLandScape()).dp
        val width = lyricWidthBesideCapsule(
            fixedEdge = when (alignment) {
                Gravity.RIGHT -> lyricBounds.right
                Gravity.CENTER_HORIZONTAL -> lyricBounds.centerX()
                else -> lyricBounds.left
            },
            alignment = when (alignment) {
                Gravity.RIGHT -> LyricHorizontalAnchor.RIGHT
                Gravity.CENTER_HORIZONTAL -> LyricHorizontalAnchor.CENTER
                else -> LyricHorizontalAnchor.LEFT
            },
            capsuleLeft = capsuleBounds.left,
            capsuleRight = capsuleBounds.right,
            barLeft = barBounds.left,
            barRight = barBounds.right,
            gapPx = gapPx,
            normalWidth = normalWidth,
            screenPxPerLayoutPx = geometry.horizontalScale(lyricView)
        )
        lyricView.setOplusCapsuleLayout(true, width)
    }

    private val statusBarAttachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = startObservingCapsule()
        override fun onViewDetachedFromWindow(v: View) = stopObservingCapsule()
    }

    override fun onScreenOn() {
        lyricView.updateVisibility()
        lyricView.isSleepMode = false
    }

    override fun onScreenOff() {
        lyricView.updateVisibility()
        lyricView.isSleepMode = true
    }

    override fun onScreenUnlocked() {
        lyricView.updateVisibility()
        lyricView.isSleepMode = false
    }

    fun onDisableStateChanged(shouldHide: Boolean) {
        lyricView.isHiddenByDisabled = shouldHide
    }

    override fun equals(other: Any?): Boolean =
        (this === other) ||
                (other is StatusBarViewController && statusBarView == other.statusBarView)

    override fun hashCode(): Int = 31 * 17 + statusBarView.hashCode()

    data class SystemStatusBarColor(val color: Int, val darkIntensity: Float)
}