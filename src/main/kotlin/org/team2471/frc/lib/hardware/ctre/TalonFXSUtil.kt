package org.team2471.frc.lib.hardware.ctre

import com.ctre.phoenix6.configs.CurrentLimitsConfigs
import com.ctre.phoenix6.configs.MotionMagicConfigs
import com.ctre.phoenix6.configs.TalonFXSConfiguration
import com.ctre.phoenix6.controls.Follower
import com.ctre.phoenix6.hardware.TalonFXS
import com.ctre.phoenix6.hardware.core.CoreTalonFXS
import com.ctre.phoenix6.signals.ExternalFeedbackSensorSourceValue
import com.ctre.phoenix6.signals.MotorAlignmentValue
import com.ctre.phoenix6.signals.GravityTypeValue
import com.ctre.phoenix6.signals.InvertedValue
import com.ctre.phoenix6.signals.NeutralModeValue
import com.ctre.phoenix6.signals.StaticFeedforwardSignValue
import org.wpilib.driverstation.DriverStationErrors
import kotlinx.coroutines.GlobalScope
import org.team2471.frc.lib.environment.isReal
import org.team2471.frc.lib.hardware.CANDevice

/**
 * Add a follower to the main motor and applies the master's configuration.
 *
 * MUST call this function AFTER configuring the master motor.
 * If the master motor's configuration changes after this function is called, the follower configuration will NOT update to match the master motor.
 *
 * (If you need to change both configurations, create another [TalonFXS] object for the follower and apply configuration to both)
 *
 * @param followerID The CAN ID of a [TalonFXS] follower motor.
 * @param motorAlignment Relationship between this motor and the master motor direction.
 *
 * @see Follower
 * @see MotorAlignmentValue
 */
fun TalonFXS.addFollower(followerID: Int, motorAlignment: MotorAlignmentValue = MotorAlignmentValue.Aligned) {
    try {
        val follower = TalonFXS(followerID, network)
        val masterConfig = TalonFXSConfiguration()
        val isSuccessful = PhoenixUtil.tryUntilOk(5) { this.configurator.refresh(masterConfig) } // Get motor configuration parameters
        if (!isSuccessful) throw Exception("Failed to add follower, could not refresh config for id ${this.deviceID}")
        follower.configurator.apply(masterConfig)
        follower.setControl(Follower(deviceID, motorAlignment))
    } catch (e: Exception) {
        DriverStationErrors.reportError("Failed to add follower to $deviceID: ${e.message}", true)
    }
}

/**
 * Add a follower to the main motor and applies the master's configuration.
 *
 * Make sure to call this function AFTER configuring the master motor.
 * If the master motor's configuration changes after this function is called, the follower configuration will NOT update to match the master motor.
 *
 * @param follower The follower motor.
 * @param motorAlignment Relationship between this motor and the master motor direction.
 *
 * @see Follower
 * @see MotorAlignmentValue
 */
fun TalonFXS.addFollower(follower: TalonFXS, motorAlignment: MotorAlignmentValue = MotorAlignmentValue.Aligned) = this.addFollower(follower.deviceID, motorAlignment)

/**
 * Add a follower to the main motor and applies the master's configuration.
 *
 * Make sure to call this function AFTER configuring the master motor.
 * If the master motor's configuration changes after this function is called, the follower configuration will NOT update to match the master motor.
 *
 * @param follower The follower motor.
 * @param motorAlignment Relationship between this motor and the master motor direction.
 *
 * @see Follower
 * @see MotorAlignmentValue
 */
fun TalonFXS.addFollower(follower: CANDevice, motorAlignment: MotorAlignmentValue = MotorAlignmentValue.Aligned) = this.addFollower(follower.id, motorAlignment)

/**
 * Set the supply current limits.
 * @param continuousLimit the continuous allowable limit
 * @param peakLimit the maximum possible current the motor can draw.
 * @param peakDuration amount of seconds the motor limits to [peakLimit], then it will limit to [continuousLimit]
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.currentLimits(continuousLimit: Double, peakLimit: Double, peakDuration: Double): TalonFXSConfiguration {
    this.CurrentLimits.apply {
        SupplyCurrentLimit = peakLimit
        SupplyCurrentLowerLimit = continuousLimit
        SupplyCurrentLowerTime = peakDuration
        SupplyCurrentLimitEnable = true
    }
    return this
}

/**
 * Set the supply current peak limit only.
 * @param peakLimit the maximum possible current the motor can draw.
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.currentLimits(peakLimit: Double): TalonFXSConfiguration {
    this.CurrentLimits.apply {
        SupplyCurrentLimit = peakLimit
        SupplyCurrentLimitEnable = true
    }
    return this
}

/**
 * Set the stator current limits.
 * @param peakLimit the maximum possible current the motor can draw.
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.statorCurrentLimit(peakLimit: Double): TalonFXSConfiguration {
    this.CurrentLimits.apply {
        StatorCurrentLimit = peakLimit
        StatorCurrentLimitEnable = true
    }
    return this
}

/**
 * Motor will update its position and velocity whenever the CANcoder publishes its information on the CAN bus.
 * The motor's internal rotor will not be used.
 *
 * @param encoderID CAN ID of the CANcoder on the same CAN bus as the motor.
 * @param motorToSensorRatio number of motor rotations for 1 CANcoder rotation.
 * @param sensorToMechanismRatio number of sensor rotations for 1 mechanism rotation.
 *
 * @see ExternalFeedbackSensorSourceValue.RemoteCANcoder
 * @see fusedCANCoder
 * @see alternateFeedbackSensor
 *
 * @author Justin likes "Remote" modes better than "Fused." Test both but start with RemoteCANCoder.
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.remoteCANCoder(encoderID: Int, motorToSensorRatio: Double, sensorToMechanismRatio: Double = 1.0): TalonFXSConfiguration =
    alternateFeedbackSensor(encoderID, ExternalFeedbackSensorSourceValue.RemoteCANcoder, motorToSensorRatio, sensorToMechanismRatio)

/**
 * Motor will fuse its position and velocity with another CANcoder. Slow speed will use CANcoder, fast speed will use motor rotor.
 *
 * Make sure the motor and encoder move in the same direction.
 *
 * @param encoderID CAN ID of the CANcoder on the same CAN bus as the motor.
 * @param motorToSensorRatio number of motor rotations for 1 CANcoder rotation.
 * @param sensorToMechanismRatio number of sensor rotations for 1 mechanism rotation.
 *
 * @see ExternalFeedbackSensorSourceValue.FusedCANcoder
 * @see remoteCANCoder
 * @see alternateFeedbackSensor
 *
 * @author Justin likes "Remote" modes better than "Fused." Test both but start with RemoteCANCoder.
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.fusedCANCoder(encoderID: Int, motorToSensorRatio: Double, sensorToMechanismRatio: Double = 1.0): TalonFXSConfiguration =
    alternateFeedbackSensor(encoderID, ExternalFeedbackSensorSourceValue.FusedCANcoder, motorToSensorRatio, sensorToMechanismRatio)

/**
 * Sets the configs that affect the feedback sensor of this motor. Aka: What it will think its own position/velocity is.
 * Useful for eliminating control error between the motor and the mechanism.
 *
 * This will automatically apply any gear ratio you put in, causing the motor to be in the "mechanism perspective".
 * In simulation and replay, it uses the integrated rotor sensor and combines both ratios.
 *
 * @param encoderID CAN ID of the feedback device on the same CAN bus as the motor.
 * @param feedbackSensorSource the type of feedback device.
 * @param motorToSensorRatio number of motor rotations for 1 feedback device rotation.
 * @param sensorToMechanismRatio number of sensor rotations for 1 mechanism rotation.
 *
 * @see ExternalFeedbackSensorSourceValue
 * @see TalonFXSConfiguration.ExternalFeedback
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.alternateFeedbackSensor(encoderID: Int, feedbackSensorSource: ExternalFeedbackSensorSourceValue, motorToSensorRatio: Double, sensorToMechanismRatio: Double = 1.0): TalonFXSConfiguration {
    if (isReal) {
        this.ExternalFeedback.apply {
            ExternalFeedbackSensorSource = feedbackSensorSource
            FeedbackRemoteSensorID = encoderID
            RotorToSensorRatio = motorToSensorRatio
            SensorToMechanismRatio = sensorToMechanismRatio
        }
    } else {
        require(motorToSensorRatio > 0.0 && sensorToMechanismRatio > 0.0) { "Feedback ratios must be positive." }
        useRotorFeedbackSensor()
        this.ExternalFeedback.SensorToMechanismRatio = motorToSensorRatio * sensorToMechanismRatio
    }
    return this
}

/**
 * Use the motor rotor as the feedback sensor.
 *
 * Changes the RotorToSensorRatio to 1.0, doesn't modify the SensorToMechanismRatio.
 *
 * @see alternateFeedbackSensor
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.useRotorFeedbackSensor(): TalonFXSConfiguration {
    this.ExternalFeedback.apply {
        ExternalFeedbackSensorSource = ExternalFeedbackSensorSourceValue.Commutation
        RotorToSensorRatio = 1.0
    }
    return this
}

/**
 * The ratio of sensor rotations to the mechanism's output, where a ratio greater than 1 is a reduction.
 *
 * This is equivalent to the mechanism's gear ratio if the sensor is located on the input of a gearbox. If sensor is on the output of a gearbox, then this is typically set to 1.
 *
 * @param sensorToMechanismRatio The ratio of sensor rotations to the mechanism's output. Defaults to 1.
 *
 * @see TalonFXSConfiguration.Feedback
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.sensorToMechanismRatio(sensorToMechanismRatio: Double): TalonFXSConfiguration {
    this.ExternalFeedback.SensorToMechanismRatio = sensorToMechanismRatio
    return this
}

/**
 * The ratio of sensor rotations to the mechanism's output, where a ratio greater than 1 is a reduction.
 *
 * This is equivalent to the mechanism's gear ratio if the sensor is located on the input of a gearbox. If sensor is on the output of a gearbox, then this is typically set to 1.
 */
fun TalonFXSConfiguration.getSensorToMechanismRatio(): Double = this.ExternalFeedback.SensorToMechanismRatio

/**
 * The ratio of motor rotor rotations to remote sensor rotations, where a ratio greater than 1 is a reduction.
 *
 * @param rotorToSensorRatio The ratio of motor rotor rotations to feedback sensor rotations. Defaults to 1.
 *
 * @see TalonFXSConfiguration.Feedback
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.rotorToSensorRatio(rotorToSensorRatio: Double): TalonFXSConfiguration {
    this.ExternalFeedback.RotorToSensorRatio = rotorToSensorRatio
    return this
}

/**
 * The ratio of motor rotor rotations to remote sensor rotations, where a ratio greater than 1 is a reduction.
 */
fun TalonFXSConfiguration.getRotorToSensorRatio(): Double = this.ExternalFeedback.RotorToSensorRatio

/**
 * Wrap differential difference position error within [-0.5, +0.5) mechanism rotations.
 *
 * @param continuousWrap Whether to wrap the position error. Defaults to false
 *
 * @see ClosedLoopGeneral
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.continuousCloseLoopWrap(continuousWrap: Boolean): TalonFXSConfiguration {
    this.ClosedLoopGeneral.ContinuousWrap = continuousWrap
    return this
}

/**
 * Set whether the motor should be inverted.
 *
 * True - Clockwise_Positive
 *
 * False - CounterClockwise_Positive (Factory Default)
 *
 * @param invert whether to invert the motor
 *
 * @see InvertedValue.CounterClockwise_Positive
 * @see InvertedValue.Clockwise_Positive
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.inverted(invert: Boolean): TalonFXSConfiguration =
    this.inverted(if (invert) InvertedValue.Clockwise_Positive else InvertedValue.CounterClockwise_Positive)


/**
 * Set which direction is positive for the motor.
 *
 * CounterClockwise_Positive (Factory Default)
 *
 * @param invertedValue determines the positive direction of the motor.
 *
 * @see InvertedValue.CounterClockwise_Positive
 * @see InvertedValue.Clockwise_Positive
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.inverted(invertedValue: InvertedValue): TalonFXSConfiguration {
    this.MotorOutput.Inverted =  invertedValue
    return this
}

/**
 * Set motor neutral mode to brake.
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.brakeMode(): TalonFXSConfiguration {
    this.MotorOutput.NeutralMode = NeutralModeValue.Brake
    return this
}

/**
 * Set motor neutral mode to coast.
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.coastMode(): TalonFXSConfiguration {
    this.MotorOutput.NeutralMode = NeutralModeValue.Coast
    return this
}

/**
 * Set the proportional gain.
 *
 * @see Slot0
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.p(p: Double, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.kP = p
        2 -> this.Slot2.kP = p
        else -> this.Slot0.kP = p
    }
    return this
}

/**
 * Set the derivative gain.
 *
 * @see Slot0
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.d(d: Double, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.kD = d
        2 -> this.Slot2.kD = d
        else -> this.Slot0.kD = d
    }
    return this
}

/**
 * Set the integral gain.
 *
 * @see Slot0
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.i(i: Double, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.kI = i
        2 -> this.Slot2.kI = i
        else -> this.Slot0.kI = i
    }
    return this
}

/**
 * Set the static feedforward gain.
 *
 * @see StaticFeedforwardSignValue.UseClosedLoopSign
 * @see StaticFeedforwardSignValue.UseVelocitySign
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.s(s: Double, staticFeedforwardSign: StaticFeedforwardSignValue, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.apply{ kS = s; StaticFeedforwardSign = staticFeedforwardSign }
        2 -> this.Slot2.apply{ kS = s; StaticFeedforwardSign = staticFeedforwardSign }
        else -> this.Slot0.apply{ kS = s; StaticFeedforwardSign = staticFeedforwardSign }
    }
    return this
}

/**
 * Set the velocity feedforward gain.
 *
 * @see Slot0
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.v(v: Double, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.kV = v
        2 -> this.Slot2.kV = v
        else -> this.Slot0.kV = v
    }
    return this
}

/**
 * Set the acceleration feedforward gain.
 *
 * @see Slot0
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.a(a: Double, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.kA = a
        2 -> this.Slot2.kA = a
        else -> this.Slot0.kA = a
    }
    return this
}

/**
 * Set the gravity feedforward/feedback gain.
 *
 * @see GravityTypeValue.Elevator_Static
 * @see GravityTypeValue.Arm_Cosine
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.g(g: Double, gravityType: GravityTypeValue, slotNumber: Int = 0): TalonFXSConfiguration {
    when (slotNumber) {
        1 -> this.Slot1.apply {
            kG = g
            GravityType = gravityType
        }
        2 -> this.Slot2.apply {
            kG = g
            GravityType = gravityType
        }
        else -> this.Slot0.apply {
            kG = g
            GravityType = gravityType
        }
    }
    return this
}

/**
 * Configure the motion magic cruse velocity, acceleration, and optional jerk.
 *
 * @see MotionMagic
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.motionMagic(cruseVelocity: Double, acceleration: Double, jerk: Double? = null): TalonFXSConfiguration {
    this.MotionMagic.apply {
        MotionMagicCruiseVelocity = cruseVelocity
        MotionMagicAcceleration = acceleration
        if (jerk != null) MotionMagicJerk = jerk
    }
    return this
}

/**
 * Configure the motion magic expo configs.
 *
 * @see MotionMagic
 * @see MotionMagicConfigs.MotionMagicExpo_kV
 * @see MotionMagicConfigs.MotionMagicExpo_kA
 * @see MotionMagicConfigs.MotionMagicCruiseVelocity
 */
@IgnorableReturnValue
fun TalonFXSConfiguration.motionMagicExpo(expoKV: Double, expoKA: Double, maxVelocity: Double? = null): TalonFXSConfiguration {
    this.MotionMagic.apply {
        MotionMagicExpo_kV = expoKV
        MotionMagicExpo_kA = expoKA
        if (maxVelocity != null) MotionMagicCruiseVelocity = maxVelocity
    }
    return this
}

/**
 * A backing safe call to set the brake mode of the motor.
 * This function will finish instantly, but the motor will take longer (>100 ms) to apply the change.
 * Preferably do not put this in a loop.
 * @see configNeutralMode
 * @see GlobalScope
 */
fun TalonFXS.brakeMode() {
    if (isReal) {
        PhoenixUtil.runOnBackgroundThread {
            this.configNeutralMode(NeutralModeValue.Brake)
        }
    }
}

/**
 * A backing safe call to set the coast mode of the motor.
 * This function will finish instantly, but the motor will take longer (>100 ms) to apply the change.
 * Preferably do not put this in a loop.
 * @see configNeutralMode
 */
fun TalonFXS.coastMode() {
    if (isReal) {
        PhoenixUtil.runOnBackgroundThread {
            this.configNeutralMode(NeutralModeValue.Coast)
        }
    }
}

/**
 * A backing safe call to set the current limits of the motor.
 * This function will finish instantly, but the motor will take longer (>100 ms) to apply the change.
 *
 * Preferably do not put this in a loop, this launches a new thread.
 * @see modifyCurrentLimits
 * @see CurrentLimitsConfigs
 */
fun CoreTalonFXS.modifyCurrentLimitsAsync(continuousLimit: Double? = null, peakCurrentLimit: Double? = null, peakCurrentDuration: Double? = null) {
    PhoenixUtil.runOnBackgroundThread {
        modifyCurrentLimits(continuousLimit, peakCurrentLimit, peakCurrentDuration)
    }
}

/**
 * Gets the current configuration of the motor and modifies the current limits specified.
 * This function is backing, so it will wait for (>100 ms) to apply the change.
 * @see modifyCurrentLimitsAsync for non-backing call
 * @see CurrentLimitsConfigs
 */
fun CoreTalonFXS.modifyCurrentLimits(continuousLimit: Double? = null, peakCurrentLimit: Double? = null, peakCurrentDuration: Double? = null) {
    this.modifyConfiguration {
        currentLimits(
            peakCurrentLimit ?: CurrentLimits.SupplyCurrentLimit,
            continuousLimit ?: CurrentLimits.SupplyCurrentLowerLimit,
            peakCurrentDuration ?: CurrentLimits.SupplyCurrentLowerTime
        )
    }
}

/**
 * Modifies the configuration currently on the motor.
 *
 * Async version is non-backing, runs on a background thread.
 *
 * @param overrides provide a block to modify the configuration before it gets sent to the device.
 *
 * @see applyConfiguration
 */
fun CoreTalonFXS.modifyConfigurationAsync(overrides: TalonFXSConfiguration.() -> Unit) {
    PhoenixUtil.runOnBackgroundThread {
        this.modifyConfiguration(overrides)
    }
}

/**
 * Modifies the configuration currently on the motor.
 *
 * @param overrides provide a block to modify the configuration before it gets sent to the device.
 *
 * @see applyConfiguration
 */
@IgnorableReturnValue
fun CoreTalonFXS.modifyConfiguration(overrides: TalonFXSConfiguration.() -> Unit): Boolean {
    val configuration = this.getConfiguration().apply(overrides) // Apply overrides to the config
    // Send config to motor.
    if (!this.applyConfiguration(configuration)) {
        DriverStationErrors.reportError("Failed to modify configuration for motor id ${this.deviceID}", true)
        println("Failed to modify configuration for motor id ${this.deviceID}")
        return false
    }
    return true
}

fun CoreTalonFXS.getConfiguration(): TalonFXSConfiguration {
    // Construct factory default configuration.
    val config = TalonFXSConfiguration()
    // Refresh config with what the motor has
    val isSuccessful = PhoenixUtil.tryUntilOk(5) { this.configurator.refresh(config) }
    // Give warning if configuration could not be retrieved
    if (!isSuccessful) {
        DriverStationErrors.reportError("Failed to get configuration for motor id ${this.deviceID}", true)
        println("Failed to get configuration for motor id ${this.deviceID}")
    }
    return config
}

/**
 * Applies a [TalonFXSConfiguration] to the [CoreTalonFXS] motor in a background thread.
 *
 * @see getConfigurator
 * @see com.ctre.phoenix6.configs.TalonFXSConfigurator.apply
 * @see PhoenixUtil.runOnBackgroundThread
 */
fun CoreTalonFXS.applyConfigurationAsync(configuration: TalonFXSConfiguration) {
    PhoenixUtil.runOnBackgroundThread {
        this.applyConfiguration(configuration)
    }
}

/**
 * Applies a factory default configuration to the [CoreTalonFXS].
 *
 * @param modifications optionally provide a block to modify the configuration before it gets sent to the motor.
 *
 * @return true if the configuration was successfully applied
 *
 * @see modifyConfiguration
 */
@IgnorableReturnValue
fun CoreTalonFXS.applyConfiguration(modifications: TalonFXSConfiguration.() -> Unit = {}) =
    this.applyConfiguration(TalonFXSConfiguration().apply(modifications))

/**
 * Applies a [TalonFXSConfiguration] to the [CoreTalonFXS] motor.
 *
 * Wrapper function just to simplify code.
 *
 * @return true if the configuration was successfully applied
 *
 * @see getConfigurator
 * @see com.ctre.phoenix6.configs.TalonFXSConfigurator.apply
 */
@IgnorableReturnValue
fun CoreTalonFXS.applyConfiguration(configuration: TalonFXSConfiguration): Boolean {
    if (!PhoenixUtil.tryUntilOk(5) { this.configurator.apply(configuration) }) {
        // Print warnings if failed
        DriverStationErrors.reportError("Failed to modify configuration for motor id ${this.deviceID}", true)
        println("Failed to modify configuration for motor id ${this.deviceID}")
        return false
    }
    return true
}
