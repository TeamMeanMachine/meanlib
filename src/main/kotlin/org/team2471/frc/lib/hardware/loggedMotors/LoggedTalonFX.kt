package org.team2471.frc.lib.hardware.loggedMotors

import com.ctre.phoenix6.BaseStatusSignal
import com.ctre.phoenix6.CANBus
import com.ctre.phoenix6.hardware.TalonFX
import org.team2471.frc.lib.units.volts
import org.littletonrobotics.junction.Logger
import org.team2471.frc.lib.environment.isReplay
import org.team2471.frc.lib.environment.isSim
import org.team2471.frc.lib.hardware.loggedMotors.LoggedTalonFXS
import org.team2471.frc.lib.units.radians
import org.team2471.frc.lib.units.radiansPerSecond
import org.team2471.frc.lib.units.radiansPerSecondSquared
import org.wpilib.hardware.bus.CANPort
import org.wpilib.math.system.DCMotor
import org.wpilib.math.system.Models
import org.wpilib.simulation.DCMotorSim

/**
 * Wrapper for [TalonFX] that supports replay and simulation when [configSim] is called.
 *
 * @param id The CAN ID of the motor.
 * @param canBus The CAN bus to use. Defaults to roboRIO or if null.
 *
 * @see TalonFX
 * @see DCMotorSim
 */
class LoggedTalonFX(id: Int, canBus: CANBus): TalonFX(id, canBus), LoggedMotor {
    private var motor: DCMotor? = null
    private var motorPhysicsSim: DCMotorSim? = null

    val loggedInputs = MotorInputsAutoLogged()

    private val positionStatusSignal = getPosition(false) // Refresh = false to avoid an initial CAN error in sim. Gets refreshed in periodic.
    private val velocityStatusSignal = getVelocity(false)
    private val accelerationStatusSignal = getAcceleration(false)
    private val supplyVoltageStatusSignal = getSupplyVoltage(false)
    private val loggingStatusSignals = listOf(positionStatusSignal, velocityStatusSignal, accelerationStatusSignal, supplyVoltageStatusSignal)

    constructor(id: Int, canPort: CANPort): this(id, CANBus(canPort))

    init {
        MasterMotor.addMotor(this)
    }

    override fun configSim(motor: DCMotor, moi: Double) {
        if (isSim) {
            this.motor = motor
            motorPhysicsSim = DCMotorSim(Models.singleJointedArmFromPhysicalConstants(this.motor, moi, 1.0), this.motor).apply {
                setState(0.0, 0.0)
            }
        }
    }

    override fun periodic() {
        if (isReplay) {
            // Apply replayed motor values
            simState.setRawRotorPosition(loggedInputs.angularPosition)
            simState.setRotorVelocity(loggedInputs.angularVelocity)
            simState.setRotorAcceleration(loggedInputs.angularAcceleration)
            simState.setSupplyVoltage(loggedInputs.supplyVoltage)
        } else {
            // If in simulation, simulate the motor values
            if (motorPhysicsSim != null) {
                // Update motor sim
                motorPhysicsSim!!.inputVoltage = simState.motorVoltage
                motorPhysicsSim!!.update(0.01)
                // Apply to talonFXSim
                simState.setRawRotorPosition(motorPhysicsSim!!.angularPosition.radians)
                simState.setRotorVelocity(motorPhysicsSim!!.angularVelocity.radiansPerSecond)
                simState.setRotorAcceleration(motorPhysicsSim!!.angularAcceleration.radiansPerSecondSquared)
                simState.setSupplyVoltage(12.0.volts) // We have no battery sim
            }

            // Log motor outputs
            BaseStatusSignal.refreshAll(loggingStatusSignals)
            loggedInputs.angularPosition = positionStatusSignal.value
            loggedInputs.angularVelocity = velocityStatusSignal.value
            loggedInputs.angularAcceleration = accelerationStatusSignal.value
            loggedInputs.supplyVoltage = supplyVoltageStatusSignal.value
        }
        Logger.processInputs("Motors/TalonFX $deviceID ${network.name}", loggedInputs)
    }
}