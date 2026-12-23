package org.team2471.frc.lib.hardware.loggedMotors

import com.ctre.phoenix6.BaseStatusSignal
import com.ctre.phoenix6.CANBus
import com.ctre.phoenix6.configs.TalonFXSConfiguration
import com.ctre.phoenix6.hardware.TalonFXS
import com.ctre.phoenix6.signals.InvertedValue
import org.littletonrobotics.junction.Logger
import org.team2471.frc.lib.environment.LOOP_PERIOD
import org.team2471.frc.lib.environment.isReplay
import org.team2471.frc.lib.environment.isSim
import org.team2471.frc.lib.units.radians
import org.team2471.frc.lib.units.asRadians
import org.team2471.frc.lib.units.radiansPerSecond
import org.team2471.frc.lib.units.radiansPerSecondSquared
import org.team2471.frc.lib.units.volts
import org.wpilib.hardware.bus.CANPort
import org.wpilib.math.system.DCMotor
import org.wpilib.math.system.Models
import org.wpilib.simulation.DCMotorSim

/**
 * Wrapper for [TalonFXS] that supports replay and simulation when [configSim] is called.
 *
 * @param id The CAN ID of the motor.
 * @param canBus The CAN bus to use. Defaults to roboRIO or if null.
 *
 * @see TalonFXS
 * @see DCMotorSim
 */
class LoggedTalonFXS(id: Int, canBus: CANBus): TalonFXS(if (id == -1 && isSim) MasterMotor.numMotors else id, if (id == -1 && isSim) CANBus("DummyMotors") else canBus), LoggedMotor { // ID of -1 is disabled in real life but enabled in sim.
    private var motorPhysicsSim: DCMotorSim? = null
    private var simGearing = 1.0
    private var simDirectionSign = 1.0
    private var simMinPosition = Double.NEGATIVE_INFINITY
    private var simMaxPosition = Double.POSITIVE_INFINITY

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

    override fun configSim(
        motor: DCMotor,
        moi: Double,
        minPosition: Double,
        maxPosition: Double
    ) {
        require(moi > 0.0) { "Simulation moment of inertia must be positive." }
        require(minPosition < maxPosition) { "Simulation position limits must be ordered." }
        simMinPosition = minPosition
        simMaxPosition = maxPosition

        if (isSim || isReplay) {
            val configuration = TalonFXSConfiguration()
            val status = configurator.refresh(configuration)
            check(status.isOK) {
                "Failed to read TalonFXS $deviceID configuration for simulation: ${status.description}"
            }
            simGearing = configuration.ExternalFeedback.RotorToSensorRatio *
                configuration.ExternalFeedback.SensorToMechanismRatio
            require(simGearing > 0.0) { "TalonFXS $deviceID has an invalid simulation gear ratio." }
            simDirectionSign = if (configuration.MotorOutput.Inverted == InvertedValue.Clockwise_Positive) -1.0 else 1.0
        }

        if (isSim) {
            motorPhysicsSim = DCMotorSim(Models.angularPositionFromPhysicalConstants(motor, moi, simGearing), motor).apply {
                setState(0.0, 0.0)
            }
        }
    }

    override fun periodic() {
        if (isReplay) {
            // Apply replayed motor values
            simState.setRawRotorPosition(loggedInputs.angularPosition * simGearing * simDirectionSign)
            simState.setRotorVelocity(loggedInputs.angularVelocity * simGearing * simDirectionSign)
            simState.setRotorAcceleration(loggedInputs.angularAcceleration * simGearing * simDirectionSign)
            simState.setSupplyVoltage(loggedInputs.supplyVoltage)
        } else {
            // If in simulation, simulate the motor values
            if (motorPhysicsSim != null) {
                // Update motor sim
                motorPhysicsSim!!.inputVoltage = simState.motorVoltage * simDirectionSign
                motorPhysicsSim!!.update(LOOP_PERIOD)
                val position = motorPhysicsSim!!.angularPosition.radians
                val limitedPosition = position.coerceIn(simMinPosition.radians, simMaxPosition.radians)
                if (limitedPosition != position) {
                    motorPhysicsSim!!.setState(limitedPosition.asRadians, 0.0)
                }
                // Apply to talonFXSim
                simState.setRawRotorPosition((motorPhysicsSim!!.angularPosition * simGearing * simDirectionSign).radians)
                simState.setRotorVelocity((motorPhysicsSim!!.angularVelocity * simGearing * simDirectionSign).radiansPerSecond)
                simState.setRotorAcceleration((motorPhysicsSim!!.angularAcceleration * simGearing * simDirectionSign).radiansPerSecondSquared)
                simState.setSupplyVoltage(12.0.volts) // We have no battery sim
            }

            // Log motor outputs
            BaseStatusSignal.refreshAll(loggingStatusSignals)
            loggedInputs.angularPosition = positionStatusSignal.value
            loggedInputs.angularVelocity = velocityStatusSignal.value
            loggedInputs.angularAcceleration = accelerationStatusSignal.value
            loggedInputs.supplyVoltage = supplyVoltageStatusSignal.value
        }
        Logger.processInputs("Motors/TalonFXS $deviceID ${network.name}", loggedInputs)
    }
}