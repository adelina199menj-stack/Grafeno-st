package com.example.modo_dex

import com.example.modo_dex.focus.DexFocusMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DexFocusMemoryTest {
    @Test
    fun `restores last focused index and id per section independently`() {
        val memory = DexFocusMemory()
        memory.recordIndex("home_lane_popular", 4)
        memory.recordId("home_lane_popular", "fullmetal-alchemist")
        memory.recordIndex("detail_episodes", 27)

        assertEquals(4, memory.getIndex("home_lane_popular"))
        assertEquals("fullmetal-alchemist", memory.getId("home_lane_popular"))
        assertEquals(27, memory.getIndex("detail_episodes"))
        assertEquals(0, memory.getIndex("unknown_section"))
        assertNull(memory.getId("unknown_section"))

        memory.clearSection("home_lane_popular")
        assertEquals(0, memory.getIndex("home_lane_popular"))
        assertEquals(27, memory.getIndex("detail_episodes"))
    }
}
