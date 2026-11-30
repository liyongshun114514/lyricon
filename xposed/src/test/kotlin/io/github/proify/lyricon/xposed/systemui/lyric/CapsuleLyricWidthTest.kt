/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.xposed.systemui.lyric

import org.junit.Assert.assertEquals
import org.junit.Test

class CapsuleLyricWidthTest {
    private fun width(
        anchor: LyricHorizontalAnchor = LyricHorizontalAnchor.LEFT,
        fixed: Float = 30f,
        pillLeft: Float = 150f,
        pillRight: Float = 250f,
        gap: Float = 8f,
        scale: Float = 1f
    ) = lyricWidthBesideCapsule(fixed, anchor, pillLeft, pillRight, 0f, 400f, gap, 100, scale)

    @Test fun movingPillEdgeIsReflectedInWidth() {
        assertEquals(112, width())
        assertEquals(92, width(pillLeft = 130f))
        assertEquals(142, width(pillLeft = 180f))
    }

    @Test fun changingGapDoesNotRequirePillGeometryToChange() {
        assertEquals(120, width(gap = 0f))
        assertEquals(100, width(gap = 20f))
        assertEquals(0, width(fixed = 140f, gap = 12f))
    }

    @Test fun rightAnchorsUseTheRightPillEdge() {
        assertEquals(112, width(LyricHorizontalAnchor.RIGHT, fixed = 370f))
        assertEquals(62, width(LyricHorizontalAnchor.RIGHT, fixed = 370f, pillRight = 300f))
    }

    @Test fun centerAnchorsLimitBothHalves() {
        assertEquals(60, width(LyricHorizontalAnchor.CENTER))
        assertEquals(64, width(LyricHorizontalAnchor.CENTER, fixed = 110f))
        assertEquals(0, width(LyricHorizontalAnchor.CENTER, fixed = 200f))
    }

    @Test fun overlapClampsToZeroAndPillBehindLyricKeepsNormalWidth() {
        assertEquals(0, width(fixed = 170f))
        assertEquals(100, width(fixed = 260f))
        assertEquals(10, width(fixed = 390f))
    }

    @Test fun convertsScreenSpaceBackToUnscaledLayoutPixels() {
        assertEquals(224, width(scale = 0.5f))
        assertEquals(89, width(gap = 8.3f, scale = 1.25f))
    }
}
