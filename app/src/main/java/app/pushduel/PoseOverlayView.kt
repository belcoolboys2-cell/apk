package app.pushduel

import android.view.View
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet

/**
 * Рисует скелет поверх превью камеры и зону "5 см от пола".
 */
class PoseOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5A0")
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6C5CE7")
        strokeWidth = 6f
        style = Paint.Style.STROKE
    }
    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF6B81")
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }
    private val zoneFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33FF6B81")
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 40f
    }

    private var points: List<Pair<Float, Float>> = emptyList()
    private var bones: List<Pair<Pair<Float, Float>, Pair<Float, Float>>> = emptyList()
    private var zoneTopY: Float = -1f
    private var zoneLabel: String = ""

    fun update(
        points: List<Pair<Float, Float>>,
        bones: List<Pair<Pair<Float, Float>, Pair<Float, Float>>>,
        zoneTopY: Float,
        zoneLabel: String
    ) {
        this.points = points
        this.bones = bones
        this.zoneTopY = zoneTopY
        this.zoneLabel = zoneLabel
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (zoneTopY > 0) {
            canvas.drawRect(0f, zoneTopY, width.toFloat(), height.toFloat(), zoneFill)
            canvas.drawLine(0f, zoneTopY, width.toFloat(), zoneTopY, zonePaint)
            canvas.drawText(zoneLabel, 24f, zoneTopY - 16f, textPaint)
        }
        bones.forEach { (a, b) -> canvas.drawLine(a.first, a.second, b.first, b.second, linePaint) }
        points.forEach { (x, y) ->
            canvas.drawCircle(x, y, 8f, pointPaint)
        }
    }
}
