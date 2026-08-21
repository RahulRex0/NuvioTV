package com.nuvio.tv.data.trailer

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InAppYouTubeExtractorCandidateFallbackTest {

    @Test
    fun `tries the next adaptive candidate when the first cannot be resolved`() = runTest {
        val attempted = mutableListOf<String>()

        val result = firstResolvedUrl(
            candidates = listOf("adaptive-2160p", "adaptive-1080p"),
            maxAttempts = 4
        ) { candidate ->
            attempted += candidate
            if (candidate == "adaptive-2160p") null else "resolved-$candidate"
        }

        assertEquals("resolved-adaptive-1080p", result)
        assertEquals(listOf("adaptive-2160p", "adaptive-1080p"), attempted)
    }

    @Test
    fun `stops probing after the first candidate resolves`() = runTest {
        val attempted = mutableListOf<String>()

        val result = firstResolvedUrl(
            candidates = listOf("adaptive-2160p", "adaptive-1080p"),
            maxAttempts = 4
        ) { candidate ->
            attempted += candidate
            "resolved-$candidate"
        }

        assertEquals("resolved-adaptive-2160p", result)
        assertEquals(listOf("adaptive-2160p"), attempted)
    }

    @Test
    fun `stops after the adaptive probe limit when all candidates fail`() = runTest {
        val candidates = (1..5).map { "adaptive-$it" }
        val attempted = mutableListOf<String>()

        val result = firstResolvedUrl(
            candidates = candidates,
            maxAttempts = 4
        ) { candidate ->
            attempted += candidate
            null
        }

        assertNull(result)
        assertEquals(candidates.take(4), attempted)
    }

    @Test
    fun `default audio track is preferred over a higher-bitrate alternate-language dub`() {
        val extractor = InAppYouTubeExtractor()
        val englishDefault = audioCandidate(url = "english", score = 64_000.0, isDefaultAudioTrack = true)
        val higherBitrateDub = audioCandidate(url = "french-dub", score = 128_000.0, isDefaultAudioTrack = false)

        val ranked = extractor.sortCandidates(listOf(higherBitrateDub, englishDefault))

        assertEquals(listOf("english", "french-dub"), ranked.map { it.url })
    }

    @Test
    fun `single-track audio with no audioTrack flag is treated as default`() {
        val extractor = InAppYouTubeExtractor()
        val onlyTrack = audioCandidate(url = "only-track", score = 64_000.0, isDefaultAudioTrack = true)

        val ranked = extractor.sortCandidates(listOf(onlyTrack))

        assertEquals(listOf("only-track"), ranked.map { it.url })
    }

    private fun audioCandidate(
        url: String,
        score: Double,
        isDefaultAudioTrack: Boolean
    ): StreamCandidate {
        return StreamCandidate(
            client = "android",
            priority = 1,
            url = url,
            score = score,
            hasN = false,
            itag = "140",
            height = 0,
            fps = 0,
            ext = "m4a",
            isDefaultAudioTrack = isDefaultAudioTrack
        )
    }
}
