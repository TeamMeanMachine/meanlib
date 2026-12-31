package org.team2471.frc.lib.control

import org.wpilib.command3.Trigger
import org.wpilib.command3.button.CommandXboxController
import org.wpilib.driverstation.GenericHID
import org.wpilib.driverstation.POVDirection

/** Extension functions for raw button values. */

inline val CommandXboxController.aButton: Boolean get() = this.controller.aButton
inline val CommandXboxController.bButton: Boolean get() = this.controller.bButton
inline val CommandXboxController.xButton: Boolean get() = this.controller.xButton
inline val CommandXboxController.yButton: Boolean get() = this.controller.yButton

inline val CommandXboxController.rightBumperButton: Boolean get() = this.controller.rightBumperButton
inline val CommandXboxController.leftBumperButton: Boolean get() = this.controller.leftBumperButton

/** Value of the 'view' button (overlapping squares). Old Xbox controllers called this the 'start' button */
inline val CommandXboxController.viewButton: Boolean get() = this.controller.viewButton
/** Value of the 'menu' button (3 lines). Old Xbox controllers called this the 'back' button */
inline val CommandXboxController.menuButton: Boolean get() = this.controller.menuButton

inline val CommandXboxController.xboxButton: Boolean get() = this.controller.xboxButton

/** Value of the [viewButton] button (overlapping squares), this is just a syntax rename for what we are used to. Old Xbox controllers called this the 'start' button */
inline val CommandXboxController.startButton: Boolean get() = this.viewButton

/** Value of the [viewButton] button (overlapping squares), this is just a syntax rename for what we are used to. Old Xbox controllers called this the 'start' button */
fun CommandXboxController.start(): Trigger = this.view()

/** Value of the [menuButton] button (3 lines), this is just a syntax rename for what we are used to. Old Xbox controllers called this the 'back' button */
inline val CommandXboxController.backButton: Boolean get() = this.menuButton

/** Value of the [menuButton] button (3 lines), this is just a syntax rename for what we are used to. Old Xbox controllers called this the 'back' button */
fun CommandXboxController.back(): Trigger = this.menu()

inline val CommandXboxController.rightStickButton: Boolean get() = this.controller.rightStickButton
inline val CommandXboxController.leftStickButton: Boolean get() = this.controller.leftStickButton

/** Gets the value of the + pov button (dpad) on the controller. */
inline val CommandXboxController.dpad: POVDirection get() = this.hid.hid.pov


inline val CommandXboxController.isConnected: Boolean get() = this.controller.isConnected

/**
 * Set the rumble output for the controller.
 *
 * @param value The value to set the rumble to.
 * @param rumbleType The rumble type to set the rumble to, can specify multiple at the same time.
 *
 * **LEFT_RUMBLE** - On most, this is the low-frequency motor.
 *
 * **RIGHT_RUMBLE** - On most, this is the high-frequency motor.
 *
 * **LEFT_TRIGGER_RUMBLE**
 *
 * **RIGHT_TRIGGER_RUMBLE**
 *
 */
fun CommandXboxController.setRumble(value: Double, vararg rumbleType: GenericHID.RumbleType = arrayOf(GenericHID.RumbleType.RIGHT_RUMBLE, GenericHID.RumbleType.LEFT_RUMBLE)) {
    rumbleType.forEach { this.controller.hid.setRumble(it, value) }
}
