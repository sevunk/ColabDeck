package com.colabdeck.spike

import org.junit.Test
import org.junit.Assert.*

class ScheduleTest {
    private fun simulate(n:Int, marks:List<Int>) {
        val plan=ScreenSchedule(n)
        assertEquals(marks,plan.samples)
        var now=0L
        for (m in marks) {
            now+=plan.delayMs(m,now)
            assertEquals(m*60000L,now)
            assertEquals(if(m==n) "RECORDED" else null,plan.status(m,now,false,true))
        }
        assertEquals("INTERRUPTED",plan.status(n,now,true,true))
        assertEquals("LOCK LOST",plan.status(n,now,false,false))
        assertEquals("LATE SAMPLE",plan.status(n,now+6000,false,true))
        assertEquals("EARLY SAMPLE",plan.status(n,now-500,false,true))
    }
    @Test fun threeMinutes() = simulate(3,listOf(3))
    @Test fun fifteenMinutes() = simulate(15,listOf(3,15))
    @Test fun thirtyMinutes() = simulate(30,listOf(3,15,30))
}
