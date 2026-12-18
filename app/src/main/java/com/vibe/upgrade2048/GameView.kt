package com.vibe.upgrade2048

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class GameView(context: Context) : View(context) {

    private enum class Screen { MENU, PLAY, SHOP, OVER }

    private val res = context.resources
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private var coins = prefs.getInt(KEY_COINS, 0)
    private var best = prefs.getInt(KEY_BEST, 0)
    private var undoLvl = prefs.getInt(KEY_UNDO, 0)
    private var bombLvl = prefs.getInt(KEY_BOMB, 0)
    private var startLvl = prefs.getInt(KEY_START, 0)
    private var coinLvl = prefs.getInt(KEY_COIN, 0)

    private var screen = Screen.MENU
    private val grid = Array(4) { IntArray(4) }
    private var score = 0
    private var undoLeft = 0
    private var bombLeft = 0
    private var bombArmed = false
    private var prevGrid: Array<IntArray>? = null
    private var prevScore = 0
    private var earned = 0
    private var newBest = false

    private val pops = Array(4) { FloatArray(4) }
    private var gainText = ""
    private var gainAlpha = 0f
    private var flashAlpha = 0f
    private var flashColor = COL_DANGER
    private var clock = 0f
    private var lastFrame = 0L

    private var w = 0f
    private var h = 0f
    private var boardSize = 0f
    private var boardLeft = 0f
    private var boardTop = 0f
    private var cell = 0f
    private var gap = 0f

    private val btnPlay = RectF()
    private val btnShop = RectF()
    private val btnAgain = RectF()
    private val btnMenu = RectF()
    private val btnBack = RectF()
    private val btnUndo = RectF()
    private val btnBomb = RectF()
    private val shopRows = Array(4) { RectF() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var downX = 0f
    private var downY = 0f
    private var tapConsumed = false

    private val frame = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val dt = min(0.05f, (now - lastFrame) / 1000f)
            lastFrame = now
            step(dt)
            invalidate()
            postOnAnimation(this)
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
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
        w = width.toFloat()
        h = height.toFloat()
        val margin = w * 0.05f
        boardSize = min(w - margin * 2f, h * 0.52f)
        gap = boardSize * 0.025f
        cell = (boardSize - gap * 5f) / 4f
        boardLeft = (w - boardSize) / 2f
        boardTop = h * 0.32f

        val bw = w * 0.44f
        val bh = h * 0.075f
        btnPlay.set(w / 2f - bw / 2f, h * 0.56f, w / 2f + bw / 2f, h * 0.56f + bh)
        btnShop.set(w / 2f - bw / 2f, h * 0.56f + bh * 1.5f, w / 2f + bw / 2f, h * 0.56f + bh * 2.5f)
        btnAgain.set(btnPlay)
        btnMenu.set(btnShop)
        btnBack.set(w * 0.05f, h * 0.03f, w * 0.30f, h * 0.03f + bh)

        val uy = boardTop - bh - gap * 2f
        val bwHalf = w * 0.27f
        btnUndo.set(w / 2f - bwHalf - gap, uy, w / 2f - gap, uy + bh)
        btnBomb.set(w / 2f + gap, uy, w / 2f + bwHalf + gap, uy + bh)

        val rowH = h * 0.11f
        val top = h * 0.20f
        for (i in 0..3) {
            val y = top + i * rowH * 1.25f
            shopRows[i].set(w * 0.05f, y, w * 0.95f, y + rowH)
        }
    }

    private fun step(dt: Float) {
        clock += dt
        for (r in 0..3) for (c in 0..3) {
            if (pops[r][c] > 0f) pops[r][c] = max(0f, pops[r][c] - dt * 3.5f)
        }
        if (gainAlpha > 0f) gainAlpha = max(0f, gainAlpha - dt * 1.2f)
        if (flashAlpha > 0f) flashAlpha = max(0f, flashAlpha - dt * 2f)
    }

    private fun startGame() {
        screen = Screen.PLAY
        for (r in 0..3) {
            grid[r].fill(0)
            pops[r].fill(0f)
        }
        score = 0
        undoLeft = undoLvl
        bombLeft = bombLvl
        bombArmed = false
        prevGrid = null
        gainAlpha = 0f
        newBest = false
        spawnTile()
        repeat(startLvl) { spawnTile(4) }
    }

    private fun spawnTile(value: Int = if (Random.nextInt(10) < 9) 2 else 4) {
        val empty = ArrayList<Pair<Int, Int>>()
        for (r in 0..3) for (c in 0..3) if (grid[r][c] == 0) empty.add(r to c)
        if (empty.isEmpty()) return
        val (r, c) = empty.random()
        grid[r][c] = value
        pops[r][c] = 1f
    }

    private fun collapse(line: IntArray): Pair<IntArray, Int> {
        val vals = line.filter { it != 0 }
        val out = IntArray(4)
        var gained = 0
        var i = 0
        var o = 0
        while (i < vals.size) {
            if (i + 1 < vals.size && vals[i] == vals[i + 1]) {
                out[o] = vals[i] * 2
                gained += out[o]
                i += 2
            } else {
                out[o] = vals[i]
                i++
            }
            o++
        }
        return out to gained
    }

    private fun move(dir: Int) {
        val horizontal = dir == 0 || dir == 2
        val forward = dir == 0 || dir == 1
        val before = Array(4) { grid[it].clone() }
        val result = Array(4) { IntArray(4) }
        var gained = 0
        for (i in 0..3) {
            val line = IntArray(4) { j -> if (horizontal) grid[i][j] else grid[j][i] }
            val src = if (forward) line else line.reversedArray()
            val (collapsed, g) = collapse(src)
            gained += g
            val out = if (forward) collapsed else collapsed.reversedArray()
            for (j in 0..3) {
                if (horizontal) result[i][j] = out[j] else result[j][i] = out[j]
            }
        }
        var moved = false
        for (r in 0..3) for (c in 0..3) {
            if (result[r][c] != grid[r][c]) {
                moved = true
                grid[r][c] = result[r][c]
                if (grid[r][c] != 0) pops[r][c] = 0.8f
            }
        }
        if (!moved) return
        prevGrid = before
        prevScore = score
        if (gained > 0) {
            score += gained
            gainText = "+$gained"
            gainAlpha = 1f
        }
        spawnTile()
        if (!canMove()) endGame()
    }

    private fun canMove(): Boolean {
        for (r in 0..3) for (c in 0..3) {
            val v = grid[r][c]
            if (v == 0) return true
            if (c < 3 && grid[r][c + 1] == v) return true
            if (r < 3 && grid[r + 1][c] == v) return true
        }
        return false
    }

    private fun endGame() {
        screen = Screen.OVER
        earned = score / 10 * (100 + 20 * coinLvl) / 100
        coins += earned
        if (score > best) {
            best = score
            newBest = true
        }
        save()
    }

    private fun doUndo() {
        val g = prevGrid ?: return
        if (undoLeft <= 0) return
        for (r in 0..3) {
            grid[r] = g[r].clone()
            pops[r].fill(0f)
        }
        score = prevScore
        undoLeft--
        prevGrid = null
        bombArmed = false
    }

    private fun useBomb(r: Int, c: Int) {
        grid[r][c] = 0
        pops[r][c] = 1f
        bombLeft--
        bombArmed = false
    }

    private fun save() {
        prefs.edit()
            .putInt(KEY_COINS, coins)
            .putInt(KEY_BEST, best)
            .putInt(KEY_UNDO, undoLvl)
            .putInt(KEY_BOMB, bombLvl)
            .putInt(KEY_START, startLvl)
            .putInt(KEY_COIN, coinLvl)
            .apply()
    }

    private fun upgradeName(i: Int): String = res.getString(
        when (i) {
            0 -> R.string.up_undo
            1 -> R.string.up_bomb
            2 -> R.string.up_start
            else -> R.string.up_coin
        }
    )

    private fun upgradeLevel(i: Int): Int = when (i) {
        0 -> undoLvl
        1 -> bombLvl
        2 -> startLvl
        else -> coinLvl
    }

    private fun upgradeCost(i: Int): Int {
        val lvl = upgradeLevel(i)
        return when (i) {
            0 -> 100 * MULT[lvl]
            1 -> 150 * MULT[lvl]
            2 -> START_COSTS[lvl]
            else -> 250 * MULT[lvl]
        }
    }

    private fun tryBuy(i: Int) {
        if (upgradeLevel(i) >= MAX_LVL) return
        val cost = upgradeCost(i)
        if (coins < cost) {
            flashColor = COL_DANGER
            flashAlpha = 0.45f
            return
        }
        coins -= cost
        when (i) {
            0 -> undoLvl++
            1 -> bombLvl++
            2 -> startLvl++
            else -> coinLvl++
        }
        save()
        flashColor = COL_COIN
        flashAlpha = 0.3f
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (screen == Screen.PLAY) {
            val dir = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> 0
                KeyEvent.KEYCODE_DPAD_UP -> 1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 2
                KeyEvent.KEYCODE_DPAD_DOWN -> 3
                else -> -1
            }
            if (dir >= 0) {
                move(dir)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                tapConsumed = false
                when (screen) {
                    Screen.PLAY -> tapConsumed = handlePlayTap(event.x, event.y)
                    else -> handleTap(event.x, event.y)
                }
            }
            MotionEvent.ACTION_UP -> {
                if (screen == Screen.PLAY && !tapConsumed) {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (hypot(dx, dy) >= w * 0.1f) {
                        move(
                            when {
                                abs(dx) > abs(dy) -> if (dx > 0) 2 else 0
                                else -> if (dy > 0) 3 else 1
                            }
                        )
                    }
                }
            }
        }
        return true
    }

    private fun handlePlayTap(x: Float, y: Float): Boolean {
        if (bombArmed) {
            val rc = cellAt(x, y)
            if (rc != null && grid[rc[0]][rc[1]] != 0) {
                useBomb(rc[0], rc[1])
            } else {
                bombArmed = false
            }
            return true
        }
        when {
            btnUndo.contains(x, y) -> {
                doUndo()
                return true
            }
            btnBomb.contains(x, y) -> {
                if (bombLeft > 0) bombArmed = !bombArmed
                return true
            }
        }
        return false
    }

    private fun handleTap(x: Float, y: Float) {
        when (screen) {
            Screen.MENU -> {
                when {
                    btnPlay.contains(x, y) -> startGame()
                    btnShop.contains(x, y) -> screen = Screen.SHOP
                }
            }
            Screen.SHOP -> {
                if (btnBack.contains(x, y)) {
                    screen = Screen.MENU
                } else {
                    shopRows.forEachIndexed { i, rect -> if (rect.contains(x, y)) tryBuy(i) }
                }
            }
            Screen.OVER -> {
                when {
                    btnAgain.contains(x, y) -> startGame()
                    btnMenu.contains(x, y) -> screen = Screen.MENU
                }
            }
            else -> {}
        }
    }

    private fun cellAt(x: Float, y: Float): IntArray? {
        if (x < boardLeft || x > boardLeft + boardSize) return null
        if (y < boardTop || y > boardTop + boardSize) return null
        val c = ((x - boardLeft - gap) / (cell + gap)).toInt().coerceIn(0, 3)
        val r = ((y - boardTop - gap) / (cell + gap)).toInt().coerceIn(0, 3)
        return intArrayOf(r, c)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(COL_BG)
        when (screen) {
            Screen.MENU -> drawMenu(canvas)
            Screen.PLAY -> drawPlay(canvas)
            Screen.SHOP -> drawShop(canvas)
            Screen.OVER -> drawOver(canvas)
        }
        if (flashAlpha > 0f) {
            paint.color = flashColor
            paint.alpha = (flashAlpha * 255).toInt()
            canvas.drawRect(0f, 0f, w, h, paint)
        }
    }

    private fun drawMenu(canvas: Canvas) {
        drawTextCenter(canvas, "2048", w / 2f, h * 0.20f, h * 0.14f, COL_ACCENT)
        drawTextCenter(canvas, res.getString(R.string.subtitle), w / 2f, h * 0.30f, h * 0.04f, COL_DIM)
        drawTextCenter(canvas, "${res.getString(R.string.coins)}: $coins", w / 2f, h * 0.40f, h * 0.045f, COL_COIN)
        drawTextCenter(canvas, "${res.getString(R.string.best)}: $best", w / 2f, h * 0.47f, h * 0.035f, COL_DIM)
        drawButton(canvas, btnPlay, res.getString(R.string.play))
        drawButton(canvas, btnShop, res.getString(R.string.shop))
    }

    private fun drawPlay(canvas: Canvas) {
        drawTextCenter(canvas, "${res.getString(R.string.score)}: $score", w * 0.27f, h * 0.08f, h * 0.042f, COL_TEXT)
        drawTextCenter(canvas, "${res.getString(R.string.best)}: $best", w * 0.74f, h * 0.08f, h * 0.042f, COL_DIM)
        if (gainAlpha > 0f) {
            drawTextCenter(canvas, gainText, w * 0.27f, h * 0.13f, h * 0.035f, COL_COIN, alpha = gainAlpha)
        }
        drawButton(canvas, btnUndo, "\u21A9 $undoLeft", enabled = undoLeft > 0)
        drawButton(canvas, btnBomb, "\uD83D\uDCA3 $bombLeft", enabled = bombLeft > 0, highlight = bombArmed)
        drawBoard(canvas)
        if (bombArmed) {
            val a = 0.55f + 0.45f * sin(clock * 6f)
            drawTextCenter(canvas, res.getString(R.string.bomb_hint), w / 2f, boardTop + boardSize + h * 0.05f, h * 0.035f, COL_DANGER, alpha = a)
        }
    }

    private fun drawBoard(canvas: Canvas) {
        paint.color = COL_BOARD
        canvas.drawRoundRect(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize, gap * 1.5f, gap * 1.5f, paint)
        for (r in 0..3) for (c in 0..3) {
            val x = boardLeft + gap + c * (cell + gap)
            val y = boardTop + gap + r * (cell + gap)
            paint.color = COL_CELL
            canvas.drawRoundRect(x, y, x + cell, y + cell, cell * 0.1f, cell * 0.1f, paint)
            val v = grid[r][c]
            if (v != 0) drawTile(canvas, r, c, v)
        }
    }

    private fun drawTile(canvas: Canvas, r: Int, c: Int, v: Int) {
        val x = boardLeft + gap + c * (cell + gap)
        val y = boardTop + gap + r * (cell + gap)
        val s = 1f + 0.2f * pops[r][c]
        val half = cell / 2f * s
        val cx = x + cell / 2f
        val cy = y + cell / 2f
        paint.color = tileColor(v)
        canvas.drawRoundRect(cx - half, cy - half, cx + half, cy + half, cell * 0.1f, cell * 0.1f, paint)
        val digits = v.toString().length
        val size = cell * when (digits) {
            1, 2 -> 0.40f
            3 -> 0.33f
            4 -> 0.26f
            else -> 0.21f
        }
        drawTextCenter(canvas, v.toString(), cx, cy, size, tileTextColor(v))
    }

    private fun drawShop(canvas: Canvas) {
        drawButton(canvas, btnBack, res.getString(R.string.back))
        drawTextCenter(canvas, "${res.getString(R.string.coins)}: $coins", w * 0.72f, btnBack.centerY(), h * 0.04f, COL_COIN)
        for (i in 0..3) {
            val rect = shopRows[i]
            paint.color = COL_CELL
            canvas.drawRoundRect(rect, rect.height() / 3f, rect.height() / 3f, paint)
            val lvl = upgradeLevel(i)
            drawTextCenter(canvas, upgradeName(i), rect.left + rect.width() * 0.27f, rect.centerY() - rect.height() * 0.12f, rect.height() * 0.28f, COL_TEXT)
            for (d in 0..2) {
                paint.color = if (d < lvl) COL_ACCENT else COL_BTN_OFF
                val dx = rect.left + rect.width() * 0.27f + (d - 1) * rect.height() * 0.22f
                canvas.drawCircle(dx, rect.centerY() + rect.height() * 0.24f, rect.height() * 0.055f, paint)
            }
            val label = if (lvl >= MAX_LVL) res.getString(R.string.max) else upgradeCost(i).toString()
            drawTextCenter(canvas, label, rect.right - rect.width() * 0.16f, rect.centerY(), rect.height() * 0.3f, if (lvl >= MAX_LVL) COL_DIM else COL_COIN)
        }
        drawTextCenter(canvas, res.getString(R.string.shop_hint), w / 2f, h * 0.88f, h * 0.03f, COL_DIM)
    }

    private fun drawOver(canvas: Canvas) {
        drawTextCenter(canvas, res.getString(R.string.game_over), w / 2f, h * 0.18f, h * 0.08f, COL_DANGER)
        drawTextCenter(canvas, "${res.getString(R.string.score)}: $score", w / 2f, h * 0.28f, h * 0.055f, COL_TEXT)
        if (newBest) {
            drawTextCenter(canvas, res.getString(R.string.new_best), w / 2f, h * 0.35f, h * 0.04f, COL_ACCENT)
        }
        drawTextCenter(canvas, res.getString(R.string.earned_fmt, earned), w / 2f, h * 0.44f, h * 0.04f, COL_COIN)
        drawButton(canvas, btnAgain, res.getString(R.string.again))
        drawButton(canvas, btnMenu, res.getString(R.string.menu))
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String, enabled: Boolean = true, highlight: Boolean = false) {
        paint.color = when {
            highlight -> COL_ACCENT
            !enabled -> COL_BTN_OFF
            else -> COL_BTN
        }
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint)
        val color = if (highlight) COL_BG else if (enabled) COL_TEXT else COL_DIM
        drawTextCenter(canvas, label, rect.centerX(), rect.centerY(), rect.height() * 0.42f, color)
    }

    private fun drawTextCenter(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = true,
        alpha: Float = 1f
    ) {
        textPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        textPaint.textSize = size
        textPaint.color = color
        textPaint.alpha = (alpha * 255).toInt()
        val ty = y - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, x, ty, textPaint)
    }

    private fun tileColor(v: Int): Int = TILE_COLORS[v] ?: COL_TILE_BIG

    companion object {
        private const val PREFS = "upgrade2048"
        private const val KEY_COINS = "coins"
        private const val KEY_BEST = "best"
        private const val KEY_UNDO = "undo"
        private const val KEY_BOMB = "bomb"
        private const val KEY_START = "start"
        private const val KEY_COIN = "coin"
        private const val MAX_LVL = 3
        private val MULT = intArrayOf(1, 3, 9)
        private val START_COSTS = intArrayOf(200, 500, 1250)

        private val COL_BG = 0xFF12131F.toInt()
        private val COL_BOARD = 0xFF1E2130.toInt()
        private val COL_CELL = 0xFF2A2E42.toInt()
        private val COL_ACCENT = 0xFF4FE3C1.toInt()
        private val COL_DANGER = 0xFFFF5C7A.toInt()
        private val COL_COIN = 0xFFFFD166.toInt()
        private val COL_TEXT = 0xFFF2F3F7.toInt()
        private val COL_DIM = 0xFF8A90A8.toInt()
        private val COL_BTN = 0xFF2E3350.toInt()
        private val COL_BTN_OFF = 0xFF23263A.toInt()
        private val COL_TILE_BIG = 0xFF3B4252.toInt()

        private val TILE_COLORS = mapOf(
            2 to 0xFFEEE4DA.toInt(),
            4 to 0xFFEDE0C8.toInt(),
            8 to 0xFFF2B179.toInt(),
            16 to 0xFFF59563.toInt(),
            32 to 0xFFF67C5F.toInt(),
            64 to 0xFFF65E3B.toInt(),
            128 to 0xFFEDCF72.toInt(),
            256 to 0xFFEDCC61.toInt(),
            512 to 0xFFEDC850.toInt(),
            1024 to 0xFFEDC53F.toInt(),
            2048 to 0xFFEDC22E.toInt()
        )

        private fun tileTextColor(v: Int): Int = if (v <= 4) 0xFF776E65.toInt() else 0xFFF9F6F2.toInt()
    }
}
