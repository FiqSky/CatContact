package com.fiqsky.catcontact.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SplashRevealHelperTest {

    @Test
    fun `computeOriginPoint returns expected coordinates for all 5 origins`() {
        val w = 1080
        val h = 2400

        assertEquals(0 to 2400, SplashRevealHelper.computeOriginPoint(SplashRevealHelper.RevealOrigin.BOTTOM_LEFT, w, h))
        assertEquals(1080 to 2400, SplashRevealHelper.computeOriginPoint(SplashRevealHelper.RevealOrigin.BOTTOM_RIGHT, w, h))
        assertEquals(0 to 0, SplashRevealHelper.computeOriginPoint(SplashRevealHelper.RevealOrigin.TOP_LEFT, w, h))
        assertEquals(1080 to 0, SplashRevealHelper.computeOriginPoint(SplashRevealHelper.RevealOrigin.TOP_RIGHT, w, h))
        assertEquals(540 to 1200, SplashRevealHelper.computeOriginPoint(SplashRevealHelper.RevealOrigin.CENTER, w, h))
    }
}
