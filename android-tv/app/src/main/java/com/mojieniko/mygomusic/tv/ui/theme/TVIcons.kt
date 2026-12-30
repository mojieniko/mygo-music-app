package com.mojieniko.mygomusic.tv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/**
 * 1:1 对标 Apple tvOS（SF Symbols 几何风格）的自研统一矢量图标库：
 * 统一 24×24 光学视口、圆头圆角描边与 EvenOdd 镂空实心轮廓，零外部依赖。
 */
object TVIcons {
    private val Black = SolidColor(Color.Black)

    private inline fun vec(
        name: String,
        crossinline block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = "TVIcons.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.fill(
        fillType: PathFillType = PathFillType.NonZero,
        block: PathBuilder.() -> Unit
    ) {
        val pb = PathBuilder().apply(block)
        addPath(pathData = pb.nodes, pathFillType = fillType, fill = Black)
    }

    private fun ImageVector.Builder.stroke(
        width: Float = 2.0f,
        block: PathBuilder.() -> Unit
    ) {
        val pb = PathBuilder().apply(block)
        addPath(
            pathData = pb.nodes,
            stroke = Black,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, cr: Float) {
        val c = cr.coerceAtMost((r - l) / 2f).coerceAtMost((b - t) / 2f)
        moveTo(l + c, t)
        lineTo(r - c, t)
        quadTo(r, t, r, t + c)
        lineTo(r, b - c)
        quadTo(r, b, r - c, b)
        lineTo(l + c, b)
        quadTo(l, b, l, b - c)
        lineTo(l, t + c)
        quadTo(l, t, l + c, t)
        close()
    }

    private fun PathBuilder.appleBubble() {
        moveTo(7.4f, 3.2f)
        lineTo(16.6f, 3.2f)
        curveTo(19.9f, 3.2f, 21.6f, 4.9f, 21.6f, 8.2f)
        lineTo(21.6f, 12.6f)
        curveTo(21.6f, 15.9f, 19.9f, 17.6f, 16.6f, 17.6f)
        lineTo(11.4f, 17.6f)
        lineTo(8.0f, 20.9f)
        quadTo(7.05f, 21.65f, 6.75f, 20.35f)
        lineTo(6.95f, 17.55f)
        curveTo(3.85f, 17.3f, 2.4f, 15.65f, 2.4f, 12.6f)
        lineTo(2.4f, 8.2f)
        curveTo(2.4f, 4.9f, 4.1f, 3.2f, 7.4f, 3.2f)
        close()
    }

    // ─── 顶部导航栏（5 枚，经 10x SF Symbols 像素级比对校准）───────

    /** house.fill：宽扁比例 + 独立厚屋顶 + 右侧小烟囱 + 留缝屋身 + 带门槛居中门洞 */
    val HouseFill: ImageVector by lazy {
        vec("HouseFill") {
            fill {
                moveTo(12.0f, 2.6f)
                quadTo(12.85f, 2.6f, 13.45f, 3.25f)
                lineTo(16.4f, 5.8f)
                lineTo(16.4f, 3.95f)
                quadTo(16.4f, 3.2f, 17.2f, 3.2f)
                lineTo(18.4f, 3.2f)
                quadTo(19.2f, 3.2f, 19.2f, 3.95f)
                lineTo(19.2f, 8.2f)
                lineTo(22.15f, 10.75f)
                quadTo(22.85f, 11.4f, 22.25f, 12.2f)
                quadTo(21.55f, 12.8f, 20.8f, 12.15f)
                lineTo(12.6f, 5.15f)
                quadTo(12.0f, 4.65f, 11.4f, 5.15f)
                lineTo(3.2f, 12.15f)
                quadTo(2.45f, 12.8f, 1.75f, 12.2f)
                quadTo(1.15f, 11.4f, 1.85f, 10.75f)
                lineTo(10.55f, 3.25f)
                quadTo(11.15f, 2.6f, 12.0f, 2.6f)
                close()
            }
            fill(PathFillType.EvenOdd) {
                moveTo(12.0f, 6.45f)
                lineTo(19.65f, 12.9f)
                lineTo(19.65f, 19.15f)
                quadTo(19.65f, 21.15f, 17.65f, 21.15f)
                lineTo(6.35f, 21.15f)
                quadTo(4.35f, 21.15f, 4.35f, 19.15f)
                lineTo(4.35f, 12.9f)
                close()
                // 带底部实心白门槛的居中门洞
                roundRect(9.95f, 13.7f, 14.05f, 19.95f, 0.55f)
            }
        }
    }

    /** magnifyingglass：饱满圆环 + 粗实圆头手柄 */
    val MagnifyingGlass: ImageVector by lazy {
        vec("MagnifyingGlass") {
            stroke(2.55f) {
                circle(10.2f, 10.2f, 6.75f)
            }
            stroke(2.8f) {
                moveTo(15.15f, 15.15f)
                lineTo(20.65f, 20.65f)
            }
        }
    }

    /** music.note.list：左侧 3 条紧凑等长横线 + 右侧挺拔斜旗音符 */
    val MusicNoteList: ImageVector by lazy {
        vec("MusicNoteList") {
            stroke(2.05f) {
                moveTo(3.1f, 7.4f); lineTo(10.0f, 7.4f)
                moveTo(3.1f, 11.2f); lineTo(10.0f, 11.2f)
                moveTo(3.1f, 15.0f); lineTo(10.0f, 15.0f)
            }
            fill {
                moveTo(13.2f, 16.5f)
                lineTo(13.2f, 6.1f)
                quadTo(13.2f, 5.3f, 14.0f, 5.0f)
                lineTo(19.7f, 3.05f)
                quadTo(20.8f, 2.7f, 20.8f, 3.95f)
                lineTo(20.8f, 7.5f)
                quadTo(20.8f, 8.2f, 20.0f, 8.5f)
                lineTo(15.1f, 10.2f)
                lineTo(15.1f, 17.8f)
                close()
                // 左倾饱满椭圆符头
                moveTo(15.05f, 17.1f)
                curveTo(15.45f, 18.65f, 14.1f, 20.25f, 12.15f, 20.7f)
                curveTo(10.35f, 21.1f, 9.05f, 20.35f, 8.75f, 19.15f)
                curveTo(8.45f, 17.75f, 9.8f, 16.15f, 11.65f, 15.7f)
                curveTo(13.35f, 15.3f, 14.7f, 15.9f, 15.05f, 17.1f)
                close()
            }
        }
    }

    /** waveform：6 根双峰有机错落粗圆头柱（1:1 对标 Apple SF） */
    val Waveform: ImageVector by lazy {
        vec("Waveform") {
            stroke(1.9f) {
                moveTo(3.2f, 9.7f); lineTo(3.2f, 14.3f)
                moveTo(6.7f, 6.4f); lineTo(6.7f, 17.6f)
                moveTo(10.2f, 2.9f); lineTo(10.2f, 21.1f)
                moveTo(13.7f, 7.6f); lineTo(13.7f, 16.4f)
                moveTo(17.2f, 5.1f); lineTo(17.2f, 18.9f)
                moveTo(20.7f, 9.3f); lineTo(20.7f, 14.7f)
            }
        }
    }

    /** gearshape.fill：8 枚宽胖圆润梯形厚齿 + 浅圆齿谷 + 适中中孔 */
    val GearshapeFill: ImageVector by lazy {
        vec("GearshapeFill") {
            fill(PathFillType.EvenOdd) {
                val outerR = 10.05f
                val innerR = 7.95f
                val teeth = 8
                val step = (2.0 * Math.PI) / teeth
                fun pt(a: Double, r: Float): Pair<Float, Float> =
                    (12f + (Math.cos(a) * r).toFloat()) to (12f + (Math.sin(a) * r).toFloat())

                for (i in 0 until teeth) {
                    val b = i * step
                    val (p0x, p0y) = pt(b - 0.25, innerR)
                    val (p1x, p1y) = pt(b - 0.19, outerR)
                    val (c1x, c1y) = pt(b, outerR * 1.03f)
                    val (p2x, p2y) = pt(b + 0.19, outerR)
                    val (p3x, p3y) = pt(b + 0.25, innerR)
                    val (c2x, c2y) = pt(b + step * 0.5, innerR * 0.96f)
                    val (p4x, p4y) = pt(b + step - 0.25, innerR)
                    if (i == 0) moveTo(p0x, p0y) else lineTo(p0x, p0y)
                    lineTo(p1x, p1y)
                    quadTo(c1x, c1y, p2x, p2y)
                    lineTo(p3x, p3y)
                    quadTo(c2x, c2y, p4x, p4y)
                }
                close()
                circle(12f, 12f, 3.65f)
            }
        }
    }

    // ─── 播放底栏模式（5 枚，经 10x SF Symbols 像素级比对校准）──────

    /** square.fill：略宽微圆角方砖 */
    val SquareFill: ImageVector by lazy {
        vec("SquareFill") {
            fill { roundRect(3.6f, 4.1f, 20.4f, 19.9f, 3.1f) }
        }
    }

    /** quote.bubble.fill：宽扁大圆角气泡 + 左下小尾 + 饱满 99 双引号 */
    val QuoteBubbleFill: ImageVector by lazy {
        vec("QuoteBubbleFill") {
            fill(PathFillType.EvenOdd) {
                appleBubble()
                circle(9.25f, 9.25f, 1.85f)
                moveTo(11.05f, 9.2f)
                curveTo(11.2f, 11.8f, 10.05f, 13.15f, 8.35f, 13.4f)
                quadTo(7.75f, 13.4f, 7.95f, 12.4f)
                curveTo(9.1f, 12.05f, 9.65f, 11.4f, 9.6f, 10.6f)
                close()
                circle(14.75f, 9.25f, 1.85f)
                moveTo(16.55f, 9.2f)
                curveTo(16.7f, 11.8f, 15.55f, 13.15f, 13.85f, 13.4f)
                quadTo(13.25f, 13.4f, 13.45f, 12.4f)
                curveTo(14.6f, 12.05f, 15.15f, 11.4f, 15.1f, 10.6f)
                close()
            }
        }
    }

    /** sparkles：中下偏右修长主星 + 中左中星 + 正上偏左小星 */
    val Sparkles: ImageVector by lazy {
        vec("Sparkles") {
            fun PathBuilder.star(cx: Float, cy: Float, rx: Float, ry: Float, pinch: Float) {
                moveTo(cx, cy - ry)
                quadTo(cx + pinch, cy - pinch, cx + rx, cy)
                quadTo(cx + pinch, cy + pinch, cx, cy + ry)
                quadTo(cx - pinch, cy + pinch, cx - rx, cy)
                quadTo(cx - pinch, cy - pinch, cx, cy - ry)
                close()
            }
            fill {
                star(13.4f, 14.7f, 6.4f, 7.2f, 0.92f)
                star(6.4f, 8.2f, 3.7f, 4.1f, 0.62f)
                star(11.2f, 4.1f, 2.3f, 2.6f, 0.42f)
            }
        }
    }

    /** list.bullet：紧凑扁宽三圆点 + 等长圆头三横线 */
    val ListBullet: ImageVector by lazy {
        vec("ListBullet") {
            fill {
                circle(4.2f, 6.8f, 1.55f)
                circle(4.2f, 12.0f, 1.55f)
                circle(4.2f, 17.2f, 1.55f)
            }
            stroke(2.05f) {
                moveTo(8.6f, 6.8f); lineTo(20.6f, 6.8f)
                moveTo(8.6f, 12.0f); lineTo(20.6f, 12.0f)
                moveTo(8.6f, 17.2f); lineTo(20.6f, 17.2f)
            }
        }
    }

    /** text.bubble.fill：同款宽扁大圆角气泡 + 上长下短两条纤细横槽 */
    val TextBubbleFill: ImageVector by lazy {
        vec("TextBubbleFill") {
            fill(PathFillType.EvenOdd) {
                appleBubble()
                roundRect(6.8f, 7.6f, 17.2f, 9.1f, 0.75f)
                roundRect(6.8f, 11.5f, 13.4f, 13.0f, 0.75f)
            }
        }
    }

    // ─── 核心播控（10 枚）─────────────────────────────────────────

    /** play.fill：微右偏圆角实心三角 */
    val PlayFill: ImageVector by lazy {
        vec("PlayFill") {
            fill {
                moveTo(7.3f, 5.2f)
                quadTo(7.3f, 3.8f, 8.6f, 4.55f)
                lineTo(19.2f, 10.75f)
                quadTo(20.45f, 11.5f, 20.45f, 12.0f)
                quadTo(20.45f, 12.5f, 19.2f, 13.25f)
                lineTo(8.6f, 19.45f)
                quadTo(7.3f, 20.2f, 7.3f, 18.8f)
                close()
            }
        }
    }

    /** pause.fill：双圆角竖条 */
    val PauseFill: ImageVector by lazy {
        vec("PauseFill") {
            fill {
                roundRect(5.8f, 4.4f, 10.1f, 19.6f, 1.6f)
                roundRect(13.9f, 4.4f, 18.2f, 19.6f, 1.6f)
            }
        }
    }

    /** backward.fill：Apple Music 经典双联左向圆角三角 ◀◀ */
    val BackwardFill: ImageVector by lazy {
        vec("BackwardFill") {
            fill {
                // 左三角
                moveTo(11.3f, 6.7f)
                quadTo(11.3f, 5.6f, 10.35f, 6.18f)
                lineTo(2.9f, 11.15f)
                quadTo(2.0f, 11.75f, 2.0f, 12.0f)
                quadTo(2.0f, 12.25f, 2.9f, 12.85f)
                lineTo(10.35f, 17.82f)
                quadTo(11.3f, 18.4f, 11.3f, 17.3f)
                close()
                // 右三角
                moveTo(20.9f, 6.7f)
                quadTo(20.9f, 5.6f, 19.95f, 6.18f)
                lineTo(12.5f, 11.15f)
                quadTo(11.6f, 11.75f, 11.6f, 12.0f)
                quadTo(11.6f, 12.25f, 12.5f, 12.85f)
                lineTo(19.95f, 17.82f)
                quadTo(20.9f, 18.4f, 20.9f, 17.3f)
                close()
            }
        }
    }

    /** forward.fill：Apple Music 经典双联右向圆角三角 ▶▶ */
    val ForwardFill: ImageVector by lazy {
        vec("ForwardFill") {
            fill {
                // 左三角
                moveTo(3.1f, 6.7f)
                quadTo(3.1f, 5.6f, 4.05f, 6.18f)
                lineTo(11.5f, 11.15f)
                quadTo(12.4f, 11.75f, 12.4f, 12.0f)
                quadTo(12.4f, 12.25f, 11.5f, 12.85f)
                lineTo(4.05f, 17.82f)
                quadTo(3.1f, 18.4f, 3.1f, 17.3f)
                close()
                // 右三角
                moveTo(12.7f, 6.7f)
                quadTo(12.7f, 5.6f, 13.65f, 6.18f)
                lineTo(21.1f, 11.15f)
                quadTo(22.0f, 11.75f, 22.0f, 12.0f)
                quadTo(22.0f, 12.25f, 21.1f, 12.85f)
                lineTo(13.65f, 17.82f)
                quadTo(12.7f, 18.4f, 12.7f, 17.3f)
                close()
            }
        }
    }

    /** shuffle：平滑交叉双路径 + 双箭头 */
    val Shuffle: ImageVector by lazy {
        vec("Shuffle") {
            stroke(2.0f) {
                moveTo(3.2f, 17.2f)
                lineTo(6.4f, 17.2f)
                curveTo(10.0f, 17.2f, 11.8f, 6.8f, 16.0f, 6.8f)
                lineTo(20.2f, 6.8f)
                moveTo(17.9f, 4.5f); lineTo(20.4f, 6.8f); lineTo(17.9f, 9.1f)

                moveTo(3.2f, 6.8f)
                lineTo(6.4f, 6.8f)
                curveTo(10.0f, 6.8f, 11.8f, 17.2f, 16.0f, 17.2f)
                lineTo(20.2f, 17.2f)
                moveTo(17.9f, 14.9f); lineTo(20.4f, 17.2f); lineTo(17.9f, 19.5f)
            }
        }
    }

    /** repeat：圆角上下循环双箭头 */
    val Repeat: ImageVector by lazy {
        vec("Repeat") {
            stroke(2.0f) {
                moveTo(4.0f, 11.2f)
                lineTo(4.0f, 9.0f)
                quadTo(4.0f, 6.2f, 6.8f, 6.2f)
                lineTo(19.6f, 6.2f)
                moveTo(17.1f, 3.8f); lineTo(19.8f, 6.2f); lineTo(17.1f, 8.6f)

                moveTo(20.0f, 12.8f)
                lineTo(20.0f, 15.0f)
                quadTo(20.0f, 17.8f, 17.2f, 17.8f)
                lineTo(4.4f, 17.8f)
                moveTo(6.9f, 15.4f); lineTo(4.2f, 17.8f); lineTo(6.9f, 20.2f)
            }
        }
    }

    /** repeat.1：圆角循环箭头 + 居中 1 */
    val Repeat1: ImageVector by lazy {
        vec("Repeat1") {
            stroke(2.0f) {
                moveTo(4.0f, 11.2f)
                lineTo(4.0f, 9.0f)
                quadTo(4.0f, 6.2f, 6.8f, 6.2f)
                lineTo(19.6f, 6.2f)
                moveTo(17.1f, 3.8f); lineTo(19.8f, 6.2f); lineTo(17.1f, 8.6f)

                moveTo(20.0f, 12.8f)
                lineTo(20.0f, 15.0f)
                quadTo(20.0f, 17.8f, 17.2f, 17.8f)
                lineTo(4.4f, 17.8f)
                moveTo(6.9f, 15.4f); lineTo(4.2f, 17.8f); lineTo(6.9f, 20.2f)
            }
            stroke(1.9f) {
                moveTo(11.1f, 10.2f)
                lineTo(12.2f, 9.2f)
                lineTo(12.2f, 14.8f)
            }
        }
    }

    /** heart：饱满圆润轮廓心形 */
    val Heart: ImageVector by lazy {
        vec("Heart") {
            stroke(2.0f) {
                moveTo(12f, 19.6f)
                curveTo(11.6f, 19.6f, 3.4f, 14.35f, 3.4f, 8.85f)
                curveTo(3.4f, 5.95f, 5.65f, 4.0f, 8.2f, 4.0f)
                curveTo(9.95f, 4.0f, 11.25f, 4.95f, 12.0f, 6.25f)
                curveTo(12.75f, 4.95f, 14.05f, 4.0f, 15.8f, 4.0f)
                curveTo(18.35f, 4.0f, 20.6f, 5.95f, 20.6f, 8.85f)
                curveTo(20.6f, 14.35f, 12.4f, 19.6f, 12f, 19.6f)
                close()
            }
        }
    }

    /** heart.fill：饱满圆润实心心形 */
    val HeartFill: ImageVector by lazy {
        vec("HeartFill") {
            fill {
                moveTo(12f, 20.0f)
                curveTo(11.55f, 20.0f, 2.9f, 14.55f, 2.9f, 8.8f)
                curveTo(2.9f, 5.65f, 5.35f, 3.55f, 8.1f, 3.55f)
                curveTo(9.9f, 3.55f, 11.25f, 4.55f, 12.0f, 5.95f)
                curveTo(12.75f, 4.55f, 14.1f, 3.55f, 15.9f, 3.55f)
                curveTo(18.65f, 3.55f, 21.1f, 5.65f, 21.1f, 8.8f)
                curveTo(21.1f, 14.55f, 12.45f, 20.0f, 12f, 20.0f)
                close()
            }
        }
    }

    /** hand.thumbsup：圆润线框点赞拇指 */
    val HandThumbsUp: ImageVector by lazy {
        vec("HandThumbsUp") {
            stroke(1.9f) {
                moveTo(7.4f, 10.6f)
                lineTo(10.8f, 3.9f)
                quadTo(11.6f, 2.8f, 12.8f, 3.3f)
                quadTo(13.9f, 3.8f, 13.7f, 5.4f)
                lineTo(13.1f, 9.6f)
                lineTo(18.4f, 9.6f)
                quadTo(20.6f, 9.6f, 20.2f, 12.1f)
                lineTo(19.0f, 18.0f)
                quadTo(18.6f, 19.9f, 16.7f, 19.9f)
                lineTo(7.4f, 19.9f)
                close()
                moveTo(7.4f, 10.6f)
                lineTo(4.0f, 10.6f)
                lineTo(4.0f, 19.9f)
                lineTo(7.4f, 19.9f)
            }
        }
    }

    // ─── 首页探索与全站通用图标 ────────────────────────────────────

    val Calendar: ImageVector by lazy {
        vec("Calendar") {
            stroke(1.9f) {
                roundRect(3.5f, 5.2f, 20.5f, 20.0f, 3.0f)
                moveTo(3.5f, 10.0f); lineTo(20.5f, 10.0f)
                moveTo(8.0f, 3.4f); lineTo(8.0f, 6.8f)
                moveTo(16.0f, 3.4f); lineTo(16.0f, 6.8f)
            }
            fill {
                roundRect(7.4f, 12.8f, 10.0f, 15.2f, 0.7f)
                roundRect(11.0f, 12.8f, 13.6f, 15.2f, 0.7f)
                roundRect(14.6f, 12.8f, 17.2f, 15.2f, 0.7f)
            }
        }
    }

    val ChartBarFill: ImageVector by lazy {
        vec("ChartBarFill") {
            fill {
                roundRect(3.6f, 11.4f, 7.6f, 20.2f, 1.5f)
                roundRect(10.0f, 4.0f, 14.0f, 20.2f, 1.5f)
                roundRect(16.4f, 8.2f, 20.4f, 20.2f, 1.5f)
            }
        }
    }

    val MicFill: ImageVector by lazy {
        vec("MicFill") {
            fill { roundRect(8.8f, 3.0f, 15.2f, 13.4f, 3.2f) }
            stroke(1.95f) {
                moveTo(5.8f, 11.2f)
                arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 18.2f, 11.2f)
                moveTo(12.0f, 17.4f); lineTo(12.0f, 20.6f)
                moveTo(8.6f, 20.6f); lineTo(15.4f, 20.6f)
            }
        }
    }

    val StarFill: ImageVector by lazy {
        vec("StarFill") {
            fill {
                moveTo(12.0f, 3.2f)
                lineTo(14.65f, 8.6f)
                lineTo(20.6f, 9.45f)
                lineTo(16.3f, 13.65f)
                lineTo(17.3f, 19.6f)
                lineTo(12.0f, 16.8f)
                lineTo(6.7f, 19.6f)
                lineTo(7.7f, 13.65f)
                lineTo(3.4f, 9.45f)
                lineTo(9.35f, 8.6f)
                close()
            }
        }
    }

    val RadioWaves: ImageVector by lazy {
        vec("RadioWaves") {
            fill { circle(12f, 12f, 2.0f) }
            stroke(1.9f) {
                moveTo(8.2f, 8.2f); arcTo(5.4f, 5.4f, 0f, false, false, 8.2f, 15.8f)
                moveTo(15.8f, 8.2f); arcTo(5.4f, 5.4f, 0f, false, true, 15.8f, 15.8f)
                moveTo(5.3f, 5.3f); arcTo(9.5f, 9.5f, 0f, false, false, 5.3f, 18.7f)
                moveTo(18.7f, 5.3f); arcTo(9.5f, 9.5f, 0f, false, true, 18.7f, 18.7f)
            }
        }
    }

    val OpticalDisc: ImageVector by lazy {
        vec("OpticalDisc") {
            fill(PathFillType.EvenOdd) {
                circle(12f, 12f, 9.0f)
                circle(12f, 12f, 3.1f)
            }
            fill { circle(12f, 12f, 1.3f) }
        }
    }

    val PersonFill: ImageVector by lazy {
        vec("PersonFill") {
            fill {
                circle(12f, 7.6f, 4.1f)
                moveTo(4.2f, 19.4f)
                curveTo(4.2f, 15.5f, 7.7f, 13.3f, 12.0f, 13.3f)
                curveTo(16.3f, 13.3f, 19.8f, 15.5f, 19.8f, 19.4f)
                quadTo(19.8f, 20.4f, 18.8f, 20.4f)
                lineTo(5.2f, 20.4f)
                quadTo(4.2f, 20.4f, 4.2f, 19.4f)
                close()
            }
        }
    }

    val MusicNote: ImageVector by lazy {
        vec("MusicNote") {
            fill {
                moveTo(8.5f, 16.5f)
                lineTo(8.5f, 6.2f)
                quadTo(8.5f, 5.3f, 9.35f, 5.05f)
                lineTo(18.8f, 3.15f)
                quadTo(19.9f, 2.9f, 19.9f, 4.0f)
                lineTo(19.9f, 15.0f)
                lineTo(18.0f, 15.0f)
                lineTo(18.0f, 6.7f)
                lineTo(10.4f, 8.2f)
                lineTo(10.4f, 17.5f)
                close()
                circle(7.4f, 17.6f, 3.0f)
                circle(16.9f, 15.6f, 3.0f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        vec("Clock") {
            stroke(2.0f) {
                circle(12f, 12f, 8.6f)
                moveTo(12f, 7.2f); lineTo(12f, 12.2f); lineTo(15.6f, 14.3f)
            }
        }
    }

    val FolderFill: ImageVector by lazy {
        vec("FolderFill") {
            fill {
                moveTo(3.0f, 7.6f)
                quadTo(3.0f, 5.4f, 5.2f, 5.4f)
                lineTo(8.9f, 5.4f)
                quadTo(10.0f, 5.4f, 10.7f, 6.25f)
                lineTo(11.9f, 7.6f)
                lineTo(18.8f, 7.6f)
                quadTo(21.0f, 7.6f, 21.0f, 9.8f)
                lineTo(21.0f, 17.6f)
                quadTo(21.0f, 19.8f, 18.8f, 19.8f)
                lineTo(5.2f, 19.8f)
                quadTo(3.0f, 19.8f, 3.0f, 17.6f)
                close()
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        vec("ChevronRight") {
            stroke(2.25f) {
                moveTo(9.0f, 5.8f); lineTo(15.2f, 12.0f); lineTo(9.0f, 18.2f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        vec("Plus") {
            stroke(2.2f) {
                moveTo(12f, 5.0f); lineTo(12f, 19.0f)
                moveTo(5.0f, 12f); lineTo(19.0f, 12f)
            }
        }
    }

    val Checkmark: ImageVector by lazy {
        vec("Checkmark") {
            stroke(2.3f) {
                moveTo(4.8f, 12.5f); lineTo(9.6f, 17.3f); lineTo(19.2f, 7.2f)
            }
        }
    }

    val CheckmarkCircleFill: ImageVector by lazy {
        vec("CheckmarkCircleFill") {
            fill(PathFillType.EvenOdd) {
                circle(12f, 12f, 9.0f)
                moveTo(7.7f, 12.1f)
                lineTo(10.55f, 14.95f)
                lineTo(16.45f, 8.65f)
                lineTo(17.7f, 9.85f)
                lineTo(10.55f, 17.5f)
                lineTo(6.45f, 13.35f)
                close()
            }
        }
    }

    val Xmark: ImageVector by lazy {
        vec("Xmark") {
            stroke(2.2f) {
                moveTo(6.0f, 6.0f); lineTo(18.0f, 18.0f)
                moveTo(18.0f, 6.0f); lineTo(6.0f, 18.0f)
            }
        }
    }

    val ArrowClockwise: ImageVector by lazy {
        vec("ArrowClockwise") {
            stroke(2.05f) {
                moveTo(18.9f, 9.5f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 18.2f, 16.5f)
                moveTo(19.1f, 5.2f); lineTo(19.2f, 9.6f); lineTo(14.8f, 9.5f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        vec("Trash") {
            stroke(1.9f) {
                moveTo(4.2f, 7.0f); lineTo(19.8f, 7.0f)
                moveTo(9.2f, 7.0f); lineTo(9.6f, 4.4f); lineTo(14.4f, 4.4f); lineTo(14.8f, 7.0f)
                moveTo(6.2f, 7.0f); lineTo(7.1f, 19.2f)
                quadTo(7.2f, 20.5f, 8.5f, 20.5f)
                lineTo(15.5f, 20.5f)
                quadTo(16.8f, 20.5f, 16.9f, 19.2f)
                lineTo(17.8f, 7.0f)
                moveTo(10.0f, 10.6f); lineTo(10.2f, 17.0f)
                moveTo(14.0f, 10.6f); lineTo(13.8f, 17.0f)
            }
        }
    }

    val TextInsert: ImageVector by lazy {
        vec("TextInsert") {
            stroke(2.0f) {
                moveTo(9.5f, 6.8f); lineTo(20.0f, 6.8f)
                moveTo(9.5f, 12.0f); lineTo(20.0f, 12.0f)
                moveTo(4.2f, 17.2f); lineTo(20.0f, 17.2f)
                moveTo(4.2f, 6.8f); lineTo(6.8f, 9.4f); lineTo(4.2f, 12.0f)
            }
        }
    }

    val TextAppend: ImageVector by lazy {
        vec("TextAppend") {
            stroke(2.0f) {
                moveTo(4.0f, 6.8f); lineTo(19.8f, 6.8f)
                moveTo(4.0f, 12.0f); lineTo(19.8f, 12.0f)
                moveTo(4.0f, 17.2f); lineTo(12.2f, 17.2f)
                moveTo(17.2f, 14.4f); lineTo(17.2f, 20.0f)
                moveTo(14.4f, 17.2f); lineTo(20.0f, 17.2f)
            }
        }
    }

    val GoBackward15: ImageVector by lazy {
        vec("GoBackward15") {
            stroke(1.95f) {
                moveTo(5.6f, 8.6f)
                arcTo(7.8f, 7.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4.4f, 14.0f)
                moveTo(5.4f, 4.6f); lineTo(5.4f, 8.8f); lineTo(9.6f, 8.8f)
            }
            stroke(1.75f) {
                moveTo(9.0f, 11.2f); lineTo(9.8f, 10.4f); lineTo(9.8f, 15.6f)
                moveTo(15.2f, 10.4f); lineTo(12.8f, 10.4f); lineTo(12.6f, 12.8f)
                quadTo(14.6f, 12.3f, 15.1f, 13.7f)
                quadTo(15.4f, 15.5f, 13.4f, 15.6f)
                quadTo(12.4f, 15.6f, 12.2f, 15.0f)
            }
        }
    }

    val GoForward30: ImageVector by lazy {
        vec("GoForward30") {
            stroke(1.95f) {
                moveTo(18.4f, 8.6f)
                arcTo(7.8f, 7.8f, 0f, isMoreThanHalf = true, isPositiveArc = false, 19.6f, 14.0f)
                moveTo(18.6f, 4.6f); lineTo(18.6f, 8.8f); lineTo(14.4f, 8.8f)
            }
            stroke(1.7f) {
                moveTo(8.3f, 10.8f)
                quadTo(9.6f, 10.0f, 10.5f, 11.0f)
                quadTo(10.8f, 12.3f, 9.2f, 12.8f)
                quadTo(11.0f, 13.2f, 10.5f, 14.8f)
                quadTo(9.6f, 15.9f, 8.2f, 15.1f)
                circle(14.3f, 13.0f, 2.15f)
            }
        }
    }

    val PuzzlepieceFill: ImageVector by lazy {
        vec("PuzzlepieceFill") {
            fill {
                moveTo(10.2f, 6.2f)
                arcTo(2.1f, 2.1f, 0f, true, true, 13.8f, 6.2f)
                lineTo(16.6f, 6.2f)
                quadTo(17.8f, 6.2f, 17.8f, 7.4f)
                lineTo(17.8f, 10.2f)
                arcTo(2.1f, 2.1f, 0f, true, true, 17.8f, 13.8f)
                lineTo(17.8f, 17.6f)
                quadTo(17.8f, 18.8f, 16.6f, 18.8f)
                lineTo(6.4f, 18.8f)
                quadTo(5.2f, 18.8f, 5.2f, 17.6f)
                lineTo(5.2f, 13.9f)
                arcTo(2.0f, 2.0f, 0f, true, false, 5.2f, 10.1f)
                lineTo(5.2f, 7.4f)
                quadTo(5.2f, 6.2f, 6.4f, 6.2f)
                close()
            }
        }
    }

    val SquareGrid2x2Fill: ImageVector by lazy {
        vec("SquareGrid2x2Fill") {
            fill {
                roundRect(3.6f, 3.6f, 10.8f, 10.8f, 2.4f)
                roundRect(13.2f, 3.6f, 20.4f, 10.8f, 2.4f)
                roundRect(3.6f, 13.2f, 10.8f, 20.4f, 2.4f)
                roundRect(13.2f, 13.2f, 20.4f, 20.4f, 2.4f)
            }
        }
    }

    val QrCode: ImageVector by lazy {
        vec("QrCode") {
            stroke(1.9f) {
                roundRect(3.8f, 3.8f, 10.2f, 10.2f, 1.3f)
                roundRect(13.8f, 3.8f, 20.2f, 10.2f, 1.3f)
                roundRect(3.8f, 13.8f, 10.2f, 20.2f, 1.3f)
            }
            fill {
                roundRect(5.9f, 5.9f, 8.1f, 8.1f, 0.5f)
                roundRect(15.9f, 5.9f, 18.1f, 8.1f, 0.5f)
                roundRect(5.9f, 15.9f, 8.1f, 18.1f, 0.5f)
                roundRect(13.6f, 13.6f, 16.0f, 16.0f, 0.5f)
                roundRect(17.2f, 13.6f, 20.4f, 16.0f, 0.5f)
                roundRect(13.6f, 17.2f, 16.0f, 20.4f, 0.5f)
                roundRect(17.2f, 17.2f, 20.4f, 20.4f, 0.5f)
            }
        }
    }

    val SliderHorizontal: ImageVector by lazy {
        vec("SliderHorizontal") {
            stroke(1.95f) {
                moveTo(3.6f, 6.8f); lineTo(20.4f, 6.8f)
                moveTo(3.6f, 12.0f); lineTo(20.4f, 12.0f)
                moveTo(3.6f, 17.2f); lineTo(20.4f, 17.2f)
            }
            fill {
                circle(9.2f, 6.8f, 2.2f)
                circle(15.6f, 12.0f, 2.2f)
                circle(10.8f, 17.2f, 2.2f)
            }
        }
    }

    val PaintpaletteFill: ImageVector by lazy {
        vec("PaintpaletteFill") {
            fill(PathFillType.EvenOdd) {
                moveTo(12f, 3.2f)
                curveTo(17.0f, 3.2f, 20.8f, 6.8f, 20.8f, 11.4f)
                curveTo(20.8f, 14.1f, 18.9f, 15.4f, 16.6f, 15.4f)
                lineTo(14.8f, 15.4f)
                quadTo(13.4f, 15.4f, 13.4f, 16.8f)
                quadTo(13.4f, 17.6f, 14.0f, 18.2f)
                quadTo(14.6f, 18.8f, 14.1f, 19.8f)
                quadTo(13.5f, 20.8f, 12.0f, 20.8f)
                curveTo(7.0f, 20.8f, 3.2f, 16.9f, 3.2f, 12.0f)
                curveTo(3.2f, 7.1f, 7.0f, 3.2f, 12f, 3.2f)
                close()
                circle(7.9f, 10.6f, 1.45f)
                circle(10.6f, 7.1f, 1.45f)
                circle(14.8f, 7.6f, 1.45f)
                circle(17.1f, 11.2f, 1.45f)
            }
        }
    }

    val Wifi: ImageVector by lazy {
        vec("Wifi") {
            fill { circle(12f, 18.2f, 1.55f) }
            stroke(2.0f) {
                moveTo(8.5f, 14.7f); arcTo(5.0f, 5.0f, 0f, false, true, 15.5f, 14.7f)
                moveTo(5.6f, 11.8f); arcTo(9.0f, 9.0f, 0f, false, true, 18.4f, 11.8f)
                moveTo(2.8f, 8.9f); arcTo(13.0f, 13.0f, 0f, false, true, 21.2f, 8.9f)
            }
        }
    }

    val Speedometer: ImageVector by lazy {
        vec("Speedometer") {
            stroke(2.0f) {
                moveTo(4.9f, 17.8f)
                arcTo(8.8f, 8.8f, 0f, true, true, 19.1f, 17.8f)
                moveTo(12.0f, 14.2f); lineTo(16.2f, 9.4f)
            }
            fill { circle(12f, 14.2f, 1.6f) }
        }
    }

    val Logout: ImageVector by lazy {
        vec("Logout") {
            stroke(1.95f) {
                moveTo(10.4f, 4.4f); lineTo(5.6f, 4.4f)
                quadTo(4.0f, 4.4f, 4.0f, 6.0f); lineTo(4.0f, 18.0f)
                quadTo(4.0f, 19.6f, 5.6f, 19.6f); lineTo(10.4f, 19.6f)
                moveTo(9.2f, 12.0f); lineTo(19.6f, 12.0f)
                moveTo(16.0f, 8.4f); lineTo(19.8f, 12.0f); lineTo(16.0f, 15.6f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        vec("Backspace") {
            stroke(1.9f) {
                moveTo(8.8f, 5.6f)
                lineTo(19.2f, 5.6f)
                quadTo(20.8f, 5.6f, 20.8f, 7.2f)
                lineTo(20.8f, 16.8f)
                quadTo(20.8f, 18.4f, 19.2f, 18.4f)
                lineTo(8.8f, 18.4f)
                lineTo(3.2f, 12.0f)
                close()
                moveTo(11.8f, 9.4f); lineTo(16.6f, 14.6f)
                moveTo(16.6f, 9.4f); lineTo(11.8f, 14.6f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        vec("Warning") {
            fill(PathFillType.EvenOdd) {
                moveTo(12.0f, 3.6f)
                quadTo(12.9f, 3.6f, 13.5f, 4.65f)
                lineTo(20.9f, 17.8f)
                quadTo(21.7f, 19.3f, 20.0f, 19.6f)
                lineTo(4.0f, 19.6f)
                quadTo(2.3f, 19.3f, 3.1f, 17.8f)
                lineTo(10.5f, 4.65f)
                quadTo(11.1f, 3.6f, 12.0f, 3.6f)
                close()
                roundRect(11.15f, 8.6f, 12.85f, 13.9f, 0.85f)
                circle(12.0f, 16.35f, 1.05f)
            }
        }
    }

    /** arrow.up.left.and.arrow.down.right：纯净全屏展开 */
    val ExpandArrows: ImageVector by lazy {
        vec("ExpandArrows") {
            stroke(2.0f) {
                moveTo(4.2f, 9.8f); lineTo(4.2f, 4.2f); lineTo(9.8f, 4.2f)
                moveTo(4.2f, 4.2f); lineTo(10.0f, 10.0f)
                moveTo(19.8f, 14.2f); lineTo(19.8f, 19.8f); lineTo(14.2f, 19.8f)
                moveTo(19.8f, 19.8f); lineTo(14.0f, 14.0f)
            }
        }
    }

    /** arrow.down.right.and.arrow.up.left：退出纯净全屏 */
    val CollapseArrows: ImageVector by lazy {
        vec("CollapseArrows") {
            stroke(2.0f) {
                moveTo(10.0f, 4.6f); lineTo(10.0f, 10.0f); lineTo(4.6f, 10.0f)
                moveTo(4.2f, 4.2f); lineTo(10.0f, 10.0f)
                moveTo(14.0f, 19.4f); lineTo(14.0f, 14.0f); lineTo(19.4f, 14.0f)
                moveTo(19.8f, 19.8f); lineTo(14.0f, 14.0f)
            }
        }
    }

    /** hand.thumbsup.fill：实心点赞图标（对标 Apple SF） */
    val HandThumbsUpFill: ImageVector by lazy {
        vec("HandThumbsUpFill") {
            fill {
                roundRect(2.8f, 10.2f, 7.0f, 20.4f, 1.4f)
                moveTo(8.8f, 10.6f)
                lineTo(12.2f, 4.1f)
                quadTo(12.8f, 3.0f, 14.1f, 3.2f)
                quadTo(15.6f, 3.5f, 15.5f, 5.2f)
                lineTo(15.1f, 8.8f)
                lineTo(19.2f, 8.8f)
                quadTo(21.1f, 8.8f, 21.0f, 10.8f)
                lineTo(20.1f, 17.6f)
                quadTo(19.8f, 20.4f, 17.0f, 20.4f)
                lineTo(10.0f, 20.4f)
                quadTo(8.8f, 20.4f, 8.8f, 19.2f)
                close()
            }
        }
    }

    /** wand.and.stars：专属律动舞台风格切换图标（消除与底栏 Sparkles 撞车） */
    val WandAndStars: ImageVector by lazy {
        vec("WandAndStars") {
            stroke(2.0f) {
                moveTo(4.2f, 19.8f); lineTo(15.4f, 8.6f)
            }
            fill {
                moveTo(15.4f, 8.6f)
                lineTo(18.0f, 6.0f)
                lineTo(19.2f, 7.2f)
                lineTo(16.6f, 9.8f)
                close()
                // 主星
                moveTo(18.0f, 2.2f); lineTo(18.75f, 4.1f); lineTo(20.7f, 4.8f); lineTo(18.75f, 5.5f)
                lineTo(18.0f, 7.4f); lineTo(17.25f, 5.5f); lineTo(15.3f, 4.8f); lineTo(17.25f, 4.1f); close()
                // 左上小星
                moveTo(10.8f, 3.6f); lineTo(11.3f, 4.9f); lineTo(12.6f, 5.4f); lineTo(11.3f, 5.9f)
                lineTo(10.8f, 7.2f); lineTo(10.3f, 5.9f); lineTo(9.0f, 5.4f); lineTo(10.3f, 4.9f); close()
                // 右下小星
                moveTo(20.0f, 11.2f); lineTo(20.45f, 12.4f); lineTo(21.6f, 12.85f); lineTo(20.45f, 13.3f)
                lineTo(20.0f, 14.5f); lineTo(19.55f, 13.3f); lineTo(18.4f, 12.85f); lineTo(19.55f, 12.4f); close()
            }
        }
    }

    /** book.fill：有声书专属图标 */
    val BookFill: ImageVector by lazy {
        vec("BookFill") {
            fill(PathFillType.EvenOdd) {
                roundRect(4.0f, 3.2f, 19.6f, 20.8f, 2.0f)
                roundRect(7.4f, 6.2f, 16.4f, 7.8f, 0.7f)
                roundRect(7.4f, 9.8f, 13.6f, 11.2f, 0.6f)
            }
        }
    }

    /** cloud.fill：音乐云盘专属图标 */
    val CloudFill: ImageVector by lazy {
        vec("CloudFill") {
            fill {
                moveTo(6.8f, 18.6f)
                curveTo(3.9f, 18.6f, 2.0f, 16.6f, 2.0f, 14.1f)
                curveTo(2.0f, 11.9f, 3.6f, 10.1f, 5.8f, 9.8f)
                curveTo(6.4f, 6.8f, 9.0f, 4.8f, 12.2f, 4.8f)
                curveTo(15.7f, 4.8f, 18.4f, 7.3f, 18.8f, 10.6f)
                curveTo(20.7f, 11.0f, 22.0f, 12.6f, 22.0f, 14.6f)
                curveTo(22.0f, 16.9f, 20.1f, 18.6f, 17.6f, 18.6f)
                close()
            }
        }
    }

    /** crown.fill：VIP 会员专属图标 */
    val CrownFill: ImageVector by lazy {
        vec("CrownFill") {
            fill {
                moveTo(3.2f, 17.8f)
                lineTo(2.4f, 7.4f)
                lineTo(7.4f, 11.4f)
                lineTo(12.0f, 5.2f)
                lineTo(16.6f, 11.4f)
                lineTo(21.6f, 7.4f)
                lineTo(20.8f, 17.8f)
                close()
                roundRect(3.4f, 18.8f, 20.6f, 20.4f, 0.8f)
            }
        }
    }

    data class ThemeArtworkSpec(
        val icon: ImageVector,
        val paletteIndex: Int,
        val tag: String
    )

    /**
     * 对标 Apple 蓝本 `TVNavIconKind.resolveThemeArtwork`：
     * 优先按插件 navigationIcon 与 16+ 中英文品牌/流派语义分配专属图标与渐变色盘；
     * 右上角角标严格收敛至 `TOP / FM / VIP`（其余流派留白干净）。
     */
    fun resolveThemeArtwork(
        title: String,
        subtitle: String? = null,
        navigationIcon: String? = null
    ): ThemeArtworkSpec {
        val navHint = navigationIcon?.lowercase()?.trim().orEmpty()
        when (navHint) {
            "chart" -> return ThemeArtworkSpec(ChartBarFill, 0, "TOP")
            "radio" -> return ThemeArtworkSpec(RadioWaves, 4, "FM")
            "podcast" -> return ThemeArtworkSpec(MicFill, 2, "")
            "audiobook", "book" -> return ThemeArtworkSpec(BookFill, 3, "")
            "calendar" -> return ThemeArtworkSpec(Calendar, 1, "")
            "cloud" -> return ThemeArtworkSpec(CloudFill, 6, "")
            "vip", "crown" -> return ThemeArtworkSpec(CrownFill, 3, "VIP")
            "heart" -> return ThemeArtworkSpec(HeartFill, 0, "")
            "album" -> return ThemeArtworkSpec(OpticalDisc, 7, "")
            "artist" -> return ThemeArtworkSpec(PersonFill, 8, "")
            "playlist" -> return ThemeArtworkSpec(MusicNoteList, 9, "")
        }
        val text = "$title ${subtitle.orEmpty()}".lowercase()
        return when {
            containsAny(text, "vip", "会员", "黑胶会员", "svip", "premium") ->
                ThemeArtworkSpec(CrownFill, 3, "VIP")
            containsAny(text, "云盘", "cloud drive", "music cloud") ->
                ThemeArtworkSpec(CloudFill, 6, "")
            containsAny(text, "有声书", "听书", "audiobook", "story", "小说") ->
                ThemeArtworkSpec(BookFill, 3, "")
            containsAny(text, "每日推荐", "日推", "daily pick", "daily mix", "今天") ->
                ThemeArtworkSpec(Calendar, 1, "")
            containsAny(text, "播客", "podcast", "电台节目") ->
                ThemeArtworkSpec(MicFill, 2, "")
            containsAny(text, "电台", "fm", "radio", "直播") ->
                ThemeArtworkSpec(RadioWaves, 4, "FM")
            containsAny(text, "飙升", "热歌", "榜", "chart", "top ", "hot", "billboard", "流行") ->
                ThemeArtworkSpec(ChartBarFill, 0, "TOP")
            containsAny(text, "新歌", "首发", "新碟", "new release", "fresh") ->
                ThemeArtworkSpec(Sparkles, 1, "")
            containsAny(text, "摇滚", "金属", "朋克", "rock", "metal", "punk", "band") ->
                ThemeArtworkSpec(Waveform, 5, "")
            containsAny(text, "嘻哈", "说唱", "rap", "hip-hop", "hiphop", "trap") ->
                ThemeArtworkSpec(MicFill, 3, "")
            containsAny(text, "国风", "古风", "戏曲", "华语", "民族", "chinese") ->
                ThemeArtworkSpec(MusicNote, 9, "")
            containsAny(text, "电音", "舞曲", "dj", "edm", "electronic", "house", "techno") ->
                ThemeArtworkSpec(RadioWaves, 4, "")
            containsAny(text, "民谣", "原声", "吉他", "folk", "acoustic", "indie") ->
                ThemeArtworkSpec(MusicNote, 8, "")
            containsAny(text, "粤语", "港台", "香港", "cantopop") ->
                ThemeArtworkSpec(OpticalDisc, 7, "")
            containsAny(text, "欧美", "英语", "western", "english", "pop") ->
                ThemeArtworkSpec(StarFill, 6, "")
            containsAny(text, "日韩", "acg", "动漫", "二次元", "j-pop", "k-pop", "anime", "ost") ->
                ThemeArtworkSpec(Sparkles, 10, "")
            containsAny(text, "助眠", "轻音乐", "纯音乐", "学习", "专注", "放松", "睡眠", "sleep", "chill", "study", "ambient", "piano") ->
                ThemeArtworkSpec(Clock, 2, "")
            containsAny(text, "运动", "跑步", "健身", "燃脂", "workout", "run", "gym", "fitness") ->
                ThemeArtworkSpec(Speedometer, 5, "")
            containsAny(text, "咖啡", "爵士", "蓝调", "jazz", "blues", "cafe", "bossa") ->
                ThemeArtworkSpec(OpticalDisc, 9, "")
            containsAny(text, "经典", "怀旧", "金曲", "老歌", "classic", "retro", "80s", "90s") ->
                ThemeArtworkSpec(StarFill, 3, "")
            containsAny(text, "派对", "车载", "驾车", "夜店", "party", "drive", "car") ->
                ThemeArtworkSpec(RadioWaves, 11, "")
            containsAny(text, "儿童", "亲子", "儿歌", "童话", "kids", "children") ->
                ThemeArtworkSpec(HeartFill, 1, "")
            containsAny(text, "影视", "电影", "剧集", "原声带", "movie", "soundtrack", "tv") ->
                ThemeArtworkSpec(SquareFill, 6, "")
            else ->
                ThemeArtworkSpec(MusicNoteList, TVDesign.stablePaletteIndex(title), "")
        }
    }

    /**
     * 无封面歌单主题海报解析：「我喜欢的音乐 / 红心 / Liked」升级为绯红心形渐变，其余走语义主题。
     */
    fun resolvePlaylistFallbackArtwork(title: String, owner: String? = null): ThemeArtworkSpec {
        val text = title.lowercase()
        return if (containsAny(text, "喜欢", "红心", "我爱听", "liked", "favorite", "favourite")) {
            ThemeArtworkSpec(HeartFill, 0, "FAV")
        } else {
            resolveThemeArtwork(title, owner)
        }
    }

    private fun containsAny(haystack: String, vararg keywords: String): Boolean =
        keywords.any { haystack.contains(it) }

    /** 对照 Apple 蓝本 `sfSymbol(for:)` 的探索胶囊图标映射 */
    fun forNavIcon(icon: String?): ImageVector = when (icon?.lowercase()?.trim()) {
        "chart" -> ChartBarFill
        "radio" -> RadioWaves
        "podcast" -> MicFill
        "audiobook", "book" -> BookFill
        "calendar" -> Calendar
        "cloud" -> CloudFill
        "vip", "crown" -> CrownFill
        "heart" -> HeartFill
        "album" -> OpticalDisc
        "artist" -> PersonFill
        "playlist" -> MusicNoteList
        "star" -> StarFill
        else -> Sparkles
    }
}
