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

    // ─── 顶部导航栏（5 枚）────────────────────────────────────────

    /** house.fill：1:1 复刻 Apple 独立厚屋顶 + 留缝饱满屋身 + 宽圆角拱门镂空 */
    val HouseFill: ImageVector by lazy {
        vec("HouseFill") {
            // 独立厚实圆角人字屋顶
            fill {
                moveTo(12.0f, 2.3f)
                quadTo(12.75f, 2.3f, 13.35f, 2.82f)
                lineTo(21.45f, 9.8f)
                quadTo(22.1f, 10.35f, 21.65f, 11.1f)
                quadTo(21.2f, 11.8f, 20.4f, 11.35f)
                lineTo(19.9f, 10.95f)
                lineTo(12.65f, 4.75f)
                quadTo(12.0f, 4.2f, 11.35f, 4.75f)
                lineTo(4.1f, 10.95f)
                lineTo(3.6f, 11.35f)
                quadTo(2.8f, 11.8f, 2.35f, 11.1f)
                quadTo(1.9f, 10.35f, 2.55f, 9.8f)
                lineTo(10.65f, 2.82f)
                quadTo(11.25f, 2.3f, 12.0f, 2.3f)
                close()
            }
            // 留缝饱满屋身 + 宽圆角拱门镂空
            fill(PathFillType.EvenOdd) {
                moveTo(12.0f, 6.25f)
                lineTo(18.8f, 12.1f)
                lineTo(18.8f, 18.8f)
                quadTo(18.8f, 20.8f, 16.8f, 20.8f)
                lineTo(7.2f, 20.8f)
                quadTo(5.2f, 20.8f, 5.2f, 18.8f)
                lineTo(5.2f, 12.1f)
                close()
                // 宽大圆角拱门镂空
                moveTo(9.4f, 20.8f)
                lineTo(9.4f, 15.8f)
                quadTo(9.4f, 14.2f, 11.0f, 14.2f)
                lineTo(13.0f, 14.2f)
                quadTo(14.6f, 14.2f, 14.6f, 15.8f)
                lineTo(14.6f, 20.8f)
                close()
            }
        }
    }

    /** magnifyingglass：饱满粗圆环 + 粗实手柄 */
    val MagnifyingGlass: ImageVector by lazy {
        vec("MagnifyingGlass") {
            stroke(2.65f) {
                circle(10.2f, 10.2f, 6.6f)
            }
            stroke(2.85f) {
                moveTo(15.1f, 15.1f)
                lineTo(20.7f, 20.7f)
            }
        }
    }

    /** music.note.list：粗实三条短横线 + 饱满粗梁与左倾椭圆音符头 */
    val MusicNoteList: ImageVector by lazy {
        vec("MusicNoteList") {
            stroke(2.25f) {
                moveTo(2.6f, 6.2f); lineTo(11.0f, 6.2f)
                moveTo(2.6f, 11.4f); lineTo(10.6f, 11.4f)
                moveTo(2.6f, 16.6f); lineTo(8.4f, 16.6f)
            }
            fill {
                // 饱满竖杆 + 微斜厚旗梁
                moveTo(14.7f, 16.8f)
                lineTo(14.7f, 6.2f)
                quadTo(14.7f, 5.2f, 15.65f, 4.95f)
                lineTo(20.15f, 3.8f)
                quadTo(21.2f, 3.55f, 21.2f, 4.65f)
                lineTo(21.2f, 5.9f)
                quadTo(21.2f, 6.75f, 20.3f, 7.0f)
                lineTo(17.0f, 7.85f)
                lineTo(17.0f, 17.6f)
                close()
                // 饱满微斜椭圆符头（左倾 -18°）
                moveTo(17.15f, 16.5f)
                curveTo(17.6f, 17.95f, 16.3f, 19.65f, 14.3f, 20.2f)
                curveTo(12.3f, 20.75f, 10.45f, 20.0f, 10.05f, 18.55f)
                curveTo(9.65f, 17.1f, 10.95f, 15.45f, 12.95f, 14.9f)
                curveTo(14.95f, 14.35f, 16.75f, 15.05f, 17.15f, 16.5f)
                close()
            }
        }
    }

    /** waveform：1:1 复刻 Apple 6 根有机错落粗圆头柱 */
    val Waveform: ImageVector by lazy {
        vec("Waveform") {
            stroke(2.15f) {
                moveTo(3.0f, 9.8f); lineTo(3.0f, 14.2f)
                moveTo(6.6f, 6.4f); lineTo(6.6f, 17.6f)
                moveTo(10.2f, 2.6f); lineTo(10.2f, 21.4f)
                moveTo(13.8f, 5.6f); lineTo(13.8f, 18.4f)
                moveTo(17.4f, 7.6f); lineTo(17.4f, 16.4f)
                moveTo(21.0f, 10.0f); lineTo(21.0f, 14.0f)
            }
        }
    }

    /** gearshape.fill：圆润花瓣式 8 齿实心齿轮 + 宽大通透中孔 */
    val GearshapeFill: ImageVector by lazy {
        vec("GearshapeFill") {
            fill(PathFillType.EvenOdd) {
                val outerR = 9.9f
                val innerR = 7.1f
                val outerCtrlR = outerR * 1.03f
                val innerCtrlR = innerR * 0.96f
                val teeth = 8
                val step = (2.0 * Math.PI) / teeth
                fun pt(a: Double, r: Float): Pair<Float, Float> =
                    (12f + (Math.cos(a) * r).toFloat()) to (12f + (Math.sin(a) * r).toFloat())

                for (i in 0 until teeth) {
                    val base = i * step
                    val (tStartX, tStartY) = pt(base - 0.16, outerR)
                    val (tCtrlX, tCtrlY) = pt(base, outerCtrlR)
                    val (tEndX, tEndY) = pt(base + 0.16, outerR)
                    val (vStartX, vStartY) = pt(base + 0.25, innerR)
                    val (vCtrlX, vCtrlY) = pt(base + step * 0.5, innerCtrlR)
                    val (vEndX, vEndY) = pt(base + step - 0.25, innerR)
                    if (i == 0) moveTo(tStartX, tStartY) else lineTo(tStartX, tStartY)
                    quadTo(tCtrlX, tCtrlY, tEndX, tEndY)
                    lineTo(vStartX, vStartY)
                    quadTo(vCtrlX, vCtrlY, vEndX, vEndY)
                }
                close()
                circle(12f, 12f, 3.75f)
            }
        }
    }

    // ─── 播放底栏模式（5 枚）──────────────────────────────────────

    /** square.fill：饱满微圆角封面方块 */
    val SquareFill: ImageVector by lazy {
        vec("SquareFill") {
            fill { roundRect(3.6f, 3.6f, 20.4f, 20.4f, 4.4f) }
        }
    }

    /** quote.bubble.fill：宽润圆角气泡 + 通透双引号镂空 */
    val QuoteBubbleFill: ImageVector by lazy {
        vec("QuoteBubbleFill") {
            fill(PathFillType.EvenOdd) {
                moveTo(6.4f, 3.2f)
                lineTo(17.6f, 3.2f)
                quadTo(21.8f, 3.2f, 21.8f, 7.4f)
                lineTo(21.8f, 13.2f)
                quadTo(21.8f, 17.4f, 17.6f, 17.4f)
                lineTo(10.0f, 17.4f)
                lineTo(5.6f, 20.8f)
                quadTo(4.65f, 21.45f, 4.6f, 20.3f)
                lineTo(4.8f, 17.1f)
                quadTo(2.2f, 16.25f, 2.2f, 13.2f)
                lineTo(2.2f, 7.4f)
                quadTo(2.2f, 3.2f, 6.4f, 3.2f)
                close()
                // 左引号（饱满圆头 + 清晰短钩）
                circle(9.0f, 9.4f, 1.75f)
                moveTo(10.75f, 9.4f)
                quadTo(10.75f, 13.2f, 7.8f, 14.15f)
                lineTo(7.25f, 12.95f)
                quadTo(9.1f, 12.25f, 9.25f, 10.65f)
                lineTo(9.0f, 10.65f)
                close()
                // 右引号（饱满圆头 + 清晰短钩）
                circle(15.0f, 9.4f, 1.75f)
                moveTo(16.75f, 9.4f)
                quadTo(16.75f, 13.2f, 13.8f, 14.15f)
                lineTo(13.25f, 12.95f)
                quadTo(15.1f, 12.25f, 15.25f, 10.65f)
                lineTo(15.0f, 10.65f)
                close()
            }
        }
    }

    /** sparkles：复刻 Apple 三星布局（右下主大星 + 左上中星 + 左下小星） */
    val Sparkles: ImageVector by lazy {
        vec("Sparkles") {
            fill {
                // 右下主大星
                moveTo(14.2f, 6.2f)
                quadTo(15.1f, 12.7f, 21.6f, 13.6f)
                quadTo(15.1f, 14.5f, 14.2f, 21.0f)
                quadTo(13.3f, 14.5f, 6.8f, 13.6f)
                quadTo(13.3f, 12.7f, 14.2f, 6.2f)
                close()
                // 左上中星
                moveTo(7.0f, 2.1f)
                quadTo(7.65f, 5.95f, 11.5f, 6.6f)
                quadTo(7.65f, 7.25f, 7.0f, 11.1f)
                quadTo(6.35f, 7.25f, 2.5f, 6.6f)
                quadTo(6.35f, 5.95f, 7.0f, 2.1f)
                close()
                // 左下小星
                moveTo(6.0f, 14.2f)
                quadTo(6.4f, 16.4f, 8.6f, 16.8f)
                quadTo(6.4f, 17.2f, 6.0f, 19.4f)
                quadTo(5.6f, 17.2f, 3.4f, 16.8f)
                quadTo(5.6f, 16.4f, 6.0f, 14.2f)
                close()
            }
        }
    }

    /** list.bullet：饱满三圆点 + 粗实三横线 */
    val ListBullet: ImageVector by lazy {
        vec("ListBullet") {
            fill {
                circle(4.2f, 6.2f, 1.65f)
                circle(4.2f, 12.0f, 1.65f)
                circle(4.2f, 17.8f, 1.65f)
            }
            stroke(2.35f) {
                moveTo(8.8f, 6.2f); lineTo(21.0f, 6.2f)
                moveTo(8.8f, 12.0f); lineTo(21.0f, 12.0f)
                moveTo(8.8f, 17.8f); lineTo(21.0f, 17.8f)
            }
        }
    }

    /** text.bubble.fill：宽润圆角气泡 + 粗实通透双横槽镂空 */
    val TextBubbleFill: ImageVector by lazy {
        vec("TextBubbleFill") {
            fill(PathFillType.EvenOdd) {
                moveTo(6.4f, 3.2f)
                lineTo(17.6f, 3.2f)
                quadTo(21.8f, 3.2f, 21.8f, 7.4f)
                lineTo(21.8f, 13.2f)
                quadTo(21.8f, 17.4f, 17.6f, 17.4f)
                lineTo(10.0f, 17.4f)
                lineTo(5.6f, 20.8f)
                quadTo(4.65f, 21.45f, 4.6f, 20.3f)
                lineTo(4.8f, 17.1f)
                quadTo(2.2f, 16.25f, 2.2f, 13.2f)
                lineTo(2.2f, 7.4f)
                quadTo(2.2f, 3.2f, 6.4f, 3.2f)
                close()
                roundRect(6.6f, 7.3f, 17.4f, 9.5f, 1.0f)
                roundRect(6.6f, 11.4f, 13.8f, 13.6f, 1.0f)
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

    /** 对照 Apple 蓝本 `sfSymbol(for:)` 的探索胶囊图标映射 */
    fun forNavIcon(icon: String?): ImageVector = when (icon?.lowercase()?.trim()) {
        "chart" -> ChartBarFill
        "radio" -> RadioWaves
        "podcast" -> MicFill
        "calendar" -> Calendar
        "heart" -> HeartFill
        "album" -> OpticalDisc
        "artist" -> PersonFill
        "playlist" -> MusicNoteList
        "star" -> StarFill
        else -> Sparkles
    }
}
