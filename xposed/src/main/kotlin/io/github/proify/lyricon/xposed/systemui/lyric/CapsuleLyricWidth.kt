/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.xposed.systemui.lyric

import kotlin.math.floor

internal enum class LyricHorizontalAnchor { LEFT, CENTER, RIGHT }

/** Returns the available screen space, converted back into layout pixels. */
internal fun lyricWidthBesideCapsule(
    fixedEdge: Float,
    alignment: LyricHorizontalAnchor,
    capsuleLeft: Float,
    capsuleRight: Float,
    barLeft: Float,
    barRight: Float,
    gapPx: Float,
    normalWidth: Int,
    screenPxPerLayoutPx: Float = 1f
): Int {
    if (barRight <= barLeft || screenPxPerLayoutPx <= 0f) return 0
    val leftRoom = (fixedEdge - barLeft).coerceAtLeast(0f)
    val rightRoom = (barRight - fixedEdge).coerceAtLeast(0f)
    val leftLimit = fixedEdge - capsuleRight - gapPx
    val rightLimit = capsuleLeft - fixedEdge - gapPx
    val normalPx = normalWidth * screenPxPerLayoutPx
    val space = when (alignment) {
        LyricHorizontalAnchor.LEFT -> when {
            fixedEdge < capsuleLeft -> minOf(rightRoom, rightLimit)
            fixedEdge >= capsuleRight -> minOf(rightRoom, normalPx)
            else -> 0f
        }
        LyricHorizontalAnchor.RIGHT -> when {
            fixedEdge > capsuleRight -> minOf(leftRoom, leftLimit)
            fixedEdge <= capsuleLeft -> minOf(leftRoom, normalPx)
            else -> 0f
        }
        LyricHorizontalAnchor.CENTER -> when {
            fixedEdge < capsuleLeft -> 2 * minOf(leftRoom, rightRoom, rightLimit)
            fixedEdge > capsuleRight -> 2 * minOf(leftRoom, rightRoom, leftLimit)
            else -> 0f
        }
    }
    // Round down so re-layout cannot intrude into the selected gap.
    return floor(space.coerceAtLeast(0f) / screenPxPerLayoutPx).toInt()
}
