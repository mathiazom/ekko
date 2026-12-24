package no.oterbust.ekko.data.network

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

// The same file is parsed by the server's tests, which build it from the sample feeds.
class CatalogueContractTest {
    private val example =
        File("../../server/testdata/catalogue.example.json").readText()

    private fun parseExample() = ekkoJson.decodeFromString<CatalogueDto>(example)

    @Test
    fun `parses the example catalogue from the server`() {
        val episodes = parseExample().episodes

        assertEquals(11, episodes.size)
        val first = episodes.first()
        assertEquals("rr:r-2012-03-19", first.id)
        assertEquals("rr", first.era)
        assertEquals(1, first.number)
        assertEquals("2012-03-19", first.airDate)
        assertEquals(3601, first.durationSeconds)
        assertEquals("https://audio.example.test/rr/r-2012-03-19.mp3", first.audioUrl)
    }

    @Test
    fun `extra is null for ordinary episodes and set for specials`() {
        val episodes = parseExample().episodes

        assertNull(episodes[0].extra)
        assertEquals("Påskekoronaspesial", episodes[5].extra)
    }

    @Test
    fun `compilation defaults to false and is true for flagged episodes`() {
        val episodes = parseExample().episodes

        assertFalse(episodes[0].compilation)
        assertEquals(
            listOf("papaya:9003", "papaya:9002"),
            episodes.filter { it.compilation }.map { it.id }
        )
    }

    @Test
    fun `a field the app does not know yet is ignored`() {
        val json = """
            {"version": 2, "episodes": [{
              "id": "rr:x", "era": "rr", "number": 1, "airDate": "2012-03-19",
              "description": "", "audioUrl": "https://audio.example.test/x.mp3",
              "durationSeconds": 60, "artworkUrl": "https://audio.example.test/x.jpg"
            }]}
        """.trimIndent()

        assertEquals("rr:x", ekkoJson.decodeFromString<CatalogueDto>(json).episodes.single().id)
    }
}
