package org.team2471.frc.lib.whimsy

import org.wpilib.command3.button.CommandXboxController
import org.wpilib.driverstation.DriverStationDisplay
import org.wpilib.opmode.OpMode
import org.wpilib.opmode.Utility
import org.wpilib.system.Timer
import kotlin.math.abs
import kotlin.random.Random

/**
 * Utility OpMode that runs a Snake game on the 2027 Driver Station display while disabled.
 * Sized to fit within a 26x9 character viewport using uniform ASCII 2-space cells (12x7 playable grid).
 * Controls: driverController left or right joystick to steer, joystick or A button to restart after game over.
 */
@Utility(name = "snake")
class SnakeOpMode @JvmOverloads constructor(
    private val controller: CommandXboxController = CommandXboxController(0),
    private val restoreDisplayText: () -> String = { "" }
) : OpMode {
    private data class Point(val x: Int, val y: Int)

    private enum class Direction(val dx: Int, val dy: Int) {
        UP(0, -1),
        DOWN(0, 1),
        LEFT(-1, 0),
        RIGHT(1, 0);

        fun isOpposite(other: Direction): Boolean = dx == -other.dx && dy == -other.dy
    }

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
    private var displayActive = false

    init {
        DriverStationDisplay.setMode(DriverStationDisplay.Mode.RawAnsi)
        displayActive = true
        resetGame()
        render(fullClear = true)
    }

    override fun disabledPeriodic() {
        val now = Timer.getTimestamp()
        val inputDir = readJoystickDirection()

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

    override fun close() {
        if (!displayActive) return
        displayActive = false
        // Restore directly with ANSI before switching back to Line mode so it updates immediately
        // even if less than DriverStationDisplay's 230 ms throttle window has elapsed.
        val restored = restoreDisplayText()
        if (restored.isNotEmpty()) {
            DriverStationDisplay.writeRawAnsi("$CLEAR_DISPLAY$restored$RESET_STYLE\n")
        } else {
            DriverStationDisplay.clearRaw()
        }
        DriverStationDisplay.setMode(DriverStationDisplay.Mode.Line)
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

    private fun readJoystickDirection(): Direction? {
        val leftX = controller.leftX
        val leftY = controller.leftY
        val useLeft = abs(leftX) >= JOYSTICK_DEADBAND || abs(leftY) >= JOYSTICK_DEADBAND
        val x = if (useLeft) leftX else controller.rightX
        val y = if (useLeft) leftY else controller.rightY

        if (abs(x) < JOYSTICK_DEADBAND && abs(y) < JOYSTICK_DEADBAND) {
            return null
        }

        return if (abs(x) >= abs(y)) {
            if (x > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (y > 0) Direction.DOWN else Direction.UP
        }
    }

    private fun render(fullClear: Boolean) {
        val head = snake.first()
        val body = snake.toHashSet()
        val sb = StringBuilder(512)

        sb.append(if (fullClear) CLEAR_DISPLAY else "$RESET_STYLE$CURSOR_HOME")

        // Line 1: top border with integrated score header (exact width: 26 chars).
        sb.append(formatBorderLine("SNAKE S:$score B:$highScore", top = true)).append('\n')

        // Lines 2..8: 7 rows x 12 square ASCII cells (each cell is 2 chars wide).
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

        // Line 9: bottom border with status on game over/win (exact width: 26 chars).
        val footerText = when {
            won -> "YOU WIN! A/Stick"
            gameOver -> "GAME OVER! A/Stick"
            else -> ""
        }
        sb.append(formatBorderLine(footerText, top = false))

        DriverStationDisplay.writeRawAnsi(sb.toString())
    }

    private fun formatBorderLine(label: String, top: Boolean): String {
        val corner = '+'
        val fill = '-'
        val innerWidth = BOARD_WIDTH * CELL_WIDTH
        if (label.isEmpty()) {
            return corner + fill.toString().repeat(innerWidth) + corner
        }
        val clipped = if (label.length > innerWidth - 2) label.substring(0, innerWidth - 2) else label
        val text = " $clipped "
        val remaining = (innerWidth - text.length).coerceAtLeast(0)
        val leftPad = if (top) 1.coerceAtMost(remaining) else remaining / 2
        val rightPad = remaining - leftPad
        return "$corner${fill.toString().repeat(leftPad)}$text${fill.toString().repeat(rightPad)}$corner"
    }

    companion object {
        // Total rendered viewport: 26 chars wide x 9 lines tall.
        private const val BOARD_WIDTH = 12
        private const val BOARD_HEIGHT = 7
        private const val CELL_WIDTH = 2

        private const val JOYSTICK_DEADBAND = 0.4
        private const val BASE_STEP_SECONDS = 0.30
        private const val MIN_STEP_SECONDS = 0.18
        private const val SPEEDUP_PER_POINT_SECONDS = 0.005
        private const val RESTART_COOLDOWN_SECONDS = 0.5

        private const val CLEAR_DISPLAY = "\u001b[0m\u001b[2J\u001b[H"
        private const val CURSOR_HOME = "\u001b[H"
        private const val RESET_STYLE = "\u001b[0m"
    }
}
