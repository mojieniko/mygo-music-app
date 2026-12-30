package com.mojieniko.mygomusic.tv.core.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 国际化引擎（对照 Apple 端 `I18n.swift`）。
 */
object I18n {
    @Volatile
    private var selectedBacking: AppLanguage = AppLanguage.SYSTEM

    // 接入 Compose Snapshot 状态，使切换语言时全站即时重组生效
    private var selectedState by mutableStateOf(AppLanguage.SYSTEM)

    fun setLanguage(lang: AppLanguage) {
        selectedBacking = lang
        selectedState = lang
    }

    fun languageCode(): String = when (selectedState) {
        AppLanguage.ENGLISH -> "en"
        AppLanguage.CHINESE -> "zh-CN"
        AppLanguage.SYSTEM -> {
            val lang = Locale.getDefault().language.lowercase()
            if (lang.startsWith("zh")) "zh-CN" else "en"
        }
    }

    fun t(key: String): String {
        if (languageCode() == "zh-CN") {
            zhCN[key]?.let { return it }
        }
        val pipe = key.indexOf('|')
        return if (pipe >= 0) key.substring(0, pipe) else key
    }

    fun tc(key: String, context: String): String = t("$key|$context")

    private val swiftObjPlaceholderRegex = Regex("%(\\d+\\$)?@")

    fun tf(key: String, vararg args: Any?): String {
        val fmt = swiftObjPlaceholderRegex.replace(t(key)) { m ->
            val pos = m.groupValues[1]
            "%${pos}s"
        }
        return try {
            String.format(Locale.getDefault(), fmt, *args)
        } catch (_: Exception) {
            fmt
        }
    }

    fun songs(count: Int): String =
        if (languageCode() == "zh-CN") "$count 首" else if (count == 1) "1 song" else "$count songs"

    fun albums(count: Int): String =
        if (languageCode() == "zh-CN") "$count 张专辑" else if (count == 1) "1 album" else "$count albums"

    fun today(): String {
        val pattern = if (languageCode() == "zh-CN") "M月d日 EEEE" else "EEEE, MMM d"
        val locale = if (languageCode() == "zh-CN") Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
        return SimpleDateFormat(pattern, locale).format(Date())
    }

    private val zhCN: Map<String, String> = mapOf(
        "Home" to "首页",
        "Search" to "搜索",
        "Library" to "音乐库",
        "Now Playing" to "正在播放",
        "Settings" to "设置",
        "Explore" to "探索",
        "Daily Picks" to "每日推荐",
        "Recently Played" to "最近播放",
        "Liked Songs" to "我喜欢的音乐",
        "Playlists" to "歌单",
        "Playlist" to "歌单",
        "Albums" to "专辑",
        "Album" to "专辑",
        "Artists" to "歌手",
        "Artist" to "歌手",
        "Songs" to "歌曲",
        "Stations" to "电台",
        "Podcasts" to "播客",
        "Local Files" to "本地文件",
        "Play" to "播放",
        "Pause" to "暂停",
        "Play All" to "播放全部",
        "Shuffle" to "随机播放",
        "Next" to "下一首",
        "Previous" to "上一首",
        "See All" to "查看全部",
        "Show Less" to "收起",
        "Load More" to "加载更多",
        "Loading…" to "正在加载…",
        "Searching…" to "正在搜索…",
        "Nothing here yet" to "这里还没有内容",
        "Nothing found" to "没有找到相关内容",
        "Retry" to "重试",
        "Cancel" to "取消",
        "Save" to "保存",
        "Save|library" to "收藏",
        "Saved" to "已收藏",
        "Done" to "完成",
        "Close" to "关闭",
        "Follow" to "关注",
        "Following" to "已关注",
        "Top Songs" to "热门歌曲",
        "Latest Release" to "最新发行",
        "Latest Album" to "最新专辑",
        "Cover" to "封面",
        "Lyrics" to "歌词",
        "Stage" to "律动",
        "Up Next" to "待播清单",
        "Comments" to "评论",
        "Top Comment" to "热门评论",
        "No comments yet" to "暂无评论",
        "Loading lyrics…" to "正在加载歌词…",
        "No lyrics. Enjoy the music." to "暂无歌词，享受音乐。",
        "Nothing Playing" to "当前未在播放",
        "Start Listening" to "开始听歌",
        "Pick a song from Home, Search or Library to start listening on Android TV" to "从首页、搜索或音乐库选择一首歌曲开始聆听",
        "Clear Queue" to "清空队列",
        "Queue Cleared" to "已清空队列",
        "Removed from Up Next" to "已从待播清单移除",
        "Playing next" to "已添加到下一首播放",
        "Play Next" to "下一首播放",
        "Add to Up Next" to "添加到待播清单",
        "Remove from Up Next" to "从待播清单移除",
        "Added to Up Next" to "已添加到待播清单",
        "Like" to "喜欢",
        "Unlike" to "取消喜欢",
        "Go to Album" to "前往专辑",
        "Go to Artist" to "前往歌手",
        "Search Music" to "搜索音乐",
        "Songs, albums, artists, playlists" to "搜索歌曲、专辑、歌手、歌单",
        "Recent Searches" to "最近搜索",
        "Clear History" to "清空历史",
        "No liked songs yet" to "还没有喜欢的歌曲",
        "No recent tracks yet" to "暂无最近播放记录",
        "No local audio files found" to "未找到本地音频文件",
        "No playlists yet" to "暂无歌单",
        "No saved albums yet" to "暂无收藏专辑",
        "No subscribed podcasts yet" to "暂无订阅播客",
        "Upload songs via Phone Companion to play offline" to "可通过手机伴侣上传本地音频文件离线播放",
        "Plugins" to "插件",
        "Plugin Store" to "插件商店",
        "Phone Companion" to "手机伴侣",
        "Audio Quality" to "音质与播放",
        "Appearance" to "外观",
        "Streaming Quality" to "在线播放音质",
        "Standard" to "标准",
        "High" to "高品",
        "Lossless" to "无损",
        "Hi-Res Lossless" to "高解析度无损",
        "Bit-Perfect Lossless" to "无损音频",
        "Standard Audio" to "标准音频",
        "Audio Signal Path" to "音频信号路径",
        "Source" to "音源",
        "Container Format" to "容器格式",
        "Sample Rate & Bit Depth" to "采样率与位深",
        "Bitrate" to "码率",
        "Delivery" to "传输方式",
        "Transition" to "切歌衔接",
        "Audio Output" to "音频输出",
        "Gapless Playback" to "无缝播放",
        "Gapless Playback Description" to "预缓冲下一首，实现曲目间零停顿衔接",
        "Off" to "关闭",
        "Clear Audio Cache" to "清理音频缓存",
        "Clear Audio Cache Description" to "删除已缓存的在线音频文件",
        "Cache cleared" to "缓存已清理",
        "Accent Color" to "主题强调色",
        "Crimson" to "绯红",
        "Amber Gold" to "琥珀金",
        "Glacier Blue" to "冰川蓝",
        "Dream Purple" to "梦幻紫",
        "Emerald Green" to "翡翠绿",
        "Stage Style" to "律动舞台风格",
        "Flow" to "流光",
        "Steps" to "云阶",
        "Tilt" to "倾诉",
        "Stage Sparks" to "音律火花粒子",
        "Stage Sparks Description" to "随鼓点与重音绽放放射光束火花",
        "Reduced Effects" to "低端设备精简动效",
        "Reduced Effects Description" to "降低粒子与光晕负载，提升老盒子流畅度",
        "Language" to "语言",
        "Language Description" to "切换界面显示语言",
        "Follow System" to "跟随系统",
        "Enabled" to "已启用",
        "Disabled" to "已禁用",
        "Active" to "当前使用",
        "Switch Source" to "切换音源",
        "Sign In" to "登录",
        "Sign Out" to "退出登录",
        "Config" to "配置",
        "Hide Config" to "收起配置",
        "Detecting…" to "检测中…",
        "Lossless Source · Bluetooth Audio" to "无损音源 · 蓝牙音频",
        "Bluetooth Audio" to "蓝牙音频",
        "USB Audio" to "USB 音频",
        "Headphones" to "有线耳机",
        "Built-in Speaker" to "内置扬声器",
        "Decoder" to "解码器",
        "Lossless unavailable, switched to High quality" to "当前曲目无损不可用，已切换高品音质",
        "Unsupported encrypted audio format" to "暂不支持播放加密音频格式",
        "Signed in" to "已登录",
        "Preparing sign-in…" to "正在准备登录…",
        "Enable" to "启用",
        "Disable" to "禁用",
        "Remove" to "移除",
        "Update" to "更新",
        "Update All" to "全部更新",
        "Check for Updates" to "检查更新",
        "Update to %s" to "可更新至 %s",
        "Install" to "安装",
        "Installed" to "已安装",
        "Installing…" to "正在安装…",
        "Install from GitHub" to "从 GitHub 安装插件",
        "Refresh" to "刷新",
        "No plugins installed" to "尚未安装插件",
        "Load Warnings" to "加载警告",
        "Companion Running" to "伴侣服务运行中",
        "Companion Stopped" to "伴侣服务已停止",
        "Pairing Code" to "配对码",
        "Start Companion" to "启动伴侣服务",
        "Stop Companion" to "停止伴侣服务",
        "Refresh QR Code" to "刷新二维码",
        "Scan QR code with your iPhone to install plugins, enter settings or complete web sign-in" to "用 iPhone 扫描二维码即可一键同步插件与登录态，或管理电视配置",
        "TV Companion Sync Tip" to "支持 iPhone 版 MyGo Music 一键直传插件源码、会员 Cookie 与偏好",
        "Companion Step 1" to "确保手机与电视连接在同一局域网 Wi-Fi",
        "Companion Step 2" to "使用相机或 iPhone 版 MyGo Music 扫描左侧二维码",
        "Companion Step 3" to "支持远程装插件、同步登录态、传本地无损音乐",
        "Complete Sign-In on iPhone" to "请在手机上完成登录",
        "Web Sign-In Relay" to "网页 Cookie 接管",
        "Scan with iPhone on Same Wi-Fi" to "请使用同一 Wi-Fi 下的手机扫码",
        "Sign in to play this song" to "请先登录以播放此歌曲",
        "The plugin needs setting up" to "请先完成插件设置",
        "This song isn't available" to "此歌曲暂不可用",
        "Couldn't play this song" to "无法播放此歌曲",
        "Unavailable" to "暂不可播",
        "This track is currently unavailable (VIP or copyright restricted)" to "此歌曲暂不可播（VIP 或版权受限）",
        "No playable tracks in this list (VIP or copyright restricted)" to "此列表暂无可播放曲目（VIP 或版权受限）",
        "This plugin update requests additional permissions:" to "此插件更新申请了新的权限：",
        "Approve & Update" to "授权并更新",
        "Seek Hint" to "左右方向键快退 / 快进 10 秒",
        "◀ -10s · +10s ▶" to "◀ 快退 10s · 快进 10s ▶",
        "%d Tracks" to "%d 首歌曲",
        "%s and more · %s" to "%s 等 · %s",
        "Synced %d plugins and %d accounts from %s" to "已从 %3\$s 同步 %1\$d 个插件和 %2\$d 个账号",
        "Press Back again to exit" to "再按一次返回键退出",
        "Clear Up Next confirmation" to "确定要清空当前待播清单中的 %d 首歌曲吗？",
        "Confirm remove plugin message" to "确定要移除「%s」吗？移除后相关登录态将被清除。",
        "Remove Plugin" to "移除插件",
        "Configure" to "配置",
        "No plugin settings" to "此插件暂无可配置项",
        "Configured" to "已配置",
        "Not configured" to "未配置",
        "Clear history confirmation" to "确定要清空所有最近搜索记录吗？",
        "Space" to "空格",
        "Backspace" to "退格",
        "Clear" to "清空",
        "No songs match" to "没有找到匹配的歌曲",
        "No albums match" to "没有找到匹配的专辑",
        "No artists match" to "没有找到匹配的歌手",
        "No playlists match" to "没有找到匹配的歌单",
        "No podcasts match" to "没有找到匹配的播客",
        "Loading plugin store…" to "正在加载插件商店…",
        "GitHub repo placeholder" to "输入 owner/repo（如 mojieniko/mygo-plugin）",
        "Open Settings" to "前往设置",
        "Open Plugin Store" to "前往插件商店",
        "Open Phone Companion" to "打开手机伴侣",
        "No plugins hint" to "可在「插件商店」一键安装，或通过「手机伴侣」从 iPhone 同步",
        "Saved to library" to "已收藏到音乐库",
        "Removed from library" to "已从音乐库移除",
        "No tracks available" to "暂无曲目",
        "Loading details…" to "正在加载详情…",
        "Empty playlist hint" to "这里还没有任何曲目",
        "Audio cache used" to "当前缓存占用：%s",
        "Checking updates…" to "正在检查更新…"
    )
}
