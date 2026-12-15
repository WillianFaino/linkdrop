package com.linkdrop.app.engine

import com.linkdrop.app.domain.model.AudioFormat
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.GifPreset
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpCommandBuilderTest {

    @Test
    fun `video mode builds height-capped mp4 selector and no-playlist by default`() {
        val opts = YtDlpCommandBuilder.buildOptions(
            outputTemplate = "/tmp/%(title)s.%(ext)s",
            options = DownloadOptions(mode = MediaMode.VIDEO, videoQuality = VideoQuality.P720),
            cookieFilePath = "/data/cookies.txt"
        )
        val map = opts.groupBy({ it.key }, { it.value })
        assertTrue(map.containsKey("--no-playlist"))
        assertEquals(listOf("/data/cookies.txt"), map["--cookies"])
        assertEquals(listOf("mp4"), map["--merge-output-format"])
        assertTrue(map["-f"]?.first().orEmpty().contains("height<=720"))
    }

    @Test
    fun `audio mode extracts mp3 with embedded metadata`() {
        val opts = YtDlpCommandBuilder.buildOptions(
            outputTemplate = "/tmp/out.%(ext)s",
            options = DownloadOptions(mode = MediaMode.AUDIO, audioFormat = AudioFormat.MP3, allowPlaylist = true)
        )
        val keys = opts.map { it.key }
        assertTrue("-x" in keys)
        assertTrue("--no-playlist" !in keys)
        assertEquals("mp3", opts.first { it.key == "--audio-format" }.value)
    }

    @Test
    fun `gif mode configures palettegen and paletteuse ffmpeg pipeline`() {
        val opts = YtDlpCommandBuilder.buildOptions(
            outputTemplate = "/tmp/out.%(ext)s",
            options = DownloadOptions(mode = MediaMode.GIF, gifPreset = GifPreset.BALANCED_480P_15FPS)
        )
        assertEquals("gif", opts.first { it.key == "--recode-video" }.value)
        val ppArgs = opts.first { it.key == "--postprocessor-args" }.value.orEmpty()
        assertTrue(ppArgs.contains("fps=15"))
        assertTrue(ppArgs.contains("scale=480:-1"))
        assertTrue(ppArgs.contains("palettegen=max_colors=128"))
        assertTrue(ppArgs.contains("paletteuse"))
        assertTrue(ppArgs.contains("-loop 0"))
    }
}