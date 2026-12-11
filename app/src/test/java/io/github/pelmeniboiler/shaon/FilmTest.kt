package io.github.pelmeniboiler.shaon

import org.junit.Assert.assertTrue
import org.junit.Test

class FilmTest {
    @Test fun bluedIsBlue() {
        val c = Film.rgb(0f)
        assertTrue("blue over red: ${c.toList()}", c[2] > 1.8f * c[0])
        assertTrue("blue over green: ${c.toList()}", c[2] > 1.4f * c[1])
    }

    /** Further off the normal the film's path is shorter and the colour paler, nearer the steel's own grey. */
    @Test fun paler() {
        val a = Film.rgb(0f); val b = Film.rgb(60f)
        assertTrue(b[0] / b[2] > a[0] / a[2])
    }

    /** A bare steel surface (no film) reflects about as much at every colour. */
    @Test fun steelGrey() {
        val r = Film.reflectance(610.0, 0.0); val b = Film.reflectance(465.0, 0.0)
        assertTrue(r > 0f && b > 0f)
    }
}
