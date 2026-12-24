package com.jeiel85.dagwasang

import com.jeiel85.dagwasang.core.Serving
import com.jeiel85.dagwasang.core.Table
import com.jeiel85.dagwasang.core.Table.Companion.SLOTS
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    private val tables = (1..60).map { Table(it) }

    @Test fun `every table holds threes of its kinds, and every sweet above the first layer rests on four`() = tables.forEach { t ->
        val n = t.sweets.size; assertEquals("table ${t.number}", 0, n % 3)
        val of = t.sweets.groupingBy { it.kind }.eachCount()
        assertEquals("table ${t.number}", t.kinds, of.size); assertTrue(of.keys.all { it in 0 until t.kinds }); assertTrue("table ${t.number} $of", of.values.all { it % 3 == 0 })
        assertEquals(t.sweets.map { it.layer }.sorted(), t.sweets.map { it.layer })
        assertEquals("table ${t.number}", n, t.sweets.map { Triple(it.x, it.y, it.layer) }.toSet().size)
        for ((i, s) in t.sweets.withIndex()) {
            assertTrue(s.x in 0..t.wide - 2 && s.y in 0..t.tall - 2)
            if (s.layer > 0) assertEquals("table ${t.number} sweet $i", 4, t.sweets.indices.count { s.layer - t.sweets[it].layer == 1 && i in t.over[it] })
            for (o in t.over[i]) { val a = t.sweets[o]; assertTrue(a.layer > s.layer && a.x - s.x in -1..1 && a.y - s.y in -1..1) }
        }
    }

    @Test fun `a table is the same every time and later ones are bigger`() {
        for (n in listOf(1, 9, 40)) { val a = Table(n); val b = Table(n); assertEquals(a.way, b.way); assertEquals(a.sweets.map { listOf(it.x, it.y, it.layer, it.kind) }, b.sweets.map { listOf(it.x, it.y, it.layer, it.kind) }) }
        assertEquals(12, tables[0].sweets.size); assertEquals(4, tables[0].kinds); assertEquals(72, tables.last().sweets.size); assertEquals(Table.KINDS, tables.last().kinds)
        assertTrue(tables.zipWithNext().all { (a, b) -> a.sweets.size <= b.sweets.size && a.kinds <= b.kinds && a.hold <= b.hold })
        assertTrue(tables.all { it.wide <= 12 && it.tall <= 14 && it.hold <= SLOTS - 2 })
    }

    @Test fun `the way a table was dealt along serves all of it and never crowds the tray`() = tables.forEach { t ->
        val s = Serving(t); var most = 0
        assertEquals(t.sweets.indices.toList(), t.way.sorted())
        for (i in t.way) { assertTrue("table ${t.number} sweet $i", s.take(i)); most = maxOf(most, s.tray.size) }
        assertTrue(s.done); assertEquals(t.sweets.size / 3, s.served); assertTrue("table ${t.number} held $most", most <= t.hold)
        if (t.number > 12) assertTrue("table ${t.number} is too plain", most >= 4)
    }

    @Test fun `only a bare sweet is taken, kinds lie together on the tray, and a third is served with its two`() {
        val t = tables[20]; val s = Serving(t)
        val covered = t.sweets.indices.first { t.over[it].isNotEmpty() }
        assertFalse(s.bare(covered)); assertFalse(s.take(covered)); assertFalse(s.take(-1)); assertFalse(s.take(t.sweets.size)); assertEquals(0, s.picks)
        // Bare sweets of two kinds, turn about: each goes next to its own kind.
        val bare = t.sweets.indices.filter { s.bare(it) }.groupBy { t.sweets[it].kind }.values.sortedByDescending { it.size }
        val a = bare[0]; val b = bare[1]; assertTrue(a.size >= 2 && b.size >= 2)
        assertTrue(s.take(a[0])); assertEquals(0, s.slot); assertTrue(s.take(b[0])); assertEquals(1, s.slot); assertTrue(s.take(a[1])); assertEquals(1, s.slot)
        assertEquals(listOf(a[0], a[1], b[0]), s.tray); assertFalse(s.three); assertTrue(s.gone(a[0])); assertFalse(s.take(a[0]))
        // The dealt way, on a new tray: whenever a third comes, the three leave together.
        val u = Serving(t); var before = 0
        for (i in t.way) { val had = u.tray.count { t.sweets[it].kind == t.sweets[i].kind }; u.take(i); assertEquals(had == 2, u.three); assertEquals(if (had == 2) before - 2 else before + 1, u.tray.size); before = u.tray.size }
    }

    @Test fun `a seventh sweet that makes no three fills the tray, and taking back puts sweets and threes where they were`() {
        val t = tables[59]; val s = Serving(t); val random = Random(5)
        // Sweets are taken blindly until the tray is full.
        while (!s.stuck) { val bare = t.sweets.indices.filter { s.bare(it) }; assertTrue(s.take(bare[random.nextInt(bare.size)])) }
        assertEquals(SLOTS, s.tray.size); assertFalse(s.done)
        assertTrue(t.sweets.indices.none { s.take(it) })
        val log = s.log; val picks = s.picks
        assertTrue(s.undo()); assertEquals(picks - 1, s.picks); assertFalse(s.stuck); assertTrue(s.bare(log.split(",").last().toInt()))
        // All the way back, also through threes that were served.
        val trays = ArrayList<List<Int>>(); val again = Serving(t)
        for (i in log.split(",").dropLast(1).map { it.toInt() }) { trays += again.tray.toList(); again.take(i) }
        assertEquals(again.tray, s.tray)
        for (k in trays.indices.reversed()) { assertTrue(s.undo()); assertEquals(trays[k], s.tray) }
        assertFalse(s.undo()); assertEquals("", s.log); assertTrue(t.sweets.indices.none { s.gone(it) })
    }

    @Test fun `a table comes back from its log, and a log that could not have been played is not used`() {
        val t = tables[30]; val s = Serving(t)
        for (i in t.way.take(17)) s.take(i)
        val back = Serving(t, s.log)
        assertEquals(s.log, back.log); assertEquals(s.tray, back.tray); assertEquals(s.served, back.served); assertEquals(s.left, back.left)
        val covered = t.sweets.indices.first { t.over[it].isNotEmpty() }
        for (bad in listOf("$covered", "x", "0,0", "999", "${t.way[0]},,${t.way[0]}")) { val b = Serving(t, bad); assertEquals("log $bad", "", b.log); assertEquals(0, b.picks); assertTrue(b.tray.isEmpty()) }
        val whole = Serving(t, t.way.joinToString(",")); assertTrue(whole.done); assertFalse(whole.undo()); assertFalse(whole.hint())
    }

    @Test fun `a way is found for every table without the dealt one, and help ends any table from any tray`() {
        tables.forEach { t ->
            val way = t.solve(BooleanArray(t.sweets.size)); assertNotNull("table ${t.number}", way)
            val s = Serving(t); for (i in way!!) assertTrue("table ${t.number} sweet $i", s.take(i)); assertTrue(s.done)
        }
        val random = Random(11)
        for (t in tables.filter { it.number % 3 == 0 }) repeat(4) {
            val s = Serving(t)
            // Some way in blindly, perhaps into a full tray, then help all the way.
            repeat(random.nextInt(t.sweets.size)) { val bare = t.sweets.indices.filter { s.bare(it) }; if (bare.isNotEmpty() && !s.stuck) s.take(bare[random.nextInt(bare.size)]) }
            var presses = 0
            while (!s.done) { assertTrue(s.hint()); presses++; assertTrue("table ${t.number} is not done after $presses presses", presses <= 4 * t.sweets.size) }
            assertEquals(t.sweets.size / 3, s.served); assertFalse(s.hint())
        }
    }
}
