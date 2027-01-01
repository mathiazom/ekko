package no.oterbust.ekko.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoRulesTest {
    private val ids = listOf("a", "b", "c")

    @Test
    fun `without photos there is nothing to show or choose`() {
        assertNull(shownPhoto(emptyList(), null))
        assertNull(shownPhoto(emptyList(), "a"))
        assertNull(nextPhoto(emptyList(), "a"))
        assertNull(nextPhoto(emptyList(), null))
    }

    @Test
    fun `the first photo is shown until another is chosen`() {
        assertEquals("a", shownPhoto(ids, null))
    }

    @Test
    fun `the chosen photo is shown`() {
        assertEquals("b", shownPhoto(ids, "b"))
    }

    @Test
    fun `a chosen photo that has been removed gives the first one`() {
        assertEquals("a", shownPhoto(ids, "gone"))
    }

    @Test
    fun `tapping goes to the one after what is shown`() {
        assertEquals("b", nextPhoto(ids, null))
        assertEquals("c", nextPhoto(ids, "b"))
        assertEquals("b", nextPhoto(ids, "gone"))
    }

    @Test
    fun `after the last comes the first`() {
        assertEquals("a", nextPhoto(ids, "c"))
    }

    @Test
    fun `a single photo stays`() {
        assertEquals("a", nextPhoto(listOf("a"), "a"))
    }
}
