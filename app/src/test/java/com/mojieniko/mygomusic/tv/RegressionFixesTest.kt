package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.state.AppState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
