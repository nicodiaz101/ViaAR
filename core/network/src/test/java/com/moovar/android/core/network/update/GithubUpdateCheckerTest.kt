package com.moovar.android.core.network.update

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class GithubUpdateCheckerTest {

    private lateinit var checker: GithubUpdateChecker

    @Before
    fun setup() {
        checker = GithubUpdateChecker(
            okHttpClient = OkHttpClient(),
            json = Json {
                ignoreUnknownKeys = true
                isLenient = true
            }
        )
    }

    @Test
    fun parseAndEvaluateRelease_newerStableRelease_returnsUpdateInfo() {
        val body = """
            {
              "tag_name": "v1.2",
              "name": "MoovAR 1.2",
              "body": "  - Viajes programados\n- Fix Mitre  ",
              "html_url": "https://github.com/nicodiaz101/MoovAR/releases/tag/v1.2",
              "draft": false,
              "prerelease": false
            }
        """.trimIndent()

        val result = checker.parseAndEvaluateRelease(body, "1.1")

        assertNotNull(result)
        assertEquals("1.2", result!!.latestVersion)
        assertEquals("MoovAR 1.2", result.releaseName)
        assertEquals("- Viajes programados\n- Fix Mitre", result.releaseNotes)
        assertEquals("https://github.com/nicodiaz101/MoovAR/releases/tag/v1.2", result.releaseUrl)
    }

    @Test
    fun parseAndEvaluateRelease_sameOrOlderVersion_returnsNull() {
        val body = """
            {
              "tag_name": "1.1",
              "name": "MoovAR 1.1",
              "html_url": "https://github.com/nicodiaz101/MoovAR/releases/tag/1.1",
              "draft": false,
              "prerelease": false
            }
        """.trimIndent()

        assertNull(checker.parseAndEvaluateRelease(body, "1.1"))
        assertNull(checker.parseAndEvaluateRelease(body, "1.2"))
    }

    @Test
    fun parseAndEvaluateRelease_draftOrPrerelease_returnsNull() {
        val draft = """
            {
              "tag_name": "1.3",
              "html_url": "https://github.com/nicodiaz101/MoovAR/releases/tag/1.3",
              "draft": true,
              "prerelease": false
            }
        """.trimIndent()
        val prerelease = """
            {
              "tag_name": "1.3",
              "html_url": "https://github.com/nicodiaz101/MoovAR/releases/tag/1.3",
              "draft": false,
              "prerelease": true
            }
        """.trimIndent()

        assertNull(checker.parseAndEvaluateRelease(draft, "1.1"))
        assertNull(checker.parseAndEvaluateRelease(prerelease, "1.1"))
    }

    @Test
    fun parseAndEvaluateRelease_nonGithubUrl_returnsNull() {
        val body = """
            {
              "tag_name": "2.0",
              "html_url": "https://evil.example.com/releases/2.0",
              "draft": false,
              "prerelease": false
            }
        """.trimIndent()

        assertNull(checker.parseAndEvaluateRelease(body, "1.1"))
    }

    @Test
    fun parseAndEvaluateRelease_malformedJson_returnsNull() {
        assertNull(checker.parseAndEvaluateRelease("{not valid json", "1.1"))
    }
}
