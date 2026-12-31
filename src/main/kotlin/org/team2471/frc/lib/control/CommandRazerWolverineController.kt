package org.team2471.frc.lib.control

import org.wpilib.command3.Trigger
import org.wpilib.command3.button.CommandXboxController
import org.wpilib.driverstation.POVDirection

/**
 * Custom extension class of a [CommandXboxController] for the Razer Wolverine controller, with custom rebinding inside the Razer software. The controller bindings should be configured accurately for this class to work.
 *
 * The two left/right "claw grip" buttons (small ones at top, M1, M2) are bound to the L/R *stick buttons*. (Buttons that activate when you press the stick in)
 *
 * The back paddles are bounded to the dpad buttons. Where:
 *
 * - Upper Left: `dpad == POVDirection.UP`
 * - Lower Left: `dpad == POVDirection.LEFT`
 * - Lower Right: `dpad == POVDirection.DOWN`
 * - Upper Right: `dpad == POVDirection.RIGHT`
 *
 * (dpad cardinal directions rotated 45° counterclockwise)
 */
class CommandRazerWolverineController(port: Int): CommandXboxController(port) {

    // BUTTON GETTERS
    /**
     * Gets the Top Left Small Button on the Razer Wolverine controller.
     *
     * (Same as [leftStickButton] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    val leftClawGripButton: Boolean get() = leftStickButton

    /**
     * Gets the Top Right Small Button on the Razer Wolverine controller.
     *
     * (Same as [rightStickButton] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    val rightClawGripButton: Boolean get() = rightStickButton

    /**
     * Gets the Backside Upper Right Paddle on the Razer Wolverine controller.
     *
     * (Same as `dpad == POVDirection.RIGHT` from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    val upperRightPaddleButton: Boolean get() = dpad == POVDirection.RIGHT

    /**
     * Gets the Backside Upper Left Paddle on the Razer Wolverine controller.
     *
     * (Same as `dpad == POVDirection.UP` from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    val upperLeftPaddleButton: Boolean get() = dpad == POVDirection.UP

    /**
     * Gets the Backside Lower Right Paddle on the Razer Wolverine controller.
     *
     * (Same as `dpad == POVDirection.DOWN` from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    val lowerRightPaddleButton: Boolean get() = dpad == POVDirection.DOWN

    /**
     * Gets the Backside Lower Left Paddle on the Razer Wolverine controller.
     *
     * (Same as `dpad == POVDirection.LEFT` from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    val lowerLeftPaddleButton: Boolean get() = dpad == POVDirection.LEFT

    // TRIGGERS

    /**
     * Constructs a Trigger instance around the [leftClawGripButton] digital signal on the Razer Wolverine controller.
     *
     * (Same as [leftStick] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    fun leftClawGrip(): Trigger = leftStick()

    /**
     * Constructs a Trigger instance around the [rightClawGripButton] digital signal on the Razer Wolverine controller.
     *
     * (Same as [rightStick] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    fun rightClawGrip(): Trigger = rightStick()


    /**
     * Constructs a Trigger instance around the [upperLeftPaddleButton] digital signal on the Razer Wolverine controller.
     *
     * (Same as [dpadUp] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    fun upperLeftPaddle(): Trigger = dpadUp()

    /**
     * Constructs a Trigger instance around the [upperRightPaddleButton] digital signal on the Razer Wolverine controller.
     *
     * (Same as [dpadRight] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    fun upperRightPaddle(): Trigger = dpadRight()

    /**
     * Constructs a Trigger instance around the [lowerLeftPaddleButton] digital signal on the Razer Wolverine controller.
     *
     * (Same as [dpadLeft] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    fun lowerLeftPaddle(): Trigger = dpadLeft()

    /**
     * Constructs a Trigger instance around the [lowerRightPaddleButton] digital signal on the Razer Wolverine controller.
     *
     * (Same as [dpadDown] from custom controller bindings. Check Razer Synapse software to verify button bindings)
     */
    fun lowerRightPaddle(): Trigger = dpadDown()
}