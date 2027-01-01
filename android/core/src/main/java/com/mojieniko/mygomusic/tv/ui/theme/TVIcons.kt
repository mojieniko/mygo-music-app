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

    /** house.fill：SF Symbols 紧凑实心小屋（门洞贯通底边） */
    val HouseFill: ImageVector by lazy {
        vec("HouseFill") {
            fill {
                moveTo(12.0f, 2.7f)
                quadTo(12.8f, 2.7f, 13.4f, 3.3f)
                lineTo(16.5f, 5.9f)
                lineTo(16.5f, 4.0f)
                quadTo(16.5f, 3.3f, 17.25f, 3.3f)
                lineTo(18.4f, 3.3f)
                quadTo(19.15f, 3.3f, 19.15f, 4.0f)
                lineTo(19.15f, 8.2f)
                lineTo(22.1f, 10.7f)
                quadTo(22.75f, 11.3f, 22.15f, 12.1f)
                quadTo(21.5f, 12.65f, 20.8f, 12.05f)
                lineTo(12.55f, 5.05f)
                quadTo(12.0f, 4.6f, 11.45f, 5.05f)
                lineTo(3.2f, 12.05f)
                quadTo(2.5f, 12.65f, 1.85f, 12.1f)
                quadTo(1.25f, 11.3f, 1.9f, 10.7f)
                lineTo(10.6f, 3.3f)
                quadTo(11.2f, 2.7f, 12.0f, 2.7f)
                close()
            }
            fill {
                moveTo(12.0f, 6.2f)
                lineTo(19.65f, 12.65f)
                lineTo(19.65f, 19.2f)
                quadTo(19.65f, 21.15f, 17.7f, 21.15f)
                lineTo(14.15f, 21.15f)
                lineTo(14.15f, 15.35f)
                quadTo(14.15f, 14.35f, 13.15f, 14.35f)
                lineTo(10.85f, 14.35f)
                quadTo(9.85f, 14.35f, 9.85f, 15.35f)
                lineTo(9.85f, 21.15f)
                lineTo(6.3f, 21.15f)
                quadTo(4.35f, 21.15f, 4.35f, 19.2f)
                lineTo(4.35f, 12.65f)
                close()
            }
        }
    }

    /** house：空心描边小屋（未选中首页 Tab） */
    val HouseOutline: ImageVector by lazy {
        vec("HouseOutline") {
            stroke(1.75f) {
                moveTo(2.6f, 11.2f)
                lineTo(11.25f, 3.85f)
                quadTo(12.0f, 3.2f, 12.75f, 3.85f)
                lineTo(21.4f, 11.2f)
                moveTo(4.8f, 10.6f)
                lineTo(4.8f, 19.1f)
                quadTo(4.8f, 20.6f, 6.3f, 20.6f)
                lineTo(17.7f, 20.6f)
                quadTo(19.2f, 20.6f, 19.2f, 19.1f)
                lineTo(19.2f, 10.6f)
                moveTo(9.8f, 20.6f)
                lineTo(9.8f, 14.9f)
                quadTo(9.8f, 14.0f, 10.7f, 14.0f)
                lineTo(13.3f, 14.0f)
                quadTo(14.2f, 14.0f, 14.2f, 14.9f)
                lineTo(14.2f, 20.6f)
            }
        }
    }

    /** magnifyingglass：纤细圆润放大镜 */
    val MagnifyingGlass: ImageVector by lazy {
        vec("MagnifyingGlass") {
            stroke(1.9f) {
                circle(10.3f, 10.3f, 6.55f)
            }
            stroke(2.15f) {
                moveTo(15.2f, 15.2f)
                lineTo(20.4f, 20.4f)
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

    val ChevronLeft: ImageVector by lazy {
        vec("ChevronLeft") {
            stroke(2.25f) {
                moveTo(15.0f, 5.8f); lineTo(8.8f, 12.0f); lineTo(15.0f, 18.2f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        vec("ChevronDown") {
            stroke(2.25f) {
                moveTo(5.8f, 9.0f); lineTo(12.0f, 15.2f); lineTo(18.2f, 9.0f)
            }
        }
    }

    val SpeakerWave1Fill: ImageVector by lazy {
        vec("SpeakerWave1Fill") {
            fill {
                moveTo(4.0f, 9.5f); lineTo(7.4f, 9.5f); lineTo(11.6f, 5.6f)
                curveTo(12.2f, 5.05f, 13.0f, 5.45f, 13.0f, 6.25f)
                lineTo(13.0f, 17.75f)
                curveTo(13.0f, 18.55f, 12.2f, 18.95f, 11.6f, 18.4f)
                lineTo(7.4f, 14.5f); lineTo(4.0f, 14.5f)
                curveTo(3.2f, 14.5f, 2.7f, 14.0f, 2.7f, 13.2f)
                lineTo(2.7f, 10.8f)
                curveTo(2.7f, 10.0f, 3.2f, 9.5f, 4.0f, 9.5f)
                close()
            }
            stroke(1.9f) {
                moveTo(16.2f, 9.4f)
                curveTo(17.4f, 10.6f, 17.4f, 13.4f, 16.2f, 14.6f)
            }
        }
    }

    val SpeakerWave3Fill: ImageVector by lazy {
        vec("SpeakerWave3Fill") {
            fill {
                moveTo(3.5f, 9.5f); lineTo(6.9f, 9.5f); lineTo(11.1f, 5.6f)
                curveTo(11.7f, 5.05f, 12.5f, 5.45f, 12.5f, 6.25f)
                lineTo(12.5f, 17.75f)
                curveTo(12.5f, 18.55f, 11.7f, 18.95f, 11.1f, 18.4f)
                lineTo(6.9f, 14.5f); lineTo(3.5f, 14.5f)
                curveTo(2.7f, 14.5f, 2.2f, 14.0f, 2.2f, 13.2f)
                lineTo(2.2f, 10.8f)
                curveTo(2.2f, 10.0f, 2.7f, 9.5f, 3.5f, 9.5f)
                close()
            }
            stroke(1.8f) {
                moveTo(15.2f, 9.4f)
                curveTo(16.4f, 10.6f, 16.4f, 13.4f, 15.2f, 14.6f)
                moveTo(17.7f, 7.2f)
                curveTo(19.9f, 9.5f, 19.9f, 14.5f, 17.7f, 16.8f)
                moveTo(20.1f, 5.0f)
                curveTo(23.1f, 8.4f, 23.1f, 15.6f, 20.1f, 19.0f)
            }
        }
    }

    val Headphones: ImageVector by lazy {
        vec("Headphones") {
            stroke(2.0f) {
                moveTo(4.2f, 13.8f)
                lineTo(4.2f, 11.6f)
                curveTo(4.2f, 6.9f, 7.6f, 3.8f, 12.0f, 3.8f)
                curveTo(16.4f, 3.8f, 19.8f, 6.9f, 19.8f, 11.6f)
                lineTo(19.8f, 13.8f)
            }
            fill {
                moveTo(3.2f, 13.2f); lineTo(5.8f, 13.2f)
                curveTo(6.6f, 13.2f, 7.2f, 13.8f, 7.2f, 14.6f)
                lineTo(7.2f, 18.2f)
                curveTo(7.2f, 19.0f, 6.6f, 19.6f, 5.8f, 19.6f)
                lineTo(4.6f, 19.6f)
                curveTo(3.3f, 19.6f, 2.4f, 18.7f, 2.4f, 17.4f)
                lineTo(2.4f, 14.0f)
                curveTo(2.4f, 13.55f, 2.75f, 13.2f, 3.2f, 13.2f)
                close()
                moveTo(18.2f, 13.2f); lineTo(20.8f, 13.2f)
                curveTo(21.25f, 13.2f, 21.6f, 13.55f, 21.6f, 14.0f)
                lineTo(21.6f, 17.4f)
                curveTo(21.6f, 18.7f, 20.7f, 19.6f, 19.4f, 19.6f)
                lineTo(18.2f, 19.6f)
                curveTo(17.4f, 19.6f, 16.8f, 19.0f, 16.8f, 18.2f)
                lineTo(16.8f, 14.6f)
                curveTo(16.8f, 13.8f, 17.4f, 13.2f, 18.2f, 13.2f)
                close()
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

    // ─── iOS 26 手机端专属图标（纯增量，不影响 TV 端）────────────

    /** 音乐库叠层双连音符图标（1:1 移植自 apple/App/Assets.xcassets/LibraryTabNote.imageset/glyph.svg） */
    val LibraryStackFill: ImageVector by lazy {
        ImageVector.Builder(
            name = "TVIcons.LibraryStackFill",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 25f,
            viewportHeight = 26f
        ).apply {
            fill(PathFillType.NonZero) {
                moveTo(7.1f, 1.55f)
                curveTo(7.28f, 0.53f, 7.99f, 0f, 9.07f, 0f)
                horizontalLineTo(15.93f)
                curveTo(17.01f, 0f, 17.72f, 0.53f, 17.9f, 1.55f)
                close()
                moveTo(5.03f, 4.55f)
                curveTo(5.2f, 3.4f, 6.05f, 2.86f, 7.24f, 2.86f)
                horizontalLineTo(17.76f)
                curveTo(18.95f, 2.86f, 19.8f, 3.4f, 19.97f, 4.55f)
                close()
            }
            fill(PathFillType.EvenOdd) {
                moveTo(6.08f, 6.33f)
                horizontalLineTo(18.92f)
                curveTo(21.18f, 6.33f, 22.32f, 7.5f, 22.32f, 9.75f)
                verticalLineTo(22.58f)
                curveTo(22.32f, 24.83f, 21.18f, 26f, 18.92f, 26f)
                horizontalLineTo(6.08f)
                curveTo(3.82f, 26f, 2.68f, 24.83f, 2.68f, 22.58f)
                verticalLineTo(9.75f)
                curveTo(2.68f, 7.5f, 3.82f, 6.33f, 6.08f, 6.33f)
                close()
                // 镂空双连八分音符（完全对齐原版 SVG）
                moveTo(16.81f, 10.75f)
                curveToRelative(0f, -0.51f, -0.28f, -0.73f, -0.76f, -0.6f)
                lineToRelative(-5.74f, 1.51f)
                curveToRelative(-0.5f, 0.13f, -0.74f, 0.42f, -0.74f, 0.93f)
                verticalLineToRelative(6.64f)
                lineToRelative(-1.31f, 0.28f)
                curveToRelative(-1.2f, 0.25f, -1.83f, 0.93f, -1.83f, 1.88f)
                curveToRelative(0f, 0.96f, 0.75f, 1.54f, 1.69f, 1.54f)
                curveToRelative(1.5f, 0f, 2.57f, -0.95f, 2.57f, -2.42f)
                verticalLineToRelative(-5.97f)
                lineToRelative(5.01f, -1.32f)
                verticalLineToRelative(4.48f)
                lineToRelative(-1.32f, 0.28f)
                curveToRelative(-1.19f, 0.26f, -1.82f, 0.94f, -1.82f, 1.89f)
                curveToRelative(0f, 0.94f, 0.73f, 1.53f, 1.68f, 1.53f)
                curveToRelative(1.51f, 0f, 2.57f, -0.96f, 2.57f, -2.41f)
                close()
            }
        }.build()
    }

    /** gearshape：细描边镂空 8 齿齿轮（收紧外径与拉宽齿谷防 22dp 糊齿） */
    val GearshapeOutline: ImageVector by lazy {
        vec("GearshapeOutline") {
            val outerR = 9.0f
            val innerR = 6.6f
            val teeth = 8
            val step = (2.0 * Math.PI) / teeth
            fun pt(a: Double, r: Float): Pair<Float, Float> =
                (12f + (Math.cos(a) * r).toFloat()) to (12f + (Math.sin(a) * r).toFloat())
            stroke(1.6f) {
                for (i in 0 until teeth) {
                    val b = i * step
                    val (p0x, p0y) = pt(b - 0.21, innerR)
                    val (p1x, p1y) = pt(b - 0.14, outerR)
                    val (c1x, c1y) = pt(b, outerR * 1.02f)
                    val (p2x, p2y) = pt(b + 0.14, outerR)
                    val (p3x, p3y) = pt(b + 0.21, innerR)
                    val (c2x, c2y) = pt(b + step * 0.5, innerR * 0.98f)
                    val (p4x, p4y) = pt(b + step - 0.21, innerR)
                    if (i == 0) moveTo(p0x, p0y) else lineTo(p0x, p0y)
                    lineTo(p1x, p1y)
                    quadTo(c1x, c1y, p2x, p2y)
                    lineTo(p3x, p3y)
                    quadTo(c2x, c2y, p4x, p4y)
                }
                close()
            }
            stroke(1.6f) {
                circle(12f, 12f, 3.3f)
            }
        }
    }

    /** quote.bubble：描边歌词气泡 + 内部双引号 */
    val QuoteBubbleOutline: ImageVector by lazy {
        vec("QuoteBubbleOutline") {
            stroke(1.7f) {
                appleBubble()
            }
            fill {
                circle(9.4f, 9.5f, 1.4f)
                moveTo(10.75f, 9.5f)
                curveTo(10.85f, 11.4f, 10.0f, 12.55f, 8.75f, 12.75f)
                quadTo(8.3f, 12.75f, 8.45f, 12.0f)
                curveTo(9.3f, 11.75f, 9.75f, 11.2f, 9.7f, 10.55f)
                close()
                circle(14.6f, 9.5f, 1.4f)
                moveTo(15.95f, 9.5f)
                curveTo(16.05f, 11.4f, 15.2f, 12.55f, 13.95f, 12.75f)
                quadTo(13.5f, 12.75f, 13.65f, 12.0f)
                curveTo(14.5f, 11.75f, 14.95f, 11.2f, 14.9f, 10.55f)
                close()
            }
        }
    }

    /** airplayaudio：严格同心圆心 (12, 11.4)、等差半径 (8.4 / 5.7 / 3.0) + 独立圆角三角 */
    val AirPlayAudio: ImageVector by lazy {
        vec("AirPlayAudio") {
            stroke(1.65f) {
                val cx = 12.0f
                val cy = 11.4f
                // 底部开口 112°：左右端点位于 +146° 与 +34°（cos(34°)=0.82904, sin(34°)=0.55919）
                listOf(8.4f, 5.7f, 3.0f).forEach { r ->
                    val dx = r * 0.82904f
                    val dy = r * 0.55919f
                    moveTo(cx - dx, cy + dy)
                    arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + dx, cy + dy)
                }
            }
            fill {
                moveTo(11.45f, 15.35f)
                quadTo(12.0f, 14.65f, 12.55f, 15.35f)
                lineTo(16.55f, 19.75f)
                quadTo(17.1f, 20.4f, 16.2f, 20.4f)
                lineTo(7.8f, 20.4f)
                quadTo(6.9f, 20.4f, 7.45f, 19.75f)
                close()
            }
        }
    }

    /** ellipsis：水平居中三圆点 */
    val Ellipsis: ImageVector by lazy {
        vec("Ellipsis") {
            fill {
                circle(5.5f, 12.0f, 1.65f)
                circle(12.0f, 12.0f, 1.65f)
                circle(18.5f, 12.0f, 1.65f)
            }
        }
    }

    /** speaker.fill：实心小喇叭（比例与右侧 SpeakerWave3Fill 对齐） */
    val SpeakerFill: ImageVector by lazy {
        vec("SpeakerFill") {
            fill {
                moveTo(5.8f, 8.9f)
                lineTo(9.8f, 8.9f)
                lineTo(14.9f, 4.5f)
                curveTo(15.65f, 3.9f, 16.6f, 4.35f, 16.6f, 5.3f)
                lineTo(16.6f, 18.7f)
                curveTo(16.6f, 19.65f, 15.65f, 20.1f, 14.9f, 19.5f)
                lineTo(9.8f, 15.1f)
                lineTo(5.8f, 15.1f)
                curveTo(4.85f, 15.1f, 4.3f, 14.5f, 4.3f, 13.55f)
                lineTo(4.3f, 10.45f)
                curveTo(4.3f, 9.5f, 4.85f, 8.9f, 5.8f, 8.9f)
                close()
            }
        }
    }

    /** speaker.slash.fill：静音斜杠喇叭 */
    val SpeakerSlashFill: ImageVector by lazy {
        vec("SpeakerSlashFill") {
            fill {
                moveTo(5.8f, 9.5f)
                lineTo(9.0f, 9.5f)
                lineTo(13.2f, 5.6f)
                curveTo(13.8f, 5.05f, 14.6f, 5.45f, 14.6f, 6.25f)
                lineTo(14.6f, 12.6f)
                lineTo(10.6f, 8.6f)
                close()
                moveTo(14.6f, 16.3f)
                lineTo(14.6f, 17.85f)
                curveTo(14.6f, 18.65f, 13.8f, 19.05f, 13.2f, 18.5f)
                lineTo(9.0f, 14.6f)
                lineTo(5.8f, 14.6f)
                curveTo(5.0f, 14.6f, 4.5f, 14.1f, 4.5f, 13.3f)
                lineTo(4.5f, 10.8f)
                curveTo(4.5f, 10.1f, 4.9f, 9.65f, 5.5f, 9.55f)
                close()
            }
            stroke(2.0f) {
                moveTo(4.0f, 4.2f)
                lineTo(20.0f, 19.8f)
            }
        }
    }

    /** 100% 原生 Apple Music 官方无损矢量图标（直接采用 CoreGlyphsPrivate `apple.music.lossless` 42 段三次贝塞尔闭合轮廓） */
    val LosslessWaves: ImageVector by lazy {
        ImageVector.Builder(
            name = "TVIcons.LosslessWaves",
            defaultWidth = 38.553f.dp,
            defaultHeight = 20.3166f.dp,
            viewportWidth = 38.553f,
            viewportHeight = 20.3166f
        ).apply {
            fill(PathFillType.NonZero) {
                moveTo(17.4265f, 20.3166f)
                curveTo(18.7106f, 20.3166f, 19.6537f, 19.6949f, 20.3736f, 18.9226f)
                lineTo(19.4400f, 17.5569f)
                curveTo(18.9825f, 18.0158f, 18.4782f, 18.2647f, 17.9373f, 18.2647f)
                curveTo(13.9187f, 18.2647f, 13.4054f, 0.0000f, 6.4345f, 0.0000f)
                curveTo(2.5454f, 0.0000f, 0.6523f, 5.5869f, 0.0667f, 11.3153f)
                curveTo(0.0000f, 11.9590f, 0.2751f, 12.3033f, 0.8247f, 12.3033f)
                curveTo(1.2376f, 12.3033f, 1.4989f, 12.0639f, 1.5550f, 11.5762f)
                curveTo(1.9151f, 8.1912f, 3.2274f, 2.0782f, 5.8014f, 2.0782f)
                curveTo(7.2308f, 2.0782f, 8.0552f, 3.7081f, 8.5462f, 5.4584f)
                curveTo(8.0665f, 7.0166f, 7.6613f, 8.7360f, 7.3797f, 11.3153f)
                curveTo(7.3174f, 11.9590f, 7.5838f, 12.3033f, 8.1377f, 12.3033f)
                curveTo(8.5619f, 12.3033f, 8.8232f, 12.0639f, 8.8706f, 11.5762f)
                curveTo(8.9790f, 10.6656f, 9.2170f, 8.9324f, 9.4831f, 8.0118f)
                curveTo(10.9590f, 12.8857f, 13.0785f, 20.3166f, 17.4265f, 20.3166f)
                close()

                moveTo(24.8399f, 20.3166f)
                curveTo(25.9926f, 20.3166f, 26.9602f, 19.7932f, 27.6663f, 19.0471f)
                lineTo(26.7027f, 17.6970f)
                curveTo(26.3371f, 18.0158f, 25.8804f, 18.2647f, 25.3570f, 18.2647f)
                curveTo(21.3716f, 18.2647f, 20.8274f, 0.0000f, 13.8414f, 0.0000f)
                curveTo(12.5047f, 0.0000f, 11.5246f, 0.6217f, 10.8135f, 1.3941f)
                lineTo(11.7603f, 2.7773f)
                curveTo(12.2284f, 2.3271f, 12.7221f, 2.0782f, 13.2630f, 2.0782f)
                curveTo(17.0405f, 2.0782f, 17.8761f, 20.3166f, 24.8399f, 20.3166f)
                close()

                moveTo(32.1690f, 20.3166f)
                curveTo(36.0581f, 20.3166f, 37.9600f, 14.7297f, 38.5456f, 9.0013f)
                curveTo(38.6035f, 8.3576f, 38.3284f, 8.0133f, 37.7788f, 8.0133f)
                curveTo(37.3659f, 8.0133f, 37.1046f, 8.2527f, 37.0485f, 8.7404f)
                curveTo(36.6885f, 12.1254f, 35.3893f, 18.2296f, 32.8109f, 18.2296f)
                curveTo(31.3815f, 18.2296f, 30.5483f, 16.6086f, 30.0661f, 14.8495f)
                curveTo(30.5370f, 13.3000f, 30.9510f, 11.5788f, 31.2326f, 9.0013f)
                curveTo(31.2949f, 8.3576f, 31.0234f, 8.0133f, 30.4746f, 8.0133f)
                curveTo(30.0416f, 8.0133f, 29.7909f, 8.2527f, 29.7330f, 8.7404f)
                curveTo(29.6352f, 9.6511f, 29.3865f, 11.3755f, 29.1292f, 12.3048f)
                curveTo(27.6533f, 7.4310f, 25.5251f, 0.0000f, 21.1771f, 0.0000f)
                curveTo(19.8930f, 0.0000f, 18.9498f, 0.6217f, 18.2387f, 1.4028f)
                lineTo(19.1723f, 2.7598f)
                curveTo(19.6229f, 2.3008f, 20.1253f, 2.0520f, 20.6681f, 2.0520f)
                curveTo(24.6848f, 2.0520f, 25.2069f, 20.3166f, 32.1690f, 20.3166f)
                close()
            }
        }.build()
    }

    /** scope：定位当前曲准星图标（待播清单与歌词回位胶囊） */
    val Scope: ImageVector by lazy {
        vec("Scope") {
            stroke(1.9f) {
                circle(12f, 12f, 7.2f)
                moveTo(12f, 2.6f); lineTo(12f, 6.2f)
                moveTo(12f, 17.8f); lineTo(12f, 21.4f)
                moveTo(2.6f, 12f); lineTo(6.2f, 12f)
                moveTo(17.8f, 12f); lineTo(21.4f, 12f)
            }
            fill { circle(12f, 12f, 1.7f) }
        }
    }

    /** chevron.up：向上小箭头 */
    val ChevronUp: ImageVector by lazy {
        vec("ChevronUp") {
            stroke(2.2f) {
                moveTo(6.0f, 15.0f); lineTo(12.0f, 9.0f); lineTo(18.0f, 15.0f)
            }
        }
    }

    /** chevron.up.chevron.down：iOS Picker 右侧上下双尖角 */
    val ChevronUpDown: ImageVector by lazy {
        vec("ChevronUpDown") {
            stroke(1.95f) {
                moveTo(8.0f, 9.2f); lineTo(12.0f, 5.2f); lineTo(16.0f, 9.2f)
                moveTo(8.0f, 14.8f); lineTo(12.0f, 18.8f); lineTo(16.0f, 14.8f)
            }
        }
    }

    /** xmark.circle.fill：搜索清除实心圆叉号 */
    val XmarkCircleFill: ImageVector by lazy {
        vec("XmarkCircleFill") {
            fill(PathFillType.EvenOdd) {
                circle(12f, 12f, 9.2f)
                moveTo(8.7f, 7.6f)
                lineTo(12.0f, 10.9f)
                lineTo(15.3f, 7.6f)
                lineTo(16.4f, 8.7f)
                lineTo(13.1f, 12.0f)
                lineTo(16.4f, 15.3f)
                lineTo(15.3f, 16.4f)
                lineTo(12.0f, 13.1f)
                lineTo(8.7f, 16.4f)
                lineTo(7.6f, 15.3f)
                lineTo(10.9f, 12.0f)
                lineTo(7.6f, 8.7f)
                close()
            }
        }
    }

    /** arrow.down.circle.fill：已离线下载标识（单一无交叉闭合箭头轮廓，避免 EvenOdd 反相杂点） */
    val ArrowDownCircleFill: ImageVector by lazy {
        vec("ArrowDownCircleFill") {
            fill(PathFillType.EvenOdd) {
                circle(12f, 12f, 9.2f)
                moveTo(11.1f, 6.8f)
                lineTo(12.9f, 6.8f)
                lineTo(12.9f, 13.1f)
                lineTo(14.8f, 11.2f)
                lineTo(16.0f, 12.4f)
                lineTo(12.0f, 16.6f)
                lineTo(8.0f, 12.4f)
                lineTo(9.2f, 11.2f)
                lineTo(11.1f, 13.1f)
                close()
            }
        }
    }

    /** arrow.down.circle：下载离线描边圆标 */
    val ArrowDownCircle: ImageVector by lazy {
        vec("ArrowDownCircle") {
            stroke(1.75f) {
                circle(12f, 12f, 9.0f)
                moveTo(12f, 7.6f); lineTo(12f, 15.2f)
                moveTo(8.7f, 12.0f); lineTo(12f, 15.4f); lineTo(15.3f, 12.0f)
            }
        }
    }

    /** square.and.arrow.up：系统分享图标 */
    val SquareAndArrowUp: ImageVector by lazy {
        vec("SquareAndArrowUp") {
            stroke(1.75f) {
                moveTo(12f, 3.2f); lineTo(12f, 14.5f)
                moveTo(8.6f, 6.6f); lineTo(12f, 3.2f); lineTo(15.4f, 6.6f)
                moveTo(7.5f, 9.6f); lineTo(6.2f, 9.6f)
                curveTo(5.0f, 9.6f, 4.2f, 10.4f, 4.2f, 11.6f)
                lineTo(4.2f, 19.0f)
                curveTo(4.2f, 20.2f, 5.0f, 21.0f, 6.2f, 21.0f)
                lineTo(17.8f, 21.0f)
                curveTo(19.0f, 21.0f, 19.8f, 20.2f, 19.8f, 19.0f)
                lineTo(19.8f, 11.6f)
                curveTo(19.8f, 10.4f, 19.0f, 9.6f, 17.8f, 9.6f)
                lineTo(16.5f, 9.6f)
            }
        }
    }

    /** moon.zzz.fill：睡眠定时器激活态图标（收细 Z 防 16dp 糊块） */
    val MoonZzzFill: ImageVector by lazy {
        vec("MoonZzzFill") {
            fill {
                moveTo(14.8f, 14.4f)
                arcTo(6.4f, 6.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9.0f, 4.9f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 18.6f, 15.0f)
                curveTo(17.4f, 14.7f, 16.1f, 14.5f, 14.8f, 14.4f)
                close()
            }
            stroke(1.25f) {
                moveTo(14.0f, 5.0f); lineTo(18.6f, 5.0f); lineTo(14.0f, 9.6f); lineTo(18.6f, 9.6f)
            }
        }
    }

    /** tv.fill：圆角电视显示屏 + 底座（设置页「同步到电视」） */
    val TvFill: ImageVector by lazy {
        vec("TvFill") {
            fill {
                roundRect(2.5f, 4.8f, 21.5f, 16.8f, 2.2f)
            }
            stroke(1.8f) {
                moveTo(8.2f, 19.6f)
                lineTo(15.8f, 19.6f)
            }
        }
    }

    /** key.fill：凭据/Token 钥匙图标 */
    val KeyFill: ImageVector by lazy {
        vec("KeyFill") {
            fill(PathFillType.EvenOdd) {
                circle(8.2f, 12.0f, 4.4f)
                circle(7.4f, 12.0f, 1.4f)
            }
            stroke(2.0f) {
                moveTo(12.2f, 12.0f)
                lineTo(20.6f, 12.0f)
                moveTo(16.6f, 12.0f)
                lineTo(16.6f, 15.2f)
                moveTo(19.6f, 12.0f)
                lineTo(19.6f, 14.6f)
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
                ThemeArtworkSpec(MusicNoteList, stablePaletteIndex(title), "")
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

    private const val DEFAULT_PALETTE_COUNT = 12

    fun stablePaletteIndex(seed: String, paletteCount: Int = DEFAULT_PALETTE_COUNT): Int {
        var hash = 14695981039346656037uL
        for (b in seed.trim().lowercase().toByteArray(Charsets.UTF_8)) {
            hash = hash xor (b.toUByte().toULong())
            hash *= 1099511628211uL
        }
        return (hash % paletteCount.coerceAtLeast(1).toULong()).toInt()
    }

    private fun containsAny(haystack: String, vararg keywords: String): Boolean =
        keywords.any { haystack.contains(it) }

    /** 对照 Apple 蓝本 `sfSymbol(for:)` 的探索胶囊图标映射 */
    fun forNavIcon(icon: String?): ImageVector = when (icon?.lowercase()?.trim()) {
        "home" -> HouseFill
        "note", "music" -> MusicNote
        "search" -> MagnifyingGlass
        "recent", "history", "clock" -> Clock
        "discover", "explore" -> Sparkles
        "chart" -> ChartBarFill
        "radio", "stations", "station" -> RadioWaves
        "podcast", "podcasts", "show", "shows" -> MicFill
        "audiobook", "book" -> BookFill
        "calendar" -> Calendar
        "cloud" -> CloudFill
        "vip", "crown" -> CrownFill
        "heart", "liked" -> HeartFill
        "album", "albums", "savedalbums" -> OpticalDisc
        "artist", "artists" -> PersonFill
        "playlist", "playlists" -> MusicNoteList
        "star" -> StarFill
        else -> Sparkles
    }
}
