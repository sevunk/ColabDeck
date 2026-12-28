package com.colabdeck.spike

internal class ScreenSchedule(val minutes: Int) {
    private val stops = listOf(3,15,30)
    init { require(minutes in stops) }
    val samples = stops.filter { it<=minutes }
    fun delayMs(mark:Int,elapsed:Long):Long = (mark*60000L-elapsed).coerceAtLeast(0)
    fun status(mark:Int,elapsed:Long,interactive:Boolean,locked:Boolean):String? = when {
        interactive -> "INTERRUPTED"
        !locked -> "LOCK LOST"
        elapsed > mark*60000L+5000 -> "LATE SAMPLE"
        elapsed < mark*60000L -> "EARLY SAMPLE"
        mark == minutes -> "RECORDED"
        else -> null
    }
}
