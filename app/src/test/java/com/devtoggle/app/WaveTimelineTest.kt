package com.devtoggle.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveTimelineTest {
    @Test fun coversThenLeaves() {
        for (on in listOf(true, false)) {
            val t = WaveTimeline(on)
            assertEquals(0f, t.cover(0f), 0.001f)
            assertEquals(1f, t.cover(t.closeAt), 0.001f)
            assertEquals(0f, t.cover(t.total), 0.001f)
        }
    }

    @Test fun drawingIsCompleteBeforeItLeavesWhenTurningOn() {
        val t = WaveTimeline(true)
        assertEquals(0f, t.part(100f, 60f, 480f), 0.001f)
        assertEquals(1f, t.part(t.closeAt, 430f, 260f), 0.001f)
    }

    @Test fun turningOffPlaysBackwards() {
        val t = WaveTimeline(false)
        assertEquals(1f, t.part(0f, 60f, 480f), 0.001f)
        assertEquals(0f, t.part(t.closeAt, 60f, 480f), 0.001f)
        assertTrue(t.part(200f, 60f, 480f) > t.part(400f, 60f, 480f))
    }
}
