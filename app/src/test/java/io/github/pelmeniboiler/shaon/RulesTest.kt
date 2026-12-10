package io.github.pelmeniboiler.shaon

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * The rules name the siddur's lines by number: each must still be the line it means
 * (src/test/resources/rule-anchors.txt: part/section, line, words it holds, unpointed).
 * A refetch that moves a line fails here, not in someone's tefila.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RulesTest {
    private val dir = File("src/main/assets/siddur")
    private fun section(key: String): List<String> {
        val (part, id) = key.split("/")
        val s = JSONObject(File(dir, "$part.json").readText()).getJSONArray("sections")
        val o = (0 until s.length()).map { s.getJSONObject(it) }.first { it.getString("id") == id }
        val t = o.getJSONArray("text")
        return (0 until t.length()).map { t.getString(it) }
    }

    @Test fun anchors() {
        val misses = mutableListOf<String>()
        javaClass.classLoader!!.getResource("rule-anchors.txt").readText().lines().filter { it.isNotBlank() }.forEach { l ->
            val (key, i, words) = l.split("|")
            val text = Minyan.plain(section(key)[i.toInt()])
            if (!text.contains(words)) misses += "$key $i: \"$words\" not in \"${text.take(60)}\""
        }
        assertEquals(emptyList<String>(), misses)
    }

    @Test fun everyRuledSectionExists() {
        for (key in Rules.RULES.keys) section(key)
        for (steps in Rules.PLAN.values) for (s in steps) section(s.file + "/" + s.section)
    }

    private fun shown(c: Ctx, key: String) = section(key).indices.filter { Rules.show(c, key, it) }.toSet()

    @Test fun today() {
        // 30 Kislev 5787: Rosh Chodesh Tevet and the sixth day of Chanukah, in Jerusalem.
        val c = Ctx(Day(LocalDate.parse("2026-12-10"), true, true), Service.SHACHARIT, minyan = false, woman = true)
        val a = shown(c, "weekday-shacharit/amidah")
        assertTrue(85 in a); assertFalse(86 in a); assertTrue(98 in a); assertFalse(100 in a); assertTrue(102 in a)
        assertTrue(57 in a); assertFalse(55 in a); assertTrue(11 in a); assertFalse(9 in a); assertFalse(36 in a)
        assertFalse(19 in a)
        val steps = Rules.PLAN.getValue(Service.SHACHARIT).filter { it.show(c) }.map { it.file + "/" + it.section }
        assertTrue("rosh-chodesh/hallel" in steps); assertTrue("rosh-chodesh/mussaf" in steps)
        assertFalse("weekday-shacharit/tachanun" in steps); assertFalse("upon-arising/tefilin" in steps)
        val h = shown(c, "rosh-chodesh/hallel"); assertTrue(6 in h); assertTrue(9 in h)
        assertTrue(23 in shown(c, "rosh-chodesh/mussaf"))
        val omer = Ctx(Day(LocalDate.parse("2027-04-25"), true), Service.MAARIV, false, true)
        assertEquals(setOf(6), shown(omer, "weekday-maariv/sefirat-haomer").filter { it in 4..52 }.toSet())
    }

    @Test fun minyanLines() {
        val he = section("weekday-shacharit/aleinu") + section("weekday-shacharit/the-shema")
        val shown = BooleanArray(he.size) { true }
        Minyan.hide(he, shown)
        assertTrue(he.indices.filter { !shown[it] }.all { i ->
            val p = Minyan.plain(he[i]); p.length < 300 || p.contains("יתגדל") || p.contains("ברכו")
        })
        assertEquals("עוֹשֶׂה שָׁלוֹם בִּמְרוֹמָיו", Minyan.noAyt("עוֹשֶׂה שָׁלוֹם (בעשי\"ת הַשָּׁלוֹם) בִּמְרוֹמָיו"))
    }
}
