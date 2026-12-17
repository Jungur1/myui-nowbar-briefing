package com.jungur1.todobriefing.model

data class CalendarStyle(
    val done:String="check", val open:String="auto", val future:String="count",
    val mark:String="bar", val today:String="border", val height:Int=52,
    val note:String="dot", val sat:String="default", val sun:String="default"
) {
    // null hides every task marker. An empty label keeps the category colors.
    fun label(offset:Long, total:Int, remaining:Int, percent:Boolean):String? {
        if (total<=0) return null
        val left=remaining.coerceIn(0,total)
        val mode=when {
            offset>0 -> future
            offset==0L -> if(left==0) "check" else "auto"
            left==0 -> done
            else -> open
        }
        return when {
            mode=="hide" -> null
            mode=="color" -> ""
            mode=="check" && left==0 -> "✓"
            mode=="percent" || (mode=="auto" && percent) -> "${(total-left)*100L/total}%"
            else -> (if(offset>0 || left==0) total else left).toString()
        }
    }
}
