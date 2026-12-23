package org.team2471.frc.lib.hardware.loggedMotors

import org.wpilib.math.system.DCMotor

interface LoggedMotor {
    /**
     * Configure the simulation to have accurate values.
     * @param motor The type of [DCMotor] motor to sim.
     * @param moi The mechanism-side moment of inertia in kg-m^2.
     * @param minPosition Minimum mechanism position in radians.
     * @param maxPosition Maximum mechanism position in radians.
     *
     * Talon simulations derive gearing and motor direction from the applied motor configuration.
     * @see DCMotor
     */
    fun configSim(
        motor: DCMotor,
        moi: Double,
        minPosition: Double = Double.NEGATIVE_INFINITY,
        maxPosition: Double = Double.POSITIVE_INFINITY
    )
    fun periodic()
}