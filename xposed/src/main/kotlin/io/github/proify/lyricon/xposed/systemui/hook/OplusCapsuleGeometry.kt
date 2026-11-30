/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.xposed.systemui.hook

import android.graphics.Matrix
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import java.lang.reflect.Method

/** Reads visible ColorOS pill bounds in the status bar's window, without changing system views. */
internal class OplusCapsuleGeometry(private val host: View) {
    private val matrix = Matrix()
    private val matrixValues = FloatArray(9)
    private val scratch = RectF()
    private val animatedWidthMethods = mutableMapOf<Class<*>, AnimatedWidthMethods?>()
    private val capsuleChildIds = mutableMapOf<Class<*>, Set<Int>>()

    fun readInto(out: RectF): Boolean {
        out.setEmpty()
        if (!host.isShown) return false
        collect(host, emptySet(), out)
        return !out.isEmpty
    }

    private fun collect(view: View, auxiliaryIds: Set<Int>, out: RectF) {
        if (view.visibility != View.VISIBLE || view.alpha <= 0f) return
        val kind = view.javaClass.simpleName
        if (kind == "CapsuleView" || view.id in auxiliaryIds) {
            readPill(view, kind == "CapsuleView", out)
            return
        }
        if (view is ViewGroup) {
            val ids = if (kind == "CapsuleContainer") capsuleChildIds.getOrPut(view.javaClass) {
                // Mini mode can show these while no full CapsuleView is visible.
                setOf("mimi_view", "left_moon", "right_moon").mapNotNull { name ->
                    view.resources.getIdentifier(name, "id", view.context.packageName).takeIf { it != 0 }
                }.toSet()
            } else auxiliaryIds
            for (i in 0 until view.childCount) collect(view.getChildAt(i), ids, out)
        }
    }

    private fun readPill(view: View, standard: Boolean, out: RectF) {
        if (view.width <= 0 || view.height <= 0) return
        var left = 0
        var right = view.width
        if (standard) {
            // ColorOS 17 animates the drawable bounds without necessarily relaying out the view.
            val methods = animatedWidthMethods.getOrPut(view.javaClass) {
                AnimatedWidthMethods.resolve(view.javaClass)
            }
            val animatedWidth = methods?.read(view)
            when {
                animatedWidth != null && animatedWidth > 0 -> {
                    left = (view.measuredWidth - animatedWidth) / 2
                    right = left + animatedWidth
                }
                animatedWidth == null -> {
                    view.background?.bounds?.takeUnless { it.isEmpty }?.let {
                        left = it.left
                        right = it.right
                    }
                }
            }
        }
        if (right <= left) return
        scratch.set(left.toFloat(), 0f, right.toFloat(), view.height.toFloat())
        mapToWindow(view, scratch)
        out.union(scratch)
    }

    fun mapToWindow(view: View, rect: RectF) {
        matrix.reset()
        view.transformMatrixToGlobal(matrix)
        matrix.mapRect(rect)
    }

    private class AnimatedWidthMethods(val changing: Method, val width: Method) {
        fun read(view: View): Int? = runCatching {
            if (changing.invoke(view) == true) width.invoke(view) as Int else 0
        }.getOrNull()

        companion object {
            fun resolve(type: Class<*>): AnimatedWidthMethods? = runCatching {
                AnimatedWidthMethods(
                    type.getMethod("getWidthChanging"),
                    type.getMethod("getCapsuleDrawableWidth")
                )
            }.getOrNull()
        }
    }

    fun horizontalScale(view: View): Float {
        matrix.reset()
        view.transformMatrixToGlobal(matrix)
        matrix.getValues(matrixValues)
        return kotlin.math.abs(matrixValues[Matrix.MSCALE_X])
    }

    @Suppress("DiscouragedApi")
    companion object {
        fun forStatusBar(statusBar: ViewGroup): OplusCapsuleGeometry? {
            val slot = statusBar.findViewWithTag<View>("status_bar_capsule_container")
            if (slot != null) return OplusCapsuleGeometry(slot)
            // Some ColorOS releases don't tag the plugin slot. Stay within this status bar, not
            // other windows (e.g. the keyguard or an expanded Fluid Cloud card).
            val supported = runCatching {
                statusBar.context.classLoader.loadClass(
                    "com.android.systemui.plugins.statusbar.CapsulePlugin"
                )
            }.isSuccess
            return if (supported) OplusCapsuleGeometry(statusBar) else null
        }
    }
}
