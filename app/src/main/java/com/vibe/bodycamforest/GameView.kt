package com.vibe.bodycamforest

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scale: Float) = Vec3(x * scale, y * scale, z * scale)
    fun length() = sqrt(x * x + y * y + z * z)
    fun dot(other: Vec3) = x * other.x + y * other.y + z * other.z
    fun cross(other: Vec3) = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )
    fun normalized(): Vec3 {
        val value = length()
        return if (value > 0.0001f) this * (1f / value) else Vec3(0f, 0f, 1f)
    }
}

private data class ScreenPoint(val x: Float, val y: Float, val depth: Float, val scale: Float)

private data class Tree(
    val pos: Vec3,
    val height: Float,
    val radius: Float,
    val pine: Boolean,
    val tint: Int
)

private enum class BotModel(val label: String, val height: Float, val width: Float) {
    RANGER("RANGER", 1.8f, 0.55f),
    SCOUT("SCOUT", 1.7f, 0.45f),
    HEAVY("HEAVY", 2.0f, 0.75f)
}

private enum class WeaponModel { RIFLE, SHOTGUN, PISTOL }

private data class WeaponSpec(
    val name: String,
    val shortName: String,
    val model: WeaponModel,
    val damage: Float,
    val fireDelay: Float,
    val magazine: Int,
    val reloadTime: Float,
    val pellets: Int,
    val spread: Float
)

private val WEAPON_SPECS = listOf(
    WeaponSpec("AK-47", "AK", WeaponModel.RIFLE, 34f, 0.12f, 30, 1.4f, 1, 0.004f),
    WeaponSpec("ДРОБОВИК", "SG", WeaponModel.SHOTGUN, 14f, 0.75f, 6, 1.8f, 8, 0.075f),
    WeaponSpec("ПИСТОЛЕТ", "PIST", WeaponModel.PISTOL, 26f, 0.22f, 12, 1.1f, 1, 0.012f)
)

private data class WeaponRig(
    val forward: Vec3,
    val right: Vec3,
    val up: Vec3,
    val camera: Vec3,
    val gunForward: Vec3,
    val gunRight: Vec3,
    val gunUp: Vec3,
    val center: Vec3,
    val reloadArc: Float
)

private data class Bot(
    var pos: Vec3,
    var yaw: Float,
    val model: BotModel,
    val color: Int,
    var health: Float = 100f,
    var walkPhase: Float = 0f,
    var wanderAngle: Float = 0f,
    var wanderTimer: Float = 0f,
    var attackTimer: Float = 0f,
    var moving: Boolean = false,
    var dead: Boolean = false,
    var deadTimer: Float = 0f,
    val skin: Int = Color.rgb(201, 142, 104),
    val boss: Boolean = false,
    val maxHealth: Float = 100f,
    val team: Int = 1,
    val name: String = "БОЕЦ"
)

private data class Door(
    val side: Float,
    val z: Float,
    var open: Float = 0f,
    var target: Float = 0f
)

private data class BloodParticle(
    var pos: Vec3,
    var velocity: Vec3,
    var life: Float,
    val size: Float
)

private data class BloodDecal(val pos: Vec3, val radius: Float)

private data class Obstacle(val pos: Vec3, val radius: Float)

private data class RenderItem(
    val distance: Float,
    val tree: Tree? = null,
    val bot: Bot? = null
)

private data class Face3D(
    val points: List<Vec3>,
    val normal: Vec3,
    val color: Int,
    val emissive: Boolean = false
)

private data class DrawFace(
    val depth: Float,
    val points: List<ScreenPoint>,
    val color: Int
)

private data class BoxFace(val indices: List<Int>, val normal: Vec3)

private val BOX_FACES = listOf(
    BoxFace(listOf(4, 5, 6, 7), Vec3(0f, 0f, 1f)),
    BoxFace(listOf(1, 0, 3, 2), Vec3(0f, 0f, -1f)),
    BoxFace(listOf(5, 1, 2, 6), Vec3(1f, 0f, 0f)),
    BoxFace(listOf(0, 4, 7, 3), Vec3(-1f, 0f, 0f)),
    BoxFace(listOf(3, 7, 6, 2), Vec3(0f, 1f, 0f)),
    BoxFace(listOf(0, 1, 5, 4), Vec3(0f, -1f, 0f))
)

private val LIGHT_DIR = Vec3(-0.35f, 0.85f, 0.25f).normalized()

private val CEILING_LIGHTS = listOf(
    Vec3(-6f, 7.4f, -24f), Vec3(0f, 7.4f, -24f), Vec3(6f, 7.4f, -24f),
    Vec3(-6f, 7.4f, -12f), Vec3(0f, 7.4f, -12f), Vec3(6f, 7.4f, -12f),
    Vec3(-6f, 7.4f, 0f), Vec3(0f, 7.4f, 0f), Vec3(6f, 7.4f, 0f),
    Vec3(-6f, 7.4f, 12f), Vec3(0f, 7.4f, 12f), Vec3(6f, 7.4f, 12f),
    Vec3(-6f, 7.4f, 24f), Vec3(0f, 7.4f, 24f), Vec3(6f, 7.4f, 24f)
)

private const val PI_F = 3.1415927f

private val CHARACTER_COLORS = intArrayOf(
    Color.rgb(91, 110, 72),
    Color.rgb(161, 132, 91),
    Color.rgb(83, 96, 112),
    Color.rgb(133, 72, 65)
)

private val ALLY_COLORS = intArrayOf(
    Color.rgb(60, 90, 120),
    Color.rgb(70, 110, 90),
    Color.rgb(80, 100, 130)
)

private val ALLY_NAMES = arrayOf("АЛЕКСЕЙ", "МАКСИМ", "ДЕНИС", "ИЛЬЯ")
private val ENEMY_NAMES = arrayOf("ВОЛК", "ТИГР", "БАРС", "РЫСЬ", "ГРОМ", "ТЕНЬ")

private val CHARACTER_COLOR_NAMES = arrayOf("OLIVE", "TAN", "GRAY", "RED")

private val SKIN_TONES = intArrayOf(
    Color.rgb(201, 142, 104),
    Color.rgb(166, 108, 76),
    Color.rgb(222, 170, 132),
    Color.rgb(125, 82, 58)
)

class GameView(context: Context) : View(context) {

    private enum class Screen { MENU, PLAY, OVER, ENDING }
    private enum class MissionStage { HUNT, BOSS, EXTRACTION }
    private enum class EndingKind { ESCAPED, STAYED }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cameraTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val random = Random.Default
    private val trees = ArrayList<Tree>()
    private val bots = ArrayList<Bot>()
    private val worldFaces = ArrayList<Face3D>()
    private val obstacles = ArrayList<Obstacle>()
    private val doors = ArrayList<Door>()
    private val bloodParticles = ArrayList<BloodParticle>()
    private val bloodDecals = ArrayList<BloodDecal>()
    private val pointerActions = HashMap<Int, String>()

    private val modelButtons = Array(3) { RectF() }
    private val colorButtons = Array(4) { RectF() }
    private val startButton = RectF()
    private val restartButton = RectF()
    private val menuButton = RectF()
    private val pauseButton = RectF()
    private val forwardButton = RectF()
    private val backButton = RectF()
    private val leftButton = RectF()
    private val rightButton = RectF()
    private val fireButton = RectF()
    private val reloadButton = RectF()
    private val doorButton = RectF()
    private val stayButton = RectF()
    private val weaponButton = RectF()

    private var screen = Screen.MENU
    private var weaponIndex = 0
    private var weaponSwitchTimer = 0f
    private var missionStage = MissionStage.HUNT
    private var missionKills = 0
    private var bossSpawned = false
    private var endingKind = EndingKind.ESCAPED
    private var aimAmount = 0f
    private var selectedModel = BotModel.RANGER
    private var selectedColor = 0
    private var w = 0f
    private var h = 0f
    private var focal = 1f
    private var clock = 0f
    private var elapsed = 0f
    private var lastFrame = 0L

    private var playerPos = Vec3(0f, 0f, 0f)
    private var yaw = 0f
    private var pitch = 0f
    private var health = 100f
    private var ammo = WEAPON_SPECS[0].magazine
    private var score = 0
    private var reloadTimer = 0f
    private var fireCooldown = 0f
    private var recoil = 0f
    private var muzzleFlash = 0f
    private var damageFlash = 0f
    private var hitMarker = 0f
    private var tracerTimer = 0f
    private var walkPhase = 0f
    private var moveAmount = 0f
    private var paused = false
    private var glitchTimer = 2f
    private var glitchStrength = 0f

    private var forwardHeld = false
    private var backHeld = false
    private var leftHeld = false
    private var rightHeld = false
    private var fireHeld = false
    private var lookPointer = -1
    private var lastLookX = 0f
    private var lastLookY = 0f

    private val frame = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val dt = min(0.05f, (now - lastFrame) / 1000f)
            lastFrame = now
            clock += dt
            if (screen == Screen.PLAY && !paused) step(dt)
            invalidate()
            postOnAnimation(this)
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        buildHangar()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrame = SystemClock.uptimeMillis()
        postOnAnimation(frame)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frame)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(width, height, oldw, oldh)
        w = width.toFloat()
        h = height.toFloat()
        focal = w * 0.92f
        val s = min(w, h)

        for (i in 0..2) {
            val left = w * 0.07f + i * w * 0.16f
            modelButtons[i].set(left, h * 0.37f, left + w * 0.14f, h * 0.47f)
        }
        for (i in 0..3) {
            val left = w * 0.07f + i * w * 0.10f
            colorButtons[i].set(left, h * 0.59f, left + s * 0.065f, h * 0.59f + s * 0.065f)
        }
        startButton.set(w * 0.07f, h * 0.78f, w * 0.43f, h * 0.90f)
        restartButton.set(w * 0.27f, h * 0.60f, w * 0.48f, h * 0.73f)
        menuButton.set(w * 0.52f, h * 0.60f, w * 0.73f, h * 0.73f)

        val dpadX = w * 0.13f
        val dpadY = h * 0.72f
        val buttonSize = s * 0.12f
        forwardButton.set(dpadX - buttonSize / 2f, dpadY - buttonSize * 1.5f,
            dpadX + buttonSize / 2f, dpadY - buttonSize * 0.5f)
        backButton.set(dpadX - buttonSize / 2f, dpadY + buttonSize * 0.5f,
            dpadX + buttonSize / 2f, dpadY + buttonSize * 1.5f)
        leftButton.set(dpadX - buttonSize * 1.5f, dpadY - buttonSize / 2f,
            dpadX - buttonSize * 0.5f, dpadY + buttonSize / 2f)
        rightButton.set(dpadX + buttonSize * 0.5f, dpadY - buttonSize / 2f,
            dpadX + buttonSize * 1.5f, dpadY + buttonSize / 2f)
        fireButton.set(w * 0.87f - s * 0.09f, h * 0.67f - s * 0.09f,
            w * 0.87f + s * 0.09f, h * 0.67f + s * 0.09f)
        reloadButton.set(w * 0.72f - s * 0.06f, h * 0.87f - s * 0.06f,
            w * 0.72f + s * 0.06f, h * 0.87f + s * 0.06f)
        doorButton.set(w * 0.58f - s * 0.06f, h * 0.87f - s * 0.06f,
            w * 0.58f + s * 0.06f, h * 0.87f + s * 0.06f)
        stayButton.set(w * 0.44f - s * 0.06f, h * 0.87f - s * 0.06f,
            w * 0.44f + s * 0.06f, h * 0.87f + s * 0.06f)
        weaponButton.set(w * 0.30f - s * 0.06f, h * 0.87f - s * 0.06f,
            w * 0.30f + s * 0.06f, h * 0.87f + s * 0.06f)
        pauseButton.set(w - s * 0.13f, s * 0.03f, w - s * 0.03f, s * 0.13f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                performClick()
                if (screen == Screen.PLAY) {
                    handlePlayDown(event.getPointerId(0), event.getX(0), event.getY(0))
                } else {
                    handleMenuTap(event.getX(0), event.getY(0))
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (screen == Screen.PLAY) {
                    val index = event.actionIndex
                    handlePlayDown(event.getPointerId(index), event.getX(index), event.getY(index))
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (screen == Screen.PLAY && !paused) {
                    for (index in 0 until event.pointerCount) {
                        if (event.getPointerId(index) == lookPointer) {
                            val x = event.getX(index)
                            val y = event.getY(index)
                            yaw += (x - lastLookX) * 0.005f
                            pitch = (pitch - (y - lastLookY) * 0.004f).coerceIn(-0.65f, 0.65f)
                            lastLookX = x
                            lastLookY = y
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                releasePointer(event.getPointerId(event.actionIndex))
            }
            MotionEvent.ACTION_UP -> {
                releaseAll()
            }
            MotionEvent.ACTION_CANCEL -> {
                releaseAll()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (screen != Screen.PLAY) return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_W -> forwardHeld = true
            KeyEvent.KEYCODE_S -> backHeld = true
            KeyEvent.KEYCODE_A -> leftHeld = true
            KeyEvent.KEYCODE_D -> rightHeld = true
            KeyEvent.KEYCODE_1 -> switchWeapon(0)
            KeyEvent.KEYCODE_2 -> switchWeapon(1)
            KeyEvent.KEYCODE_3 -> switchWeapon(2)
            KeyEvent.KEYCODE_Q -> cycleWeapon()
            KeyEvent.KEYCODE_R -> startReload()
            KeyEvent.KEYCODE_E -> toggleNearestDoor()
            KeyEvent.KEYCODE_F -> finishGame(EndingKind.STAYED)
            KeyEvent.KEYCODE_SPACE -> shoot()
            KeyEvent.KEYCODE_ESCAPE -> paused = !paused
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_W -> forwardHeld = false
            KeyEvent.KEYCODE_S -> backHeld = false
            KeyEvent.KEYCODE_A -> leftHeld = false
            KeyEvent.KEYCODE_D -> rightHeld = false
            else -> return super.onKeyUp(keyCode, event)
        }
        return true
    }

    private fun handleMenuTap(x: Float, y: Float) {
        if (screen == Screen.OVER || screen == Screen.ENDING) {
            if (restartButton.contains(x, y)) startGame()
            if (menuButton.contains(x, y)) screen = Screen.MENU
            return
        }
        for (i in 0..2) {
            if (modelButtons[i].contains(x, y)) selectedModel = BotModel.values()[i]
        }
        for (i in 0..3) {
            if (colorButtons[i].contains(x, y)) selectedColor = i
        }
        if (startButton.contains(x, y)) startGame()
    }

    private fun handlePlayDown(id: Int, x: Float, y: Float) {
        if (pauseButton.contains(x, y)) {
            paused = !paused
            releaseAll()
            return
        }
        if (paused) return
        when {
            fireButton.contains(x, y) -> {
                pointerActions[id] = "fire"
                fireHeld = true
                shoot()
            }
            weaponButton.contains(x, y) -> {
                pointerActions[id] = "weapon"
                cycleWeapon()
            }
            stayButton.contains(x, y) -> {
                pointerActions[id] = "stay"
                finishGame(EndingKind.STAYED)
            }
            doorButton.contains(x, y) -> {
                pointerActions[id] = "door"
                toggleNearestDoor()
            }
            reloadButton.contains(x, y) -> {
                pointerActions[id] = "reload"
                startReload()
            }
            forwardButton.contains(x, y) -> {
                pointerActions[id] = "forward"
                forwardHeld = true
            }
            backButton.contains(x, y) -> {
                pointerActions[id] = "back"
                backHeld = true
            }
            leftButton.contains(x, y) -> {
                pointerActions[id] = "left"
                leftHeld = true
            }
            rightButton.contains(x, y) -> {
                pointerActions[id] = "right"
                rightHeld = true
            }
            else -> {
                pointerActions[id] = "look"
                lookPointer = id
                lastLookX = x
                lastLookY = y
            }
        }
    }

    private fun releasePointer(id: Int) {
        when (pointerActions.remove(id)) {
            "fire" -> fireHeld = false
            "forward" -> forwardHeld = false
            "back" -> backHeld = false
            "left" -> leftHeld = false
            "right" -> rightHeld = false
            "look" -> if (lookPointer == id) lookPointer = -1
        }
    }

    private fun releaseAll() {
        pointerActions.clear()
        forwardHeld = false
        backHeld = false
        leftHeld = false
        rightHeld = false
        fireHeld = false
        lookPointer = -1
    }

    private fun currentWeapon(): WeaponSpec = WEAPON_SPECS[weaponIndex]

    private fun randomFloat(from: Float, until: Float): Float =
        from + random.nextFloat() * (until - from)

    private fun startGame() {
        screen = Screen.PLAY
        paused = false
        glitchTimer = 2f
        glitchStrength = 0f
        missionStage = MissionStage.HUNT
        missionKills = 0
        bossSpawned = false
        aimAmount = 0f
        weaponIndex = 0
        weaponSwitchTimer = 0f
        ammo = currentWeapon().magazine
        playerPos = Vec3(0f, 0f, -24f)
        yaw = 0f
        pitch = 0f
        health = 100f
        ammo = currentWeapon().magazine
        score = 0
        elapsed = 0f
        reloadTimer = 0f
        fireCooldown = 0f
        recoil = 0f
        muzzleFlash = 0f
        damageFlash = 0f
        hitMarker = 0f
        tracerTimer = 0f
        walkPhase = 0f
        moveAmount = 0f
        releaseAll()
        generateWorld()
    }

    private fun generateWorld() {
        trees.clear()
        bots.clear()
        worldFaces.clear()
        obstacles.clear()
        doors.clear()
        bloodParticles.clear()
        bloodDecals.clear()
        buildHangar()
        repeat(4) { index ->
            bots.add(Bot(
                Vec3(-4.5f + index * 3f, 0f, -20f),
                0f,
                BotModel.values()[random.nextInt(3)],
                ALLY_COLORS[random.nextInt(ALLY_COLORS.size)],
                skin = SKIN_TONES[random.nextInt(SKIN_TONES.size)],
                team = 0,
                name = ALLY_NAMES[index],
                wanderTimer = randomFloat(1f, 4f)
            ))
        }
        repeat(6) { index ->
            bots.add(Bot(
                Vec3(-7.5f + index * 3f, 0f, 12f + (index % 2) * 3f),
                PI_F,
                BotModel.values()[random.nextInt(3)],
                CHARACTER_COLORS[random.nextInt(CHARACTER_COLORS.size)],
                skin = SKIN_TONES[random.nextInt(SKIN_TONES.size)],
                team = 1,
                name = ENEMY_NAMES[index],
                wanderAngle = PI_F,
                wanderTimer = randomFloat(1f, 4f)
            ))
        }
    }

    private fun buildHangar() {
        val floorColors = intArrayOf(
            Color.rgb(82, 86, 84), Color.rgb(92, 96, 92),
            Color.rgb(75, 80, 78), Color.rgb(98, 102, 98)
        )
        val wallColors = intArrayOf(
            Color.rgb(105, 115, 120), Color.rgb(115, 125, 130),
            Color.rgb(95, 105, 110)
        )
        val steel = Color.rgb(55, 62, 66)
        val dark = Color.rgb(30, 34, 36)
        var index = 0
        for (z in -30..24 step 6) {
            val centerZ = (z + 3).toFloat()
            for (x in intArrayOf(-12, -6, 0, 6)) {
                addBox(worldFaces, Vec3(x + 3f, -0.12f, centerZ), Vec3(5.96f, 0.24f, 5.96f),
                    floorColors[index % floorColors.size])
                addBox(worldFaces, Vec3(x + 3f, 8.1f, centerZ), Vec3(5.96f, 0.20f, 5.96f),
                    Color.rgb(48, 54, 58))
                index++
            }
            for (side in floatArrayOf(-1f, 1f)) {
                addBox(worldFaces, Vec3(side * 12.15f, 4f, centerZ),
                    Vec3(0.30f, 8f, 5.96f), wallColors[index % wallColors.size])
                addBox(worldFaces, Vec3(side * 11.85f, 4f, centerZ),
                    Vec3(0.35f, 8f, 0.35f), steel)
            }
            index++
        }
        for (z in -27..27 step 6) {
            addBox(worldFaces, Vec3(0f, 7.55f, z.toFloat()), Vec3(24f, 0.25f, 0.25f), steel)
            addBeam(worldFaces, Vec3(-12f, 7.5f, z.toFloat()), Vec3(0f, 6.8f, z.toFloat()), 0.18f, steel)
            addBeam(worldFaces, Vec3(0f, 6.8f, z.toFloat()), Vec3(12f, 7.5f, z.toFloat()), 0.18f, steel)
        }
        for (side in floatArrayOf(-1f, 1f)) {
            addBox(worldFaces, Vec3(0f, 4f, side * 30f), Vec3(24f, 8f, 0.30f), wallColors[1])
            addBox(worldFaces, Vec3(side * 11.5f, 6.8f, 0f), Vec3(0.15f, 0.15f, 60f), steel)
        }
        addBox(worldFaces, Vec3(0f, 3f, 29.8f), Vec3(8f, 6f, 0.20f), steel)
        addBox(worldFaces, Vec3(0f, 6.2f, 29.7f), Vec3(8.5f, 0.20f, 0.25f), dark)
        for (doorZ in intArrayOf(-18, -6, 6, 18)) {
            for (side in floatArrayOf(-1f, 1f)) {
                val x = side * 11.96f
                doors.add(Door(side, doorZ.toFloat()))
                addBox(worldFaces, Vec3(side * 11.985f, 2.25f, doorZ.toFloat()),
                    Vec3(0.02f, 4.5f, 2.5f), Color.rgb(15, 18, 20))
                addBox(worldFaces, Vec3(x, 4.55f, doorZ.toFloat()),
                    Vec3(0.16f, 0.16f, 2.8f), steel)
                addBox(worldFaces, Vec3(x, 2.25f, doorZ - 1.35f),
                    Vec3(0.16f, 4.5f, 0.16f), steel)
                addBox(worldFaces, Vec3(x, 2.25f, doorZ + 1.35f),
                    Vec3(0.16f, 4.5f, 0.16f), steel)
                addBox(worldFaces, Vec3(side * 11.85f, 0.03f, doorZ.toFloat()),
                    Vec3(0.30f, 0.06f, 2.7f), dark)
                addBox(worldFaces, Vec3(x, 5.0f, doorZ.toFloat()),
                    Vec3(0.03f, 0.25f, 0.60f), Color.rgb(80, 220, 120), emissive = true)
            }
        }
        for (light in CEILING_LIGHTS) {
            addBox(worldFaces, light + Vec3(0f, 0.12f, 0f), Vec3(2f, 0.12f, 0.60f), steel)
            addBox(worldFaces, light, Vec3(1.8f, 0.05f, 0.45f),
                Color.rgb(255, 244, 200), emissive = true)
        }
        val containers = arrayOf(
            Vec3(-7f, 1.5f, -10f), Vec3(7f, 1.5f, -2f),
            Vec3(-7f, 1.5f, 10f), Vec3(7f, 1.5f, 20f)
        )
        val containerColors = intArrayOf(
            Color.rgb(125, 75, 50), Color.rgb(55, 85, 110),
            Color.rgb(100, 90, 60), Color.rgb(70, 100, 85)
        )
        for ((containerIndex, container) in containers.withIndex()) {
            obstacles.add(Obstacle(container, 2.8f))
            addBox(worldFaces, container, Vec3(4f, 3f, 6f), containerColors[containerIndex % containerColors.size])
            addBox(worldFaces, container + Vec3(0f, 1.55f, 0f), Vec3(4.1f, 0.15f, 6.1f), dark)
        }
        for (x in intArrayOf(-8, -4, 0, 4, 8)) {
            addBox(worldFaces, Vec3(x.toFloat(), 0.01f, 0f), Vec3(0.08f, 0.02f, 50f),
                Color.rgb(160, 140, 60))
        }
    }

    private fun buildCorridor() {
        val floorColors = intArrayOf(
            Color.rgb(116, 82, 49),
            Color.rgb(126, 89, 53),
            Color.rgb(108, 75, 45),
            Color.rgb(133, 94, 57)
        )
        val wallColors = intArrayOf(
            Color.rgb(174, 132, 82),
            Color.rgb(184, 142, 91),
            Color.rgb(165, 123, 77),
            Color.rgb(190, 148, 96)
        )
        val darkWood = Color.rgb(70, 45, 28)
        val frameWood = Color.rgb(133, 91, 51)
        var index = 0
        for (z in -30..26 step 4) {
            val centerZ = (z + 2).toFloat()
            addBox(worldFaces, Vec3(0f, -0.08f, centerZ), Vec3(6f, 0.16f, 3.96f),
                floorColors[index % floorColors.size])
            addBox(worldFaces, Vec3(0f, 3.25f, centerZ), Vec3(6f, 0.12f, 3.96f),
                Color.rgb(92, 72, 51))
            index++
        }
        for (z in -30..27 step 3) {
            val centerZ = (z + 1.5f).toFloat()
            for (side in floatArrayOf(-1f, 1f)) {
                val wallColor = wallColors[index % wallColors.size]
                addBox(worldFaces, Vec3(side * 3.08f, 1.6f, centerZ),
                    Vec3(0.16f, 3.2f, 2.96f), wallColor)
                if (index % 2 == 0) {
                    addBox(worldFaces, Vec3(side * 2.99f, 1.1f + (index % 3) * 0.45f, centerZ),
                        Vec3(0.01f, 0.018f, 2.8f), shade(wallColor, 0.72f))
                }
                index++
            }
        }
        for (z in -30..24 step 6) {
            val centerZ = (z + 3f).toFloat()
            for (side in floatArrayOf(-1f, 1f)) {
                addBox(worldFaces, Vec3(side * 2.97f, 0.12f, centerZ),
                    Vec3(0.08f, 0.24f, 5.96f), darkWood)
            }
            addBox(worldFaces, Vec3(0f, 3.02f, centerZ), Vec3(6f, 0.18f, 0.18f), darkWood)
        }
        for (doorZ in intArrayOf(-18, -6, 6, 18)) {
            for (side in floatArrayOf(-1f, 1f)) {
                val x = side * 2.96f
                doors.add(Door(side, doorZ.toFloat()))
                addBox(worldFaces, Vec3(side * 2.985f, 1.15f, doorZ.toFloat()),
                    Vec3(0.02f, 2.3f, 1.25f), Color.rgb(18, 20, 18))
                addBox(worldFaces, Vec3(x, 2.35f, doorZ.toFloat()),
                    Vec3(0.12f, 0.12f, 1.45f), frameWood)
                addBox(worldFaces, Vec3(x, 1.15f, doorZ - 0.68f),
                    Vec3(0.12f, 2.3f, 0.12f), frameWood)
                addBox(worldFaces, Vec3(x, 1.15f, doorZ + 0.68f),
                    Vec3(0.12f, 2.3f, 0.12f), frameWood)
                addBox(worldFaces, Vec3(side * 2.90f, 0.025f, doorZ.toFloat()),
                    Vec3(0.18f, 0.05f, 1.35f), darkWood)
                addBox(worldFaces, Vec3(side * 2.94f, 1.8f, doorZ + 1.0f),
                    Vec3(0.06f, 0.20f, 0.15f), Color.rgb(90, 96, 90))
                addBox(worldFaces, Vec3(x, 2.65f, doorZ.toFloat()),
                    Vec3(0.03f, 0.18f, 0.45f), Color.rgb(80, 220, 120), emissive = true)
            }
        }
        for (light in CEILING_LIGHTS) {
            addBox(worldFaces, Vec3(0f, 3.18f, light.z), Vec3(1.55f, 0.10f, 0.55f), darkWood)
            addBox(worldFaces, Vec3(0f, 3.10f, light.z), Vec3(1.35f, 0.04f, 0.36f),
                Color.rgb(255, 244, 200), emissive = true)
        }
        for (x in intArrayOf(-2, -1, 0, 1, 2)) {
            addBox(worldFaces, Vec3(x.toFloat(), 0.006f, 0f), Vec3(0.025f, 0.012f, 60f),
                Color.rgb(70, 48, 30))
        }
        for (z in -27..27 step 6) {
            for (side in floatArrayOf(-1f, 1f)) {
                addBox(worldFaces, Vec3(side * 2.98f, 1.6f, z.toFloat()),
                    Vec3(0.12f, 3.2f, 0.12f), darkWood)
            }
        }
        for (side in floatArrayOf(-1f, 1f)) {
            addBox(worldFaces, Vec3(side * 2.55f, 2.88f, 0f), Vec3(0.08f, 0.08f, 60f),
                Color.rgb(60, 65, 62))
        }
        val crates = arrayOf(
            Vec3(-2.1f, 0.45f, -10f), Vec3(2.1f, 0.45f, -2f),
            Vec3(-2.1f, 0.45f, 10f), Vec3(2.1f, 0.45f, 20f)
        )
        for (crate in crates) {
            obstacles.add(Obstacle(crate, 0.75f))
            addBox(worldFaces, crate, Vec3(0.9f, 0.9f, 0.9f), Color.rgb(125, 87, 48))
            addBox(worldFaces, crate + Vec3(0f, 0.48f, 0f), Vec3(0.94f, 0.06f, 0.94f), darkWood)
        }
        addBox(worldFaces, Vec3(0f, 1.6f, 30f), Vec3(6f, 3.2f, 0.2f), wallColors[1])
        addBox(worldFaces, Vec3(0f, 1.6f, -30f), Vec3(6f, 3.2f, 0.2f), wallColors[2])
    }

    private fun addBox(
        faces: MutableList<Face3D>,
        center: Vec3,
        size: Vec3,
        color: Int,
        right: Vec3 = Vec3(1f, 0f, 0f),
        up: Vec3 = Vec3(0f, 1f, 0f),
        forward: Vec3 = Vec3(0f, 0f, 1f),
        emissive: Boolean = false
    ) {
        val hx = size.x * 0.5f
        val hy = size.y * 0.5f
        val hz = size.z * 0.5f
        val local = arrayOf(
            Vec3(-hx, -hy, -hz), Vec3(hx, -hy, -hz),
            Vec3(hx, hy, -hz), Vec3(-hx, hy, -hz),
            Vec3(-hx, -hy, hz), Vec3(hx, -hy, hz),
            Vec3(hx, hy, hz), Vec3(-hx, hy, hz)
        )
        val world = local.map { center + right * it.x + up * it.y + forward * it.z }
        for (face in BOX_FACES) {
            val normal = (right * face.normal.x + up * face.normal.y + forward * face.normal.z).normalized()
            faces.add(Face3D(face.indices.map { world[it] }, normal, color, emissive))
        }
    }

    private fun addBeam(
        faces: MutableList<Face3D>,
        start: Vec3,
        end: Vec3,
        width: Float,
        color: Int
    ) {
        val delta = end - start
        val length = delta.length()
        if (length < 0.001f) return
        val forward = delta * (1f / length)
        val reference = if (abs(forward.y) > 0.95f) Vec3(1f, 0f, 0f) else Vec3(0f, 1f, 0f)
        val right = reference.cross(forward).normalized()
        val up = forward.cross(right).normalized()
        addBox(faces, (start + end) * 0.5f, Vec3(width, width, length), color, right, up, forward)
    }

    private fun addCylinder(
        faces: MutableList<Face3D>,
        start: Vec3,
        end: Vec3,
        radius: Float,
        color: Int,
        sides: Int = 8
    ) {
        val delta = end - start
        val length = delta.length()
        if (length < 0.001f) return
        val forward = delta * (1f / length)
        val reference = if (abs(forward.y) > 0.95f) Vec3(1f, 0f, 0f) else Vec3(0f, 1f, 0f)
        val right = reference.cross(forward).normalized()
        val up = forward.cross(right).normalized()
        val startRing = Array(sides) { index ->
            val angle = 2f * PI_F * index / sides
            start + right * (cos(angle) * radius) + up * (sin(angle) * radius)
        }
        val endRing = Array(sides) { index ->
            val angle = 2f * PI_F * index / sides
            end + right * (cos(angle) * radius) + up * (sin(angle) * radius)
        }
        for (index in 0 until sides) {
            val next = (index + 1) % sides
            val angle = 2f * PI_F * (index + 0.5f) / sides
            val normal = (right * cos(angle) + up * sin(angle)).normalized()
            faces.add(Face3D(listOf(startRing[index], startRing[next], endRing[next], endRing[index]), normal, color))
        }
        faces.add(Face3D(startRing.reversed(), forward * -1f, color))
        faces.add(Face3D(endRing.toList(), forward, color))
    }

    private fun addEllipsoid(
        faces: MutableList<Face3D>,
        center: Vec3,
        radii: Vec3,
        color: Int,
        right: Vec3 = Vec3(1f, 0f, 0f),
        up: Vec3 = Vec3(0f, 1f, 0f),
        forward: Vec3 = Vec3(0f, 0f, 1f),
        segments: Int = 8,
        rings: Int = 4
    ) {
        val vertices = Array(rings + 1) { ring ->
            val phi = PI_F * ring / rings
            val vertical = cos(phi)
            val ringRadius = sin(phi)
            Array(segments) { segment ->
                val theta = 2f * PI_F * segment / segments
                val local = Vec3(
                    cos(theta) * ringRadius * radii.x,
                    vertical * radii.y,
                    sin(theta) * ringRadius * radii.z
                )
                val normal = (right * (local.x / (radii.x * radii.x)) +
                    up * (local.y / (radii.y * radii.y)) +
                    forward * (local.z / (radii.z * radii.z))).normalized()
                (center + right * local.x + up * local.y + forward * local.z) to normal
            }
        }
        for (ring in 0 until rings) {
            for (segment in 0 until segments) {
                val next = (segment + 1) % segments
                val a = vertices[ring][segment]
                val b = vertices[ring][next]
                val c = vertices[ring + 1][next]
                val d = vertices[ring + 1][segment]
                val normal = (a.second + b.second + c.second + d.second).normalized()
                faces.add(Face3D(listOf(a.first, b.first, c.first, d.first), normal, color))
            }
        }
    }

    private fun addDoorFaces(faces: MutableList<Face3D>, door: Door) {
        val angle = -door.side * door.open * (PI_F * 0.5f)
        val right = Vec3(cos(angle), 0f, -sin(angle))
        val forward = Vec3(sin(angle), 0f, cos(angle))
        val up = Vec3(0f, 1f, 0f)
        val hinge = Vec3(door.side * 11.96f, 0f, door.z - 1.25f)
        val center = hinge + forward * 1.25f + Vec3(0f, 2.25f, 0f)
        val doorColor = Color.rgb(75, 85, 90)
        addBox(faces, center, Vec3(0.12f, 4.5f, 2.5f), doorColor, right, up, forward)
        addBox(faces, center + right * (-door.side * 0.07f) + Vec3(0f, 0.8f, 0f),
            Vec3(0.01f, 1.5f, 1.8f), shade(doorColor, 0.72f), right, up, forward)
        addBox(faces, center + right * (-door.side * 0.08f) + forward * 0.85f - Vec3(0f, 0.1f, 0f),
            Vec3(0.08f, 0.08f, 0.25f), Color.rgb(170, 175, 165), right, up, forward)
    }

    private fun nearbyDoor(): Door? {
        var best: Door? = null
        var bestDistance = 5f
        for (door in doors) {
            val dx = door.side * 11.96f - playerPos.x
            val dz = door.z - playerPos.z
            val distance = sqrt(dx * dx + dz * dz)
            if (distance < bestDistance) {
                bestDistance = distance
                best = door
            }
        }
        return best
    }

    private fun toggleNearestDoor() {
        if (screen != Screen.PLAY || paused) return
        if (missionStage == MissionStage.EXTRACTION && playerPos.z > 24f) {
            finishGame(EndingKind.ESCAPED)
            return
        }
        nearbyDoor()?.let { door ->
            door.target = if (door.target > 0.5f) 0f else 1f
        }
    }

    private fun spawnBlood(position: Vec3, count: Int) {
        repeat(count) {
            bloodParticles.add(BloodParticle(
                position,
                Vec3(randomFloat(-1.5f, 1.5f), randomFloat(0.5f, 2.5f), randomFloat(-1.5f, 1.5f)),
                randomFloat(0.5f, 1.2f),
                randomFloat(0.025f, 0.06f)
            ))
        }
        if (bloodParticles.size > 60) {
            bloodParticles.subList(0, bloodParticles.size - 60).clear()
        }
    }

    private fun updateEffects(dt: Float) {
        for (door in doors) {
            val difference = door.target - door.open
            door.open += difference.coerceIn(-dt * 2.2f, dt * 2.2f)
        }
        for (index in bloodParticles.size - 1 downTo 0) {
            val particle = bloodParticles[index]
            particle.life -= dt
            if (particle.life <= 0f) {
                bloodParticles.removeAt(index)
                continue
            }
            particle.velocity = particle.velocity + Vec3(0f, -9.8f * dt, 0f)
            particle.pos = particle.pos + particle.velocity * dt
            if (particle.pos.y < 0.03f) {
                particle.pos = Vec3(particle.pos.x, 0.03f, particle.pos.z)
                particle.velocity = Vec3(particle.velocity.x * 0.3f, 0f, particle.velocity.z * 0.3f)
            }
        }
    }

    private fun step(dt: Float) {
        elapsed += dt
        fireCooldown = max(0f, fireCooldown - dt)
        weaponSwitchTimer = max(0f, weaponSwitchTimer - dt)
        recoil = max(0f, recoil - dt * 4.5f)
        muzzleFlash = max(0f, muzzleFlash - dt)
        damageFlash = max(0f, damageFlash - dt * 1.8f)
        hitMarker = max(0f, hitMarker - dt * 4f)
        tracerTimer = max(0f, tracerTimer - dt)
        updateEffects(dt)
        glitchTimer -= dt
        if (glitchTimer <= 0f) {
            glitchStrength = randomFloat(0.45f, 1.0f)
            glitchTimer = randomFloat(1.5f, 3.5f)
        }
        glitchStrength = max(0f, glitchStrength - dt * 1.2f)
        aimAmount = if (fireHeld) min(1f, aimAmount + dt * 4f) else max(0f, aimAmount - dt * 3f)
        if (reloadTimer > 0f) {
            reloadTimer -= dt
            if (reloadTimer <= 0f) {
                reloadTimer = 0f
                ammo = currentWeapon().magazine
            }
        }

        val forwardInput = (if (forwardHeld) 1 else 0) - (if (backHeld) 1 else 0)
        val sideInput = (if (rightHeld) 1 else 0) - (if (leftHeld) 1 else 0)
        val moving = forwardInput != 0 || sideInput != 0
        if (moving) {
            val forward = Vec3(sin(yaw), 0f, cos(yaw))
            val right = Vec3(cos(yaw), 0f, -sin(yaw))
            val direction = (forward * forwardInput.toFloat() + right * sideInput.toFloat()).normalized()
            val speed = if (forwardHeld && !backHeld) 4.2f else 2.8f
            playerPos = resolveCollision(playerPos + direction * (speed * dt))
            walkPhase += dt * speed * 3.2f
            moveAmount = min(1f, moveAmount + dt * 6f)
        } else {
            moveAmount = max(0f, moveAmount - dt * 6f)
        }

        if (fireHeld && fireCooldown <= 0f && reloadTimer <= 0f) shoot()
        updateBots(dt)
        if (health <= 0f) {
            health = 0f
            screen = Screen.OVER
            releaseAll()
        }
    }

    private fun resolveCollision(next: Vec3): Vec3 {
        val clamped = Vec3(next.x.coerceIn(-11.4f, 11.4f), 0f, next.z.coerceIn(-28.5f, 28.5f))
        for (obstacle in obstacles) {
            val dx = clamped.x - obstacle.pos.x
            val dz = clamped.z - obstacle.pos.z
            val radius = obstacle.radius + 0.45f
            if (dx * dx + dz * dz < radius * radius) return playerPos
        }
        return clamped
    }

    private fun updateBots(dt: Float) {
        for (bot in bots.toList()) {
            if (bot.dead) {
                bot.deadTimer += dt
                bot.moving = false
                continue
            }
            bot.attackTimer = max(0f, bot.attackTimer - dt)
            var targetBot: Bot? = null
            var targetPos = playerPos
            var targetIsPlayer = false
            var hasTarget = false
            var bestDistance = 12f
            if (bot.team == 1) {
                val playerDistance = (playerPos - bot.pos).length()
                if (playerDistance < bestDistance) {
                    bestDistance = playerDistance
                    targetPos = playerPos
                    targetIsPlayer = true
                    hasTarget = true
                }
            }
            for (other in bots) {
                if (other === bot || other.dead || other.team == bot.team) continue
                val distance = (other.pos - bot.pos).length()
                if (distance < bestDistance) {
                    bestDistance = distance
                    targetBot = other
                    targetPos = other.pos
                    targetIsPlayer = false
                    hasTarget = true
                }
            }
            var direction = Vec3(0f, 0f, 1f)
            var speed = 0f
            if (hasTarget) {
                val toTarget = targetPos - bot.pos
                val distance = toTarget.length()
                bot.yaw = atan2(toTarget.x, toTarget.z)
                if (distance > 1.5f) {
                    direction = toTarget.normalized()
                    speed = if (bot.boss) 2.4f else if (bot.team == 0) 2.0f else 1.8f
                } else if (bot.attackTimer <= 0f) {
                    val damage = if (bot.boss) 15f else 8f
                    if (targetIsPlayer) {
                        health = max(0f, health - damage)
                        damageFlash = 1f
                    } else {
                        targetBot?.let { target ->
                            target.health -= damage
                            spawnBlood(target.pos + Vec3(0f, target.model.height * 0.55f, 0f), 4)
                            if (target.health <= 0f) killBot(target, false)
                        }
                    }
                    bot.attackTimer = if (bot.boss) 0.8f else 1.2f
                }
            } else if (bot.team == 0) {
                val toPlayer = playerPos - bot.pos
                val distance = toPlayer.length()
                if (distance > 4f) {
                    direction = toPlayer.normalized()
                    speed = 1.6f
                    bot.yaw = atan2(toPlayer.x, toPlayer.z)
                }
            } else {
                bot.wanderTimer -= dt
                if (bot.wanderTimer <= 0f) {
                    bot.wanderAngle = randomFloat(-PI_F, PI_F)
                    bot.wanderTimer = randomFloat(1.5f, 4.5f)
                }
                bot.yaw = bot.wanderAngle
                direction = Vec3(sin(bot.wanderAngle), 0f, cos(bot.wanderAngle))
                speed = 0.7f
            }
            bot.moving = speed > 0f
            if (bot.moving) {
                val next = bot.pos + direction * (speed * dt)
                bot.pos = Vec3(next.x.coerceIn(-11.4f, 11.4f), 0f, next.z.coerceIn(-28.5f, 28.5f))
                bot.walkPhase += dt * speed * 5f
            }
        }
    }

    private fun switchWeapon(index: Int) {
        if (screen != Screen.PLAY || paused || index == weaponIndex || index !in WEAPON_SPECS.indices) return
        weaponIndex = index
        ammo = currentWeapon().magazine
        reloadTimer = 0f
        fireCooldown = 0.25f
        weaponSwitchTimer = 0.35f
    }

    private fun cycleWeapon() {
        switchWeapon((weaponIndex + 1) % WEAPON_SPECS.size)
    }

    private fun startReload() {
        val weapon = currentWeapon()
        if (screen == Screen.PLAY && !paused && reloadTimer <= 0f && ammo < weapon.magazine) {
            reloadTimer = weapon.reloadTime
        }
    }

    private fun spawnBoss() {
        bossSpawned = true
        missionStage = MissionStage.BOSS
        bots.add(Bot(
            Vec3(0f, 0f, 24f),
            PI_F,
            BotModel.HEAVY,
            Color.rgb(133, 72, 65),
            health = 300f,
            skin = SKIN_TONES[3],
            boss = true,
            maxHealth = 300f,
            name = "КОМАНДИР"
        ))
    }

    private fun finishGame(kind: EndingKind) {
        if (screen != Screen.PLAY || missionStage != MissionStage.EXTRACTION || playerPos.z <= 24f) return
        endingKind = kind
        screen = Screen.ENDING
        releaseAll()
    }

    private fun shoot() {
        val weapon = currentWeapon()
        if (screen != Screen.PLAY || paused || reloadTimer > 0f || fireCooldown > 0f) return
        if (ammo <= 0) {
            startReload()
            return
        }
        ammo--
        fireCooldown = weapon.fireDelay
        recoil = when (weapon.model) {
            WeaponModel.SHOTGUN -> 1.4f
            WeaponModel.PISTOL -> 0.7f
            WeaponModel.RIFLE -> 1f
        }
        muzzleFlash = when (weapon.model) {
            WeaponModel.SHOTGUN -> 0.10f
            WeaponModel.PISTOL -> 0.05f
            WeaponModel.RIFLE -> 0.07f
        }
        tracerTimer = 0.06f
        val forward = Vec3(
            sin(yaw) * cos(pitch),
            sin(pitch),
            cos(yaw) * cos(pitch)
        ).normalized()
        val right = Vec3(cos(yaw), 0f, -sin(yaw))
        val up = forward.cross(right).normalized()
        repeat(weapon.pellets) {
            val direction = (forward +
                right * randomFloat(-weapon.spread, weapon.spread) +
                up * randomFloat(-weapon.spread, weapon.spread)).normalized()
            traceShot(direction, weapon.damage)
        }
        if (ammo == 0) startReload()
    }

    private fun killBot(bot: Bot, byPlayer: Boolean) {
        if (bot.dead) return
        bot.dead = true
        bot.deadTimer = 0f
        if (bot.team == 1) {
            score += if (bot.boss) 500 else if (byPlayer) 100 else 50
        }
        if (bot.boss) {
            missionStage = MissionStage.EXTRACTION
            for (door in doors) door.target = 1f
        } else if (bot.team == 1) {
            missionKills++
            if (missionKills >= 5 && !bossSpawned) spawnBoss()
        }
        spawnBlood(bot.pos + Vec3(0f, bot.model.height * 0.55f, 0f), if (byPlayer) 12 else 6)
        if (byPlayer) {
            if (bloodDecals.size >= 20) bloodDecals.removeAt(0)
            bloodDecals.add(BloodDecal(bot.pos, 0.45f))
        }
    }

    private fun traceShot(forward: Vec3, damage: Float) {
        val camera = playerPos + Vec3(0f, 1.55f, 0f)
        var bestBot: Bot? = null
        var bestDot = 0.975f
        for (bot in bots) {
            if (bot.dead || bot.team == 0) continue
            val target = bot.pos + Vec3(0f, bot.model.height * 0.55f, 0f)
            val delta = target - camera
            val distance = delta.length()
            if (distance > 35f) continue
            val dot = delta.normalized().dot(forward)
            if (dot > bestDot) {
                bestDot = dot
                bestBot = bot
            }
        }
        bestBot?.let { bot ->
            bot.health -= damage
            hitMarker = 1f
            val hitPosition = bot.pos + Vec3(0f, bot.model.height * 0.55f, 0f)
            if (bot.health <= 0f) {
                killBot(bot, true)
            } else {
                spawnBlood(hitPosition, 8)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (w <= 0f || h <= 0f) return
        when (screen) {
            Screen.MENU -> drawMenu(canvas)
            Screen.PLAY -> drawGame(canvas)
            Screen.OVER -> {
                drawGame(canvas)
                drawGameOver(canvas)
            }
            Screen.ENDING -> {
                drawGame(canvas)
                drawEnding(canvas)
            }
        }
    }

    private fun label(
        canvas: Canvas,
        value: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = false
    ) {
        textPaint.color = color
        textPaint.textSize = size
        textPaint.textAlign = align
        textPaint.isFakeBoldText = bold
        textPaint.style = Paint.Style.FILL
        canvas.drawText(value, x, y, textPaint)
    }

    private fun drawButton(canvas: Canvas, rect: RectF, value: String, selected: Boolean = false) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(80, 0, 0, 0)
        canvas.drawRoundRect(rect.left + 3f, rect.top + 4f, rect.right + 3f, rect.bottom + 4f, 10f, 10f, paint)
        val startColor = if (selected) Color.rgb(70, 110, 55) else Color.rgb(35, 45, 38)
        val endColor = if (selected) Color.rgb(35, 65, 40) else Color.rgb(15, 22, 18)
        paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(startColor, endColor), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        paint.color = Color.WHITE
        canvas.drawRoundRect(rect, 10f, 10f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = if (selected) Color.rgb(156, 255, 87) else Color.rgb(85, 100, 88)
        canvas.drawRoundRect(rect, 10f, 10f, paint)
        label(canvas, value, rect.centerX(), rect.centerY() + h * 0.018f,
            min(w, h) * 0.047f, Color.WHITE, Paint.Align.CENTER, true)
    }

    private fun drawMenuHangar(canvas: Canvas) {
        val oldPos = playerPos
        val oldYaw = yaw
        val oldPitch = pitch
        val oldAim = aimAmount
        try {
            playerPos = Vec3(0f, 0f, -24f)
            yaw = 0f
            pitch = 0f
            aimAmount = 0f
            val faces = ArrayList<Face3D>(worldFaces)
            for (door in doors) addDoorFaces(faces, door)
            drawFaces(canvas, faces)
        } finally {
            playerPos = oldPos
            yaw = oldYaw
            pitch = oldPitch
            aimAmount = oldAim
        }
    }

    private fun drawMenu(canvas: Canvas) {
        drawMenuHangar(canvas)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(155, 5, 8, 7)
        canvas.drawRect(0f, 0f, w, h, paint)

        val s = min(w, h)
        label(canvas, "BODYCAM", w * 0.07f, h * 0.18f, s * 0.12f,
            Color.rgb(156, 255, 87), bold = true)
        label(canvas, "КОМАНДНЫЙ БОЙ // АНГАР", w * 0.07f, h * 0.25f, s * 0.045f,
            Color.rgb(190, 205, 194))
        label(canvas, "МОДЕЛЬ ПЕРСОНАЖА", w * 0.07f, h * 0.33f, s * 0.035f,
            Color.rgb(150, 165, 153), bold = true)
        for (i in 0..2) {
            drawButton(canvas, modelButtons[i], BotModel.values()[i].label, selectedModel == BotModel.values()[i])
        }
        label(canvas, "ЦВЕТ ФОРМЫ", w * 0.07f, h * 0.55f, s * 0.035f,
            Color.rgb(150, 165, 153), bold = true)
        for (i in 0..3) {
            val rect = colorButtons[i]
            paint.style = Paint.Style.FILL
            paint.color = CHARACTER_COLORS[i]
            canvas.drawRoundRect(rect, 8f, 8f, paint)
            if (selectedColor == i) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                paint.color = Color.WHITE
                canvas.drawRoundRect(rect, 8f, 8f, paint)
            }
            label(canvas, CHARACTER_COLOR_NAMES[i], rect.centerX(), rect.bottom + s * 0.04f,
                s * 0.026f, Color.rgb(190, 205, 194), Paint.Align.CENTER)
        }
        label(canvas, "4 СОЮЗНИКА  •  6 ПРОТИВНИКОВ  •  БОСС  •  2 КОНЦОВКИ",
            w * 0.07f, h * 0.70f, s * 0.026f, Color.rgb(190, 205, 194))
        drawButton(canvas, startButton, "НАЧАТЬ КОМАНДНЫЙ БОЙ", true)
        label(canvas, "Движение: панель слева  •  Камера: перетаскивание  •  Oгонь: FIRE  •  R: перезарядка",
            w * 0.07f, h * 0.96f, s * 0.027f, Color.rgb(150, 165, 153))
        drawMenuCharacter3D(canvas)
    }

    private fun drawMenuCharacter3D(canvas: Canvas) {
        val oldPos = playerPos
        val oldYaw = yaw
        val oldPitch = pitch
        val distance = (3.0f * w / h).coerceIn(4f, 12f)
        try {
            playerPos = Vec3(0f, 0f, -distance)
            yaw = 0f
            pitch = 0f
            val bot = Bot(
                Vec3(0f, 0f, 0f),
                PI_F,
                selectedModel,
                CHARACTER_COLORS[selectedColor],
                moving = true,
                walkPhase = clock * 2f
            )
            val faces = ArrayList<Face3D>()
            addBox(faces, Vec3(0f, -0.06f, 0f), Vec3(1.1f, 0.12f, 1.1f), Color.rgb(35, 42, 38))
            addBotFaces(faces, bot)
            canvas.save()
            canvas.translate(w * 0.26f, -h * 0.12f)
            drawFaces(canvas, faces)
            canvas.restore()
        } finally {
            playerPos = oldPos
            yaw = oldYaw
            pitch = oldPitch
        }
        val s = min(w, h)
        val cx = w * 0.76f
        val baseY = h * 0.82f
        label(canvas, selectedModel.label, cx, baseY + s * 0.07f, s * 0.04f,
            Color.rgb(156, 255, 87), Paint.Align.CENTER, true)
        label(canvas, "Промышленный ангар", cx, baseY + s * 0.12f, s * 0.03f,
            Color.rgb(190, 205, 194), Paint.Align.CENTER)
    }

    private fun drawMenuCharacter(canvas: Canvas) {
        val s = min(w, h)
        val cx = w * 0.76f
        val baseY = h * 0.78f
        val scale = s / 260f
        val model = selectedModel
        val color = CHARACTER_COLORS[selectedColor]
        val skin = Color.rgb(201, 142, 104)
        val height = model.height * 90f * scale
        val width = model.width * 90f * scale
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(cx - width / 2f, baseY - height * 0.72f,
            cx + width / 2f, baseY - height * 0.30f, 12f, 12f, paint)
        paint.color = skin
        canvas.drawCircle(cx, baseY - height * 0.84f, width * 0.28f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = width * 0.22f
        paint.color = color
        canvas.drawLine(cx - width * 0.45f, baseY - height * 0.65f,
            cx - width * 0.75f, baseY - height * 0.35f, paint)
        canvas.drawLine(cx + width * 0.45f, baseY - height * 0.65f,
            cx + width * 0.75f, baseY - height * 0.35f, paint)
        paint.color = Color.rgb(35, 42, 38)
        canvas.drawLine(cx - width * 0.22f, baseY - height * 0.30f,
            cx - width * 0.35f, baseY, paint)
        canvas.drawLine(cx + width * 0.22f, baseY - height * 0.30f,
            cx + width * 0.35f, baseY, paint)
        label(canvas, model.label, cx, baseY + s * 0.07f, s * 0.04f,
            Color.rgb(156, 255, 87), Paint.Align.CENTER, true)
        label(canvas, "Промышленный ангар", cx, baseY + s * 0.12f, s * 0.03f,
            Color.rgb(190, 205, 194), Paint.Align.CENTER)
    }

    private fun cameraSpace(point: Vec3): Vec3 {
        val delta = point - (playerPos + Vec3(0f, 1.55f, 0f))
        val sy = sin(yaw)
        val cy = cos(yaw)
        val sp = sin(pitch)
        val cp = cos(pitch)
        val rightX = delta.x * cy - delta.z * sy
        val forwardFlat = delta.x * sy + delta.z * cy
        val up = -forwardFlat * sp + delta.y * cp
        val forward = forwardFlat * cp + delta.y * sp
        return Vec3(rightX, up, forward)
    }

    private fun projectCamera(point: Vec3): ScreenPoint? {
        if (point.z <= 0.15f) return null
        val scale = focal * (1f + aimAmount * 0.08f) / point.z
        val baseX = w / 2f + point.x * scale
        val baseY = h / 2f - point.y * scale
        val nx = (baseX - w / 2f) / (w / 2f)
        val ny = (baseY - h / 2f) / (h / 2f)
        val distortion = 1f + 0.14f * (nx * nx + ny * ny)
        return ScreenPoint(
            w / 2f + nx * distortion * (w / 2f),
            h / 2f + ny * distortion * (h / 2f),
            point.z,
            scale
        )
    }

    private fun project(point: Vec3): ScreenPoint? = projectCamera(cameraSpace(point))

    private fun drawWorldLine(canvas: Canvas, start: Vec3, end: Vec3, color: Int, width: Float) {
        var a = cameraSpace(start)
        var b = cameraSpace(end)
        val near = 0.15f
        if (a.z < near && b.z < near) return
        if (a.z < near) {
            val t = (near - a.z) / (b.z - a.z)
            a = Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, near)
        } else if (b.z < near) {
            val t = (near - b.z) / (a.z - b.z)
            b = Vec3(b.x + (a.x - b.x) * t, b.y + (a.y - b.y) * t, near)
        }
        val pa = projectCamera(a) ?: return
        val pb = projectCamera(b) ?: return
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = width
        paint.color = color
        canvas.drawLine(pa.x, pa.y, pb.x, pb.y, paint)
    }

    private fun drawGame(canvas: Canvas) {
        canvas.drawColor(Color.rgb(12, 16, 14))

        val shake = (1f - moveAmount) * 0.7f + recoil * 2.5f
        val glitchX = sin(clock * 47f) * glitchStrength * 2.5f
        val glitchY = cos(clock * 39f) * glitchStrength * 1.5f
        canvas.save()
        canvas.translate(sin(clock * 17f) * shake + glitchX, cos(clock * 13f) * shake + glitchY)
        drawWorld(canvas)
        if (tracerTimer > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.argb(190, 255, 220, 120)
            canvas.drawLine(w * 0.58f, h * 0.72f, w / 2f, h / 2f, paint)
        }
        drawWeapon3D(canvas)
        canvas.restore()
        drawBodycam(canvas)
        if (paused) drawPaused(canvas)
    }

    private fun drawGround(canvas: Canvas) {
        for (value in -30..30 step 5) {
            drawWorldLine(canvas, Vec3(value.toFloat(), 0f, -30f), Vec3(value.toFloat(), 0f, 30f),
                Color.argb(45, 130, 155, 125), 1f)
            drawWorldLine(canvas, Vec3(-30f, 0f, value.toFloat()), Vec3(30f, 0f, value.toFloat()),
                Color.argb(45, 130, 155, 125), 1f)
        }
    }

    private fun drawWorld(canvas: Canvas) {
        val faces = ArrayList<Face3D>(worldFaces.size)
        faces.addAll(worldFaces)
        for (door in doors) addDoorFaces(faces, door)
        if (missionStage == MissionStage.EXTRACTION) {
            addBox(faces, Vec3(0f, 0.02f, 27f), Vec3(2.4f, 0.04f, 2f),
                Color.rgb(60, 130, 80), emissive = true)
            for (side in floatArrayOf(-1f, 1f)) {
                addBox(faces, Vec3(side * 1.2f, 1.5f, 27f), Vec3(0.05f, 3f, 0.05f),
                    Color.rgb(100, 220, 120), emissive = true)
            }
        }
        for (bot in bots) {
            if (!bot.dead || bot.deadTimer < 4f) addBotFaces(faces, bot)
        }
        for (decal in bloodDecals) {
            addBox(faces, Vec3(decal.pos.x, 0.012f, decal.pos.z),
                Vec3(decal.radius * 2f, 0.012f, decal.radius * 1.4f), Color.rgb(90, 18, 20))
        }
        for (particle in bloodParticles) {
            addBox(faces, particle.pos, Vec3(particle.size, particle.size, particle.size),
                Color.rgb(170, 25, 30))
        }
        repeat(24) { index ->
            val z = (index * 7.3f + clock * 0.3f) % 60f - 30f
            val x = sin(clock * 0.4f + index) * 2.4f
            val y = 0.4f + (index % 5) * 0.45f + sin(clock * 0.7f + index) * 0.1f
            addBox(faces, Vec3(x, y, z), Vec3(0.018f, 0.018f, 0.018f), Color.rgb(180, 170, 130))
        }
        drawFaces(canvas, faces)
        for (bot in bots) drawBotHealth(canvas, bot)
        for (bot in bots) drawTeamMarker(canvas, bot)
    }

    private fun drawFaces(canvas: Canvas, faces: List<Face3D>) {
        val renderList = ArrayList<DrawFace>(faces.size)
        val cameraPosition = playerPos + Vec3(0f, 1.55f, 0f)
        for (face in faces) {
            val center = face.points.fold(Vec3(0f, 0f, 0f)) { sum, point -> sum + point } *
                (1f / face.points.size)
            if (face.normal.dot(cameraPosition - center) <= 0f) continue
            val clipped = clipNear(face.points.map { cameraSpace(it) }, 0.15f)
            if (clipped.size < 3) continue
            val points = ArrayList<ScreenPoint>(clipped.size)
            var depth = 0f
            var valid = true
            for (point in clipped) {
                val projected = projectCamera(point)
                if (projected == null) {
                    valid = false
                    break
                }
                points.add(projected)
                depth += point.z
            }
            if (!valid || points.size < 3) continue
            depth /= clipped.size
            val diffuse = max(0f, face.normal.dot(LIGHT_DIR))
            val nearestLight = CEILING_LIGHTS.minByOrNull { (it - center).length() } ?: CEILING_LIGHTS.first()
            val toLight = nearestLight - center
            val lightDistance = toLight.length()
            val pointDiffuse = max(0f, face.normal.dot(toLight.normalized())) /
                (1f + lightDistance * lightDistance * 0.12f)
            val brightness = (0.45f + diffuse * 0.35f + pointDiffuse * 1.10f).coerceIn(0.35f, 1.35f)
            var color = if (face.emissive) face.color else shade(face.color, brightness)
            if (!face.emissive) {
                val fog = (depth / 38f).coerceIn(0f, 0.55f)
                color = blend(color, Color.rgb(28, 34, 30), fog)
            }
            renderList.add(DrawFace(depth, points, color))
        }
        renderList.sortByDescending { it.depth }
        for (face in renderList) {
            val path = Path()
            face.points.forEachIndexed { index, point ->
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            path.close()
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = face.color
            canvas.drawPath(path, paint)
        }
    }

    private fun clipNear(points: List<Vec3>, near: Float): List<Vec3> {
        val result = ArrayList<Vec3>()
        if (points.isEmpty()) return result
        for (index in points.indices) {
            val current = points[index]
            val previous = points[(index + points.size - 1) % points.size]
            val currentInside = current.z >= near
            val previousInside = previous.z >= near
            if (currentInside != previousInside) {
                val t = (near - previous.z) / (current.z - previous.z)
                result.add(Vec3(
                    previous.x + (current.x - previous.x) * t,
                    previous.y + (current.y - previous.y) * t,
                    near
                ))
            }
            if (currentInside) result.add(current)
        }
        return result
    }

    private fun blend(start: Int, end: Int, t: Float): Int {
        val red = (Color.red(start) + (Color.red(end) - Color.red(start)) * t)
            .toInt().coerceIn(0, 255)
        val green = (Color.green(start) + (Color.green(end) - Color.green(start)) * t)
            .toInt().coerceIn(0, 255)
        val blue = (Color.blue(start) + (Color.blue(end) - Color.blue(start)) * t)
            .toInt().coerceIn(0, 255)
        return Color.rgb(red, green, blue)
    }

    private fun addBotFaces(faces: MutableList<Face3D>, bot: Bot) {
        val forward = Vec3(sin(bot.yaw), 0f, cos(bot.yaw))
        val right = Vec3(cos(bot.yaw), 0f, -sin(bot.yaw))
        val up = Vec3(0f, 1f, 0f)
        if (bot.dead) {
            addBox(faces, bot.pos + Vec3(0f, 0.12f, 0f), Vec3(0.85f, 0.24f, 0.55f),
                Color.rgb(30, 34, 31), right, up, forward)
            return
        }
        val width = bot.model.width
        val height = bot.model.height
        val swing = if (bot.moving) sin(bot.walkPhase) * 0.32f else 0f
        val hip = bot.pos + Vec3(0f, height * 0.48f, 0f)
        val shoulder = bot.pos + Vec3(0f, height * 0.82f, 0f)
        val head = bot.pos + Vec3(0f, height * 0.94f, 0f)
        val hipLeft = hip + right * (width * 0.18f)
        val hipRight = hip - right * (width * 0.18f)
        val footLeft = bot.pos + right * (width * 0.18f) + forward * swing + Vec3(0f, 0.05f, 0f)
        val footRight = bot.pos - right * (width * 0.18f) - forward * swing + Vec3(0f, 0.05f, 0f)
        val kneeLeft = (hipLeft + footLeft) * 0.5f + Vec3(0f, 0.06f, 0f)
        val kneeRight = (hipRight + footRight) * 0.5f + Vec3(0f, 0.06f, 0f)
        val dark = shade(bot.color, 0.55f)
        val skin = bot.skin
        addCylinder(faces, hipLeft, kneeLeft, 0.08f, dark, sides = 6)
        addCylinder(faces, kneeLeft, footLeft, 0.075f, dark, sides = 6)
        addCylinder(faces, hipRight, kneeRight, 0.08f, dark, sides = 6)
        addCylinder(faces, kneeRight, footRight, 0.075f, dark, sides = 6)
        addBox(faces, footLeft + forward * 0.06f + Vec3(0f, 0.02f, 0f),
            Vec3(0.16f, 0.10f, 0.28f), dark, right, up, forward)
        addBox(faces, footRight + forward * 0.06f + Vec3(0f, 0.02f, 0f),
            Vec3(0.16f, 0.10f, 0.28f), dark, right, up, forward)
        addEllipsoid(faces, hip, Vec3(width * 0.42f, 0.12f, width * 0.25f),
            dark, right, up, forward, segments = 6, rings = 3)
        val torsoCenter = (hip + shoulder) * 0.5f
        addEllipsoid(faces, torsoCenter, Vec3(width * 0.52f, height * 0.20f, width * 0.30f),
            bot.color, right, up, forward, segments = 8, rings = 4)
        addBox(faces, torsoCenter + forward * (width * 0.24f),
            Vec3(width * 0.72f, height * 0.20f, width * 0.10f), dark, right, up, forward)
        if (bot.model == BotModel.HEAVY) {
            addBox(faces, torsoCenter + forward * 0.04f,
                Vec3(width * 0.88f, height * 0.22f, width * 0.66f), dark, right, up, forward)
        }
        val shoulderLeft = shoulder + right * (width * 0.55f)
        val shoulderRight = shoulder - right * (width * 0.55f)
        val handLeft = shoulderLeft + forward * (0.25f - swing * 0.5f) + Vec3(0f, -height * 0.28f, 0f)
        val handRight = shoulderRight + forward * (0.25f + swing * 0.5f) + Vec3(0f, -height * 0.28f, 0f)
        addCylinder(faces, shoulderLeft, handLeft, 0.07f, bot.color, sides = 6)
        addCylinder(faces, shoulderRight, handRight, 0.07f, bot.color, sides = 6)
        addEllipsoid(faces, handLeft, Vec3(0.065f, 0.085f, 0.065f),
            skin, right, up, forward, segments = 6, rings = 3)
        addEllipsoid(faces, handRight, Vec3(0.065f, 0.085f, 0.065f),
            skin, right, up, forward, segments = 6, rings = 3)
        for (index in 0..2) {
            val fingerOffset = forward * (0.03f + index * 0.02f) - up * 0.02f
            val leftFinger = handLeft + fingerOffset
            val rightFinger = handRight + fingerOffset
            addCylinder(faces, leftFinger, leftFinger + forward * 0.04f,
                0.012f, shade(skin, 0.85f), sides = 5)
            addCylinder(faces, rightFinger, rightFinger + forward * 0.04f,
                0.012f, shade(skin, 0.85f), sides = 5)
        }
        addEllipsoid(faces, head, Vec3(0.14f, 0.17f, 0.14f),
            skin, right, up, forward, segments = 8, rings = 4)
        addCylinder(faces, shoulder + Vec3(0f, 0.05f, 0f), head - Vec3(0f, 0.12f, 0f),
            0.06f, skin, sides = 6)
        addEllipsoid(faces, head - forward * 0.02f - Vec3(0f, 0.10f, 0f),
            Vec3(0.11f, 0.07f, 0.11f), skin, right, up, forward, segments = 6, rings = 3)
        addEllipsoid(faces, head + forward * 0.14f - Vec3(0f, 0.02f, 0f),
            Vec3(0.035f, 0.045f, 0.04f), skin, right, up, forward, segments = 6, rings = 3)
        for (side in floatArrayOf(-1f, 1f)) {
            val eyeCenter = head + forward * 0.132f + up * 0.045f + right * (side * 0.055f)
            addEllipsoid(faces, eyeCenter, Vec3(0.028f, 0.018f, 0.012f),
                Color.rgb(230, 225, 210), right, up, forward, segments = 4, rings = 2)
            addBox(faces, eyeCenter + forward * 0.012f, Vec3(0.012f, 0.014f, 0.008f),
                Color.rgb(25, 28, 26), right, up, forward)
            addBox(faces, head + forward * 0.135f + up * 0.075f + right * (side * 0.055f),
                Vec3(0.045f, 0.012f, 0.012f), shade(skin, 0.45f), right, up, forward)
            addEllipsoid(faces, head + right * (side * 0.14f), Vec3(0.035f, 0.06f, 0.035f),
                skin, right, up, forward, segments = 6, rings = 3)
        }
        addBox(faces, head + forward * 0.14f - up * 0.055f,
            Vec3(0.055f, 0.012f, 0.012f), shade(skin, 0.55f), right, up, forward)
        when (bot.model) {
            BotModel.SCOUT -> addBox(faces, head + Vec3(0f, 0.13f, 0f),
                Vec3(0.32f, 0.08f, 0.32f), dark, right, up, forward)
            BotModel.HEAVY -> addEllipsoid(faces, head + Vec3(0f, 0.10f, 0f),
                Vec3(0.18f, 0.09f, 0.18f), dark, right, up, forward, segments = 8, rings = 3)
            BotModel.RANGER -> addEllipsoid(faces, head + Vec3(0f, 0.11f, 0f),
                Vec3(0.16f, 0.07f, 0.16f), dark, right, up, forward, segments = 8, rings = 3)
        }
        val metal = Color.rgb(28, 31, 29)
        addCylinder(faces, handRight, handRight + forward * 0.72f + Vec3(0f, 0.04f, 0f),
            0.035f, metal, sides = 6)
        addBox(faces, handRight - forward * 0.12f, Vec3(0.12f, 0.16f, 0.28f), metal, right, up, forward)
    }

    private fun drawTeamMarker(canvas: Canvas, bot: Bot) {
        if (bot.dead) return
        project(bot.pos + Vec3(0f, bot.model.height * 1.22f, 0f))?.let { point ->
            paint.style = Paint.Style.FILL
            paint.color = if (bot.team == 0) Color.rgb(80, 160, 255) else Color.rgb(255, 90, 70)
            canvas.drawCircle(point.x, point.y, (0.035f * point.scale).coerceIn(2f, 8f), paint)
        }
    }

    private fun drawBotHealth(canvas: Canvas, bot: Bot) {
        if (bot.dead || bot.health >= bot.maxHealth) return
        project(bot.pos + Vec3(0f, bot.model.height * 1.18f, 0f))?.let { point ->
            val barWidth = (0.65f * point.scale).coerceIn(12f, 100f)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(180, 0, 0, 0)
            canvas.drawRect(point.x - barWidth / 2f, point.y - 4f,
                point.x + barWidth / 2f, point.y + 4f, paint)
            paint.color = if (bot.health / bot.maxHealth > 0.35f) Color.rgb(156, 255, 87) else Color.rgb(255, 90, 70)
            canvas.drawRect(point.x - barWidth / 2f, point.y - 4f,
                point.x - barWidth / 2f + barWidth * (bot.health / bot.maxHealth), point.y + 4f, paint)
            if (bot.boss) {
                label(canvas, "КОМАНДИР", point.x, point.y - 10f, min(w, h) * 0.025f,
                    Color.rgb(255, 170, 90), Paint.Align.CENTER, true)
            }
        }
    }

    private fun shade(color: Int, factor: Float): Int {
        return Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        )
    }

    private fun drawTree(canvas: Canvas, tree: Tree) {
        val base = project(tree.pos) ?: return
        val trunkTop = project(tree.pos + Vec3(0f, tree.height * 0.68f, 0f)) ?: return
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = (0.24f * base.scale).coerceIn(2f, 42f)
        paint.color = Color.rgb(74, 57, 39)
        canvas.drawLine(base.x, base.y, trunkTop.x, trunkTop.y, paint)

        val center = project(tree.pos + Vec3(0f, tree.height * 0.76f, 0f)) ?: return
        val radius = (tree.radius * center.scale).coerceIn(4f, 320f)
        paint.style = Paint.Style.FILL
        if (tree.pine) {
            val top = project(tree.pos + Vec3(0f, tree.height, 0f)) ?: return
            val path = Path()
            path.moveTo(top.x, top.y)
            path.lineTo(center.x - radius, center.y + radius * 0.85f)
            path.lineTo(center.x + radius, center.y + radius * 0.85f)
            path.close()
            paint.color = tree.tint
            canvas.drawPath(path, paint)
            paint.color = shade(tree.tint, 0.72f)
            canvas.drawCircle(center.x + radius * 0.25f, center.y + radius * 0.25f, radius * 0.55f, paint)
        } else {
            paint.color = tree.tint
            canvas.drawCircle(center.x, center.y, radius, paint)
            paint.color = shade(tree.tint, 1.18f)
            canvas.drawCircle(center.x - radius * 0.28f, center.y - radius * 0.25f, radius * 0.62f, paint)
            paint.color = shade(tree.tint, 0.72f)
            canvas.drawCircle(center.x + radius * 0.35f, center.y + radius * 0.20f, radius * 0.52f, paint)
        }
    }

    private fun drawBot(canvas: Canvas, bot: Bot) {
        if (bot.dead) {
            val point = project(bot.pos + Vec3(0f, 0.12f, 0f)) ?: return
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(150, 25, 30, 25)
            canvas.drawCircle(point.x, point.y, (0.65f * point.scale).coerceIn(3f, 90f), paint)
            return
        }
        val center = project(bot.pos + Vec3(0f, bot.model.height * 0.55f, 0f)) ?: return
        val scale = center.scale
        val forward = Vec3(sin(bot.yaw), 0f, cos(bot.yaw))
        val right = Vec3(cos(bot.yaw), 0f, -sin(bot.yaw))
        val width = bot.model.width
        val height = bot.model.height
        val swing = if (bot.moving) sin(bot.walkPhase) * 0.32f else 0f
        val hip = bot.pos + Vec3(0f, height * 0.48f, 0f)
        val shoulder = bot.pos + Vec3(0f, height * 0.82f, 0f)
        val head = bot.pos + Vec3(0f, height * 0.94f, 0f)
        val hipLeft = hip + right * (width * 0.18f)
        val hipRight = hip - right * (width * 0.18f)
        val footLeft = bot.pos + right * (width * 0.18f) + forward * swing + Vec3(0f, 0.05f, 0f)
        val footRight = bot.pos - right * (width * 0.18f) - forward * swing + Vec3(0f, 0.05f, 0f)
        val kneeLeft = (hipLeft + footLeft) * 0.5f + Vec3(0f, 0.06f, 0f)
        val kneeRight = (hipRight + footRight) * 0.5f + Vec3(0f, 0.06f, 0f)
        val limbWidth = (0.16f * scale).coerceIn(2f, 48f)
        val dark = shade(bot.color, 0.55f)
        drawWorldLine(canvas, hipLeft, kneeLeft, dark, limbWidth)
        drawWorldLine(canvas, kneeLeft, footLeft, dark, limbWidth)
        drawWorldLine(canvas, hipRight, kneeRight, dark, limbWidth)
        drawWorldLine(canvas, kneeRight, footRight, dark, limbWidth)
        drawWorldLine(canvas, hip, shoulder, bot.color, (width * scale).coerceIn(4f, 90f))
        if (bot.model == BotModel.HEAVY) {
            drawWorldLine(canvas, hip + Vec3(0f, 0.10f, 0f), shoulder, shade(bot.color, 0.65f),
                (width * 0.72f * scale).coerceIn(3f, 70f))
        }

        val shoulderLeft = shoulder + right * (width * 0.55f)
        val shoulderRight = shoulder - right * (width * 0.55f)
        val handLeft = shoulderLeft + forward * (0.25f - swing * 0.5f) + Vec3(0f, -height * 0.28f, 0f)
        val handRight = shoulderRight + forward * (0.25f + swing * 0.5f) + Vec3(0f, -height * 0.28f, 0f)
        drawWorldLine(canvas, shoulderLeft, handLeft, bot.color, limbWidth)
        drawWorldLine(canvas, shoulderRight, handRight, bot.color, limbWidth)
        val skin = bot.skin
        project(handLeft)?.let { point ->
            paint.style = Paint.Style.FILL
            paint.color = skin
            canvas.drawCircle(point.x, point.y, (0.075f * point.scale).coerceIn(1f, 24f), paint)
        }
        project(handRight)?.let { point ->
            paint.style = Paint.Style.FILL
            paint.color = skin
            canvas.drawCircle(point.x, point.y, (0.075f * point.scale).coerceIn(1f, 24f), paint)
        }
        drawWorldLine(canvas, handRight, handRight + forward * 0.72f + Vec3(0f, 0.04f, 0f),
            Color.rgb(28, 31, 29), (0.08f * scale).coerceIn(1f, 24f))

        project(head)?.let { point ->
            paint.style = Paint.Style.FILL
            paint.color = skin
            canvas.drawCircle(point.x, point.y, (0.15f * point.scale).coerceIn(2f, 45f), paint)
            paint.color = dark
            if (bot.model == BotModel.SCOUT) {
                canvas.drawRect(point.x - point.scale * 0.17f, point.y - point.scale * 0.17f,
                    point.x + point.scale * 0.17f, point.y - point.scale * 0.06f, paint)
            } else {
                canvas.drawCircle(point.x, point.y - point.scale * 0.05f, point.scale * 0.16f, paint)
            }
        }
        if (bot.health < 100f) {
            project(head + Vec3(0f, 0.32f, 0f))?.let { point ->
                val barWidth = (0.65f * point.scale).coerceIn(12f, 100f)
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(180, 0, 0, 0)
                canvas.drawRect(point.x - barWidth / 2f, point.y - 4f,
                    point.x + barWidth / 2f, point.y + 4f, paint)
                paint.color = if (bot.health > 35f) Color.rgb(156, 255, 87) else Color.rgb(255, 90, 70)
                canvas.drawRect(point.x - barWidth / 2f, point.y - 4f,
                    point.x - barWidth / 2f + barWidth * (bot.health / 100f), point.y + 4f, paint)
            }
        }
    }

    private fun createWeaponRig(): WeaponRig {
        val forward = Vec3(
            sin(yaw) * cos(pitch),
            sin(pitch),
            cos(yaw) * cos(pitch)
        ).normalized()
        val right = Vec3(cos(yaw), 0f, -sin(yaw))
        val up = forward.cross(right).normalized()
        val camera = playerPos + Vec3(0f, 1.55f, 0f)
        val reloadProgress = if (reloadTimer > 0f) 1f - reloadTimer / currentWeapon().reloadTime else 0f
        val reloadArc = if (reloadTimer > 0f) sin(reloadProgress * PI_F) else 0f
        val switchArc = if (weaponSwitchTimer > 0f) {
            sin((1f - weaponSwitchTimer / 0.35f) * PI_F)
        } else {
            0f
        }
        var gunForward = (forward - right * 0.12f + up * 0.10f).normalized()
        var gunRight = up.cross(gunForward).normalized()
        var gunUp = gunForward.cross(gunRight).normalized()
        val rotation = reloadArc * 0.55f + switchArc * 0.45f
        if (rotation > 0f) {
            gunForward = (gunForward * cos(rotation) - gunUp * sin(rotation)).normalized()
            gunRight = up.cross(gunForward).normalized()
            gunUp = gunForward.cross(gunRight).normalized()
        }
        val center = camera +
            right * (0.22f - aimAmount * 0.025f + sin(walkPhase) * 0.014f * moveAmount) +
            up * (-0.12f + aimAmount * 0.01f + abs(cos(walkPhase)) * 0.010f * moveAmount +
                sin(clock * 2f) * 0.002f - reloadArc * 0.12f - switchArc * 0.16f) +
            forward * (0.80f - recoil * 0.06f)
        return WeaponRig(forward, right, up, camera, gunForward, gunRight, gunUp, center, reloadArc)
    }

    private fun addWeaponArms(
        faces: MutableList<Face3D>,
        rig: WeaponRig,
        rightHand: Vec3,
        leftHand: Vec3,
        sleeve: Int
    ) {
        val rightShoulder = rig.camera + rig.right * 0.32f - rig.up * 0.42f + rig.forward * 0.20f
        val rightElbow = rig.camera + rig.right * 0.38f - rig.up * 0.28f + rig.forward * 0.42f
        val leftShoulder = rig.camera - rig.right * 0.22f - rig.up * 0.42f + rig.forward * 0.20f
        val leftElbow = rig.camera - rig.right * 0.02f - rig.up * 0.30f + rig.forward * 0.48f
        addCylinder(faces, rightShoulder, rightElbow, 0.06f, shade(sleeve, 0.72f), sides = 6)
        addCylinder(faces, rightElbow, rightHand, 0.05f, sleeve, sides = 6)
        addCylinder(faces, leftShoulder, leftElbow, 0.055f, shade(sleeve, 0.72f), sides = 6)
        addCylinder(faces, leftElbow, leftHand, 0.045f, sleeve, sides = 6)
    }

    private fun addWeaponHands(
        faces: MutableList<Face3D>,
        rig: WeaponRig,
        rightHand: Vec3,
        leftHand: Vec3,
        skin: Int
    ) {
        addEllipsoid(faces, leftHand, Vec3(0.05f, 0.065f, 0.05f),
            skin, rig.gunRight, rig.gunUp, rig.gunForward, segments = 6, rings = 3)
        addEllipsoid(faces, rightHand, Vec3(0.05f, 0.065f, 0.05f),
            skin, rig.gunRight, rig.gunUp, rig.gunForward, segments = 6, rings = 3)
        for (index in 0..2) {
            val fingerOffset = rig.gunForward * (0.02f + index * 0.022f) - rig.gunUp * 0.02f
            val leftFinger = leftHand + fingerOffset
            val rightFinger = rightHand + fingerOffset + rig.gunRight * 0.02f
            addCylinder(faces, leftFinger, leftFinger + rig.gunForward * 0.045f,
                0.012f, shade(skin, 0.85f), sides = 5)
            addCylinder(faces, rightFinger, rightFinger + rig.gunForward * 0.045f,
                0.012f, shade(skin, 0.85f), sides = 5)
            addEllipsoid(faces, leftFinger, Vec3(0.016f, 0.016f, 0.016f),
                shade(skin, 0.90f), rig.gunRight, rig.gunUp, rig.gunForward, segments = 4, rings = 2)
            addEllipsoid(faces, rightFinger, Vec3(0.016f, 0.016f, 0.016f),
                shade(skin, 0.90f), rig.gunRight, rig.gunUp, rig.gunForward, segments = 4, rings = 2)
        }
        addEllipsoid(faces, rightHand + rig.gunRight * 0.045f + rig.gunUp * 0.02f,
            Vec3(0.025f, 0.035f, 0.025f), skin, rig.gunRight, rig.gunUp, rig.gunForward,
            segments = 6, rings = 3)
        addEllipsoid(faces, leftHand - rig.gunRight * 0.045f + rig.gunUp * 0.02f,
            Vec3(0.025f, 0.035f, 0.025f), skin, rig.gunRight, rig.gunUp, rig.gunForward,
            segments = 6, rings = 3)
    }

    private fun drawWeapon3D(canvas: Canvas) {
        when (currentWeapon().model) {
            WeaponModel.RIFLE -> drawRifle3D(canvas)
            WeaponModel.SHOTGUN -> drawShotgun3D(canvas)
            WeaponModel.PISTOL -> drawPistol3D(canvas)
        }
    }

    private fun drawShotgun3D(canvas: Canvas) {
        val rig = createWeaponRig()
        val faces = ArrayList<Face3D>()
        val sleeve = CHARACTER_COLORS[selectedColor]
        val skin = SKIN_TONES[0]
        val metal = Color.rgb(48, 53, 50)
        val dark = Color.rgb(28, 31, 29)
        val handguard = rig.center + rig.gunForward * 0.28f - rig.gunUp * 0.01f
        val grip = rig.center - rig.gunUp * 0.13f + rig.gunForward * 0.08f
        val rightHand = grip + rig.gunRight * 0.025f - rig.gunUp * 0.015f
        val leftHand = handguard - rig.gunRight * 0.025f - rig.gunUp * 0.02f
        addWeaponArms(faces, rig, rightHand, leftHand, sleeve)
        addBox(faces, rig.center - rig.gunForward * 0.28f, Vec3(0.11f, 0.13f, 0.30f),
            dark, rig.gunRight, rig.gunUp, rig.gunForward)
        addBox(faces, rig.center, Vec3(0.12f, 0.14f, 0.38f), metal, rig.gunRight, rig.gunUp, rig.gunForward)
        addBox(faces, handguard, Vec3(0.11f, 0.11f, 0.28f),
            Color.rgb(70, 55, 40), rig.gunRight, rig.gunUp, rig.gunForward)
        addCylinder(faces, rig.center + rig.gunForward * 0.42f, rig.center + rig.gunForward * 0.82f,
            0.028f, Color.rgb(70, 75, 71), sides = 8)
        addCylinder(faces, rig.center - rig.gunUp * 0.055f + rig.gunForward * 0.42f,
            rig.center - rig.gunUp * 0.055f + rig.gunForward * 0.76f, 0.022f, dark, sides = 6)
        addBox(faces, rig.center + rig.gunUp * 0.09f + rig.gunForward * 0.70f,
            Vec3(0.025f, 0.025f, 0.025f), Color.rgb(180, 180, 160), rig.gunRight, rig.gunUp, rig.gunForward)
        addBox(faces, grip, Vec3(0.07f, 0.16f, 0.09f), dark, rig.gunRight, rig.gunUp, rig.gunForward)
        addWeaponHands(faces, rig, rightHand, leftHand, skin)
        if (muzzleFlash > 0f) {
            addBox(faces, rig.center + rig.gunForward * 0.86f, Vec3(0.12f, 0.12f, 0.12f),
                Color.rgb(255, 220, 110), rig.gunRight, rig.gunUp, rig.gunForward, emissive = true)
        }
        drawFaces(canvas, faces)
    }

    private fun drawPistol3D(canvas: Canvas) {
        val rig = createWeaponRig()
        val faces = ArrayList<Face3D>()
        val sleeve = CHARACTER_COLORS[selectedColor]
        val skin = SKIN_TONES[0]
        val metal = Color.rgb(48, 53, 50)
        val dark = Color.rgb(28, 31, 29)
        val center = rig.center + rig.gunForward * 0.04f + rig.gunUp * 0.03f
        val grip = center - rig.gunUp * 0.12f - rig.gunForward * 0.02f
        val rightHand = grip + rig.gunRight * 0.025f - rig.gunUp * 0.015f
        val leftHand = center - rig.gunRight * 0.04f - rig.gunUp * 0.02f + rig.gunForward * 0.10f
        addWeaponArms(faces, rig, rightHand, leftHand, sleeve)
        addBox(faces, center, Vec3(0.07f, 0.08f, 0.28f), metal, rig.gunRight, rig.gunUp, rig.gunForward)
        addCylinder(faces, center + rig.gunForward * 0.12f, center + rig.gunForward * 0.23f,
            0.018f, Color.rgb(70, 75, 71), sides = 8)
        addBox(faces, grip, Vec3(0.065f, 0.16f, 0.09f), dark, rig.gunRight, rig.gunUp, rig.gunForward)
        addBeam(faces, center - rig.gunUp * 0.07f + rig.gunForward * 0.02f,
            center - rig.gunUp * 0.12f + rig.gunForward * 0.02f, 0.015f, dark)
        addBeam(faces, center - rig.gunUp * 0.12f + rig.gunForward * 0.02f,
            center - rig.gunUp * 0.12f + rig.gunForward * 0.10f, 0.015f, dark)
        addBox(faces, center + rig.gunUp * 0.06f - rig.gunForward * 0.10f,
            Vec3(0.04f, 0.025f, 0.025f), dark, rig.gunRight, rig.gunUp, rig.gunForward)
        addWeaponHands(faces, rig, rightHand, leftHand, skin)
        if (muzzleFlash > 0f) {
            addBox(faces, center + rig.gunForward * 0.25f, Vec3(0.07f, 0.07f, 0.07f),
                Color.rgb(255, 220, 110), rig.gunRight, rig.gunUp, rig.gunForward, emissive = true)
        }
        drawFaces(canvas, faces)
    }

    private fun drawRifle3D(canvas: Canvas) {
        val forward = Vec3(
            sin(yaw) * cos(pitch),
            sin(pitch),
            cos(yaw) * cos(pitch)
        ).normalized()
        val right = Vec3(cos(yaw), 0f, -sin(yaw))
        val up = forward.cross(right).normalized()
        val camera = playerPos + Vec3(0f, 1.55f, 0f)
        val reloadProgress = if (reloadTimer > 0f) 1f - reloadTimer / currentWeapon().reloadTime else 0f
        val reloadArc = if (reloadTimer > 0f) sin(reloadProgress * PI_F) else 0f
        val switchArc = if (weaponSwitchTimer > 0f) sin((1f - weaponSwitchTimer / 0.35f) * PI_F) else 0f
        val bobRight = sin(walkPhase) * 0.014f * moveAmount
        val bobUp = abs(cos(walkPhase)) * 0.010f * moveAmount + sin(clock * 2f) * 0.002f
        var gunForward = (forward - right * 0.12f + up * 0.10f).normalized()
        var gunRight = up.cross(gunForward).normalized()
        var gunUp = gunForward.cross(gunRight).normalized()
        if (reloadArc > 0f || switchArc > 0f) {
            val rotation = reloadArc * 0.55f + switchArc * 0.45f
            gunForward = (gunForward * cos(rotation) - gunUp * sin(rotation)).normalized()
            gunRight = up.cross(gunForward).normalized()
            gunUp = gunForward.cross(gunRight).normalized()
        }
        val center = camera +
            right * (0.22f - aimAmount * 0.025f + bobRight + reloadArc * 0.03f) +
            up * (-0.12f + aimAmount * 0.01f + bobUp - reloadArc * 0.12f - switchArc * 0.16f) +
            forward * (0.80f - recoil * 0.06f)
        val faces = ArrayList<Face3D>()
        val sleeve = CHARACTER_COLORS[selectedColor]
        val skin = SKIN_TONES[0]
        val metal = Color.rgb(48, 53, 50)
        val dark = Color.rgb(28, 31, 29)
        val wood = Color.rgb(115, 75, 42)
        val handguardCenter = center + gunForward * 0.34f - gunUp * 0.01f
        val gripCenter = center - gunUp * 0.13f + gunForward * 0.10f
        val rightHand = gripCenter + gunRight * 0.025f - gunUp * 0.015f
        val leftHand = handguardCenter - gunRight * 0.025f - gunUp * 0.02f
        val rightShoulder = camera + right * 0.32f - up * 0.42f + forward * 0.20f
        val rightElbow = camera + right * 0.38f - up * 0.28f + forward * 0.42f
        val leftShoulder = camera - right * 0.22f - up * 0.42f + forward * 0.20f
        val leftElbow = camera - right * 0.02f - up * 0.30f + forward * 0.48f
        addCylinder(faces, rightShoulder, rightElbow, 0.06f, shade(sleeve, 0.72f), sides = 6)
        addCylinder(faces, rightElbow, rightHand, 0.05f, sleeve, sides = 6)
        addCylinder(faces, leftShoulder, leftElbow, 0.055f, shade(sleeve, 0.72f), sides = 6)
        addCylinder(faces, leftElbow, leftHand, 0.045f, sleeve, sides = 6)
        addBox(faces, center - gunForward * 0.30f, Vec3(0.10f, 0.12f, 0.32f),
            wood, gunRight, gunUp, gunForward)
        addBox(faces, center - gunForward * 0.30f + gunUp * 0.065f,
            Vec3(0.02f, 0.008f, 0.28f), shade(wood, 0.65f), gunRight, gunUp, gunForward)
        addBox(faces, center - gunForward * 0.47f, Vec3(0.11f, 0.14f, 0.04f),
            dark, gunRight, gunUp, gunForward)
        addBox(faces, center, Vec3(0.10f, 0.12f, 0.42f), metal, gunRight, gunUp, gunForward)
        for (side in floatArrayOf(-1f, 1f)) {
            addBox(faces, center + gunRight * (side * 0.055f), Vec3(0.02f, 0.09f, 0.32f),
                shade(metal, 0.72f), gunRight, gunUp, gunForward)
        }
        addBox(faces, handguardCenter, Vec3(0.09f, 0.10f, 0.32f),
            wood, gunRight, gunUp, gunForward)
        addBox(faces, handguardCenter + gunUp * 0.055f, Vec3(0.02f, 0.008f, 0.28f),
            shade(wood, 0.65f), gunRight, gunUp, gunForward)
        addCylinder(faces, center + gunForward * 0.50f, center + gunForward * 0.82f,
            0.022f, Color.rgb(70, 75, 71), sides = 8)
        addCylinder(faces, center + gunForward * 0.80f, center + gunForward * 0.90f,
            0.035f, dark, sides = 8)
        addCylinder(faces, center + gunUp * 0.045f + gunForward * 0.52f,
            center + gunUp * 0.045f + gunForward * 0.78f, 0.012f, metal, sides = 6)
        addBox(faces, center - gunUp * 0.14f - gunForward * 0.03f,
            Vec3(0.08f, 0.16f, 0.11f), dark, gunRight, gunUp, gunForward)
        addBox(faces, center - gunUp * 0.25f - gunForward * 0.08f,
            Vec3(0.075f, 0.13f, 0.10f), dark, gunRight, gunUp, gunForward)
        addBox(faces, center - gunUp * 0.34f - gunForward * 0.14f,
            Vec3(0.07f, 0.10f, 0.09f), dark, gunRight, gunUp, gunForward)
        addBox(faces, gripCenter, Vec3(0.07f, 0.16f, 0.09f), dark, gunRight, gunUp, gunForward)
        addBeam(faces, center - gunUp * 0.08f + gunForward * 0.02f,
            center - gunUp * 0.14f + gunForward * 0.02f, 0.018f, dark)
        addBeam(faces, center - gunUp * 0.14f + gunForward * 0.02f,
            center - gunUp * 0.14f + gunForward * 0.14f, 0.018f, dark)
        addBeam(faces, center - gunUp * 0.14f + gunForward * 0.14f,
            center - gunUp * 0.08f + gunForward * 0.14f, 0.018f, dark)
        addCylinder(faces, center - gunForward * 0.15f + gunUp * 0.07f,
            center + gunForward * 0.15f + gunUp * 0.07f, 0.04f, metal, sides = 8)
        addBox(faces, center + gunUp * 0.08f + gunForward * 0.05f,
            Vec3(0.05f, 0.04f, 0.08f), dark, gunRight, gunUp, gunForward)
        addBox(faces, center + gunUp * 0.08f + gunForward * 0.62f,
            Vec3(0.04f, 0.06f, 0.04f), dark, gunRight, gunUp, gunForward)
        addBox(faces, center + gunUp * 0.11f + gunForward * 0.62f,
            Vec3(0.015f, 0.035f, 0.015f), Color.rgb(120, 120, 110), gunRight, gunUp, gunForward)
        addBox(faces, center + gunRight * 0.065f - gunUp * 0.02f + gunForward * 0.05f,
            Vec3(0.02f, 0.04f, 0.12f), dark, gunRight, gunUp, gunForward)
        addBeam(faces, center - gunForward * 0.25f - gunUp * 0.08f,
            center + gunForward * 0.30f - gunUp * 0.08f, 0.015f, Color.rgb(40, 45, 40))
        addEllipsoid(faces, leftHand, Vec3(0.05f, 0.065f, 0.05f),
            skin, gunRight, gunUp, gunForward, segments = 6, rings = 3)
        addEllipsoid(faces, rightHand, Vec3(0.05f, 0.065f, 0.05f),
            skin, gunRight, gunUp, gunForward, segments = 6, rings = 3)
        for (index in 0..2) {
            val fingerOffset = gunForward * (0.02f + index * 0.022f) - gunUp * 0.02f
            addBox(faces, leftHand + fingerOffset, Vec3(0.022f, 0.022f, 0.05f),
                shade(skin, 0.85f), gunRight, gunUp, gunForward)
            addBox(faces, rightHand + fingerOffset + gunRight * 0.02f,
                Vec3(0.022f, 0.022f, 0.05f), shade(skin, 0.85f), gunRight, gunUp, gunForward)
        }
        if (muzzleFlash > 0f) {
            addBox(faces, center + gunForward * 0.94f, Vec3(0.10f, 0.10f, 0.10f),
                Color.rgb(255, 220, 110), gunRight, gunUp, gunForward, emissive = true)
        }
        drawFaces(canvas, faces)
    }

    private fun drawWeapon(canvas: Canvas) {
        val s = min(w, h) / 500f
        val bobX = sin(walkPhase) * 8f * moveAmount * s
        val bobY = abs(cos(walkPhase)) * 6f * moveAmount * s + sin(clock * 2f) * 1.5f * s
        val reloadProgress = if (reloadTimer > 0f) 1f - reloadTimer / currentWeapon().reloadTime else 0f
        val reloadArc = if (reloadTimer > 0f) sin(reloadProgress * PI_F) else 0f
        canvas.save()
        canvas.translate(w * 0.61f + bobX + recoil * 8f * s,
            h * 0.80f + bobY + recoil * 10f * s + reloadArc * 75f * s)
        canvas.rotate(18f + recoil * 5f + reloadArc * 32f)
        canvas.scale(s, s)

        val sleeve = CHARACTER_COLORS[selectedColor]
        val skin = Color.rgb(201, 142, 104)
        val armWidth = 25f + selectedModel.width * 12f
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = armWidth
        paint.color = shade(sleeve, 0.72f)
        canvas.drawLine(190f, 170f, -105f, 18f, paint)
        canvas.drawLine(190f, 170f, 58f, 48f, paint)
        paint.color = sleeve
        paint.strokeWidth = armWidth * 0.72f
        canvas.drawLine(160f, 145f, -105f, 18f, paint)
        canvas.drawLine(160f, 145f, 58f, 48f, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(40, 45, 42)
        val stock = Path()
        stock.moveTo(72f, -18f)
        stock.lineTo(158f, -8f)
        stock.lineTo(170f, 34f)
        stock.lineTo(88f, 30f)
        stock.close()
        canvas.drawPath(stock, paint)
        paint.shader = LinearGradient(-42f, -27f, 92f, 28f,
            intArrayOf(Color.rgb(82, 88, 82), Color.rgb(28, 32, 30)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(-42f, -27f, 92f, 28f, 6f, 6f, paint)
        paint.shader = null
        paint.color = Color.rgb(70, 75, 71)
        canvas.drawRect(-224f, -10f, -38f, 6f, paint)
        paint.color = Color.rgb(125, 130, 122)
        canvas.drawRect(-224f, -10f, -38f, -7f, paint)
        paint.shader = LinearGradient(-154f, -22f, -42f, 22f,
            intArrayOf(Color.rgb(82, 91, 83), Color.rgb(35, 40, 36)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(-154f, -22f, -42f, 22f, 5f, 5f, paint)
        paint.shader = null
        paint.color = Color.rgb(31, 35, 32)
        canvas.drawRect(-142f, -17f, -54f, -11f, paint)
        canvas.drawRect(-142f, 11f, -54f, 17f, paint)
        canvas.drawRoundRect(-88f, -43f, -48f, -22f, 3f, 3f, paint)
        canvas.drawRect(-76f, -52f, -60f, -40f, paint)

        val magazineDrop = reloadArc * 45f
        paint.color = Color.rgb(35, 39, 36)
        val magazine = Path()
        magazine.moveTo(-12f, 20f + magazineDrop)
        magazine.lineTo(32f, 20f + magazineDrop)
        magazine.lineTo(24f, 84f + magazineDrop)
        magazine.lineTo(-16f, 74f + magazineDrop)
        magazine.close()
        canvas.drawPath(magazine, paint)
        val grip = Path()
        grip.moveTo(44f, 20f)
        grip.lineTo(76f, 20f)
        grip.lineTo(66f, 78f)
        grip.lineTo(40f, 70f)
        grip.close()
        canvas.drawPath(grip, paint)

        paint.style = Paint.Style.FILL
        paint.color = skin
        canvas.drawRoundRect(-126f, -4f, -70f, 30f, 12f, 12f, paint)
        canvas.drawRoundRect(36f, 30f, 82f, 66f, 12f, 12f, paint)
        paint.color = shade(skin, 0.82f)
        for (i in 0..3) {
            canvas.drawRoundRect(-119f + i * 13f, 2f, -111f + i * 13f, 25f, 4f, 4f, paint)
            canvas.drawRoundRect(43f + i * 10f, 36f, 50f + i * 10f, 59f, 4f, 4f, paint)
        }

        if (muzzleFlash > 0f) {
            paint.color = Color.argb(230, 255, 220, 110)
            val flash = Path()
            flash.moveTo(-224f, -5f)
            flash.lineTo(-260f, -28f)
            flash.lineTo(-250f, -5f)
            flash.lineTo(-275f, 8f)
            flash.lineTo(-245f, 12f)
            flash.lineTo(-260f, 35f)
            flash.close()
            canvas.drawPath(flash, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(-235f, -5f, 10f, paint)
        }
        canvas.restore()
    }

    private fun drawCameraGlitch(canvas: Canvas) {
        if (glitchStrength <= 0f) return
        val bands = 4 + (glitchStrength * 6f).toInt()
        repeat(bands) {
            val y = random.nextFloat() * h
            val height = randomFloat(1f, 4f) * glitchStrength
            val x = randomFloat(-w * 0.05f, w * 0.05f)
            paint.shader = null
            paint.style = Paint.Style.FILL
            val alpha = (60f * glitchStrength).toInt()
            paint.color = if (random.nextBoolean()) {
                Color.argb(alpha, 255, 255, 255)
            } else {
                Color.argb(alpha, 0, 0, 0)
            }
            canvas.drawRect(x, y, x + w * 0.7f, y + height, paint)
        }
        paint.color = Color.argb((40f * glitchStrength).toInt(), 255, 60, 60)
        canvas.drawRect(0f, h * 0.48f, w, h * 0.48f + 2f, paint)
    }

    private fun drawLensArtifacts(canvas: Canvas) {
        val s = min(w, h)
        val spots = arrayOf(
            floatArrayOf(w * 0.12f, h * 0.18f, s * 0.08f),
            floatArrayOf(w * 0.88f, h * 0.75f, s * 0.10f),
            floatArrayOf(w * 0.72f, h * 0.12f, s * 0.04f)
        )
        for (spot in spots) {
            paint.shader = RadialGradient(spot[0], spot[1], spot[2],
                intArrayOf(Color.argb(12, 20, 25, 20), Color.TRANSPARENT),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(spot[0], spot[1], spot[2], paint)
        }
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.argb(18, 255, 60, 60)
        canvas.drawRect(1f, 1f, w - 1f, h - 1f, paint)
        paint.color = Color.argb(14, 60, 180, 255)
        canvas.drawRect(3f, 3f, w - 3f, h - 3f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawOldCameraEffect(canvas: Canvas) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(22, 90, 70, 40)
        canvas.drawRect(0f, 0f, w, h, paint)
        repeat(3) {
            val x = random.nextFloat() * w
            paint.color = Color.argb(20, 220, 220, 200)
            canvas.drawRect(x, 0f, x + 1f, h, paint)
        }
        repeat(8) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            paint.color = Color.argb(28, 25, 22, 18)
            canvas.drawCircle(x, y, randomFloat(1f, 3f), paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = Color.argb(100, 0, 0, 0)
        canvas.drawRoundRect(RectF(3f, 3f, w - 3f, h - 3f), 18f, 18f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun teamLines(team: Int): List<String> {
        val members = bots.filter { it.team == team }
        val alive = members.filter { !it.dead }.map { it.name }
        val label = if (team == 0) "СВОИ" else "ВРАГИ"
        val split = (alive.size + 1) / 2
        val first = alive.take(split).joinToString(", ")
        val second = alive.drop(split).joinToString(", ")
        val header = "$label ${alive.size}/${members.size}" + if (first.isNotEmpty()) ": $first" else ""
        return if (second.isEmpty()) listOf(header) else listOf(header, second)
    }

    private fun drawBodycam(canvas: Canvas) {
        val s = min(w, h)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(12, 45, 65, 50)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.argb(18, 0, 0, 0)
        for (y in 0 until h.toInt() step 4) canvas.drawLine(0f, y.toFloat(), w, y.toFloat(), paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(20, 255, 255, 255)
        repeat(55) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            canvas.drawRect(x, y, x + 1.5f, y + 1.5f, paint)
        }
        drawCameraGlitch(canvas)
        paint.shader = RadialGradient(w / 2f, h / 2f, max(w, h) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(125, 0, 0, 0)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(w / 2f, h / 2f, s * 0.48f,
            intArrayOf(Color.TRANSPARENT, Color.argb(35, 0, 0, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        drawLensArtifacts(canvas)
        drawOldCameraEffect(canvas)

        val blink = (clock * 2f) % 1f < 0.55f
        if (blink) {
            paint.color = Color.rgb(255, 70, 60)
            canvas.drawCircle(s * 0.045f, s * 0.065f, s * 0.012f, paint)
        }
        val totalSeconds = elapsed.toInt()
        val minutes = (totalSeconds / 60).toString().padStart(2, '0')
        val seconds = (totalSeconds % 60).toString().padStart(2, '0')
        label(canvas, "REC  $minutes:$seconds", s * 0.07f, s * 0.075f, s * 0.038f,
            Color.WHITE, bold = true)
        val battery = (87 - elapsed.toInt() / 60).coerceIn(20, 87)
        label(canvas, "BAT $battery%  LTE", w - s * 0.04f, s * 0.065f, s * 0.032f,
            Color.WHITE, Paint.Align.RIGHT)
        label(canvas, "CAM 02", s * 0.07f, s * 0.12f, s * 0.026f,
            Color.rgb(210, 220, 210))
        label(canvas, "AUDIO ON", w - s * 0.04f, s * 0.115f, s * 0.026f,
            Color.rgb(210, 220, 210), Paint.Align.RIGHT)
        label(canvas, "GPS 55.75N 37.62E  LOW LIGHT", w / 2f, h - s * 0.055f, s * 0.022f,
            Color.rgb(210, 220, 210), Paint.Align.CENTER)
        label(canvas, cameraTimeFormat.format(Date()), w / 2f, h - s * 0.025f, s * 0.022f,
            Color.WHITE, Paint.Align.CENTER)
        label(canvas, "SCORE $score", w / 2f, s * 0.065f, s * 0.035f,
            Color.rgb(156, 255, 87), Paint.Align.CENTER, true)
        val objective = when (missionStage) {
            MissionStage.HUNT -> "КОМАНДНЫЙ БОЙ: ликвидируй врагов ($missionKills/5)"
            MissionStage.BOSS -> "ЦЕЛЬ: нейтрализуй командира"
            MissionStage.EXTRACTION -> "ЦЕЛЬ: достигни эвакуации"
        }
        label(canvas, objective, w / 2f, s * 0.20f, s * 0.027f,
            Color.rgb(220, 230, 215), Paint.Align.CENTER)
        teamLines(0).forEachIndexed { index, line ->
            label(canvas, line, s * 0.04f, s * (0.14f + index * 0.03f), s * 0.022f,
                Color.rgb(120, 190, 255), bold = index == 0)
        }
        teamLines(1).forEachIndexed { index, line ->
            label(canvas, line, w - s * 0.04f, s * (0.14f + index * 0.03f), s * 0.022f,
                Color.rgb(255, 140, 110), Paint.Align.RIGHT, bold = index == 0)
        }
        if (missionStage == MissionStage.EXTRACTION && playerPos.z > 24f) {
            label(canvas, "E — ЭВАКУАЦИЯ   F — ОСТАТЬСЯ", w / 2f, h * 0.76f, s * 0.032f,
                Color.rgb(255, 220, 120), Paint.Align.CENTER, true)
        }

        val crossColor = if (hitMarker > 0f) Color.rgb(255, 220, 90) else Color.argb(210, 255, 255, 255)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = crossColor
        canvas.drawCircle(w / 2f, h / 2f, s * 0.018f, paint)
        canvas.drawLine(w / 2f - s * 0.035f, h / 2f, w / 2f - s * 0.012f, h / 2f, paint)
        canvas.drawLine(w / 2f + s * 0.012f, h / 2f, w / 2f + s * 0.035f, h / 2f, paint)
        canvas.drawLine(w / 2f, h / 2f - s * 0.035f, w / 2f, h / 2f - s * 0.012f, paint)
        canvas.drawLine(w / 2f, h / 2f + s * 0.012f, w / 2f, h / 2f + s * 0.035f, paint)

        val healthWidth = w * 0.19f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(150, 0, 0, 0)
        canvas.drawRect(s * 0.04f, h * 0.23f, s * 0.04f + healthWidth, h * 0.23f + s * 0.025f, paint)
        paint.color = if (health > 35f) Color.rgb(156, 255, 87) else Color.rgb(255, 90, 70)
        canvas.drawRect(s * 0.04f, h * 0.23f,
            s * 0.04f + healthWidth * (health / 100f), h * 0.23f + s * 0.025f, paint)
        label(canvas, "HEALTH ${health.toInt()}", s * 0.04f, h * 0.23f - s * 0.015f,
            s * 0.03f, Color.WHITE, bold = true)
        label(canvas, "$ammo / ${currentWeapon().magazine}", w - s * 0.04f, h * 0.43f, s * 0.055f,
            Color.WHITE, Paint.Align.RIGHT, true)
        label(canvas, currentWeapon().name, w - s * 0.04f, h * 0.48f, s * 0.027f,
            Color.rgb(190, 205, 194), Paint.Align.RIGHT)
        label(canvas, selectedModel.label, w - s * 0.04f, h * 0.52f, s * 0.024f,
            Color.rgb(150, 165, 153), Paint.Align.RIGHT)

        drawControlButton(canvas, forwardButton, "▲")
        drawControlButton(canvas, backButton, "▼")
        drawControlButton(canvas, leftButton, "◀")
        drawControlButton(canvas, rightButton, "▶")
        drawControlButton(canvas, weaponButton, currentWeapon().shortName)
        drawControlButton(canvas, fireButton, "FIRE", true)
        drawControlButton(canvas, doorButton, "E")
        if (missionStage == MissionStage.EXTRACTION) {
            drawControlButton(canvas, stayButton, "F", true)
        }
        drawControlButton(canvas, reloadButton, "R")
        drawControlButton(canvas, pauseButton, if (paused) "▶" else "II")
        if (nearbyDoor() != null) {
            label(canvas, "E — ДВЕРЬ", w / 2f, h * 0.82f, s * 0.032f,
                Color.rgb(255, 220, 120), Paint.Align.CENTER, true)
        }

        if (damageFlash > 0f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((damageFlash * 85f).toInt(), 255, 30, 25)
            canvas.drawRect(0f, 0f, w, h, paint)
        }
    }

    private fun drawControlButton(canvas: Canvas, rect: RectF, value: String, accent: Boolean = false) {
        val radius = rect.height() / 2f
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(70, 0, 0, 0)
        canvas.drawRoundRect(rect.left + 2f, rect.top + 3f, rect.right + 2f, rect.bottom + 3f, radius, radius, paint)
        val startColor = if (accent) Color.rgb(90, 140, 65) else Color.rgb(35, 45, 38)
        val endColor = if (accent) Color.rgb(35, 75, 40) else Color.rgb(12, 18, 15)
        paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(startColor, endColor), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        paint.color = Color.WHITE
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = if (accent) Color.rgb(156, 255, 87) else Color.argb(150, 210, 220, 205)
        canvas.drawRoundRect(rect, radius, radius, paint)
        label(canvas, value, rect.centerX(), rect.centerY() + min(w, h) * 0.014f,
            min(w, h) * 0.042f, Color.WHITE, Paint.Align.CENTER, true)
    }

    private fun drawPaused(canvas: Canvas) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(175, 0, 0, 0)
        canvas.drawRect(0f, 0f, w, h, paint)
        label(canvas, "PAUSED", w / 2f, h * 0.45f, min(w, h) * 0.10f,
            Color.WHITE, Paint.Align.CENTER, true)
        label(canvas, "Нажмите II для продолжения", w / 2f, h * 0.55f, min(w, h) * 0.04f,
            Color.rgb(190, 205, 194), Paint.Align.CENTER)
    }

    private fun drawEnding(canvas: Canvas) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(205, 0, 0, 0)
        canvas.drawRect(0f, 0f, w, h, paint)
        val s = min(w, h)
        val escaped = endingKind == EndingKind.ESCAPED
        val title = if (escaped) "ЭВАКУАЦИЯ ЗАВЕРШЕНА" else "АНГАР ЗАКРЫТ"
        val text = if (escaped) {
            "Ты вынес архив и покинул зону. Сигнал тревоги остался за спиной."
        } else {
            "Ты остался внутри и запер эвакуационный выход. Исход миссии изменён."
        }
        label(canvas, title, w / 2f, h * 0.24f, s * 0.075f,
            if (escaped) Color.rgb(156, 255, 87) else Color.rgb(255, 170, 90),
            Paint.Align.CENTER, true)
        label(canvas, text, w / 2f, h * 0.36f, s * 0.032f,
            Color.rgb(210, 220, 210), Paint.Align.CENTER)
        label(canvas, "SCORE $score   KILLS $missionKills   TIME ${elapsed.toInt()}s",
            w / 2f, h * 0.47f, s * 0.04f, Color.WHITE, Paint.Align.CENTER, true)
        drawButton(canvas, restartButton, "ЕЩЁ РАЗ", true)
        drawButton(canvas, menuButton, "МЕНЮ")
    }

    private fun drawGameOver(canvas: Canvas) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(190, 0, 0, 0)
        canvas.drawRect(0f, 0f, w, h, paint)
        val s = min(w, h)
        label(canvas, "СМЕНА ЗАВЕРШЕНА", w / 2f, h * 0.30f, s * 0.085f,
            Color.rgb(255, 110, 85), Paint.Align.CENTER, true)
        label(canvas, "SCORE $score", w / 2f, h * 0.45f, s * 0.06f,
            Color.WHITE, Paint.Align.CENTER, true)
        drawButton(canvas, restartButton, "ЕЩЁ РАЗ", true)
        drawButton(canvas, menuButton, "МЕНЮ")
    }
}
