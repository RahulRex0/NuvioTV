package com.nuvio.tv.data.trailer

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InAppYouTubeExtractorCandidateFallbackTest {
    private val extractor = InAppYouTubeExtractor()

    @Test
    fun `reachable 2160p global candidate outranks reachable 720p vr candidate`() = runTest {
        val vr720 = videoCandidate(
            client = "android_vr",
            url = "vr-720",
            height = 720
        )
        val android2160 = videoCandidate(
            client = "android",
            url = "android-2160",
            height = 2160
        )
        val androidAudio = audioCandidate("android", "android-audio", 100.0)
        val vrAudio = audioCandidate("android_vr", "vr-audio", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = listOf(vr720, android2160),
            audioCandidates = listOf(vrAudio, androidAudio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            "resolved-$url"
        }

        assertEquals(android2160, result?.video?.candidate)
        assertEquals("resolved-android-2160", result?.video?.resolvedUrl)
        assertEquals(androidAudio, result?.audio?.candidate)
        assertEquals("resolved-android-audio", result?.audio?.resolvedUrl)
        assertEquals(listOf("android-audio", "android-2160"), attempted)
    }

    @Test
    fun `failed audio for highest video falls back to the next complete client pair`() = runTest {
        val android2160 = videoCandidate(
            client = "android",
            url = "android-2160",
            height = 2160
        )
        val vr1080 = videoCandidate(
            client = "android_vr",
            url = "vr-1080",
            height = 1080
        )
        val androidAudio = audioCandidate("android", "android-audio", 100.0)
        val vrAudio = audioCandidate("android_vr", "vr-audio", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = listOf(vr1080, android2160),
            audioCandidates = listOf(vrAudio, androidAudio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            if (url == "android-audio") null else "resolved-$url"
        }

        assertEquals(vr1080, result?.video?.candidate)
        assertEquals("resolved-vr-1080", result?.video?.resolvedUrl)
        assertEquals(vrAudio, result?.audio?.candidate)
        assertEquals("resolved-vr-audio", result?.audio?.resolvedUrl)
        assertEquals(
            listOf("android-audio", "vr-audio", "vr-1080"),
            attempted
        )
    }

    @Test
    fun `duplicate urls do not consume the probe limit`() = runTest {
        val duplicateA = videoCandidate("android", "same-url", 2160)
        val duplicateB = videoCandidate("ios", "same-url", 2160)
        val fallback = videoCandidate("android_vr", "fallback-url", 1080)
        val fallbackAudio = audioCandidate("android_vr", "fallback-audio", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = listOf(duplicateA, duplicateB, fallback),
            audioCandidates = listOf(fallbackAudio),
            maxVideoAttempts = 2,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            if (url == "same-url") null else "resolved-$url"
        }

        assertEquals(fallback, result?.video?.candidate)
        assertEquals("resolved-fallback-url", result?.video?.resolvedUrl)
        assertEquals(fallbackAudio, result?.audio?.candidate)
        assertEquals(listOf("fallback-audio", "same-url", "fallback-url"), attempted)
    }

    @Test
    fun `stops after the adaptive probe limit when all candidates fail`() = runTest {
        val candidates = (1..5).map { index ->
            videoCandidate(
                client = "client-$index",
                url = "adaptive-$index",
                height = 2160 - index
            )
        }
        val sharedAudio = audioCandidate("shared", "shared-audio", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = candidates,
            audioCandidates = listOf(sharedAudio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            if (url == "shared-audio") "resolved-shared-audio" else null
        }

        assertNull(result)
        assertEquals(
            listOf("shared-audio") + candidates.take(4).map { it.url },
            attempted
        )
    }

    @Test
    fun `does not return a video-only adaptive source when audio cannot resolve`() = runTest {
        val video = videoCandidate("android", "android-video", 2160)
        val audio = audioCandidate("android", "android-audio", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = listOf(video),
            audioCandidates = listOf(audio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            if (url == "android-video") "resolved-video" else null
        }

        assertNull(result)
        assertEquals(listOf("android-audio"), attempted)
    }

    @Test
    fun `lower ranked audio can complete the highest quality video pair`() = runTest {
        val video = videoCandidate("android", "android-2160", 2160)
        val highAudio = audioCandidate("android", "audio-high", 200.0)
        val lowerAudio = audioCandidate("android", "audio-lower", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = listOf(video),
            audioCandidates = listOf(lowerAudio, highAudio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            if (url == "audio-high") null else "resolved-$url"
        }

        assertEquals(video, result?.video?.candidate)
        assertEquals(lowerAudio, result?.audio?.candidate)
        assertEquals(listOf("audio-high", "audio-lower", "android-2160"), attempted)
    }

    @Test
    fun `failed audio client does not consume the video budget with its other formats`() = runTest {
        val androidVideos = listOf(2160, 1440, 1080, 720).map { height ->
            videoCandidate("android", "android-$height", height)
        }
        val vr720 = videoCandidate("android_vr", "vr-720", 720)
        val androidAudio = audioCandidate("android", "android-audio", 200.0)
        val vrAudio = audioCandidate("android_vr", "vr-audio", 100.0)
        val attempted = mutableListOf<String>()

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = androidVideos + vr720,
            audioCandidates = listOf(androidAudio, vrAudio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url ->
            attempted += url
            if (url == "android-audio") null else "resolved-$url"
        }

        assertEquals(vr720, result?.video?.candidate)
        assertEquals(vrAudio, result?.audio?.candidate)
        assertEquals(listOf("android-audio", "vr-audio", "vr-720"), attempted)
    }

    @Test
    fun `audio falls back globally when the winning video client has no audio formats`() = runTest {
        val video = videoCandidate("android", "android-2160", 2160)
        val iosAudio = audioCandidate("ios", "ios-audio", 200.0)

        val result = extractor.resolveBestAdaptivePair(
            videoCandidates = listOf(video),
            audioCandidates = listOf(iosAudio),
            maxVideoAttempts = 4,
            maxAudioAttempts = 3
        ) { url -> "resolved-$url" }

        assertEquals(video, result?.video?.candidate)
        assertEquals(iosAudio, result?.audio?.candidate)
    }

    @Test
    fun `googlevideo url without mn is rejected when the original host is unreachable`() = runTest {
        val url = "https://rr1---sn-a5mekn6k.googlevideo.com/videoplayback?expire=1"
        val attempted = mutableListOf<String>()

        val result = extractor.resolveReachableGoogleVideoUrl(url) { candidate ->
            attempted += candidate
            false
        }

        assertNull(result)
        assertEquals(listOf(url), attempted)
    }

    @Test
    fun `googlevideo url with one mn is rejected when the original host is unreachable`() = runTest {
        val url = "https://rr1---sn-a5mekn6k.googlevideo.com/videoplayback?mn=sn-a5mekn6k"
        val attempted = mutableListOf<String>()

        val result = extractor.resolveReachableGoogleVideoUrl(url) { candidate ->
            attempted += candidate
            false
        }

        assertNull(result)
        assertEquals(listOf(url), attempted)
    }

    private fun videoCandidate(
        client: String,
        url: String,
        height: Int
    ): StreamCandidate {
        return StreamCandidate(
            client = client,
            priority = 0,
            url = url,
            score = height * 1_000_000_000.0,
            hasN = false,
            itag = height.toString(),
            height = height,
            fps = 30,
            ext = "mp4",
            mimeType = "video/mp4"
        )
    }

    private fun audioCandidate(
        client: String,
        url: String,
        score: Double
    ): StreamCandidate {
        return StreamCandidate(
            client = client,
            priority = 0,
            url = url,
            score = score,
            hasN = false,
            itag = "audio",
            height = 0,
            fps = 0,
            ext = "m4a",
            mimeType = "audio/mp4"
        )
    }
}
