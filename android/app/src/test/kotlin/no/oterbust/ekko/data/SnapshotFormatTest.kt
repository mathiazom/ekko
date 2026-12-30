package no.oterbust.ekko.data

import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import no.oterbust.ekko.data.network.ekkoJson
import org.junit.Assert.assertEquals
import org.junit.Test

// Snapshots written by older versions of the app stay on the server, so they must keep decoding.
// Never edit snapshot-v1.json to make this pass.
class SnapshotFormatTest {
    @Test
    fun `a version 1 snapshot decodes, with nothing lost`() {
        val written = ekkoJson.parseToJsonElement(snapshotV1Json())

        val readAndWrittenAgain = ekkoJson.encodeToJsonElement(snapshotV1())

        // Fields that have been added since may only appear when they are not the default.
        assertEquals(written.jsonObject, readAndWrittenAgain.jsonObject)
    }
}
