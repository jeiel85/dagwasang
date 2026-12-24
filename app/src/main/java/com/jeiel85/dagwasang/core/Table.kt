package com.jeiel85.dagwasang.core

import kotlin.random.Random

/** One sweet on the table: its left top corner in half sweets, the layer it lies in, and its kind. */
class Sweet(val x: Int, val y: Int, val layer: Int, val kind: Int)

/** Table [number]: sweets heaped in layers, to be served three of a kind at a time. The number seeds it, so it is the same for everyone. */
class Table(val number: Int) {
    val kinds = (4 + (number - 1) / 3).coerceAtMost(KINDS)
    /** How many sweets may wait on the tray along [way]; a player who takes them in another order has the rest of the seven places to spare. */
    val hold = if (number <= 3) 3 else if (number <= 21) 4 else 5
    /** In the order they are drawn: lower layers first. */
    val sweets: List<Sweet>
    /** For every sweet, the sweets that lie on it. */
    val over: List<IntArray>
    /** An order in which the whole table can be served. */
    val way: List<Int>
    /** The size of the table in half sweets. */
    val wide: Int
    val tall: Int

    init {
        val random = Random(number * 7919L + 29)
        val count = (12 + 6 * ((number - 1) / 3)).coerceAtMost(72)
        val layers = if (count <= 18) 2 else if (count <= 42) 3 else 4
        // The smallest table whose full heap holds a fifth more than is needed: what is too many is taken off below.
        val (cols, rows) = SIZES.first { (c, r) -> (0 until layers).sumOf { (c - it) * (r - it) } * 5 >= count * 6 }
        wide = cols * 2; tall = rows * 2
        // A full heap: every layer lies half a sweet in from the one below, so a sweet rests on four.
        val heap = ArrayList<IntArray>()
        for (z in 0 until layers) for (j in 0 until rows - z) for (i in 0 until cols - z) heap += intArrayOf(2 * i + z, 2 * j + z, z)
        fun covers(a: IntArray, b: IntArray) = a[2] > b[2] && a[0] - b[0] in -1..1 && a[1] - b[1] in -1..1
        // Sweets with nothing on them are taken off, the one opposite with them where there is one, so the heap stays even.
        while (heap.size > count) {
            val bare = heap.filter { b -> heap.none { covers(it, b) } }
            val one = bare[random.nextInt(bare.size)]
            val twin = bare.firstOrNull { it[2] == one[2] && it[1] == one[1] && it[0] == wide - 2 - one[0] && it !== one }
            heap.remove(one); if (twin != null && heap.size > count) heap.remove(twin)
        }
        heap.sortWith(compareBy({ it[2] }, { it[1] }, { it[0] }))
        over = heap.map { b -> heap.indices.filter { covers(heap[it], b) }.toIntArray() }

        // A way to clear the heap: always one of the sweets that lie bare.
        val gone = BooleanArray(count); val order = ArrayList<Int>()
        repeat(count) {
            val bare = (0 until count).filter { !gone[it] && over[it].all { o -> gone[o] } }
            val take = bare[random.nextInt(bare.size)]; gone[take] = true; order += take
        }
        // Kinds are dealt along that way, three to a kind, so that never more than [hold] sweets wait on the tray.
        val deal = (0 until kinds).shuffled(random); val kind = IntArray(count)
        val open = ArrayList<IntArray>(); var opened = 0   // each: the kind, and how many of its three are dealt
        for (i in order) {
            val load = open.sumOf { it[1] }
            val two = open.filter { it[1] == 2 }; val single = open.filter { it[1] == 1 }
            val choices = ArrayList<Int>()
            if (two.isNotEmpty()) choices += 0
            if (single.isNotEmpty() && load < hold) choices += 1
            // A new kind is begun only while one more would still leave a kind that can be finished.
            if (opened < count / 3 && open.none { it[0] == deal[opened % kinds] } && (load + 1 < hold || two.isNotEmpty() && load < hold)) { choices += 2; choices += 2 }
            when (choices[random.nextInt(choices.size)]) {
                0 -> two[random.nextInt(two.size)].let { kind[i] = it[0]; open.remove(it) }
                1 -> single[random.nextInt(single.size)].let { kind[i] = it[0]; it[1] = 2 }
                else -> { kind[i] = deal[opened % kinds]; open += intArrayOf(kind[i], 1); opened++ }
            }
        }
        sweets = heap.mapIndexed { i, s -> Sweet(s[0], s[1], s[2], kind[i]) }
        way = order
    }

    /**
     * A way to serve all that is left when the sweets [gone] are off the table (what waits on the tray follows from them); null when none is
     * found in [budget] tries. Kinds near their three, and sweets that lie on many others, are tried first.
     */
    fun solve(gone: BooleanArray, budget: Int = 20000): List<Int>? {
        val off = gone.copyOf(); val held = IntArray(KINDS); var load = 0; var left = 0
        for (i in sweets.indices) if (off[i]) held[sweets[i].kind]++ else left++
        for (k in held.indices) { held[k] %= 3; load += held[k] }
        val under = IntArray(sweets.size); for (o in over) for (i in o) under[i]++
        val path = ArrayList<Int>(); val seen = HashSet<List<Long>>(); var tries = 0
        fun go(): Boolean {
            if (left == 0) return true
            if (load >= SLOTS || ++tries > budget) return false
            val key = LongArray(2); for (i in off.indices) if (off[i]) key[i / 64] = key[i / 64] or (1L shl (i % 64))
            if (!seen.add(key.asList())) return false
            val bare = sweets.indices.filter { !off[it] && over[it].all { o -> off[o] } }
            val lying = IntArray(KINDS); for (i in bare) lying[sweets[i].kind]++
            fun worth(i: Int): Int { val k = sweets[i].kind; return (if (held[k] == 2) 1000 else if (held[k] + lying[k] >= 3) 500 else 0) + held[k] * 100 + lying[k] * 10 + under[i] }
            for (i in bare.sortedByDescending { worth(it) }) {
                val k = sweets[i].kind; val third = held[k] == 2
                if (!third && load + 1 >= SLOTS) continue   // it would fill the tray
                off[i] = true; left--; path += i
                if (third) { held[k] = 0; load -= 2 } else { held[k]++; load++ }
                if (go()) return true
                if (third) { held[k] = 2; load += 2 } else { held[k]--; load-- }
                off[i] = false; left++; path.removeAt(path.lastIndex)
            }
            return false
        }
        return if (go()) path else null
    }

    companion object {
        const val KINDS = 12
        /** The places on the tray: a seventh sweet that makes no three leaves no room to go on. */
        const val SLOTS = 7
        private val SIZES = listOf(3 to 4, 4 to 4, 4 to 5, 5 to 5, 5 to 6, 6 to 6, 6 to 7)
    }
}
