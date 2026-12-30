package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.plugin.QuickJSPluginSource
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.decodeQRCodeDataUri
import com.mojieniko.mygomusic.tv.ui.components.formatAudioBadgeLabel
import com.mojieniko.mygomusic.tv.ui.components.isDirectQRImageUrl
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 覆盖本轮 14 项 Bug 修复中的关键纯逻辑回归点：
 * - I18n 长按菜单与「收藏/关注/最新发行」中文词条完整性
 * - 插件商店仓库 key 归一化与多仓库独立状态隔离
 */
class RegressionFixesTest {

    @After
    fun tearDown() {
        I18n.setLanguage(AppLanguage.SYSTEM)
    }

    @Test
    fun i18nCoversTrackActionMenuAndLibraryLabelsInChinese() {
        I18n.setLanguage(AppLanguage.CHINESE)
        assertEquals("下一首播放", I18n.t("Play Next"))
        assertEquals("添加到待播清单", I18n.t("Add to Up Next"))
        assertEquals("从待播清单移除", I18n.t("Remove from Up Next"))
        assertEquals("收藏", I18n.tc("Save", "library"))
        assertEquals("保存", I18n.t("Save"))
        assertEquals("关注", I18n.t("Follow"))
        assertEquals("已关注", I18n.t("Following"))
        assertEquals("最新发行", I18n.t("Latest Release"))
    }

    @Test
    fun normalizeRepoKeyUnifiesUrlsAndCaseForPerCardInstallState() {
        val k1 = AppState.normalizeRepoKey("Owner/MyGo-Plugin")
        val k2 = AppState.normalizeRepoKey("https://github.com/owner/mygo-plugin.git")
        val k3 = AppState.normalizeRepoKey("owner/other-plugin")

        assertEquals("owner/mygo-plugin", k1)
        assertEquals(k1, k2)

        val installing = setOf(k1)
        assertTrue(k2 in installing)
        assertFalse(k3 in installing)
    }

    @Test
    fun decodeQRCodeDataUriHandlesValidBase64AndRejectsNonDataUris() {
        val sample = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        val b64 = java.util.Base64.getEncoder().encodeToString(sample)
        val decoded = decodeQRCodeDataUri("data:image/png;base64,$b64")
        assertArrayEquals(sample, decoded)

        val withNewlines = decodeQRCodeDataUri("  data:image/png;base64,\n${b64.take(4)}\n${b64.drop(4)}  ")
        assertArrayEquals(sample, withNewlines)

        assertNull(decodeQRCodeDataUri("https://h5.kugou.com/apps/loginQRCode/index.html?qrcode=abc"))
        assertNull(decodeQRCodeDataUri("data:image/png;base64,"))
    }

    @Test
    fun isDirectQRImageUrlDistinguishesImageLinksFromLoginPages() {
        assertTrue(isDirectQRImageUrl("https://cdn.example.com/qr/login.png"))
        assertTrue(isDirectQRImageUrl("https://cdn.example.com/qr/code.JPG?token=123#top"))
        assertTrue(isDirectQRImageUrl("http://192.168.31.1/login.webp"))
        assertFalse(isDirectQRImageUrl("https://music.163.com/login?codekey=abcdef"))
        assertFalse(isDirectQRImageUrl("https://passport.bilibili.com/h5-app/passport/login/scan?navhide=1"))
    }

    @Test
    fun detectNativeQRSignInSupportPrefersNativeQRForDualModePlugins() {
        val bilibiliStyle = """
            export async function signIn() {
                if (typeof host.webSignIn === "function") return signInOnPage();
                return signInWithQR();
            }
            async function signInWithQR() {
                host.signInPrompt({ qr: "https://passport.bilibili.com/...", text: "Scan" });
            }
        """.trimIndent()
        val youtubeStyle = """
            export async function signIn() {
                const { cookie } = await host.webSignIn({ url: "https://accounts.google.com" });
                return cookie;
            }
        """.trimIndent()
        assertTrue(QuickJSPluginSource.detectNativeQRSignInSupport(bilibiliStyle))
        assertFalse(QuickJSPluginSource.detectNativeQRSignInSupport(youtubeStyle))
    }

    @Test
    fun formatAudioBadgeLabelOmitsNumbersInCompactMode() {
        I18n.setLanguage(AppLanguage.CHINESE)
        val flac = AudioSignalPathInfo(
            sourceName = "酷狗",
            deliveryMode = "HTTP",
            codecFormat = "FLAC",
            qualityTier = "无损",
            isLossless = true,
            sampleRateHz = 44_100,
            bitDepth = 16,
            transitionMode = "无缝播放",
            outputDeviceName = "HDMI",
            outputPortType = "HDMI"
        )
        assertEquals("无损 · FLAC", formatAudioBadgeLabel(flac, compact = true))
        assertEquals("无损 · FLAC · 16-bit / 44.1 kHz", formatAudioBadgeLabel(flac, compact = false))

        val wav = flac.copy(codecFormat = "WAV (PCM)")
        assertEquals("无损 · WAV", formatAudioBadgeLabel(wav, compact = true))

        val hiRes = flac.copy(sampleRateHz = 96_000, bitDepth = 24)
        assertEquals("高解析度无损", formatAudioBadgeLabel(hiRes, compact = true))
        assertEquals("高解析度无损 · 24-bit / 96 kHz", formatAudioBadgeLabel(hiRes, compact = false))

        val aac = flac.copy(codecFormat = "AAC / M4A", isLossless = false, sampleRateHz = 44_100, bitDepth = 0)
        assertEquals("AAC", formatAudioBadgeLabel(aac, compact = true))
        assertEquals("AAC / M4A", formatAudioBadgeLabel(aac, compact = false))
    }

    @Test
    fun tvIconsAllInitializeWithUniform24ViewportAndNavMapping() {
        val all = listOf(
            TVIcons.HouseFill, TVIcons.MagnifyingGlass, TVIcons.MusicNoteList, TVIcons.Waveform, TVIcons.GearshapeFill,
            TVIcons.SquareFill, TVIcons.QuoteBubbleFill, TVIcons.Sparkles, TVIcons.ListBullet, TVIcons.TextBubbleFill,
            TVIcons.PlayFill, TVIcons.PauseFill, TVIcons.BackwardFill, TVIcons.ForwardFill, TVIcons.Shuffle,
            TVIcons.Repeat, TVIcons.Repeat1, TVIcons.Heart, TVIcons.HeartFill, TVIcons.HandThumbsUp,
            TVIcons.Calendar, TVIcons.ChartBarFill, TVIcons.MicFill, TVIcons.StarFill, TVIcons.RadioWaves,
            TVIcons.OpticalDisc, TVIcons.PersonFill, TVIcons.MusicNote, TVIcons.Clock, TVIcons.FolderFill,
            TVIcons.ChevronRight, TVIcons.Plus, TVIcons.Checkmark, TVIcons.CheckmarkCircleFill, TVIcons.Xmark,
            TVIcons.ArrowClockwise, TVIcons.Trash, TVIcons.TextInsert, TVIcons.TextAppend, TVIcons.GoBackward15,
            TVIcons.GoForward30, TVIcons.PuzzlepieceFill, TVIcons.SquareGrid2x2Fill, TVIcons.QrCode,
            TVIcons.SliderHorizontal, TVIcons.PaintpaletteFill, TVIcons.Wifi, TVIcons.Speedometer,
            TVIcons.Logout, TVIcons.Backspace, TVIcons.Warning
        )
        for (icon in all) {
            assertEquals(24.dp, icon.defaultWidth)
            assertEquals(24.dp, icon.defaultHeight)
            assertEquals(24f, icon.viewportWidth, 0.001f)
            assertEquals(24f, icon.viewportHeight, 0.001f)
        }
        assertEquals(TVIcons.ChartBarFill, TVIcons.forNavIcon("chart"))
        assertEquals(TVIcons.RadioWaves, TVIcons.forNavIcon("radio"))
        assertEquals(TVIcons.MicFill, TVIcons.forNavIcon("podcast"))
        assertEquals(TVIcons.Calendar, TVIcons.forNavIcon("calendar"))
        assertEquals(TVIcons.HeartFill, TVIcons.forNavIcon("heart"))
        assertEquals(TVIcons.OpticalDisc, TVIcons.forNavIcon("album"))
        assertEquals(TVIcons.PersonFill, TVIcons.forNavIcon("artist"))
        assertEquals(TVIcons.MusicNoteList, TVIcons.forNavIcon("playlist"))
        assertEquals(TVIcons.StarFill, TVIcons.forNavIcon("star"))
        assertEquals(TVIcons.Sparkles, TVIcons.forNavIcon("unknown"))
        assertEquals(TVIcons.Sparkles, TVIcons.forNavIcon(null))
    }
}
