package com.hrvballoon

import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameRateTest {
    @Test fun `the next frame is a thirtieth of a second away on 60, 90 and 120 Hz screens`() {
        for (hz in listOf(60, 90, 120)) for (lateMs in listOf(0.0, 3.0)) {
            val vsync = 1000.0 / hz
            assertEquals("$hz Hz, callback $lateMs ms late", 1000.0 / 30, ceil((lateMs + FRAME_DELAY_MS) / vsync) * vsync, 0.01)
        }
    }
}
