package com.jeiel85.dagwasang.core

/** One table being served: the sweets taken so far. [log] is an earlier [Serving.log]. */
class Serving(val table: Table, log: String = "") {
    private val sweets = table.sweets
    private val gone = BooleanArray(sweets.size)
    private val taken = ArrayList<Int>()
    private val waiting = ArrayList<Int>()
    /** The rest of a way to the end, as long as nothing else has been taken. */
    private var plan: List<Int> = table.way

    /** The place on the tray the last sweet went to, and whether it made a three that was served. */
    var slot = -1; private set
    var three = false; private set

    init {
        // A log is used only when every sweet in it could have been taken.
        val old = log.split(",").filter { it.isNotEmpty() }.map { it.toIntOrNull() }
        if (!old.all { it != null && take(it) }) reset()
    }

    /** The sweets on the tray, in their places: those of a kind lie together. */
    val tray: List<Int> get() = waiting
    val picks get() = taken.size
    val last get() = taken.lastOrNull()
    val left get() = sweets.size - taken.size
    /** How many threes have been served. */
    val served get() = (taken.size - waiting.size) / 3
    val log get() = taken.joinToString(",")
    val done get() = taken.size == sweets.size && waiting.isEmpty()
    /** The tray is full of sweets that make no three: only taking one back helps. */
    val stuck get() = waiting.size >= Table.SLOTS

    fun gone(i: Int) = gone[i]
    /** Nothing lies on sweet [i], so it can be taken. */
    fun bare(i: Int) = !gone[i] && table.over[i].all { gone[it] }

    private fun put(i: Int) {
        val k = sweets[i].kind; gone[i] = true; taken += i
        val same = waiting.indexOfLast { sweets[it].kind == k }
        slot = if (same < 0) waiting.size else same + 1
        waiting.add(slot, i)
        three = waiting.count { sweets[it].kind == k } == 3
        if (three) waiting.removeAll { sweets[it].kind == k }
    }

    /** Takes sweet [i] to the tray; false when something lies on it, the tray is full, or it is not on the table. */
    fun take(i: Int): Boolean {
        if (i !in sweets.indices || stuck || !bare(i)) return false
        val rest = if (plan.firstOrNull() == i) plan.drop(1) else emptyList()
        put(i); plan = rest
        return true
    }

    /** Puts the last sweet back on the table, and with it a three it made; false when none was taken, or the table is done. */
    fun undo(): Boolean {
        if (taken.isEmpty() || done) return false
        val keep = taken.dropLast(1); reset(); keep.forEach { put(it) }
        plan = if (keep.isEmpty()) table.way else emptyList()
        return true
    }

    fun reset() { gone.fill(false); taken.clear(); waiting.clear(); plan = table.way; slot = -1; three = false }

    /** Takes the next sweet of a way to the end; from a tray with no way on, puts a sweet back instead. False when done. */
    fun hint(): Boolean {
        if (done) return false
        if (plan.isEmpty()) plan = table.solve(gone) ?: return undo()
        val rest = plan.drop(1); put(plan[0]); plan = rest
        return true
    }
}
