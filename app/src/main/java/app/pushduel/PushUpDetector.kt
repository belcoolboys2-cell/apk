package app.pushduel

import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.min

/**
 * Чистая логика счёта отжиманий по точкам позы.
 *
 * Отжимание засчитывается, когда человек опускается так, что линия груди
 * (плечи) оказывается не выше [downMaxDepthCm] см от пола (по умолчанию 8 см
 * на линию плеч — грудь при этом в ~5 см от пола), и возвращается наверх
 * (угол в локте почти прямой). Расстояние до пола считается от нижнего края
 * кадра: телефон кладётся на пол, камера смотрит на спортсмена сбоку.
 * Масштаб px -> см калибруется по длине торса (~50 см) в кадре.
 */
class PushUpDetector(
    private val downMaxDepthCm: Double = DEFAULT_DOWN_DEPTH_CM,
    private val downAngleDeg: Double = DOWN_ANGLE_DEG,
    private val upAngleDeg: Double = UP_ANGLE_DEG
) {
    data class Landmark(val x: Float, val y: Float, val inFrameLikelihood: Float = 1f)

    data class Frame(
        val leftShoulder: Landmark,
        val rightShoulder: Landmark,
        val leftElbow: Landmark,
        val rightElbow: Landmark,
        val leftWrist: Landmark,
        val rightWrist: Landmark,
        val leftHip: Landmark,
        val rightHip: Landmark,
        val frameWidth: Float,
        val frameHeight: Float,
    )

    enum class Phase { CALIBRATING, UP, DOWN }

    var phase: Phase = Phase.CALIBRATING
        private set
    var reps: Int = 0
        private set
    var pxPerCm: Double = 0.0
        private set
    var lastDepthCm: Double = Double.MAX_VALUE
        private set
    var lastAngleDeg: Double = 180.0
        private set
    var depthOk: Boolean = false
        private set

    private var calibrationSamples = 0

    fun onFrame(frame: Frame): Boolean {
        val shoulder = midpoint(frame.leftShoulder, frame.rightShoulder)
        val elbow = midpoint(frame.leftElbow, frame.rightElbow)
        val wrist = midpoint(frame.leftWrist, frame.rightWrist)
        val hip = midpoint(frame.leftHip, frame.rightHip)

        val torsoPx = hypot((shoulder.x - hip.x).toDouble(), (shoulder.y - hip.y).toDouble())
        val shoulderIn = shoulder.inFrameLikelihood > 0.5
        val elbowIn = elbow.inFrameLikelihood > 0.5
        val wristIn = wrist.inFrameLikelihood > 0.5
        val hipIn = hip.inFrameLikelihood > 0.5
        if (!shoulderIn || !elbowIn || !wristIn) return false

        if (phase == Phase.CALIBRATING) {
            if (torsoPx > 10 && hipIn) {
                pxPerCm = torsoPx / TORSO_CM
                if (++calibrationSamples >= CALIBRATION_FRAMES) phase = Phase.UP
            }
            return false
        }
        if (torsoPx > 10 && hipIn) {
            pxPerCm = 0.8 * pxPerCm + 0.2 * (torsoPx / TORSO_CM)
        }
        if (pxPerCm <= 0.0) return false

        lastAngleDeg = elbowAngle(shoulder, elbow, wrist)
        lastDepthCm = (frame.frameHeight - shoulder.y) / pxPerCm
        val nearFloor = lastDepthCm <= downMaxDepthCm
        depthOk = nearFloor

        return when (phase) {
            Phase.UP -> {
                if (lastAngleDeg <= downAngleDeg && nearFloor) {
                    phase = Phase.DOWN
                }
                false
            }
            Phase.DOWN -> {
                if (lastAngleDeg >= upAngleDeg) {
                    phase = Phase.UP
                    reps++
                    true
                } else {
                    false
                }
            }
            Phase.CALIBRATING -> false
        }
    }

    private fun elbowAngle(s: Landmark, e: Landmark, w: Landmark): Double {
        val v1x = (s.x - e.x).toDouble()
        val v1y = (s.y - e.y).toDouble()
        val v2x = (w.x - e.x).toDouble()
        val v2y = (w.y - e.y).toDouble()
        val n1 = hypot(v1x, v1y)
        val n2 = hypot(v2x, v2y)
        if (n1 < 1e-6 || n2 < 1e-6) return 180.0
        val cos = ((v1x * v2x + v1y * v2y) / (n1 * n2)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cos))
    }

    private fun midpoint(a: Landmark, b: Landmark): Landmark =
        Landmark((a.x + b.x) / 2f, (a.y + b.y) / 2f, min(a.inFrameLikelihood, b.inFrameLikelihood))

    fun reset() {
        phase = Phase.CALIBRATING
        reps = 0
        pxPerCm = 0.0
        calibrationSamples = 0
        lastDepthCm = Double.MAX_VALUE
        lastAngleDeg = 180.0
        depthOk = false
    }

    companion object {
        const val TORSO_CM = 50.0
        const val DEFAULT_DOWN_DEPTH_CM = 8.0
        const val DOWN_ANGLE_DEG = 100.0
        const val UP_ANGLE_DEG = 155.0
        private const val CALIBRATION_FRAMES = 12
    }
}
