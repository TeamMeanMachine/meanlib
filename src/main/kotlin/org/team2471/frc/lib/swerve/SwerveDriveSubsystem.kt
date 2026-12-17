package org.team2471.frc.lib.swerve

import choreo.trajectory.SwerveSample
import choreo.trajectory.Trajectory
import com.ctre.phoenix6.BaseStatusSignal
import com.ctre.phoenix6.CANBus
import com.ctre.phoenix6.SignalLogger
import com.ctre.phoenix6.configs.CANcoderConfiguration
import com.ctre.phoenix6.configs.TalonFXConfiguration
import com.ctre.phoenix6.hardware.CANcoder
import com.ctre.phoenix6.hardware.Pigeon2
import com.ctre.phoenix6.swerve.SwerveDrivetrain
import com.ctre.phoenix6.swerve.SwerveDrivetrainConstants
import com.ctre.phoenix6.swerve.SwerveModule
import com.ctre.phoenix6.swerve.SwerveModuleConstants
import com.ctre.phoenix6.swerve.SwerveRequest.*
import com.ctre.phoenix6.swerve.utility.PhoenixPIDController
import com.therekrab.autopilot.APConstraints
import com.therekrab.autopilot.APProfile
import com.therekrab.autopilot.APTarget
import com.therekrab.autopilot.Autopilot
import edu.wpi.first.math.controller.PIDController
import edu.wpi.first.math.geometry.Pose2d
import edu.wpi.first.math.geometry.Rotation2d
import edu.wpi.first.math.geometry.Transform2d
import edu.wpi.first.math.geometry.Translation2d
import edu.wpi.first.math.kinematics.ChassisSpeeds
import edu.wpi.first.math.kinematics.SwerveModulePosition
import edu.wpi.first.math.kinematics.SwerveModuleState
import edu.wpi.first.units.*
import edu.wpi.first.units.measure.*
import edu.wpi.first.wpilibj.Alert
import edu.wpi.first.wpilibj.DriverStation
import edu.wpi.first.wpilibj.Preferences
import edu.wpi.first.wpilibj.Timer
import edu.wpi.first.wpilibj.sysid.SysIdRoutineLog
import edu.wpi.first.wpilibj2.command.Command
import edu.wpi.first.wpilibj2.command.CommandScheduler
import edu.wpi.first.wpilibj2.command.Commands
import edu.wpi.first.wpilibj2.command.Subsystem
import edu.wpi.first.wpilibj2.command.sysid.SysIdRoutine
import edu.wpi.first.wpilibj2.command.sysid.SysIdRoutine.Mechanism
import kotlinx.coroutines.DelicateCoroutinesApi
import org.team2471.frc.lib.control.commands.beforeWait
import org.team2471.frc.lib.control.commands.finallyRun
import org.team2471.frc.lib.control.commands.onlyRunWhileFalse
import org.team2471.frc.lib.control.commands.sequenceCommand
import org.team2471.frc.lib.control.commands.use
import org.team2471.frc.lib.hardware.ctre.ApplyModuleStates
import org.team2471.frc.lib.hardware.ctre.setCANCoderAngle
import org.team2471.frc.lib.hardware.loggedMotors.LoggedTalonFX
import org.team2471.frc.lib.math.deadband
import org.team2471.frc.lib.math.findClosestPointOnLine
import org.team2471.frc.lib.math.normalize
import org.team2471.frc.lib.math.round
import org.team2471.frc.lib.math.toPose2d
import org.team2471.frc.lib.units.Gs
import org.team2471.frc.lib.units.UTranslation2d
import org.team2471.frc.lib.units.absoluteValue
import org.team2471.frc.lib.units.asDegrees
import org.team2471.frc.lib.units.asDegreesPerSecond
import org.team2471.frc.lib.units.asFeetPerSecond
import org.team2471.frc.lib.units.asInches
import org.team2471.frc.lib.units.asMeters
import org.team2471.frc.lib.units.asMetersPerSecond
import org.team2471.frc.lib.units.asRadiansPerSecond
import org.team2471.frc.lib.units.asRotation2d
import org.team2471.frc.lib.units.asVolts
import org.team2471.frc.lib.units.centimeters
import org.team2471.frc.lib.units.degrees
import org.team2471.frc.lib.units.degreesPerSecond
import org.team2471.frc.lib.units.feetPerSecondPerSecond
import org.team2471.frc.lib.units.inches
import org.team2471.frc.lib.units.meters
import org.team2471.frc.lib.units.metersPerSecond
import org.team2471.frc.lib.units.metersPerSecondPerSecond
import org.team2471.frc.lib.units.perSecond
import org.team2471.frc.lib.units.radiansPerSecond
import org.team2471.frc.lib.units.seconds
import org.team2471.frc.lib.units.volts
import org.team2471.frc.lib.units.wrap
import org.littletonrobotics.junction.AutoLogOutput
import org.littletonrobotics.junction.Logger
import org.team2471.frc.lib.control.LoopLogger
import org.team2471.frc.lib.hardware.ctre.brakeMode
import org.team2471.frc.lib.hardware.ctre.coastMode
import org.team2471.frc.lib.energy.BatteryLogger
import org.team2471.frc.lib.hardware.ctre.getRotorToSensorRatio
import org.team2471.frc.lib.hardware.ctre.modifyConfiguration
import org.team2471.frc.lib.hardware.ctre.sensorToMechanismRatio
import org.team2471.frc.lib.hardware.ctre.useRotorFeedbackSensor
import org.team2471.frc.lib.math.findClosestPointOnCircle
import org.team2471.frc.lib.swerve.simulation.MapleSimCTRESwerveDrivetrain
import org.team2471.frc.lib.units.amps
import org.team2471.frc.lib.units.asMetersPerSecondCubed
import org.team2471.frc.lib.units.asMetersPerSecondPerSecond
import org.team2471.frc.lib.units.pounds
import org.team2471.frc.lib.util.angleTo
import org.team2471.frc.lib.util.fieldToRobotCentric
import org.team2471.frc.lib.util.isReal
import org.team2471.frc.lib.util.isRedAlliance
import org.team2471.frc.lib.util.isSim
import org.team2471.frc.lib.util.robotToFieldCentric
import org.team2471.frc.lib.util.toChassisSpeedsK
import org.team2471.frc.lib.util.translation
import org.team2471.frc.lib.vision.QuixVisionSim
import kotlin.jvm.optionals.getOrNull
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.hypot
import kotlin.math.min

abstract class SwerveDriveSubsystem(
    driveConstants: SwerveDrivetrainConstants,
    vararg val moduleConstants: SwerveModuleConstants<TalonFXConfiguration, TalonFXConfiguration, CANcoderConfiguration>
): SwerveDrivetrain<LoggedTalonFX, LoggedTalonFX, CANcoder>(
    { deviceId: Int, canbus: CANBus -> LoggedTalonFX(deviceId, canbus) },
    { deviceId: Int, canbus: CANBus -> LoggedTalonFX(deviceId, canbus) },
    { deviceId: Int, canbus: CANBus -> CANcoder(deviceId, canbus) },
    driveConstants,
    *moduleConstants
), Subsystem {

    /** Percentage of max speed to drive using the joysticks. */
    abstract fun getJoystickPercentageSpeeds(): ChassisSpeeds

    /** Autopilot limits velocity, acceleration, and jerk when driving to a point. It can also respect an approach angle.
     * Better alternative to [driveToPoint], use [driveToAutopilotPoint] instead. Use [createAPObject] to construct and configure an instance. */
    abstract val autoPilot: Autopilot

    /** Path following x error pid controller. Used in [driveAlongChoreoPath]. Error in meters -> added x velocity m/s. */
    abstract val pathXController: PIDController //= PIDController(7.0, 0.0, 0.0)
    /** Path following y error pid controller. Used in [driveAlongChoreoPath]. Error in meters -> added y velocity m/s. */
    abstract val pathYController: PIDController //= PIDController(7.0, 0.0, 0.0)
    /** Path following heading error pid controller. Used in [driveAlongChoreoPath]. Error in radians -> added rotational velocity rad/s. */
    abstract val pathThetaController: PIDController //= PIDController(7.0, 0.0, 0.0)

    /** [driveToPoint] pid controller in auto. Error in meters -> applied speed m/s. */
    abstract val autoDriveToPointController: PIDController //= PIDController(3.0, 0.0, 0.1)
    /** [driveToPoint] pid controller in teleop. Error in meters -> applied speed m/s. */
    abstract val teleopDriveToPointController: PIDController //= PIDController(3.0, 0.0, 0.1)

    /** [driveAtAngle] pid controller, used in anything that the robot automatically moves heading excluding path following. Error in radians -> applied rotational speed rad/s. */
    abstract val driveAtAnglePIDController: PhoenixPIDController //= PhoenixPIDController(7.7, 0.0, 0.072)

    /**
     * choreoPathsStartOnRed:
     * Initial value determines which side all choreo paths are made for.
     * False = all choreo paths are made on the blue side.
     * True = all choreo paths are made on the red side.
     */
    @get:AutoLogOutput(key = "Drive/Path/ChoreoPathsStartOnRed")
    abstract val choreoPathsStartOnRed: Boolean

    /**
     * Supplier that provides if the robot is disabled.
     *
     * (Could have used [DriverStation.isDisabled], but I found that it would sometimes cause small occasional loop overruns when called periodically) - J 2026
     */
    abstract val isDisabledSupplier: () -> Boolean

    @get:AutoLogOutput(key = "Drive/Pose")
    abstract var pose: Pose2d // Abstract to allow for other pose sources (cameras) to also reset when this gets set.

    abstract var heading: Rotation2d // Abstract to allow for other heading sources to also reset when this gets set.

    /** Use MapleSim to simulate the swerve or CTRE? */
    var useMapleSim: Boolean = false
    set(value) {
        field = value
        mapleSimDrivetrain = if (isReal || !useMapleSim) null else MapleSimCTRESwerveDrivetrain(150.0.pounds, 34.25.inches, 34.25.inches, pose, pigeon2.simState, *moduleConstants)
    }

    /** Stores information about the current state of the drivetrain */
    var savedState: SwerveDriveState = stateCopy
        private set

    val robotRelativeSpeeds: ChassisSpeeds
        get() = savedState.Speeds

    @get:AutoLogOutput(key = "Drive/State/Speeds")
    val speeds: ChassisSpeeds
        get() = robotRelativeSpeeds.robotToFieldCentric(pose.rotation)

    val wantedSpeeds: ChassisSpeeds
        get() = kinematics.toChassisSpeedsK(moduleTargets).robotToFieldCentric(pose.rotation)

    @get:AutoLogOutput(key = "Drive/State/Velocity")
    val velocity: UTranslation2d<LinearVelocityUnit>
        get() = speeds.translation.metersPerSecond
    private var prevVelocity = velocity

    val wantedVelocity: Translation2d
        get() = wantedSpeeds.translation

    @get:AutoLogOutput(key = "Drive/State/Acceleration")
    var acceleration = Translation2d(0.0, 0.0).feetPerSecondPerSecond
        private set

    @get:AutoLogOutput(key = "Drive/State/Jerk")
    var jerk = Translation2d(0.0, 0.0).feetPerSecondPerSecond.perSecond
        private set

    private var prevTime = -0.02

    @get:AutoLogOutput(key = "Drive/State/Modules/ModuleStates")
    val moduleStates: Array<SwerveModuleState>
        get() = savedState.ModuleStates

    @get:AutoLogOutput(key = "Drive/State/Modules/ModuleTargets")
    val moduleTargets: Array<SwerveModuleState>
        get() = savedState.ModuleTargets

    @get:AutoLogOutput(key = "Drive/State/Modules/ModulePositions")
    val modulePositions: Array<SwerveModulePosition>
        get() = savedState.ModulePositions

    @get:AutoLogOutput(key = "Drive/State/RawHeading")
    val rawHeading: Rotation2d
        get() = savedState.RawHeading.wrap()

    @get:AutoLogOutput(key = "Drive/State/gyroLatency")
    val gyroLatency get() = gyro.yaw.timestamp.latency

    @get:AutoLogOutput(key = "Drive/State/gyroVoltage")
    val gyroVoltage get() = gyro.supplyVoltage.valueAsDouble

    @get:AutoLogOutput(key = "Drive/State/Timestamp")
    val stateTimestamp: Double
        get() = savedState.Timestamp

    @get:AutoLogOutput(key = "Drive/State/OdometryPeriod")
    val odometryPeriod: Double
        get() = savedState.OdometryPeriod

    @get:AutoLogOutput(key = "Drive/State/Daqs/SuccessfulDaqs")
    val successfulDaqs: Int
        get() = savedState.SuccessfulDaqs

    @get:AutoLogOutput(key = "Drive/State/Daqs/FailedDaqs")
    val failedDaqs: Int
        get() = savedState.FailedDaqs

    private val gyro: Pigeon2
        get() = pigeon2

    @get:AutoLogOutput(key = "Drive/Gyro/isConnected")
    val gyroConnected: Boolean get() = gyro.isConnected

    @get:AutoLogOutput(key = "Drive/Gyro/Yaw")
    val rawGyroYaw: Angle
        get() = BaseStatusSignal.getLatencyCompensatedValueAsDouble(gyro.yaw, gyro.angularVelocityZWorld).degrees.wrap()

    @get:AutoLogOutput(key = "Drive/Gyro/Pitch")
    val gyroPitch: Angle
        get() = BaseStatusSignal.getLatencyCompensatedValueAsDouble(gyro.pitch, gyro.angularVelocityXWorld).degrees.wrap()

    @get:AutoLogOutput(key = "Drive/Gyro/Roll")
    val gyroRoll: Angle
        get() = BaseStatusSignal.getLatencyCompensatedValueAsDouble(gyro.roll, gyro.angularVelocityYWorld).degrees.wrap()

    @get:AutoLogOutput(key = "Drive/Gyro/YawRate")
    val gyroYawRate: AngularVelocity
        get() = gyro.angularVelocityZWorld.valueAsDouble.degreesPerSecond
    @get:AutoLogOutput(key = "Drive/Gyro/PitchRate")
    val gyroPitchRate: AngularVelocity
        get() = gyro.angularVelocityXWorld.valueAsDouble.degreesPerSecond
    @get:AutoLogOutput(key = "Drive/Gyro/RollRate")
    val gyroRollRate: AngularVelocity
        get() = gyro.angularVelocityYWorld.valueAsDouble.degreesPerSecond

    @get:AutoLogOutput(key = "Drive/Gyro/AccelerationX")
    val gyroAccelerationX: LinearAcceleration
        get() = (gyro.accelerationX.valueAsDouble - gyro.gravityVectorX.valueAsDouble).Gs
    @get:AutoLogOutput(key = "Drive/Gyro/AccelerationY")
    val gyroAccelerationY: LinearAcceleration
        get() = (gyro.accelerationY.valueAsDouble - gyro.gravityVectorY.valueAsDouble).Gs


    /** Returns an array of module translations. */
    val moduleTranslations = moduleConstants.map { UTranslation2d(it.LocationX.meters, it.LocationY.meters) }.toTypedArray()

    val driveBaseRadius = moduleTranslations.maxOf { it.norm }

    /** The maximum translational speed of drivetrain. */
    val maxSpeed: LinearVelocity = moduleConstants.first().SpeedAt12Volts.metersPerSecond

    /** The maximum rotational speed of drivetrain. */
    val maxAngularSpeed: AngularVelocity = (maxSpeed.asMetersPerSecond / driveBaseRadius.asMeters).radiansPerSecond

    @get:AutoLogOutput(key = "Drive/Path/FlipChoreoPaths")
    val flipChoreoPaths
        get() = choreoPathsStartOnRed != isRedAlliance

    private val driveAtAngleRequest = FieldCentricFacingAngle()


    private val gyroDisconnectedAlert = Alert("Gyro Disconnected", Alert.AlertType.kError)
    private val driveDisconnectAlerts = Array(moduleConstants.size) { Alert("Module $it Drive Motor Disconnected", Alert.AlertType.kError) }
    private val steerDisconnectAlerts = Array(moduleConstants.size) { Alert("Module $it Steer Motor Disconnected", Alert.AlertType.kError) }
    private val encoderDisconnectAlerts = Array(moduleConstants.size) { Alert("Module $it Encoder Disconnected", Alert.AlertType.kError) }
    private var moduleErrorIndex = 0

    // SUPPLY CURRENT STATUS SIGNALS
    private val steerCurrentStatusSignals = modules.map { it.steerMotor.supplyCurrent }
    private val driveCurrentStatusSignals = modules.map { it.driveMotor.supplyCurrent }

    // INITIALIZATION

    init {
        //Register the subsystem into the CommandScheduler so periodic methods can be called.
        CommandScheduler.getInstance().registerSubsystem(this)

        println("drivetrain max speed is ${maxSpeed.asFeetPerSecond.round(2)} f/s and ${maxAngularSpeed.asDegreesPerSecond.round(2)} deg/s")

        modules.forEach {
            it.steerMotor.modifyConfiguration {
                // Only read the steer CANcoder on initialization.
                // Reconfigure steer motor to use the integrated rotor feedback sensor instead of fused/synced/remote CANcoder.
                sensorToMechanismRatio(getRotorToSensorRatio()) // Swap rotorToSensor and sensorToMechanismRatio. This line must come before useRotorFeedbackSensor()
                useRotorFeedbackSensor()
            }
        }

        // Register the telemetry loop function to be called during the odometry thread.
        registerTelemetry(::telemetryLoop)
    }

    /**
     * MUST be called from the inherited drivetrain object's init. Otherwise, [driveAtAngle] will not work, and I think you want it to work.
     *
     * Code will crash if this function is called inside [SwerveDriveSubsystem]'s init
     */
    fun finalInitialization() {
        driveAtAngleRequest.apply {
            HeadingController = driveAtAnglePIDController.apply {
                enableContinuousInput(-Math.PI, Math.PI)
            }
            DriveRequestType = SwerveModule.DriveRequestType.Velocity
            //RotationalDeadband = maxAngularSpeed.asRadiansPerSecond * 0.025
        }
        pathThetaController.enableContinuousInput(-Math.PI, Math.PI)
    }

    // LOOPS

    /**
     * Loop that is called every 10 ms (or less) during the odometry thread.
     */
    private fun telemetryLoop(state: SwerveDriveState) {
        val currTime = Timer.getFPGATimestamp()
        updateSavedState(state) // Refresh so we get current data

        // Calculate acceleration and jerk
        val prevAcceleration = acceleration
        val deltaTime = currTime - prevTime

        // To have accurate acceleration, we grab directly from the drive motor.
        // Although during sim, the motor's acceleration doesn't get updated (as of 2025), so we manually calculate it from ∆velocity.
        if (isReal) {
            acceleration = kinematics.toChassisSpeeds(*moduleStates.mapIndexed { i, m -> 
                SwerveModuleState(
                    modules[i].driveMotor.acceleration.valueAsDouble * moduleConstants[i].DriveMotorGearRatio * moduleConstants[i].WheelRadius,
                    m.angle
                )
            }.toTypedArray()).translation.metersPerSecondPerSecond
        } else {
            val currVelocity = velocity
            acceleration = ((currVelocity - prevVelocity) / deltaTime).perSecond
            prevVelocity = currVelocity
        }

        jerk = ((acceleration - prevAcceleration) / deltaTime).perSecond

        val isGyroConnected = gyroConnected

        gyroDisconnectedAlert.set(!isGyroConnected)

        // Check if a part of any modules have been disconnected. Save on cycle time by only checking one module every loop.
        val module = modules[moduleErrorIndex]
        driveDisconnectAlerts[moduleErrorIndex].set(!module.driveMotor.isConnected)
        steerDisconnectAlerts[moduleErrorIndex].set(!module.steerMotor.isConnected)
        encoderDisconnectAlerts[moduleErrorIndex].set(!module.encoder.isConnected)
        moduleErrorIndex = (moduleErrorIndex + 1) % modules.size

        // Calculate heading from swerve odometry when gyro is disconnected.
//        if (!isGyroConnected && isReal) {
//            val deltaYaw = kinematics.toChassisSpeeds(*moduleStates).omegaRadiansPerSecond * deltaTime
//            resetRotation(heading + deltaYaw.radians.asRotation2d)
//        }

        prevTime = currTime
    }

    /**
     * This is responsible for providing disconnect warnings, and more good things.
     */
    override fun periodic() {
        // Disabled actions
        if (isDisabledSupplier()) {
            // Set module setpoints to their current position.
            setControl(ApplyModuleStates())
            if (isReal) {
                modules.forEach {
                    if (it.steerMotor.isConnected && it.encoder.isConnected) {
                        // Set steer motor to encoder position if it is not already there.
                        val encoderPosition = it.encoder.absolutePosition.value
                        val steerPosition = it.steerMotor.position.value
                        if ((steerPosition - encoderPosition).wrap().absoluteValue() > 0.5.degrees ) {
                            println("steer motor position: ${steerPosition.asDegrees}")
                            println("encoder position: ${encoderPosition.asDegrees}")
                            it.steerMotor.setPosition(encoderPosition)
                        }
                    }
                }
            }
        }

        // Power logging
        BaseStatusSignal.refreshAll(steerCurrentStatusSignals + driveCurrentStatusSignals) // Refresh supply current motor data
        BatteryLogger.recordCurrent("Steer", steerCurrentStatusSignals.sumOf { it.valueAsDouble }.amps)
        BatteryLogger.recordCurrent("Drive", driveCurrentStatusSignals.sumOf { it.valueAsDouble }.amps)
    }

    // STATE METHODS

    /**
     *  Refreshes the savedState to the current state of the swerve.
     *
     *  Sometimes takes a long time when data acquisitions fail, this is why it's not a getter.
     */
    fun updateSavedState(state: SwerveDriveState = stateCopy) {
        savedState = state
    }

    override fun resetTranslation(translation: Translation2d?) {
        super.resetTranslation(translation)
        mapleSimDrivetrain?.setSimulationWorldPose(Pose2d(translation, heading))
        updateSavedState() // Refresh state so we see an instant response.
    }

    override fun resetRotation(rotation: Rotation2d?) {
        super.resetRotation(rotation)
        mapleSimDrivetrain?.setSimulationWorldPose(Pose2d(pose.translation, rotation))
        updateSavedState() // Refresh state so we see an instant response.
    }

    override fun resetPose(pose2d: Pose2d) {
        // Intentionally not calling super.resetPose(). This allows for the custom setters on heading and pose to trigger.
        resetTranslation(pose2d.translation)
        heading = pose2d.rotation
    }

    /**
     * Sets the [heading] to be 180 or 0 degrees depending on the current alliance.
     */
    fun zeroGyro() {
        val wantedAngle = (if (isRedAlliance) 180.0.degrees else 0.0.degrees).asRotation2d
        println("zero gyro isRedAlliance  ${isRedAlliance} zeroing to ${wantedAngle.degrees} degrees")
        heading = wantedAngle
        println("heading: ${heading}")
    }

    /**
     * Set the module offsets to the current position of the module.
     */
    fun setAngleOffsets(): Command = runOnce {
        val offsets = modules.map { it.encoder.setCANCoderAngle(0.0.degrees) }
        offsets.forEachIndexed { i, offset ->
            Preferences.setDouble("Module $i Offset", offset.asDegrees)
        }
    }.apply { addRequirements(this@SwerveDriveSubsystem) }

    // CONTROL METHODS

    /**
     * Runs the drive at the desired velocity. Velocity control, Field-centric.
     * @param speeds Speeds in meters/sec
     */
    fun driveVelocity(speeds: ChassisSpeeds) {
        Logger.recordOutput("Drive/Wanted ChassisSpeeds", speeds.fieldToRobotCentric(heading))
        setControl(
            ApplyFieldSpeeds().apply{
                Speeds = speeds
                DriveRequestType = SwerveModule.DriveRequestType.Velocity
            }
        )
    }

    /**
     * Runs the drive at the desired percentage. Open loop voltage control, Field-centric.
     * @param speedsInPercentage Speeds in percentage of max speed
     */
    fun drivePercentage(speedsInPercentage: ChassisSpeeds) {
        val translation = speedsInPercentage.translation * maxSpeed.asMetersPerSecond
        val omega = speedsInPercentage.omegaRadiansPerSecond * maxAngularSpeed.asRadiansPerSecond
        val speeds = ChassisSpeeds(translation.x, translation.y, omega)
        Logger.recordOutput("Drive/Wanted ChassisSpeeds", speeds.fieldToRobotCentric(heading))
        setControl(
            ApplyFieldSpeeds().apply {
                Speeds = speeds
                DriveRequestType = SwerveModule.DriveRequestType.OpenLoopVoltage
            }
        )
    }

    /**
     * Runs the drive at the desired voltage. Open loop voltage control, Field-centric.
     * @param speedsInVolts Speeds in volts
     */
    fun driveVoltage(speedsInVolts: ChassisSpeeds) {
        drivePercentage(speedsInVolts / 12.0)
    }

    /**
     * Set the swerve drive modules to point inward in an "X" fashion.
     */
    fun xPose() = setControl(SwerveDriveBrake())

    /**
     * Applies a 0v output to the drivetrain.
     */
    fun stop() = drivePercentage(ChassisSpeeds())

    /**
     * Set all the drive and steer motors to brake mode.
     */
    fun brakeMode() {
        modules.forEach {
            it.steerMotor.brakeMode()
            it.driveMotor.brakeMode()
        }
    }

    /**
     * Set all the drive and steer motors to coast mode.
     */
    fun coastMode() {
        modules.forEach {
            it.steerMotor.coastMode()
            it.driveMotor.coastMode()
        }
    }

    /**
     * Returns the wanted chassis speeds from the joystick.
     * @see getJoystickPercentageSpeeds
     * @see maxSpeed
     */
    fun getChassisSpeedsFromJoystick(): ChassisSpeeds = getJoystickPercentageSpeeds().apply {
        vxMetersPerSecond *= maxSpeed.asMetersPerSecond
        vyMetersPerSecond *= maxSpeed.asMetersPerSecond
        omegaRadiansPerSecond *= maxAngularSpeed.asRadiansPerSecond
    }

    // All of these driveAtAngle function variations exist to make syntax good when calling the function
    fun driveAtAngle(angle: Rotation2d) = driveAtAngle { angle }
    fun driveAtAngle(angle: () -> Rotation2d) = driveAtAngle(angle) { getChassisSpeedsFromJoystick().translation }
    fun driveAtAngle(
        angle: () -> Rotation2d,
        translation: () -> Translation2d = { getChassisSpeedsFromJoystick().translation }
    ) = driveAtAngle(angle(), translation())

    /**
     * Uses the [driveAtAnglePIDController] to drive the robot with a field-centric angle and translation.
     */
    fun driveAtAngle(angle: Rotation2d, translation: Translation2d) {
        Logger.recordOutput("Drive/DriveAtAngle/Angle", angle)
        Logger.recordOutput("Drive/DriveAtAngle/Translation", translation)
        setControl(
            driveAtAngleRequest.apply {
                VelocityX = translation.x
                VelocityY = translation.y
                TargetDirection = angle
            }
        )
    }

    // COMMANDS

    /**
     * Drives the robot using the joystick. Velocity control [getChassisSpeedsFromJoystick]
     */
    fun joystickVelocityDrive(): Command {
        return run {
            //get chassis speeds and send it
            driveVelocity(getChassisSpeedsFromJoystick())
        }
    }

    /**
     * Drives the robot using the joystick. Percent Out control [getJoystickPercentageSpeeds]
     */
    fun joystickPercentageDrive(): Command {
        return run {
            //get percentage out speeds and send it
            val speeds = getJoystickPercentageSpeeds()
            if (speeds.omegaRadiansPerSecond.absoluteValue > 0.00001 && speeds.translation.norm > 0.00001) {
                drivePercentage(getJoystickPercentageSpeeds())
            }
        }
    }

    /**
     * Translates the robot using the joystick, does not turn. [getChassisSpeedsFromJoystick]
     */
    fun joystickOnlyTranslationDrive(): Command {
        return run {
            driveVelocity(getChassisSpeedsFromJoystick().apply { omegaRadiansPerSecond = 0.0 })
        }
    }


    fun driveToPoint(
        wantedPose: Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        exitSupplier: (Distance, Angle) -> Boolean = { error, headingError -> error < 0.75.inches && headingError < 1.0.degrees },
        maxVelocity: LinearVelocity = maxSpeed
    ): Command = driveToPoint({ wantedPose }, poseSupplier, exitSupplier, maxVelocity)

    /**
     * Drives the robot to a [wantedPose]. Uses the [autoDriveToPointController] or [teleopDriveToPointController]
     *
     * @param wantedPose The pose to drive to
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param exitSupplier A function that returns true if the command should abort. The default value ends when the robot is within 0.75 inches of the target.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxSpeed] from constants.
     */
    fun driveToPoint(
        wantedPose: () -> Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        exitSupplier: (Distance, Angle) -> Boolean = { error, headingError -> error < 0.75.inches && headingError < 1.0.degrees },
        maxVelocity: LinearVelocity = maxSpeed
    ): Command {
        var distanceToPose: Double = Double.POSITIVE_INFINITY
        var translationToPose = Translation2d()



        return run {
//            println("running drive to point error ${distanceToPose.meters.asInches}")
            val pidController = if (DriverStation.isAutonomous()) autoDriveToPointController else teleopDriveToPointController
            val velocityOutput = min(abs(pidController.calculate(distanceToPose, 0.0)), maxVelocity.asMetersPerSecond)
            val wantedVelocity = translationToPose.normalize() * velocityOutput
            driveAtAngle(wantedPose().rotation, wantedVelocity)
        }.onlyRunWhileFalse {
//            println("checking exit error ${distanceToPose.meters.asInches}")
            translationToPose = wantedPose().translation.minus(poseSupplier().translation)
            distanceToPose = translationToPose.norm

            val distanceError = distanceToPose.meters
            val headingError = (wantedPose().rotation - poseSupplier().rotation).measure.absoluteValue()

            Logger.recordOutput("Drive/DriveToPoint/DistanceError", distanceError)
            Logger.recordOutput("Drive/DriveToPoint/HeadingError", headingError)
            Logger.recordOutput("Drive/DriveToPoint/Point", wantedPose())

            val result = exitSupplier(distanceError, headingError)
            if (result) {
                println("stopping driveToPoint. Distance error ${distanceError.asInches.round(2)}in. Heading error ${headingError.asDegrees.round(2)}deg.")
            }
            result
        }.finallyRun {
            stop()
            Logger.recordOutput("Drive/DriveToPoint/Point", Pose2d())
        }.withName("DriveToPoint")
    }

    fun driveToAutopilotPoint(
        wantedPose: Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        entryAngleSupplier: () -> Angle? = { null },
        autopilotSupplier: Autopilot = autoPilot,
        earlyExit: (Pose2d, APTarget) -> Boolean = { robotPose, target -> autopilotSupplier.atTarget(robotPose, target) }
    ) = driveToAutopilotPoint({ wantedPose }, poseSupplier, entryAngleSupplier, autopilotSupplier, earlyExit)

    /**
     * Drives the robot to a [wantedPose] using [Autopilot]. Uses [autoPilot] to control the robot.
     *
     * Finishes when the [Autopilot.atTarget] method returns true.
     *
     * @param wantedPose The position to drive to
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param entryAngleSupplier The angle [Autopilot] will try to enter the wantedPose at. The default value is null.
     */
    fun driveToAutopilotPoint(
        wantedPose: () -> Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        entryAngleSupplier: () -> Angle? = { null },
        autopilotSupplier: Autopilot = autoPilot,
        earlyExit: (Pose2d, APTarget) -> Boolean = { robotPose, target -> autopilotSupplier.atTarget(robotPose, target) }
    ): Command = use(this) {
        val entryAngle = entryAngleSupplier()
        val targetPose = wantedPose()
        val target: APTarget = if (entryAngle != null) {
            APTarget(targetPose).withEntryAngle(entryAngle.asRotation2d)
        } else {
            APTarget(targetPose)
        }
        Logger.recordOutput("Drive/AutoPilot/Target", targetPose)
        println("running driveToAutopilotPoint")

        run {
            val output = autopilotSupplier.calculate(poseSupplier(), speeds, target)
            val velocity = Translation2d(output.vx.asMetersPerSecond, output.vy.asMetersPerSecond)
            Logger.recordOutput("Drive/AutoPilot/Velocity", velocity.norm)

            driveAtAngle(output.targetAngle(), velocity)
        }.onlyRunWhileFalse {
            val pose = poseSupplier()
            val result = earlyExit(pose, target)
            if (result) {
                val error = wantedPose() - pose
                println("Stopping driveToAutopilotPoint error meters: ${error.translation.norm} degrees: ${error.rotation.degrees}")
            }
            result
        }.finallyRun {
            stop()
            Logger.recordOutput("Drive/AutoPilot/Target", Pose2d())
        }.withName("DriveToAutopilotPoint")
    }


    /**
     * Drives the robot to the closest point on a circle but also lets the driver control the robot along it. Uses the [autoDriveToPointController] or [teleopDriveToPointController]
     *
     * @param centerSupplier A function that returns the center of the circle.
     * @param radius The radius of the circle.
     * @param headingSupplier A function that returns the wanted heading of the robot to align to. The default value doesn't restrict the heading and allows joystick rotation control.
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxSpeed] from constants.
     *
     * @see driveToPoint
     * @see joystickDriveAlongLineSegment
     */
    fun joystickDriveAlongCircle(
        centerSupplier: () -> Translation2d,
        radius: Distance,
        headingSupplier: () -> Rotation2d? = { null },
        poseSupplier: () -> Pose2d = { pose },
        lineTolerance: Distance = 0.5.inches,
        maxVelocity: LinearVelocity = maxSpeed
    ): Command {
        return joystickDriveAlongLine(
            { findClosestPointOnCircle(centerSupplier(), radius, poseSupplier().translation) },
            { (poseSupplier().translation.angleTo(centerSupplier()) + 90.0.degrees).asRotation2d },
            headingSupplier,
            poseSupplier,
            lineTolerance,
            maxVelocity
        ).withName("JoystickDriveAlongCircle")
    }

    /**
     * Drives the robot to the closest point along a line segment but also lets the driver control the robot along it. Uses the [autoDriveToPointController] or [teleopDriveToPointController]
     *
     * @param pointOne The first line endpoint.
     * @param pointTwo The second line endpoint.
     * @param heading The wanted heading of the robot to align to. The default value doesn't restrict the heading and allows joystick rotation control.
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxSpeed] from constants.
     *
     * @see driveToPoint
     * @see joystickDriveAlongCircle
     */
    fun joystickDriveAlongLineSegment(
        pointOne: Translation2d,
        pointTwo: Translation2d,
        heading: Rotation2d? = null,
        poseSupplier: () -> Pose2d = { pose },
        lineTolerance: Distance = 0.5.inches,
        maxVelocity: LinearVelocity = maxSpeed
    ): Command {
        return joystickDriveAlongLine(
            { findClosestPointOnLine(pointOne, pointTwo, poseSupplier().translation) },
            { (pointTwo - pointOne).angle },
            { heading },
            poseSupplier,
            lineTolerance,
            maxVelocity
        ).withName("JoystickDriveAlongLineSegment")
    }


    /**
     * Drives the robot to the closest point along a line but also lets the driver control the robot along it. Uses the [autoDriveToPointController] or [teleopDriveToPointController]
     *
     * @param closestPointSupplier A function that returns the closest point on the line.
     * @param angleSupplier A function that returns the angle of the line.
     * @param headingSupplier A function that returns the wanted heading of the robot to align to. The default value doesn't restrict the heading and allows joystick rotation control.
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxSpeed] from constants.
     *
     * @see driveToPoint
     * @see joystickDriveAlongLineSegment
     */
    fun joystickDriveAlongLine(
        closestPointSupplier: () -> Translation2d,
        angleSupplier: () -> Rotation2d,
        headingSupplier: () -> Rotation2d? = { null },
        poseSupplier: () -> Pose2d = { pose },
        lineTolerance: Distance = 0.5.inches,
        maxVelocity: LinearVelocity = maxSpeed
    ): Command {
        return run {
            val lineAngle = angleSupplier()
            val currentPose = poseSupplier()
            val linePoint = closestPointSupplier()
            val translationToPose = linePoint.minus(currentPose.translation)
            val distanceToPose = translationToPose.norm.deadband(lineTolerance.asMeters)
            val driveToPointPower = min(abs(teleopDriveToPointController.calculate(distanceToPose, 0.0)), maxVelocity.asMetersPerSecond)

            val driveToPointVelocity = translationToPose.normalize() * driveToPointPower
            val teleopChassisSpeeds = getChassisSpeedsFromJoystick().apply {
                // Limit joystick speeds to be along the line
                val modifiedTranslation = translation.rotateBy(-lineAngle)
                val lineCentricTranslation = Translation2d(modifiedTranslation.x, 0.0).rotateBy(lineAngle)
                vxMetersPerSecond = lineCentricTranslation.x
                vyMetersPerSecond = lineCentricTranslation.y
            }

            val currentHeading = headingSupplier()
            if (currentHeading == null) {
                val driveToPointChassisSpeeds = ChassisSpeeds(driveToPointVelocity.x, driveToPointVelocity.y, 0.0)
                val wantedChassisSpeeds = driveToPointChassisSpeeds + teleopChassisSpeeds
                driveVelocity(wantedChassisSpeeds)
            } else {
                val wantedVelocity = teleopChassisSpeeds.translation + driveToPointVelocity
                driveAtAngle(currentHeading, wantedVelocity)
            }

        }.finallyRun {
            Logger.recordOutput("Drive/AlongLine/line", *arrayOf<Translation2d>())
            Logger.recordOutput("Drive/AlongLine/closestPoint", Pose2d())
            stop()
        }
    }


    /**
     * Drives the robot to the closest point along a line specified by [pointOne] and [pointTwo]
     *
     * @param pointOne The first line endpoint.
     * @param pointTwo The second line endpoint.
     * @param heading The wanted heading of the robot to align to.
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxSpeed] from constants.
     *
     * @see driveToPoint
     * @see joystickDriveAlongLineSegment
     * @see joystickDriveAlongCircle
     */
    fun driveToLine(
        pointOne: Translation2d,
        pointTwo: Translation2d,
        heading: Rotation2d,
        poseSupplier: () -> Pose2d = { pose },
        exitSupplier: ((Distance, Angle) -> Boolean)? = null,
        maxVelocity: LinearVelocity = maxSpeed
    ): Command {
        var closestPoseOnLine: Pose2d? = null

        return sequenceCommand(
            runOnce {
                println("driveToPointOnLine")

                closestPoseOnLine =
                    findClosestPointOnLine(pointOne, pointTwo, poseSupplier().translation).toPose2d(heading)

                Logger.recordOutput("Drive/ToPointOnLine/Points", *arrayOf(pointOne, pointTwo))
                Logger.recordOutput("Drive/ToPointOnLine/ClosestPose", closestPoseOnLine)
            },
            Commands.either(
                defer { driveToPoint(closestPoseOnLine!!, poseSupplier, maxVelocity = maxVelocity) },
                defer { driveToPoint(closestPoseOnLine!!, poseSupplier, exitSupplier!!, maxVelocity) },
                { exitSupplier == null })
        ).finallyRun {
            Logger.recordOutput("Drive/ToPointOnLine/Points", *arrayOf<Translation2d>())
            Logger.recordOutput("Drive/ToPointOnLine/ClosestPose", *arrayOf<Pose2d>())
        }.withName("DriveToLine")
    }

    /**
     * Drives the robot along a path from Choreo. Uses the [pathXController], [pathYController], and [pathThetaController] to control the robot.
     *
     * @param path The path to drive along
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param resetOdometry Whether to reset the odometry to the start of the path. The default value is false.
     * @param exitSupplier A function that returns true if the command should abort. The default value ends when the path duration finishes.
     */
    fun driveAlongChoreoPath(
        path: Trajectory<SwerveSample>,
        poseSupplier: () -> Pose2d = ::pose,
        resetOdometry: Boolean = false,
        exitSupplier: (Double, Transform2d) -> Boolean = { percentage, error -> percentage >= 1.0 }
    ): Command {
        val totalTime = path.totalTime
        var t = 0.0
        val timer = Timer()
        var firstLoop = true
        val applyFieldSpeedsRequest = ApplyFieldSpeeds().withDriveRequestType(SwerveModule.DriveRequestType.Velocity)
        var error = Transform2d(Double.MAX_VALUE, Double.MAX_VALUE, Rotation2d(Double.MAX_VALUE))

        return run {
            LoopLogger.record("DriveAlongPath start")
            if (firstLoop) {
                t = 0.0
                timer.restart()
                firstLoop = false

                if (resetOdometry) {
                    pose = path.getInitialPose(flipChoreoPaths).orElseThrow()
                    val pose = pose
                    println("Resetting odometry. (${pose.translation.x}, ${pose.translation.y}, ${pose.rotation.degrees})")
                }
                println("Running DriveAlongChoreoPath")

                Logger.recordOutput("Drive/Path/Name", path.name())
                Logger.recordOutput("Drive/Path/TotalTime", totalTime)
            }
            LoopLogger.record("DriveAlongPath reset odom")
//            println("Inside driveAlongPathLoop ${timer.get()}")

            t = min(timer.get() + 0.02, totalTime) //added 0.02 to start moving faster.
            LoopLogger.record("DriveAlongPath time")
            val currentPose = poseSupplier()
            LoopLogger.record("DriveAlongPath poseSupplier")
            val sample = path.sampleAt(t, flipChoreoPaths).get()
            LoopLogger.record("DriveAlongPath sampleAt")
            val wantedPose = sample.pose
            val wantedSpeeds = sample.chassisSpeeds
            val moduleForcesX = sample.moduleForcesX()
            val moduleForcesY = sample.moduleForcesY()
            error = wantedPose - currentPose
            LoopLogger.record("DriveAlongPath pathInfo")

            // Add heading and xy error
            wantedSpeeds.apply {
                vxMetersPerSecond += pathXController.calculate(currentPose.x, wantedPose.x)
                vyMetersPerSecond += pathYController.calculate(currentPose.y, wantedPose.y)
                omegaRadiansPerSecond += pathThetaController.calculate(currentPose.rotation.radians, sample.heading)
            }
            LoopLogger.record("DriveAlongPath pid")
            setControl(
                applyFieldSpeedsRequest
                    .withSpeeds(wantedSpeeds)
                    .withWheelForceFeedforwardsX(moduleForcesX)
                    .withWheelForceFeedforwardsY(moduleForcesY)
            )
            LoopLogger.record("DriveAlongPath setControl")

            Logger.recordOutput("Drive/Path/Time", t)
            Logger.recordOutput("Drive/Path/Pose", wantedPose)
            Logger.recordOutput("Drive/Path/Speeds", sample.chassisSpeeds)
            Logger.recordOutput("Drive/Path/AppliedSpeeds", wantedSpeeds)
            Logger.recordOutput("Drive/Path/Path Acceleration", hypot(sample.ax, sample.ay).metersPerSecondPerSecond)
//            Logger.recordOutput("Drive/Path/Module Forces X", moduleForcesX)
//            Logger.recordOutput("Drive/Path/Module Forces Y", moduleForcesY)
//            Logger.recordOutput("Drive/Path/Pose Error", (wantedPose - currentPose).translation.norm.meters)
            LoopLogger.record("DriveAlongPath logger")
        }.onlyRunWhileFalse {
            val percentComplete = t / totalTime
            Logger.recordOutput("Drive/Path/Done %", percentComplete)
            exitSupplier(percentComplete, error)
        }.finallyRun {
            val finalSample = path.getFinalSample(flipChoreoPaths).getOrNull()
            // Are we stopping?
            if (finalSample != null) {
//                println("final sample ${finalSample.chassisSpeeds.translation.norm.round(2)} m/s")
                setControl(
                    ApplyFieldSpeeds().apply {
                        Speeds = finalSample.chassisSpeeds
                        DriveRequestType = SwerveModule.DriveRequestType.Velocity
                    }
                )
            } else {
                // Tell drivetrain to apply no output
                stop()
            }


            println("Finished driveAlongChoreoPath at ${(t / totalTime * 100.0).round(2)}% done")
            // Publish empty data to show that the path is done
            Logger.recordOutput("Drive/Path/Pose", Pose2d())
            // Stop and reset timer so command can run again
            firstLoop = true
            t = 0.0
            timer.stop()
            timer.reset()
        }.withName("DriveAlongChoreoPath")
    }

    // OTHER

    /**
     * Simple constructor for creating an [Autopilot] object.
     *
     * @param maxVelocity The maximum velocity Autopilot will allow. meters/sec
     * @param maxAcceleration The maximum acceleration Autopilot will allow. meters/sec^2
     * @param maxJerk The maximum jerk Autopilot will allow. meters/sec^3
     * @param xyTolerance The xy translation tolerance for the robot to be at the target position, effects [Autopilot.atTarget]. Meters
     * @param thetaTolerance The theta rotation tolerance for the robot to be at the target position, effects [Autopilot.atTarget]. Radians
     * @param beelineRadius The beeline radius is a distance where, under that range, an entry angle is no longer respected. Default value 8 cm
     *
     * @see Autopilot
     * @see APConstraints
     * @see APProfile
     */
    fun createAPObject(
        maxVelocity: LinearVelocity,
        maxAcceleration: LinearAcceleration,
        maxJerk: Velocity<LinearAccelerationUnit>,
        xyTolerance: Distance,
        thetaTolerance: Angle,
        beelineRadius: Distance = 8.0.centimeters
    ): Autopilot {
        return Autopilot(APProfile(APConstraints(maxVelocity.asMetersPerSecond, maxAcceleration.asMetersPerSecondPerSecond, maxJerk.asMetersPerSecondCubed))
            .withErrorXY(xyTolerance).withErrorTheta(thetaTolerance).withBeelineRadius(beelineRadius)
        )
    }

    // SysID Routines

    /** Used to find drive motor PID and SVA constants. */
    private val translationSysIdRoutine = SysIdRoutine(
        SysIdRoutine.Config(
            null,
            7.0.volts,
            2.0.seconds
        ) { state: SysIdRoutineLog.State ->
            SignalLogger.writeString("SysIdTranslation_State", state.toString())
            Logger.recordOutput("SysIdTranslation_State", state.toString())
          },
        Mechanism({ output: Voltage ->
            modules.forEachIndexed { i, m ->
                Logger.recordOutput("SysID/Translation/motor${i}Position", m.driveMotor.position.valueAsDouble + (Math.random() - 0.5) * 0.0001)
                Logger.recordOutput("SysID/Translation/motor${i}Velocity", m.driveMotor.velocity.valueAsDouble + (Math.random() - 0.5) * 0.0001)
                Logger.recordOutput("SysID/Translation/motor${i}Volts Applied", m.driveMotor.motorVoltage.valueAsDouble + (Math.random() - 0.5) * 0.0001)
            }
            setControl(SysIdSwerveTranslation().withVolts(output))
        }, null, this)
    )
    /** Used to find [driveAtAnglePIDController] PID values. */
    private val rotationSysIdRoutine = SysIdRoutine(
        SysIdRoutine.Config(
            Units.Volts.of(Math.PI / 6).per(Units.Second),
            Math.PI.volts,
            5.0.seconds
        ) { state: SysIdRoutineLog.State ->
            SignalLogger.writeString("SysIdRotation_State", state.toString())
            Logger.recordOutput("SysIdRotation_State", state.toString())
          },
        Mechanism({ output: Voltage ->
            /* output is actually radians per second, but SysId only supports "volts" */
            setControl(SysIdSwerveRotation().withRotationalRate(output.asVolts))
            /* also log the requested output for SysId */
            // Adding randomness because values need to constantly be updating for sysid to pick up new samples
            SignalLogger.writeDouble("Rotational_Rate", output.asVolts + (Math.random() - 0.5) * 0.0001)
            Logger.recordOutput("Rotational_Rate", output.asVolts + (Math.random() - 0.5) * 0.0001)
            Logger.recordOutput("SysID/Rotation/yaw", gyro.yaw.valueAsDouble + (Math.random() - 0.5) * 0.0001)
            Logger.recordOutput("SysID/Rotation/yawRate", gyro.angularVelocityZWorld.valueAsDouble + (Math.random() - 0.5) * 0.0001)
        }, null, this)
    )
    /** Used to find steer motor PID and SVA constants. */
    private val steerSysIdRoutine = SysIdRoutine(
        SysIdRoutine.Config(
            null,
            7.0.volts,
            null
        ) { state: SysIdRoutineLog.State ->
            SignalLogger.writeString("SysIdSteer_State", state.toString())
            Logger.recordOutput("SysIdSteer_State", state.toString())
          },
        Mechanism({ volts: Voltage? -> setControl(SysIdSwerveSteerGains().withVolts(volts)) }, null, this)
    )

    // SysID Commands

    fun sysIDTranslationDynamic(direction: SysIdRoutine.Direction): Command = translationSysIdRoutine.dynamic(direction).beforeWait(1.0)
    fun sysIDTranslationQuasistatic(direction: SysIdRoutine.Direction): Command = translationSysIdRoutine.quasistatic(direction).beforeWait(1.0)
    fun sysIDRotationDynamic(direction: SysIdRoutine.Direction): Command = rotationSysIdRoutine.dynamic(direction).beforeWait(1.0)
    fun sysIDRotationQuasistatic(direction: SysIdRoutine.Direction): Command = rotationSysIdRoutine.quasistatic(direction).beforeWait(1.0)
    fun sysIDSteerDynamic(direction: SysIdRoutine.Direction): Command = steerSysIdRoutine.dynamic(direction).beforeWait(1.0)
    fun sysIDSteerQuasistatic(direction: SysIdRoutine.Direction): Command = steerSysIdRoutine.quasistatic(direction).beforeWait(1.0)

    // Full SysID test commands
    fun sysIDTranslationAll() = sequenceCommand(
        sysIDTranslationQuasistatic(SysIdRoutine.Direction.kForward),
        sysIDTranslationQuasistatic(SysIdRoutine.Direction.kReverse),
        sysIDTranslationDynamic(SysIdRoutine.Direction.kForward),
        sysIDTranslationDynamic(SysIdRoutine.Direction.kReverse)
    )
    fun sysIDRotationAll() = sequenceCommand(
        sysIDRotationQuasistatic(SysIdRoutine.Direction.kForward),
        sysIDRotationQuasistatic(SysIdRoutine.Direction.kReverse),
        sysIDRotationDynamic(SysIdRoutine.Direction.kForward),
        sysIDRotationDynamic(SysIdRoutine.Direction.kReverse),
    )
    fun sysIDSteerAll() = sequenceCommand(
        sysIDSteerQuasistatic(SysIdRoutine.Direction.kForward),
        sysIDSteerQuasistatic(SysIdRoutine.Direction.kReverse),
        sysIDSteerDynamic(SysIdRoutine.Direction.kForward),
        sysIDSteerDynamic(SysIdRoutine.Direction.kReverse),
    )

    // SIM
    var mapleSimDrivetrain: MapleSimCTRESwerveDrivetrain? = null//if (isReal || !useMapleSim) null else MapleSimCTRESwerveDrivetrain(150.0.pounds, 34.25.inches, 34.25.inches, pose, pigeon2.simState, *moduleConstants)

    /** Must be called periodically during sim for swerve sim to work */
    override fun updateSimState(dtSeconds: Double, supplyVoltage: Double) {
        if (isSim) {
            if (mapleSimDrivetrain != null) {
                mapleSimDrivetrain!!.updateCTRE(dtSeconds, supplyVoltage.volts, *modules)
            } else {
                super.updateSimState(dtSeconds, supplyVoltage)
            }
        } else {
            DriverStation.reportError("DriveIOCTRE.updateSim() called while robot is real", true)
            throw Error("DriveIOCTRE.updateSim() called while robot is real")
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun simulationPeriodic() {
        LoopLogger.record("b4 Drive Sim periodic")
        updateSimState(0.02, 12.0)
        if (mapleSimDrivetrain != null) {
            QuixVisionSim.updatePose(mapleSimDrivetrain!!.actualPoseInSimulationWorld)
            Logger.recordOutput("Drive/MapleSim/ActualPose", mapleSimDrivetrain!!.actualPoseInSimulationWorld)
        } else {
            QuixVisionSim.updatePose(pose)
        }
        LoopLogger.record("Drive Sim periodic")
    }
}