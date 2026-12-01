package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Test

class GitHubUpdatesTest {
    @Test
    fun `versions compare as numbers`() {
        assertEquals(1, GitHubUpdates.compare("1.0.89", "1.0.88"))
        assertEquals(1, GitHubUpdates.compare("1.0.100", "1.0.99"))
        assertEquals(0, GitHubUpdates.compare("1.0.88", "1.0.88"))
        assertEquals(-1, GitHubUpdates.compare("1.0.88", "1.1.0"))
        assertEquals(0, GitHubUpdates.compare("1.0.88-test", "1.0.88"))
    }

    @Test
    fun `Gemini edition only looks at -gemini releases`() {
        val list = org.json.JSONArray(
            """[{"tag_name":"v1.1.30","draft":false},{"tag_name":"v1.1.30-gemini","draft":true},
               {"tag_name":"v1.1.29-gemini","draft":false},{"tag_name":"v1.1.29","draft":false}]""",
        )
        assertEquals("v1.1.29-gemini", GitHubUpdates.newestInChannel(list, "gemini")?.getString("tag_name"))
        assertEquals(null, GitHubUpdates.newestInChannel(org.json.JSONArray("[]"), "gemini"))
        assertEquals(0, GitHubUpdates.compare("1.1.29-gemini", "1.1.29"))
    }
}
