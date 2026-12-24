package org.team2471.frc.lib.whimsy

import org.wpilib.command3.button.CommandXboxController
import org.wpilib.driverstation.DriverStationDisplay
import org.wpilib.opmode.OpMode
import org.wpilib.opmode.Utility
import org.wpilib.system.Timer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Single Utility OpMode that hosts a menu for Snake, Minesweeper, 2048, and Flappy Bird
 * on the 2027 Driver Station display (26x9 pure-ASCII viewport) while the robot is disabled.
 *
 * Controls:
 * - Menu: Left/right joystick Up/Down to move cursor, A to select.
 * - Inside a game: View (Back) button to escape back to the menu.
 * - Unselecting the OpMode restores the previous Driver Station display.
 */
@Utility(
    name = "waiting",
    description = "Play Snake, Minesweeper, 2048, or Flappy Bird on the Driver Station display while disabled."
)
class ArcadeOpMode @JvmOverloads constructor(
    private val controller: CommandXboxController = CommandXboxController(0),
    private val restoreDisplayText: () -> String = { "" }
) : OpMode {
    private enum class MenuItem(val label: String) {
        SNAKE("Snake"),
        MINESWEEPER("Minesweeper"),
        GAME_2048("2048"),
        FLAPPY_BIRD("Flappy Bird")
    }

    private val items = MenuItem.entries
    private var selectedIndex = 0
    private var activeGame: ArcadeGame? = null

    private var prevA = false
    private var prevView = false
    private var lastMoveTime = 0.0
    private var lastDir = 0
    private var displayActive = false

    init {
        DriverStationDisplay.setMode(DriverStationDisplay.Mode.RawAnsi)
        displayActive = true
        // Seed edge detectors so holding a button while selecting doesn't immediately trigger.
        prevA = controller.a().asBoolean
        prevView = controller.view().asBoolean
        renderMenu(fullClear = true)
    }

    override fun disabledPeriodic() {
        val now = Timer.getTimestamp()
        val aPressed = controller.a().asBoolean
        val viewPressed = controller.view().asBoolean
        val aEdge = aPressed && !prevA
        val viewEdge = viewPressed && !prevView
        prevA = aPressed
        prevView = viewPressed

        val current = activeGame
        if (current != null) {
            if (viewEdge) {
                returnToMenu()
                return
            }
            current.update(now)
            return
        }

        val dir = readVerticalDirection()
        var dirty = false
        if (dir != 0) {
            val shouldStep = dir != lastDir || now - lastMoveTime >= MENU_MOVE_REPEAT_SECONDS
            if (shouldStep) {
                selectedIndex = (selectedIndex + dir + items.size) % items.size
                dirty = true
                lastMoveTime = now
                lastDir = dir
            }
        } else {
            lastDir = 0
        }

        if (aEdge) {
            launchGame(items[selectedIndex])
            return
        }

        if (dirty) {
            renderMenu(fullClear = false)
        }
    }

    override fun close() {
        activeGame = null
        if (!displayActive) return
        displayActive = false
        val restored = restoreDisplayText()
        if (restored.isNotEmpty()) {
            DriverStationDisplay.writeRawAnsi("$CLEAR_DISPLAY$restored$RESET_STYLE\n")
        } else {
            DriverStationDisplay.clearRaw()
        }
        DriverStationDisplay.setMode(DriverStationDisplay.Mode.Line)
    }

    private fun launchGame(item: MenuItem) {
        activeGame = when (item) {
            MenuItem.SNAKE -> SnakeGame(controller)
            MenuItem.MINESWEEPER -> MinesweeperGame(controller)
            MenuItem.GAME_2048 -> Game2048Game(controller)
            MenuItem.FLAPPY_BIRD -> FlappyBirdGame(controller)
        }
        prevA = controller.a().asBoolean
        prevView = controller.view().asBoolean
    }

    private fun returnToMenu() {
        activeGame = null
        prevA = controller.a().asBoolean
        prevView = controller.view().asBoolean
        lastDir = 0
        renderMenu(fullClear = true)
    }

    private fun readVerticalDirection(): Int {
        val leftY = controller.leftY
        val rightY = controller.rightY
        val y = if (abs(leftY) >= MENU_JOYSTICK_DEADBAND) leftY else rightY
        return when {
            y <= -MENU_JOYSTICK_DEADBAND -> -1
            y >= MENU_JOYSTICK_DEADBAND -> 1
            else -> 0
        }
    }

    private fun renderMenu(fullClear: Boolean) {
        val sb = StringBuilder(384)
        sb.append(if (fullClear) CLEAR_DISPLAY else "$RESET_STYLE$CURSOR_HOME")

        sb.append(formatBorderLine(INNER_WIDTH, "ARCADE MENU", top = true)).append('\n')
        sb.append('|').append(" ".repeat(INNER_WIDTH)).append("|\n")

        for ((index, item) in items.withIndex()) {
            sb.append('|')
            if (index == selectedIndex) {
                val content = " > ${item.label}".padEnd(INNER_WIDTH)
                sb.append("\u001b[92m").append(content).append(RESET_STYLE)
            } else {
                sb.append("   ${item.label}".padEnd(INNER_WIDTH))
            }
            sb.append("|\n")
        }

        sb.append('|').append(" ".repeat(INNER_WIDTH)).append("|\n")
        sb.append('|').append("  View: Menu in game".padEnd(INNER_WIDTH)).append("|\n")
        sb.append(formatBorderLine(INNER_WIDTH, "Stick:Move A:Pick", top = false))

        DriverStationDisplay.writeRawAnsi(sb.toString())
    }

    companion object {
        // Shared viewport dimensions: 26 chars wide x 9 lines tall.
        private const val INNER_WIDTH = 24
        private const val MENU_JOYSTICK_DEADBAND = 0.45
        private const val MENU_MOVE_REPEAT_SECONDS = 0.22
    }
}

private const val CLEAR_DISPLAY = "\u001b[0m\u001b[2J\u001b[H"
private const val CURSOR_HOME = "\u001b[H"
private const val RESET_STYLE = "\u001b[0m"
private const val RESTART_COOLDOWN_SECONDS = 0.5

private interface ArcadeGame {
    fun update(now: Double)
}

private enum class Direction(val dx: Int, val dy: Int) {
    UP(0, -1),
    DOWN(0, 1),
    LEFT(-1, 0),
    RIGHT(1, 0);

    fun isOpposite(other: Direction): Boolean = dx == -other.dx && dy == -other.dy
}

private fun readStickDirection(controller: CommandXboxController, deadband: Double): Direction? {
    val leftX = controller.leftX
    val leftY = controller.leftY
    val useLeft = abs(leftX) >= deadband || abs(leftY) >= deadband
    val x = if (useLeft) leftX else controller.rightX
    val y = if (useLeft) leftY else controller.rightY

    if (abs(x) < deadband && abs(y) < deadband) {
        return null
    }

    return if (abs(x) >= abs(y)) {
        if (x > 0) Direction.RIGHT else Direction.LEFT
    } else {
        if (y > 0) Direction.DOWN else Direction.UP
    }
}

private fun formatBorderLine(innerWidth: Int, label: String, top: Boolean): String {
    if (label.isEmpty()) {
        return "+" + "-".repeat(innerWidth) + "+"
    }
    val clipped = if (label.length > innerWidth - 2) label.substring(0, innerWidth - 2) else label
    val text = " $clipped "
    val remaining = (innerWidth - text.length).coerceAtLeast(0)
    val leftPad = if (top) 1.coerceAtMost(remaining) else remaining / 2
    val rightPad = remaining - leftPad
    return "+${"-".repeat(leftPad)}$text${"-".repeat(rightPad)}+"
}

private class SnakeGame(private val controller: CommandXboxController) : ArcadeGame {
    private data class Point(val x: Int, val y: Int)

    private enum class CellStyle(val fg: Int, val text: String) {
        EMPTY(0, "  "),
        HEAD(92, "[]"),
        DEAD_HEAD(91, "XX"),
        BODY(32, "##"),
        FOOD(91, "()")
    }

    private val snake = ArrayDeque<Point>()
    private var direction = Direction.RIGHT
    private var pendingDirection = Direction.RIGHT
    private var food = Point(0, 0)
    private var score = 0
    private var highScore = 0
    private var gameOver = false
    private var won = false
    private var lastTickTime = 0.0
    private var gameOverTime = 0.0

    init {
        resetGame()
        render(fullClear = true)
    }

    override fun update(now: Double) {
        val inputDir = readStickDirection(controller, JOYSTICK_DEADBAND)

        if (gameOver) {
            val restartPressed = controller.a().asBoolean
            if ((restartPressed || inputDir != null) && now - gameOverTime >= RESTART_COOLDOWN_SECONDS) {
                resetGame()
                render(fullClear = true)
            }
            return
        }

        if (inputDir != null && !inputDir.isOpposite(direction)) {
            pendingDirection = inputDir
        }

        val stepPeriod = (BASE_STEP_SECONDS - score * SPEEDUP_PER_POINT_SECONDS)
            .coerceAtLeast(MIN_STEP_SECONDS)

        if (now - lastTickTime >= stepPeriod) {
            lastTickTime = now
            stepGame(now)
            render(fullClear = false)
        }
    }

    private fun resetGame() {
        snake.clear()
        val startX = 3
        val startY = BOARD_HEIGHT / 2
        snake.addLast(Point(startX, startY))
        snake.addLast(Point(startX - 1, startY))
        snake.addLast(Point(startX - 2, startY))

        direction = Direction.RIGHT
        pendingDirection = Direction.RIGHT
        score = 0
        gameOver = false
        won = false
        lastTickTime = Timer.getTimestamp()
        spawnFood()
    }

    private fun stepGame(now: Double) {
        direction = pendingDirection
        val head = snake.first()
        val next = Point(head.x + direction.dx, head.y + direction.dy)

        val hitWall = next.x < 0 || next.x >= BOARD_WIDTH || next.y < 0 || next.y >= BOARD_HEIGHT
        val grows = next == food
        val bodyToCheck = if (grows) snake else snake.dropLast(1)
        val hitSelf = bodyToCheck.contains(next)

        if (hitWall || hitSelf) {
            gameOver = true
            gameOverTime = now
            if (score > highScore) {
                highScore = score
            }
            return
        }

        snake.addFirst(next)
        if (grows) {
            score++
            if (score > highScore) {
                highScore = score
            }
            if (snake.size < BOARD_WIDTH * BOARD_HEIGHT) {
                spawnFood()
            } else {
                won = true
                gameOver = true
                gameOverTime = now
            }
        } else {
            snake.removeLast()
        }
    }

    private fun spawnFood() {
        val occupied = snake.toHashSet()
        val openCells = ArrayList<Point>(BOARD_WIDTH * BOARD_HEIGHT - occupied.size)
        for (y in 0 until BOARD_HEIGHT) {
            for (x in 0 until BOARD_WIDTH) {
                val p = Point(x, y)
                if (!occupied.contains(p)) {
                    openCells.add(p)
                }
            }
        }
        if (openCells.isNotEmpty()) {
            food = openCells[Random.nextInt(openCells.size)]
        }
    }

    private fun render(fullClear: Boolean) {
        val head = snake.first()
        val body = snake.toHashSet()
        val sb = StringBuilder(512)
        val innerWidth = BOARD_WIDTH * CELL_WIDTH

        sb.append(if (fullClear) CLEAR_DISPLAY else "$RESET_STYLE$CURSOR_HOME")
        sb.append(formatBorderLine(innerWidth, "SNAKE S:$score B:$highScore", top = true)).append('\n')

        var lastFg = 0
        for (y in 0 until BOARD_HEIGHT) {
            if (lastFg != 0) {
                sb.append(RESET_STYLE)
                lastFg = 0
            }
            sb.append('|')

            for (x in 0 until BOARD_WIDTH) {
                val p = Point(x, y)
                val style = when {
                    p == head -> if (gameOver && !won) CellStyle.DEAD_HEAD else CellStyle.HEAD
                    body.contains(p) -> CellStyle.BODY
                    p == food -> CellStyle.FOOD
                    else -> CellStyle.EMPTY
                }

                if (style.fg != lastFg) {
                    if (style.fg == 0) {
                        sb.append(RESET_STYLE)
                    } else {
                        sb.append("\u001b[").append(style.fg).append('m')
                    }
                    lastFg = style.fg
                }
                sb.append(style.text)
            }

            if (lastFg != 0) {
                sb.append(RESET_STYLE)
                lastFg = 0
            }
            sb.append("|\n")
        }

        val footerText = when {
            won -> "YOU WIN! A/Stick"
            gameOver -> "GAME OVER! A/Stick"
            else -> ""
        }
        sb.append(formatBorderLine(innerWidth, footerText, top = false))
        DriverStationDisplay.writeRawAnsi(sb.toString())
    }

    companion object {
        private const val BOARD_WIDTH = 12
        private const val BOARD_HEIGHT = 7
        private const val CELL_WIDTH = 2
        private const val JOYSTICK_DEADBAND = 0.4
        private const val BASE_STEP_SECONDS = 0.30
        private const val MIN_STEP_SECONDS = 0.18
        private const val SPEEDUP_PER_POINT_SECONDS = 0.005
    }
}

private class MinesweeperGame(private val controller: CommandXboxController) : ArcadeGame {
    private data class Point(val x: Int, val y: Int)

    private val mines = Array(BOARD_HEIGHT) { BooleanArray(BOARD_WIDTH) }
    private val revealed = Array(BOARD_HEIGHT) { BooleanArray(BOARD_WIDTH) }
    private val flagged = Array(BOARD_HEIGHT) { BooleanArray(BOARD_WIDTH) }
    private val adjacent = Array(BOARD_HEIGHT) { IntArray(BOARD_WIDTH) }

    private var cursorX = BOARD_WIDTH / 2
    private var cursorY = BOARD_HEIGHT / 2
    private var generated = false
    private var gameOver = false
    private var won = false
    private var hitMine: Point? = null
    private var revealedCount = 0
    private var flagCount = 0

    private var lastMoveTime = 0.0
    private var lastDirection: Direction? = null
    private var prevAPressed = controller.a().asBoolean
    private var prevFlagPressed = controller.b().asBoolean || controller.x().asBoolean
    private var gameOverTime = 0.0

    init {
        resetGame()
        render(fullClear = true)
    }

    override fun update(now: Double) {
        val aPressed = controller.a().asBoolean
        val flagPressed = controller.b().asBoolean || controller.x().asBoolean
        val aEdge = aPressed && !prevAPressed
        val flagEdge = flagPressed && !prevFlagPressed
        prevAPressed = aPressed
        prevFlagPressed = flagPressed

        if (gameOver) {
            if (aEdge && now - gameOverTime >= RESTART_COOLDOWN_SECONDS) {
                resetGame()
                render(fullClear = true)
            }
            return
        }

        var dirty = false
        val dir = readStickDirection(controller, JOYSTICK_DEADBAND)
        if (dir != null) {
            val shouldStep = dir != lastDirection || now - lastMoveTime >= MOVE_REPEAT_SECONDS
            if (shouldStep) {
                val nextX = (cursorX + dir.dx).coerceIn(0, BOARD_WIDTH - 1)
                val nextY = (cursorY + dir.dy).coerceIn(0, BOARD_HEIGHT - 1)
                if (nextX != cursorX || nextY != cursorY) {
                    cursorX = nextX
                    cursorY = nextY
                    dirty = true
                }
                lastMoveTime = now
                lastDirection = dir
            }
        } else {
            lastDirection = null
        }

        if (flagEdge && !revealed[cursorY][cursorX]) {
            val wasFlagged = flagged[cursorY][cursorX]
            flagged[cursorY][cursorX] = !wasFlagged
            flagCount += if (wasFlagged) -1 else 1
            dirty = true
        }

        if (aEdge && revealCell(cursorX, cursorY, now)) {
            dirty = true
        }

        if (dirty) {
            render(fullClear = false)
        }
    }

    private fun resetGame() {
        for (y in 0 until BOARD_HEIGHT) {
            mines[y].fill(false)
            revealed[y].fill(false)
            flagged[y].fill(false)
            adjacent[y].fill(0)
        }
        cursorX = BOARD_WIDTH / 2
        cursorY = BOARD_HEIGHT / 2
        generated = false
        gameOver = false
        won = false
        hitMine = null
        revealedCount = 0
        flagCount = 0
        lastDirection = null
        lastMoveTime = Timer.getTimestamp()
    }

    private fun generateMines(safeX: Int, safeY: Int) {
        val candidates = ArrayList<Point>(BOARD_WIDTH * BOARD_HEIGHT)
        for (y in 0 until BOARD_HEIGHT) {
            for (x in 0 until BOARD_WIDTH) {
                if (abs(x - safeX) > 1 || abs(y - safeY) > 1) {
                    candidates.add(Point(x, y))
                }
            }
        }
        candidates.shuffle(Random)
        for (i in 0 until MINE_COUNT.coerceAtMost(candidates.size)) {
            val p = candidates[i]
            mines[p.y][p.x] = true
        }

        for (y in 0 until BOARD_HEIGHT) {
            for (x in 0 until BOARD_WIDTH) {
                if (mines[y][x]) continue
                var count = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = x + dx
                        val ny = y + dy
                        if (nx in 0 until BOARD_WIDTH && ny in 0 until BOARD_HEIGHT && mines[ny][nx]) {
                            count++
                        }
                    }
                }
                adjacent[y][x] = count
            }
        }
        generated = true
    }

    private fun revealCell(startX: Int, startY: Int, now: Double): Boolean {
        if (flagged[startY][startX] || revealed[startY][startX]) {
            return false
        }
        if (!generated) {
            generateMines(startX, startY)
        }
        if (mines[startY][startX]) {
            revealed[startY][startX] = true
            hitMine = Point(startX, startY)
            gameOver = true
            won = false
            gameOverTime = now
            return true
        }

        val queue = ArrayDeque<Point>()
        queue.addLast(Point(startX, startY))
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            if (revealed[p.y][p.x] || flagged[p.y][p.x] || mines[p.y][p.x]) continue
            revealed[p.y][p.x] = true
            revealedCount++

            if (adjacent[p.y][p.x] == 0) {
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = p.x + dx
                        val ny = p.y + dy
                        if (nx in 0 until BOARD_WIDTH && ny in 0 until BOARD_HEIGHT && !revealed[ny][nx]) {
                            queue.addLast(Point(nx, ny))
                        }
                    }
                }
            }
        }

        if (revealedCount >= BOARD_WIDTH * BOARD_HEIGHT - MINE_COUNT) {
            won = true
            gameOver = true
            gameOverTime = now
        }
        return true
    }

    private fun cellVisual(x: Int, y: Int): Pair<Int, String> {
        val isCursor = !gameOver && x == cursorX && y == cursorY
        val isMine = mines[y][x]
        val isRevealed = revealed[y][x]
        val isFlagged = flagged[y][x]

        return when {
            gameOver && isMine && hitMine?.x == x && hitMine?.y == y -> Pair(91, "XX")
            gameOver && isMine && !won -> Pair(91, "* ")
            isFlagged -> if (isCursor) Pair(93, ">F") else Pair(93, "F ")
            !isRevealed -> if (isCursor) Pair(96, "[]") else Pair(90, "..")
            adjacent[y][x] == 0 -> if (isCursor) Pair(96, "> ") else Pair(0, "  ")
            else -> {
                val n = adjacent[y][x]
                if (isCursor) Pair(96, ">$n") else Pair(numberColor(n), "$n ")
            }
        }
    }

    private fun numberColor(n: Int): Int = when (n) {
        1 -> 94
        2 -> 32
        3 -> 91
        4 -> 34
        5 -> 31
        6 -> 36
        7 -> 35
        else -> 37
    }

    private fun render(fullClear: Boolean) {
        val sb = StringBuilder(512)
        val innerWidth = BOARD_WIDTH * CELL_WIDTH
        sb.append(if (fullClear) CLEAR_DISPLAY else "$RESET_STYLE$CURSOR_HOME")

        sb.append(formatBorderLine(innerWidth, "MINES M:${MINE_COUNT - flagCount}", top = true)).append('\n')

        var lastFg = 0
        for (y in 0 until BOARD_HEIGHT) {
            if (lastFg != 0) {
                sb.append(RESET_STYLE)
                lastFg = 0
            }
            sb.append('|')

            for (x in 0 until BOARD_WIDTH) {
                val (fg, text) = cellVisual(x, y)
                if (fg != lastFg) {
                    if (fg == 0) {
                        sb.append(RESET_STYLE)
                    } else {
                        sb.append("\u001b[").append(fg).append('m')
                    }
                    lastFg = fg
                }
                sb.append(text)
            }

            if (lastFg != 0) {
                sb.append(RESET_STYLE)
                lastFg = 0
            }
            sb.append("|\n")
        }

        val footerText = when {
            won -> "YOU WIN! Press A"
            gameOver -> "BOOM! Press A"
            else -> "A:Dig B:Flag"
        }
        sb.append(formatBorderLine(innerWidth, footerText, top = false))
        DriverStationDisplay.writeRawAnsi(sb.toString())
    }

    companion object {
        private const val BOARD_WIDTH = 12
        private const val BOARD_HEIGHT = 7
        private const val CELL_WIDTH = 2
        private const val MINE_COUNT = 12
        private const val JOYSTICK_DEADBAND = 0.4
        private const val MOVE_REPEAT_SECONDS = 0.22
    }
}

private class Game2048Game(private val controller: CommandXboxController) : ArcadeGame {
    private val board = Array(GRID_SIZE) { IntArray(GRID_SIZE) }
    private var score = 0
    private var highScore = 0
    private var won = false
    private var winAcknowledged = false
    private var gameOver = false

    private var prevDirection: Direction? = null
    private var prevAPressed = controller.a().asBoolean
    private var endTime = 0.0

    init {
        resetGame()
        render(fullClear = true)
    }

    override fun update(now: Double) {
        val aPressed = controller.a().asBoolean
        val aEdge = aPressed && !prevAPressed
        prevAPressed = aPressed

        val dir = readStickDirection(controller, JOYSTICK_DEADBAND)
        val dirEdge = dir != null && dir != prevDirection
        prevDirection = dir

        if (gameOver) {
            if (aEdge && now - endTime >= RESTART_COOLDOWN_SECONDS) {
                resetGame()
                render(fullClear = true)
            }
            return
        }

        if (won && !winAcknowledged) {
            if (aEdge && now - endTime >= RESTART_COOLDOWN_SECONDS) {
                resetGame()
                render(fullClear = true)
                return
            }
            if (dirEdge) {
                winAcknowledged = true
            }
        }

        if (dirEdge && slide(dir)) {
            spawnTile()
            if (score > highScore) {
                highScore = score
            }
            if (!won && hasTile(TARGET_VALUE)) {
                won = true
                endTime = now
            }
            if (!canMove()) {
                gameOver = true
                endTime = now
            }
            render(fullClear = false)
        }
    }

    private fun resetGame() {
        for (y in 0 until GRID_SIZE) {
            board[y].fill(0)
        }
        score = 0
        won = false
        winAcknowledged = false
        gameOver = false
        prevDirection = null
        spawnTile()
        spawnTile()
    }

    private fun slide(dir: Direction): Boolean {
        var moved = false
        for (i in 0 until GRID_SIZE) {
            val line = IntArray(GRID_SIZE)
            for (j in 0 until GRID_SIZE) {
                line[j] = when (dir) {
                    Direction.LEFT -> board[i][j]
                    Direction.RIGHT -> board[i][GRID_SIZE - 1 - j]
                    Direction.UP -> board[j][i]
                    Direction.DOWN -> board[GRID_SIZE - 1 - j][i]
                }
            }

            val merged = mergeLine(line)
            for (j in 0 until GRID_SIZE) {
                val targetValue = merged[j]
                val current = when (dir) {
                    Direction.LEFT -> board[i][j]
                    Direction.RIGHT -> board[i][GRID_SIZE - 1 - j]
                    Direction.UP -> board[j][i]
                    Direction.DOWN -> board[GRID_SIZE - 1 - j][i]
                }
                if (current != targetValue) {
                    moved = true
                    when (dir) {
                        Direction.LEFT -> board[i][j] = targetValue
                        Direction.RIGHT -> board[i][GRID_SIZE - 1 - j] = targetValue
                        Direction.UP -> board[j][i] = targetValue
                        Direction.DOWN -> board[GRID_SIZE - 1 - j][i] = targetValue
                    }
                }
            }
        }
        return moved
    }

    private fun mergeLine(line: IntArray): IntArray {
        val compact = IntArray(GRID_SIZE)
        var writeIdx = 0
        for (value in line) {
            if (value != 0) {
                compact[writeIdx++] = value
            }
        }

        val result = IntArray(GRID_SIZE)
        var readIdx = 0
        var outIdx = 0
        while (readIdx < writeIdx) {
            val current = compact[readIdx]
            if (readIdx + 1 < writeIdx && compact[readIdx + 1] == current) {
                val doubled = current * 2
                result[outIdx++] = doubled
                score += doubled
                readIdx += 2
            } else {
                result[outIdx++] = current
                readIdx++
            }
        }
        return result
    }

    private fun spawnTile() {
        val empty = ArrayList<Pair<Int, Int>>(GRID_SIZE * GRID_SIZE)
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                if (board[y][x] == 0) {
                    empty.add(Pair(x, y))
                }
            }
        }
        if (empty.isEmpty()) return
        val (x, y) = empty[Random.nextInt(empty.size)]
        board[y][x] = if (Random.nextDouble() < 0.9) 2 else 4
    }

    private fun hasTile(target: Int): Boolean {
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                if (board[y][x] == target) return true
            }
        }
        return false
    }

    private fun canMove(): Boolean {
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                val v = board[y][x]
                if (v == 0) return true
                if (x + 1 < GRID_SIZE && board[y][x + 1] == v) return true
                if (y + 1 < GRID_SIZE && board[y + 1][x] == v) return true
            }
        }
        return false
    }

    private fun tileColor(value: Int): Int = when (value) {
        0 -> 0
        2 -> 37
        4 -> 97
        8 -> 33
        16 -> 93
        32 -> 31
        64 -> 91
        128 -> 36
        256 -> 96
        512 -> 32
        1024 -> 92
        else -> 95
    }

    private fun formatCell(value: Int): String {
        if (value == 0) return " ".repeat(CELL_WIDTH)
        val text = value.toString()
        if (text.length >= CELL_WIDTH) return text.take(CELL_WIDTH)
        val totalPad = CELL_WIDTH - text.length
        val leftPad = totalPad / 2
        val rightPad = totalPad - leftPad
        return " ".repeat(leftPad) + text + " ".repeat(rightPad)
    }

    private fun render(fullClear: Boolean) {
        val sb = StringBuilder(512)
        val innerWidth = GRID_SIZE * CELL_WIDTH + GRID_SIZE - 1
        sb.append(if (fullClear) CLEAR_DISPLAY else "$RESET_STYLE$CURSOR_HOME")
        sb.append(formatBorderLine(innerWidth, "2048 S:$score B:$highScore", top = true)).append('\n')

        val separator = "+" + ("-".repeat(CELL_WIDTH) + "+").repeat(GRID_SIZE)
        for (y in 0 until GRID_SIZE) {
            sb.append('|')
            for (x in 0 until GRID_SIZE) {
                val value = board[y][x]
                val fg = tileColor(value)
                if (fg != 0) {
                    sb.append("\u001b[").append(fg).append('m')
                    sb.append(formatCell(value))
                    sb.append(RESET_STYLE)
                } else {
                    sb.append(formatCell(0))
                }
                sb.append('|')
            }
            sb.append('\n')
            if (y < GRID_SIZE - 1) {
                sb.append(separator).append('\n')
            }
        }

        val footerText = when {
            gameOver -> "GAME OVER! Press A"
            won && !winAcknowledged -> "YOU WIN! A:Again"
            else -> "Stick:Move"
        }
        sb.append(formatBorderLine(innerWidth, footerText, top = false))
        DriverStationDisplay.writeRawAnsi(sb.toString())
    }

    companion object {
        private const val GRID_SIZE = 4
        private const val CELL_WIDTH = 5
        private const val TARGET_VALUE = 2048
        private const val JOYSTICK_DEADBAND = 0.45
    }
}

private class FlappyBirdGame(private val controller: CommandXboxController) : ArcadeGame {
    private data class Pipe(var x: Int, val gapStartY: Int, var scored: Boolean = false)

    private val pipes = ArrayList<Pipe>()
    private var birdY = BOARD_HEIGHT / 2.0
    private var birdVel = 0.0
    private var score = 0
    private var highScore = 0
    private var started = false
    private var gameOver = false
    private var flapQueued = false

    private var prevFlapPressed = isFlapPressed()
    private var lastTickTime = 0.0
    private var gameOverTime = 0.0

    init {
        resetGame()
        render(fullClear = true)
    }

    override fun update(now: Double) {
        val flapPressed = isFlapPressed()
        val flapEdge = flapPressed && !prevFlapPressed
        prevFlapPressed = flapPressed

        if (gameOver) {
            if (flapEdge && now - gameOverTime >= RESTART_COOLDOWN_SECONDS) {
                resetGame()
                render(fullClear = true)
            }
            return
        }

        if (flapEdge) {
            if (!started) {
                started = true
                lastTickTime = now
            }
            flapQueued = true
        }

        if (!started) {
            return
        }

        if (now - lastTickTime >= TICK_SECONDS) {
            lastTickTime = now
            stepGame(now)
            render(fullClear = false)
        }
    }

    private fun isFlapPressed(): Boolean =
        controller.a().asBoolean ||
            controller.leftY <= -JOYSTICK_FLAP_THRESHOLD ||
            controller.rightY <= -JOYSTICK_FLAP_THRESHOLD

    private fun resetGame() {
        pipes.clear()
        birdY = BOARD_HEIGHT / 2.0
        birdVel = 0.0
        score = 0
        started = false
        gameOver = false
        flapQueued = false
        lastTickTime = Timer.getTimestamp()
        spawnPipe(BOARD_WIDTH - 2)
    }

    private fun spawnPipe(x: Int) {
        val maxGapStart = BOARD_HEIGHT - GAP_HEIGHT - 1
        val gapStart = if (maxGapStart >= 1) Random.nextInt(1, maxGapStart + 1) else 0
        pipes.add(Pipe(x, gapStart))
    }

    private fun stepGame(now: Double) {
        if (flapQueued) {
            birdVel = FLAP_VELOCITY
            flapQueued = false
        } else {
            birdVel = (birdVel + GRAVITY).coerceAtMost(MAX_FALL_VELOCITY)
        }

        birdY += birdVel
        if (birdY < 0.0) {
            birdY = 0.0
            birdVel = 0.0
        }

        for (pipe in pipes) {
            pipe.x -= 1
            if (!pipe.scored && pipe.x < BIRD_X) {
                pipe.scored = true
                score++
                if (score > highScore) {
                    highScore = score
                }
            }
        }
        pipes.removeAll { it.x < 0 }

        val lastPipe = pipes.lastOrNull()
        if (lastPipe == null || lastPipe.x <= BOARD_WIDTH - PIPE_SPACING) {
            spawnPipe(BOARD_WIDTH - 1)
        }

        val birdRow = birdY.roundToInt()
        val hitFloor = birdY >= BOARD_HEIGHT - 0.5
        val hitPipe = pipes.any { pipe ->
            pipe.x == BIRD_X && (birdRow < pipe.gapStartY || birdRow >= pipe.gapStartY + GAP_HEIGHT)
        }

        if (hitFloor || hitPipe) {
            gameOver = true
            gameOverTime = now
            if (score > highScore) {
                highScore = score
            }
        }
    }

    private fun render(fullClear: Boolean) {
        val birdRow = birdY.roundToInt().coerceIn(0, BOARD_HEIGHT - 1)
        val pipeByX = HashMap<Int, Pipe>(pipes.size)
        for (pipe in pipes) {
            pipeByX[pipe.x] = pipe
        }

        val sb = StringBuilder(512)
        sb.append(if (fullClear) CLEAR_DISPLAY else "$RESET_STYLE$CURSOR_HOME")
        sb.append(formatBorderLine(BOARD_WIDTH, "FLAPPY S:$score B:$highScore", top = true)).append('\n')

        var lastFg = 0
        for (y in 0 until BOARD_HEIGHT) {
            if (lastFg != 0) {
                sb.append(RESET_STYLE)
                lastFg = 0
            }
            sb.append('|')

            for (x in 0 until BOARD_WIDTH) {
                val pipe = pipeByX[x]
                val isPipe = pipe != null && (y < pipe.gapStartY || y >= pipe.gapStartY + GAP_HEIGHT)
                val isBird = x == BIRD_X && y == birdRow

                val fg: Int
                val ch: Char
                when {
                    isBird && gameOver -> {
                        fg = 91
                        ch = 'X'
                    }
                    isBird -> {
                        fg = 93
                        ch = '>'
                    }
                    isPipe -> {
                        fg = 32
                        ch = '#'
                    }
                    else -> {
                        fg = 0
                        ch = ' '
                    }
                }

                if (fg != lastFg) {
                    if (fg == 0) {
                        sb.append(RESET_STYLE)
                    } else {
                        sb.append("\u001b[").append(fg).append('m')
                    }
                    lastFg = fg
                }
                sb.append(ch)
            }

            if (lastFg != 0) {
                sb.append(RESET_STYLE)
                lastFg = 0
            }
            sb.append("|\n")
        }

        val footerText = when {
            gameOver -> "CRASHED! A:Again"
            !started -> "A/Up:Flap"
            else -> ""
        }
        sb.append(formatBorderLine(BOARD_WIDTH, footerText, top = false))
        DriverStationDisplay.writeRawAnsi(sb.toString())
    }

    companion object {
        private const val BOARD_WIDTH = 24
        private const val BOARD_HEIGHT = 7
        private const val BIRD_X = 5
        private const val GAP_HEIGHT = 3
        private const val PIPE_SPACING = 9

        private const val TICK_SECONDS = 0.25
        private const val FLAP_VELOCITY = -1.25
        private const val GRAVITY = 0.55
        private const val MAX_FALL_VELOCITY = 1.4
        private const val JOYSTICK_FLAP_THRESHOLD = 0.5
    }
}
