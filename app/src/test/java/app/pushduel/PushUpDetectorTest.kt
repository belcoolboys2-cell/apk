package app.pushduel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushUpDetectorTest {

    // Схема сбоку, телефон лежит на полу: нижний край кадра (y=500) = пол.
    // Торс 250px = 50 см -> 5 px/см.
    private fun pose(shoulderY: Float, elbowY: Float, wristY: Float, elbowX: Float = 120f): PushUpDetector.Frame {
        fun l(x: Float, y: Float) = PushUpDetector.Landmark(x, y, 0.9f)
        return PushUpDetector.Frame(
            leftShoulder = l(100f, shoulderY),
            rightShoulder = l(140f, shoulderY),
            leftElbow = l(elbowX - 10f, elbowY),
            rightElbow = l(elbowX + 10f, elbowY),
            leftWrist = l(elbowX - 10f, wristY),
            rightWrist = l(elbowX + 10f, wristY),
            leftHip = l(260f, 210f),
            rightHip = l(300f, 210f),
            frameWidth = 500f,
            frameHeight = 500f
        )
    }

    private fun plankUp() = pose(shoulderY = 300f, elbowY = 400f, wristY = 500f)  // рука прямая
    private fun bottom() = pose(shoulderY = 480f, elbowY = 481f, wristY = 500f, elbowX = 170f)  // грудь у пола, локоть ~90°

    private fun fullRep(d: PushUpDetector): Boolean {
        var counted = false
        repeat(8) { counted = d.onFrame(bottom()) || counted }
        repeat(8) { counted = d.onFrame(plankUp()) || counted }
        return counted
    }

    @Test
    fun `counts a rep after down and up`() {
        val d = PushUpDetector()
        repeat(12) { d.onFrame(plankUp()) }   // калибровка в планке
        assertTrue(fullRep(d))
        assertEquals(1, d.reps)
    }

    @Test
    fun `no rep without descending to the floor zone`() {
        val d = PushUpDetector()
        repeat(12) { d.onFrame(plankUp()) }
        // «половинчатое» отжимание: локоть согнут, но плечи ~30 см от пола
        val shallow = pose(shoulderY = 350f, elbowY = 420f, wristY = 500f)
        repeat(8) { d.onFrame(shallow) }
        repeat(8) { d.onFrame(plankUp()) }
        assertEquals(0, d.reps)
    }

    @Test
    fun `two reps in a row`() {
        val d = PushUpDetector()
        repeat(12) { d.onFrame(plankUp()) }
        assertTrue(fullRep(d))
        assertTrue(fullRep(d))
        assertEquals(2, d.reps)
    }

    @Test
    fun `depth measured from floor edge in cm`() {
        val d = PushUpDetector()
        repeat(12) { d.onFrame(plankUp()) }
        d.onFrame(bottom())
        assertTrue("depth=${d.lastDepthCm}", d.lastDepthCm in 0.0..8.0)
        assertTrue(d.depthOk)
    }

    @Test
    fun `elbow angle opens fully at the top`() {
        val d = PushUpDetector()
        repeat(12) { d.onFrame(plankUp()) }
        d.onFrame(plankUp())
        assertTrue(d.lastAngleDeg >= PushUpDetector.UP_ANGLE_DEG)
    }

    @Test
    fun `reset clears state`() {
        val d = PushUpDetector()
        repeat(12) { d.onFrame(plankUp()) }
        assertTrue(fullRep(d))
        d.reset()
        assertEquals(0, d.reps)
        assertFalse(d.depthOk)
        assertEquals(PushUpDetector.Phase.CALIBRATING, d.phase)
    }
}
