package org.team2471.frc.lib.swerve

import choreo.trajectory.SwerveSample
import choreo.trajectory.Trajectory
import com.ctre.phoenix6.BaseStatusSignal
import com.ctre.phoenix6.CANBus
import com.ctre.phoenix6.SignalLogger
import com.ctre.phoenix6.StatusSignalCollection
import com.ctre.phoenix6.configs.CANcoderConfiguration
import com.ctre.phoenix6.configs.Pigeon2Configuration
import com.ctre.phoenix6.configs.TalonFXConfiguration
import com.ctre.phoenix6.hardware.CANcoder
import com.ctre.phoenix6.hardware.Pigeon2
import com.ctre.phoenix6.swerve.SwerveDrivetrain
import com.ctre.phoenix6.swerve.SwerveDrivetrainConstants
import com.ctre.phoenix6.swerve.SwerveModule.DriveRequestType
import com.ctre.phoenix6.swerve.SwerveModuleConstants
import com.ctre.phoenix6.swerve.SwerveRequest.*
import com.ctre.phoenix6.swerve.utility.PhoenixPIDController
import com.therekrab.autopilot.APConstraints
import com.therekrab.autopilot.APProfile
import com.therekrab.autopilot.APTarget
import com.therekrab.autopilot.Autopilot
import org.littletonrobotics.junction.AutoLogOutput
import org.littletonrobotics.junction.Logger
import org.team2471.frc.lib.hardware.ctre.ApplyModuleStates
import org.team2471.frc.lib.hardware.ctre.setCANCoderAngle
import org.team2471.frc.lib.hardware.loggedMotors.LoggedTalonFX
import org.team2471.frc.lib.math.findClosestPointOnLine
import org.team2471.frc.lib.math.normalize
import org.team2471.frc.lib.math.round
import org.team2471.frc.lib.math.toPose2d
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
import org.team2471.frc.lib.units.inches
import org.team2471.frc.lib.units.meters
import org.team2471.frc.lib.units.metersPerSecond
import org.team2471.frc.lib.units.radiansPerSecond
import org.team2471.frc.lib.logging.LoopLogger
import org.team2471.frc.lib.commands.periodic
import org.team2471.frc.lib.commands.command
import org.team2471.frc.lib.control.fullRoutineCommand
import org.team2471.frc.lib.environment.isReal
import org.team2471.frc.lib.environment.isRedAlliance
import org.team2471.frc.lib.environment.isSim
import org.team2471.frc.lib.math.translation
import org.team2471.frc.lib.units.Gs
import org.team2471.frc.lib.units.amps
import org.team2471.frc.lib.units.asMetersPerSecondCubed
import org.team2471.frc.lib.units.asMetersPerSecondSquared
import org.team2471.frc.lib.units.seconds
import org.team2471.frc.lib.units.wrap
import org.team2471.frc.lib.commands.PeriodicMechanism
import org.team2471.frc.lib.commands.onExit
import org.team2471.frc.lib.commands.unaryPlus
import org.team2471.frc.lib.hardware.ctre.coastMode
import org.team2471.frc.lib.energy.BatteryLogger
import org.team2471.frc.lib.environment.LOOP_PERIOD
import org.team2471.frc.lib.hardware.ctre.getRotorToSensorRatio
import org.team2471.frc.lib.hardware.ctre.modifyConfiguration
import org.team2471.frc.lib.hardware.ctre.sensorToMechanismRatio
import org.team2471.frc.lib.hardware.ctre.useRotorFeedbackSensor
import org.team2471.frc.lib.hardware.ctre.brakeMode
import org.team2471.frc.lib.hardware.ctre.refreshAll
import org.team2471.frc.lib.math.angleTo
import org.team2471.frc.lib.math.deadband
import org.team2471.frc.lib.math.findClosestPointOnCircle
import org.team2471.frc.lib.units.metersPerSecondSquared
import org.team2471.frc.lib.units.volts
import org.team2471.frc.lib.units.voltsPerSecond
import org.team2471.frc.lib.vision.QuixVisionSim
import org.wpilib.command3.Command
import org.wpilib.command3.sysid.SysIdRoutine
import org.wpilib.driverstation.DriverStationErrors
import org.wpilib.driverstation.RobotState
import org.wpilib.math.controller.PIDController
import org.wpilib.math.geometry.Pose2d
import org.wpilib.math.geometry.Rotation2d
import org.wpilib.math.geometry.Transform2d
import org.wpilib.math.geometry.Translation2d
import org.wpilib.math.kinematics.ChassisVelocities
import org.wpilib.math.kinematics.SwerveModulePosition
import org.wpilib.math.kinematics.SwerveModuleVelocity
import org.wpilib.preferences.Preferences
import org.wpilib.system.Timer
import org.wpilib.units.LinearAccelerationUnit
import org.wpilib.units.Units
import org.wpilib.units.measure.Angle
import org.wpilib.units.measure.AngularVelocity
import org.wpilib.units.measure.Distance
import org.wpilib.units.measure.LinearAcceleration
import org.wpilib.units.measure.LinearVelocity
import org.wpilib.units.measure.Time
import org.wpilib.units.measure.Velocity
import org.wpilib.units.measure.Voltage
import org.wpilib.sysid.SysIdRoutineLog
import org.wpilib.util.Alert
import kotlin.jvm.optionals.getOrNull
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Mechanism to interface with the CTRE [SwerveDrivetrain]
 *
 * Has abstract members to be overridden on a per-robot basis.
 *
 * Implements [PeriodicMechanism].
 */
abstract class SwerveDriveSubsystem(
    driveConstants: SwerveDrivetrainConstants<Pigeon2Configuration>,
    vararg val moduleConstants: SwerveModuleConstants<TalonFXConfiguration, TalonFXConfiguration, CANcoderConfiguration>
): SwerveDrivetrain<LoggedTalonFX, LoggedTalonFX, CANcoder, Pigeon2>(
    { deviceId: Int, canbus: CANBus -> LoggedTalonFX(deviceId, canbus) }, // Drive
    { deviceId: Int, canbus: CANBus -> LoggedTalonFX(deviceId, canbus) }, // Steer
    { deviceId: Int, canbus: CANBus -> CANcoder(deviceId, canbus) }, // Encoder
    { deviceId: Int, canbus: CANBus -> Pigeon2(deviceId, canbus) }, // Gyro
    driveConstants,
    0.0,
    *moduleConstants
), PeriodicMechanism {

    /** Percentage of max speed to drive using the joysticks. */
    abstract fun getJoystickPercentageVelocities(): ChassisVelocities

    /** Autopilot limits velocity, acceleration, and jerk when driving to a point. It can also respect an approach angle.
     * Better alternative to [driveToPointCmd], use [driveToAutopilotPointCmd] instead. Use [createAPObject] to construct and configure an instance. */
    abstract val autoPilot: Autopilot

    /** Path following xy error pid controller. Used in [driveAlongChoreoPathCmd]. Error in meters -> added xy velocity m/s. */
    abstract val pathTranslationController: PIDController //= PIDController(7.0, 0.0, 0.0)
    /** Path following heading error pid controller. Used in [driveAlongChoreoPathCmd]. Error in radians -> added rotational velocity rad/s. */
    abstract val pathThetaController: PIDController //= PIDController(7.0, 0.0, 0.0)

    /** [driveToPointCmd] pid controller in auto. Error in meters -> applied speed m/s. */
    abstract val autoDriveToPointController: PIDController //= PIDController(3.0, 0.0, 0.1)
    /** [driveToPointCmd] pid controller in teleop. Error in meters -> applied speed m/s. */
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
     * Wheel odometry position of the robot. Use this for resetting position
     *
     * Abstract to allow for other pose sources (like cameras) to override the setter and to reset when this is set.
     */
    @get:AutoLogOutput(key = "Drive/Pose")
    abstract var pose: Pose2d

    /**
     * Odometry heading. Use this for resetting heading.
     *
     * Abstract to allow for other pose sources (like cameras) to override the setter and to reset when this is set.
     */
    abstract var heading: Rotation2d

    /**
     * Point where the robot rotates from.
     */
    abstract var centerOfRotation: Translation2d

    /** Use MapleSim to simulate the swerve or CTRE? */
    var useMapleSim: Boolean = false
        set(value) {
            field = value
    //        mapleSimDrivetrain = if (isReal || !useMapleSim) null else MapleSimCTRESwerveDrivetrain( TODO MAPLESIM
    //            150.0.pounds,
    //            34.25.inches,
    //            34.25.inches,
    //            pose,
    //            pigeon2.simState,
    //            *moduleConstants
    //        )
        }

    /** Stores information about the current state of the drivetrain */
    var savedState: SwerveDriveState = stateCopy
        private set

    /** Robot-centric velocity of drivetrain xy and heading. */
    val robotRelativeChassisVelocity: ChassisVelocities
        get() = savedState.Velocity

    /** Field-centric velocity of drivetrain xy and heading. */
    @get:AutoLogOutput(key = "Drive/State/Velocities")
    val chassisVelocities: ChassisVelocities
        get() = robotRelativeChassisVelocity.toFieldRelative(pose.rotation)

    val robotCentricWantedVelocities: ChassisVelocities
        get() = kinematics.toChassisVelocities(*moduleTargets)

    val wantedVelocities: ChassisVelocities
        get() = robotCentricWantedVelocities.toFieldRelative(pose.rotation)

    /** Field-centric drivetrain xy velocity. */
    @get:AutoLogOutput(key = "Drive/State/Velocity")
    val velocity: Translation2d get() = chassisVelocities.translation

    val wantedVelocity: Translation2d
        get() = wantedVelocities.translation

    /** Field-centric drivetrain xy acceleration. */
    @get:AutoLogOutput(key = "Drive/State/Acceleration")
    var acceleration = Translation2d(0.0, 0.0)
        private set

    /** Field-centric drivetrain xy jerk. */
    @get:AutoLogOutput(key = "Drive/State/Jerk")
    var jerk = Translation2d(0.0, 0.0)
        private set

    private var prevTime = -LOOP_PERIOD

    /** Stores the velocity and angle of each swerve module. */
    @get:AutoLogOutput(key = "Drive/State/Modules/ModuleStates")
    val moduleStates: Array<SwerveModuleVelocity>
        get() = savedState.ModuleVelocities

    /** Stores the velocity and angle setpoints of each swerve module. */
    @get:AutoLogOutput(key = "Drive/State/Modules/ModuleTargets")
    val moduleTargets: Array<SwerveModuleVelocity>
        get() = savedState.ModuleTargets

    /** Stores the distance and angle of each swerve module. */
    @get:AutoLogOutput(key = "Drive/State/Modules/ModulePositions")
    val modulePositions: Array<SwerveModulePosition>
        get() = savedState.ModulePositions

    /** The raw heading of the robot, unaffected by vision updates and odometry resets. Not Wrapped */
    @get:AutoLogOutput(key = "Drive/State/RawHeading")
    val rawHeading: Rotation2d
        get() = savedState.RawHeading

    /** The timestamp of the state capture, in the timebase of [com.ctre.phoenix6.Utils.getCurrentTimeSeconds] */
    @get:AutoLogOutput(key = "Drive/State/Timestamp")
    val stateTimestamp: Double
        get() = savedState.Timestamp

    /** Loop frequency of the odometry thread. */
    @get:AutoLogOutput(key = "Drive/State/OdometryPeriod")
    val odometryPeriod: Double
        get() = savedState.OdometryPeriod

    /** Successful Data Acquisitions */
    @get:AutoLogOutput(key = "Drive/State/Daqs/SuccessfulDaqs")
    val successfulDaqs: Int
        get() = savedState.SuccessfulDaqs

    /** Failed Data Acquisitions */
    @get:AutoLogOutput(key = "Drive/State/Daqs/FailedDaqs")
    val failedDaqs: Int
        get() = savedState.FailedDaqs

    private val gyro: Pigeon2
        get() = pigeon

    @get:AutoLogOutput(key = "Drive/Gyro/isConnected")
    val gyroConnected: Boolean
        get() = gyro.isConnected

    @get:AutoLogOutput(key = "Drive/Gyro/Yaw")
    val rawGyroYaw: Angle
        get() = BaseStatusSignal.getLatencyCompensatedValueAsDouble(gyro.yaw, gyro.angularVelocityZProj).degrees.wrap()

    @get:AutoLogOutput(key = "Drive/Gyro/Pitch")
    val rawGyroPitch: Angle
        get() = BaseStatusSignal.getLatencyCompensatedValueAsDouble(gyro.pitch, gyro.angularVelocityXProj).degrees.wrap()

    @get:AutoLogOutput(key = "Drive/Gyro/Roll")
    val rawGyroRoll: Angle
        get() = BaseStatusSignal.getLatencyCompensatedValueAsDouble(gyro.roll, gyro.angularVelocityYProj).degrees.wrap()

    @get:AutoLogOutput(key = "Drive/Gyro/YawRate")
    val gyroYawRate: AngularVelocity
        get() = gyro.angularVelocityZProj.valueAsDouble.degreesPerSecond
    @get:AutoLogOutput(key = "Drive/Gyro/PitchRate")
    val gyroPitchRate: AngularVelocity
        get() = gyro.angularVelocityXProj.valueAsDouble.degreesPerSecond
    @get:AutoLogOutput(key = "Drive/Gyro/RollRate")
    val gyroRollRate: AngularVelocity
        get() = gyro.angularVelocityYProj.valueAsDouble.degreesPerSecond

    @get:AutoLogOutput(key = "Drive/Gyro/AccelerationX")
    val gyroAccelerationX: LinearAcceleration
        get() = (gyro.accelerationX.valueAsDouble - gyro.gravityVectorX.valueAsDouble).Gs
    @get:AutoLogOutput(key = "Drive/Gyro/AccelerationY")
    val gyroAccelerationY: LinearAcceleration
        get() = (gyro.accelerationY.valueAsDouble - gyro.gravityVectorY.valueAsDouble).Gs
    @get:AutoLogOutput(key = "Drive/Gyro/AccelerationZ")
    val gyroAccelerationZ: LinearAcceleration
        get() = (gyro.accelerationZ.valueAsDouble - gyro.gravityVectorZ.valueAsDouble).Gs

    @get:AutoLogOutput(key = "Drive/Gyro/yawLatency")
    val gyroLatency: Time
        get() = gyro.yaw.timestamp.latency.seconds

    @get:AutoLogOutput(key = "Drive/Gyro/supplyVoltage")
    val gyroVoltage: Voltage
        get() = gyro.supplyVoltage.value

    @get:AutoLogOutput(key = "Drive/Gyro/fault_BootIntoMotion")
    val gyroBootIntoMotionFault: Boolean
        get() = gyro.fault_BootIntoMotion.value

    @get:AutoLogOutput(key = "Drive/Gyro/fault_Undervoltage")
    val gyroUnderVoltageFault: Boolean
        get() = gyro.fault_Undervoltage.value

    @get:AutoLogOutput(key = "Drive/Gyro/fault_BootDuringEnable")
    val gyroBootDuringEnableFault: Boolean
        get() = gyro.fault_BootDuringEnable.value

    @get:AutoLogOutput(key = "Drive/Gyro/fault_SaturatedGyroscope")
    val gyroSaturatedGyroscopeFault: Boolean
        get() = gyro.fault_SaturatedGyroscope.value


    /** Array of module translations on the robot. */
    val moduleTranslations = moduleConstants.map { Translation2d(it.LocationX.meters, it.LocationY.meters) }.toTypedArray()

    /** Radius of swerve drivetrain */
    val driveBaseRadius = moduleTranslations.maxOf { it.norm.meters }

    /** The maximum translational speed of drivetrain. */
    val maxSpeed: LinearVelocity = moduleConstants.first().SpeedAt12Volts.metersPerSecond

    /** The maximum rotational speed of drivetrain. */
    val maxAngularVelocity: AngularVelocity = (maxSpeed.asMetersPerSecond / driveBaseRadius.asMeters).radiansPerSecond

    /**
     * Determines if the choreo paths should be flipped.
     * Dependent on [choreoPathsStartOnRed].
     *
     * true = paths need to be flipped
     * false = paths do not need to be flipped
     * */
    @get:AutoLogOutput(key = "Drive/Path/FlipChoreoPaths")
    val flipChoreoPaths
        get() = choreoPathsStartOnRed != isRedAlliance

    // ALERTS
    private val gyroDisconnectedAlert = Alert("Gyro Disconnected", Alert.Level.HIGH)
    private val driveDisconnectAlerts = Array(moduleConstants.size) { Alert("Module $it Drive Motor Disconnected", Alert.Level.HIGH) }
    private val steerDisconnectAlerts = Array(moduleConstants.size) { Alert("Module $it Steer Motor Disconnected", Alert.Level.HIGH) }
    private val encoderDisconnectAlerts = Array(moduleConstants.size) { Alert("Module $it Encoder Disconnected", Alert.Level.HIGH) }
    private var moduleErrorIndex = 0

    // OTHER

    // SWERVE REQUESTS

    /** Swerve request for driving using voltage out. XY𝞱-"power" (open loop) */
    private val fieldCentricVoltsDriveRequest = ApplyFieldVelocity()
        .withDriveRequestType(DriveRequestType.OpenLoopVoltage)
    /** Swerve request for driving using velocity PID. XY𝞱-velocity (closed loop)  */
    private val fieldCentricVelocityDriveRequest = ApplyFieldVelocity()
        .withDriveRequestType(DriveRequestType.Velocity)
    /** Swerve request for driving with velocity and PID-ing heading. XY-velocity 𝞱-position */
    private val driveAtAngleRequest = FieldCentricFacingAngle()
        .withDriveRequestType(DriveRequestType.Velocity)
    /** Swerve request for Choreo path following. XY-velocity 𝞱-position */
    private val pathFollowingDriveRequest = ApplyFieldVelocity()
        .withDriveRequestType(DriveRequestType.Velocity)


    // Module STATUS SIGNALS
    private val steerCurrentStatusSignals = modules.map { it.steerMotor.supplyCurrent }.toTypedArray() // Current
    private val driveCurrentStatusSignals = modules.map { it.driveMotor.supplyCurrent }.toTypedArray()

    private val driveAccelerationStatusSignals = modules.map { it.driveMotor.acceleration }.toTypedArray()

    /** Refresh these status signals every periodic loop */
    private val statusSignalsToRefreshPeriodically = StatusSignalCollection(*steerCurrentStatusSignals, *driveCurrentStatusSignals)

    // INITIALIZATION

    private var ranPostInit = false

    init {
        println("SwerveDriveSubsystem Initialization")
        println("maxSpeed: ${maxSpeed.asFeetPerSecond.round(2)} f/s and maxAngularSpeed: ${maxAngularVelocity.asDegreesPerSecond.round(2)} deg/s")

        // Register the telemetry loop function to be called during the odometry thread.
        // This function runs every time new swerve odometry data gets received. Every 4ms-1ms (depending on CAN bus speed)
        registerTelemetry(::telemetryLoop)
    }

    // Post init actions. Only runs once.
    // These actions aren't inside the standard init because they will crash the code by accessing abstract vars and applying them to method vars
    private fun postInit() {
        pathThetaController.enableContinuousInput(-Math.PI, Math.PI)
        driveAtAngleRequest.withHeadingPID(driveAtAnglePIDController.p, driveAtAnglePIDController.i, driveAtAnglePIDController.d)

        // Inside postInit to wait for motors to boot in simulation only.
        modules.forEach {
            it.steerMotor.modifyConfiguration {
                // Only read the steer CANcoder on initialization.
                // Reconfigure steer motor to use the integrated rotor feedback sensor instead of fused/synced/remote CANcoder.
                sensorToMechanismRatio(getRotorToSensorRatio()) // Swap rotorToSensor and sensorToMechanismRatio. This line must come before useRotorFeedbackSensor()
                useRotorFeedbackSensor()
            }
        }

        ranPostInit = true
    }

    // LOOPS

    override fun periodic() {
        LoopLogger.record("SwerveDriveSubsystem periodic")
        statusSignalsToRefreshPeriodically.refreshAll() // Refresh Motor current data

        if (!ranPostInit) {
            postInit()
        }

        // Disabled actions
        if (RobotState.isDisabled()) {
            // Set module setpoints to their current position.
            if (!RobotState.isAutonomous()) {
                setControl(ApplyModuleStates())
            }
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
        BatteryLogger.recordCurrent("Steer", steerCurrentStatusSignals.sumOf { it.valueAsDouble }.amps)
        BatteryLogger.recordCurrent("Drive", driveCurrentStatusSignals.sumOf { it.valueAsDouble }.amps)
        LoopLogger.record("SwerveDriveSubsystem periodic")
    }

    /**
     * Loop that is called every 10 ms (or less) during the odometry thread.
     * Updates [savedState] for up-to-date odometry information.
     */
    private fun telemetryLoop(state: SwerveDriveState) {
        val currTime = Timer.getMonotonicTimestamp()
        updateSavedState(state) // Refresh so we get current data

        // Calculate acceleration and jerk
        val prevAcceleration = acceleration
        val deltaTime = currTime - prevTime

        // Refresh drive motor acceleration data
        driveAccelerationStatusSignals.refreshAll()
        // To have accurate acceleration, we grab directly from the drive motor.
        acceleration = kinematics.toChassisVelocities(*moduleStates.mapIndexed { i, m ->
            SwerveModuleVelocity(driveAccelerationStatusSignals[i].valueAsDouble * moduleConstants[i].DriveMotorGearRatio * moduleConstants[i].WheelRadius, m.angle)
        }.toTypedArray()).translation

        jerk = ((acceleration - prevAcceleration) / deltaTime)

        val isGyroConnected = gyroConnected
        gyroDisconnectedAlert.set(!isGyroConnected)

        // Check if a part of any modules have been disconnected. Save on cycle time by only checking one module every loop.
        val module = modules[moduleErrorIndex]
        driveDisconnectAlerts[moduleErrorIndex].set(!module.driveMotor.isConnected)
        steerDisconnectAlerts[moduleErrorIndex].set(!module.steerMotor.isConnected)
        encoderDisconnectAlerts[moduleErrorIndex].set(!module.encoder.isConnected)
        moduleErrorIndex = (moduleErrorIndex + 1) % modules.size

        // Calculate heading from swerve odometry when gyro is disconnected. evil. this isn't reliable enough. Do lots of testing, disconnecting and reconnecting gyro
//        if (!isGyroConnected && isReal) {
//            val deltaYaw = kinematics.toChassisSpeeds(*moduleStates).omegaRadiansPerSecond * deltaTime
//            resetRotation(heading + deltaYaw.radians.asRotation2d)
//        }

        prevTime = currTime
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
//        mapleSimDrivetrain?.setSimulationWorldPose(Pose2d(translation, heading)) TODO MAPLESIM
        updateSavedState() // Refresh state so we see an instant response.
    }

    override fun resetRotation(rotation: Rotation2d?) {
        super.resetRotation(rotation)
//        mapleSimDrivetrain?.setSimulationWorldPose(Pose2d(pose.translation, rotation)) TODO MAPLESIM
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
        println("zero gyro isRedAlliance  $isRedAlliance zeroing to ${wantedAngle.degrees} degrees")
        heading = wantedAngle
        println("heading: $heading")
    }

    /**
     * Set the steering module offsets to the current position of the module. This "zeros" the steer motors.
     *
     * Usually each module bevel gear should face to the right (with perspective to robot) before running this.
     */
    fun setAngleOffsets() = command("SetAngleOffsets",this) {
        println("setting angle offsets")
        val offsets = modules.map { it.encoder.setCANCoderAngle(0.0.degrees) }
        offsets.forEachIndexed { i, offset ->
            Preferences.setDouble("Module $i Offset", offset.asDegrees)
        }
    }

    // CONTROL METHODS

    /**
     * Runs the drive at the desired velocity. Velocity control, Field-centric.
     * @param velocity Speeds in meters/sec
     */
    fun driveVelocity(velocity: ChassisVelocities) {
        Logger.recordOutput("Drive/Wanted ChassisSpeeds", velocity.toRobotRelative(heading))
        setControl(
            fieldCentricVelocityDriveRequest
                .withVelocity(velocity)
                .withCenterOfRotation(centerOfRotation)
        )
    }

    /**
     * Runs the drive at the desired percentage. Open loop voltage control, Field-centric.
     * @param speedsInPercentage Speeds in percentage of max speed
     */
    fun drivePercentage(speedsInPercentage: ChassisVelocities) {
        val speeds = ChassisVelocities(
            speedsInPercentage.vx * maxSpeed.asMetersPerSecond,
            speedsInPercentage.vy * maxSpeed.asMetersPerSecond,
            speedsInPercentage.omega * maxAngularVelocity.asRadiansPerSecond
        )
//        Logger.recordOutput("Drive/Wanted ChassisSpeeds", speeds.toRobotRelative(heading))
        setControl(
            fieldCentricVoltsDriveRequest
                .withVelocity(speeds)
                .withCenterOfRotation(centerOfRotation)
        )
    }

    /**
     * Runs the drive at the desired voltage. Open loop voltage control, Field-centric.
     * @param speedsInVolts Speeds in volts
     */
    fun driveVoltage(speedsInVolts: ChassisVelocities) {
        drivePercentage(speedsInVolts / 12.0)
    }

    /**
     * Set the swerve drive modules to point inward in an "X" fashion.
     */
    fun xPose() = setControl(SwerveDriveBrake())

    /**
     * Applies a 0v output to the drivetrain.
     */
    fun stopDrive() = drivePercentage(ChassisVelocities())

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
     * @see getJoystickPercentageVelocities
     * @see maxSpeed
     */
    fun getChassisVelocitiesFromJoystick(): ChassisVelocities = getJoystickPercentageVelocities().apply {
        vx *= maxSpeed.asMetersPerSecond
        vy *= maxSpeed.asMetersPerSecond
        omega *= maxAngularVelocity.asRadiansPerSecond
    }

    /**
     * Uses the [driveAtAnglePIDController] to drive the robot with a field-centric angle and translation.
     */
    fun driveAtAngle(angle: Angle, translation: Translation2d = getChassisVelocitiesFromJoystick().translation) =
        driveAtAngle(angle.asRotation2d, translation)

    /**
     * Uses the [driveAtAnglePIDController] to drive the robot with a field-centric angle and translation.
     */
    fun driveAtAngle(angle: Rotation2d, translation: Translation2d = getChassisVelocitiesFromJoystick().translation) {
        Logger.recordOutput("Drive/DriveAtAngle/Angle", angle)
        Logger.recordOutput("Drive/DriveAtAngle/Translation", translation)
        setControl(
            driveAtAngleRequest
                .withVelocityX(translation.x)
                .withVelocityY(translation.y)
                .withTargetDirection(angle)
                .withCenterOfRotation(centerOfRotation)
        )
    }

    /**
     * Preloads the drivetrain with the initial sample of a Choreo [trajectory]. Resets odometry depending on the value of [resetOdometry] (default: true)
     *
     * Typically, called before auto is enabled so the path-following setpoint is already in place when the robot enables, reducing delay between first enable and path following commands.
     *
     * @param trajectory Choreo path of the initial sample
     * @param resetOdometry whether to reset position to the sample's pose. Default: true
     */
    fun applyInitialChoreoSample(trajectory: Trajectory<SwerveSample>?, resetOdometry: Boolean = true) {
        val sample = trajectory?.getInitialSample(flipChoreoPaths)?.getOrNull()
        if (sample == null) {
            println("Initial Choreo sample from: ${trajectory?.name()} is Null")
            DriverStationErrors.reportWarning("Initial Choreo sample from: ${trajectory?.name()} is Null", true)
            return
        }

        if (resetOdometry) pose = sample.pose
        setControl(
            pathFollowingDriveRequest
                .withVelocity(sample.chassisSpeeds)
                .withWheelForceFeedforwardsX(sample.moduleForcesX())
                .withWheelForceFeedforwardsY(sample.moduleForcesY())
                .withCenterOfRotation(centerOfRotation)
        )
    }

    // COMMANDS

    /**
     * Drives the robot using the joystick. Velocity control [getChassisVelocitiesFromJoystick] Typically used for auto.
     */
    fun joystickVelocityDrive() = command("joystickVelocityDrive", this) {
        periodic {
            if (!RobotState.isAutonomous()) driveVelocity(getChassisVelocitiesFromJoystick())
        }
    }

    /**
     * Drives the robot using the joystick. Percent Out control [getJoystickPercentageVelocities] Typically used for teleop.
     */
    fun joystickPercentageDrive() = command("joystickPercentageDrive", this) {
        periodic {
            //get percentage out speeds and send it
            drivePercentage(getJoystickPercentageVelocities())
        }
    }

    /**
     * Translates the robot using the joystick, does not turn. Velocity Control [getChassisVelocitiesFromJoystick]
     */
    fun joystickOnlyTranslationDriveVelocity() = command("JoystickOnlyTranslationDriveVelocity", this) {
        periodic {
            driveVelocity(getChassisVelocitiesFromJoystick().apply { omega = 0.0 })
        }
    }

    /**
     * Translates the robot using the joystick, does not turn. Percent Out Control [getChassisVelocitiesFromJoystick]
     */
    fun joystickOnlyTranslationDrivePercentage()= command("JoystickOnlyTranslationDrivePercentage", this) {
        periodic {
            drivePercentage(getJoystickPercentageVelocities().apply { omega = 0.0 })
        }
    }

    /**
     * Translates the robot using the joystick and points the robot towards the supplied angle. Velocity Control [getChassisVelocitiesFromJoystick]
     */
    fun joystickStickAimDrive(fieldCentricAngleSupplier: () -> Angle) = command("joystickStickAimDrive", this) {
        periodic {
            driveAtAngle(fieldCentricAngleSupplier(), getChassisVelocitiesFromJoystick().translation)
        }
    }


    fun driveToPointCmd(
        wantedPose: Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        exitSupplier: ((Distance, Angle) -> Boolean)? = null,
        maxVelocity: LinearVelocity = maxSpeed
    ) = if (exitSupplier == null) {
        driveToPointCmd({ wantedPose }, poseSupplier, maxVelocity = maxVelocity)
    } else {
        driveToPointCmd({ wantedPose }, poseSupplier, exitSupplier, maxVelocity)
    }

    /**
     * Drives the robot to a [wantedPose]. Uses the [autoDriveToPointController] or [teleopDriveToPointController]
     *
     * @param wantedPose The pose to drive to
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param exitSupplier A function that returns true if the command should abort. The default value ends when the robot is within 0.75 inches of the target.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxVelocity] from constants.
     */
    fun driveToPointCmd(
        wantedPose: () -> Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        exitSupplier: (Distance, Angle) -> Boolean = { error, headingError -> error < 0.75.inches && headingError < 1.0.degrees },
        maxVelocity: LinearVelocity = maxSpeed
    ) = command("driveToPoint", this) {
        println("running driveToPoint")
        val pidController = if (RobotState.isAutonomous()) autoDriveToPointController else teleopDriveToPointController

        periodic {
            // Calculate pose error
            val wantedPose = wantedPose()
            val currentPose = poseSupplier()
            val poseError = wantedPose.minus(currentPose)
            val translationError = wantedPose.translation - currentPose.translation
            val distanceError = translationError.norm.meters
            val headingError = poseError.rotation.measure

            // Log errors
            Logger.recordOutput("Drive/DriveToPoint/DistanceErrorM", distanceError.asMeters)
            Logger.recordOutput("Drive/DriveToPoint/HeadingErrorD", headingError.asDegrees)
            Logger.recordOutput("Drive/DriveToPoint/Point", wantedPose)

            if (exitSupplier(distanceError, headingError.absoluteValue())) {
                println("stopping driveToPoint. Distance error ${distanceError.asInches.round(2)}in. Heading error ${headingError.asDegrees.round(2)}deg.")
                stop() // Stop periodic
                return@periodic // Stop doesn't end periodic immediately, must call return to stop the singular loop.
            }

            val velocityOutput = min(abs(pidController.calculate(distanceError.asMeters, 0.0)), maxVelocity.asMetersPerSecond)
            val wantedVelocity = translationError.normalize() * velocityOutput
            driveAtAngle(wantedPose.rotation, wantedVelocity)
        }

        stopDrive() // Stop driving
    }.onExit {
        Logger.recordOutput("Drive/DriveToPoint/Point", Pose2d())
        println("Exited driveToPoint")
    }

    /**
     * Drives the robot to a [wantedPose] using [Autopilot]. Uses [autoPilot] to control the robot.
     *
     * Finishes when the [Autopilot.atTarget] method returns true.
     *
     * @param wantedPose The position to drive to
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param entryAngle The angle [Autopilot] will try to enter the wantedPose at. The default value is null.
     */
    fun driveToAutopilotPointCmd(
        wantedPose: Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        entryAngle: Angle? = null,
        autopilotSupplier: Autopilot = autoPilot,
        earlyExit: ((Pose2d, APTarget) -> Boolean)? = null
    ) = if (earlyExit == null) {
        driveToAutopilotPointCmd({ wantedPose }, poseSupplier, { entryAngle }, autopilotSupplier)
    } else {
        driveToAutopilotPointCmd({ wantedPose }, poseSupplier, { entryAngle }, autopilotSupplier, earlyExit)
    }

    /**
     * Drives the robot to a [wantedPose] using [Autopilot]. Uses [autoPilot] to control the robot.
     *
     * Finishes when the [Autopilot.atTarget] method returns true.
     *
     * @param wantedPose The position to drive to
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param entryAngle The angle [Autopilot] will try to enter the wantedPose at. The default value is null.
     */
    fun driveToAutopilotPointCmd( // TODO: Do something better with rotation. idk what. (rotate when slow but rotation can't effect translation?)
        wantedPose: () -> Pose2d,
        poseSupplier: () -> Pose2d = { pose },
        entryAngle: () -> Angle? = { null },
        autopilot: Autopilot = autoPilot,
        exitSupplier: (Pose2d, APTarget) -> Boolean = { robotPose, target -> autopilot.atTarget(robotPose, target) }
    ) = command("DriveToAutopilotPoint",this) {
        println("running driveToAutopilotPoint")
        periodic {
            val wantedPose = wantedPose()
            val entryAngle = entryAngle()
            val pose = poseSupplier()
            var target = APTarget(wantedPose)
            if (entryAngle != null) target = target.withEntryAngle(entryAngle.asRotation2d)

            // Exit or Continue
            if (exitSupplier(pose, target)) {
                println("Stopping driveToAutopilotPoint error meters/rad: ${pose - wantedPose}")
                stop()
                return@periodic
            }

            // Calculate Output
            val output = autopilot.calculate(pose, robotRelativeChassisVelocity, target)
            val velocity = Translation2d(output.vx.asMetersPerSecond, output.vy.asMetersPerSecond)

            driveAtAngle(output.targetAngle(), velocity)

            Logger.recordOutput("Drive/AutoPilot/Velocity", velocity.norm)
            Logger.recordOutput("Drive/AutoPilot/Target", wantedPose)
        }

        stopDrive()
    }.onExit {
        Logger.recordOutput("Drive/AutoPilot/Target", Pose2d())
        println("Exited driveToAutopilotPointCmd")
    }

    /**
     * Drives the robot to the closest point on a circle but also lets the driver control the robot along it. Uses the [autoDriveToPointController] or [teleopDriveToPointController]
     *
     * @param center The field-centric center of the circle.
     * @param radius The radius of the circle.
     * @param headingSupplier A function that returns the wanted heading of the robot to align to. The default value doesn't restrict the heading and allows joystick rotation control.
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxSpeed] from constants.
     *
     * @see driveToPointCmd
     * @see joystickDriveAlongLineSegment
     */
    fun joystickDriveAlongCircle(
        center: Translation2d,
        radius: Distance,
        headingSupplier: () -> Rotation2d? = { null },
        poseSupplier: () -> Pose2d = { pose },
        lineTolerance: Distance = 0.5.inches,
        maxVelocity: LinearVelocity = maxSpeed
    ) = command("JoystickDriveAlongCircle", this) {
        +joystickDriveAlongLine(
            { findClosestPointOnCircle(center, radius, poseSupplier().translation) },
            { (poseSupplier().translation.angleTo(center) + 90.0.degrees).asRotation2d },
            headingSupplier,
            poseSupplier,
            lineTolerance,
            maxVelocity
        )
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
     * @see driveToPointCmd
     * @see joystickDriveAlongCircle
     */
    fun joystickDriveAlongLineSegment(
        pointOne: Translation2d,
        pointTwo: Translation2d,
        heading: Rotation2d? = null,
        poseSupplier: () -> Pose2d = { pose },
        lineTolerance: Distance = 0.5.inches,
        maxVelocity: LinearVelocity = maxSpeed
    ) = command("JoystickDriveAlongLineSegment", this) {
        if ((pointTwo - pointOne).angle.getOrNull() == null) {
            println("JoystickDriveAlongLineSegment: Invalid line angle. Are the points the same?")
            stopDrive()
            return@command
        }
        +joystickDriveAlongLine(
            { findClosestPointOnLine(pointOne, pointTwo, poseSupplier().translation) },
            { (pointTwo - pointOne).angle.getOrNull()!! },
            { heading },
            poseSupplier,
            lineTolerance,
            maxVelocity
        )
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
     * @see driveToPointCmd
     * @see joystickDriveAlongLineSegment
     */
    fun joystickDriveAlongLine(
        closestPointSupplier: () -> Translation2d,
        angleSupplier: () -> Rotation2d,
        headingSupplier: () -> Rotation2d? = { null },
        poseSupplier: () -> Pose2d = { pose },
        lineTolerance: Distance = 0.5.inches,
        maxVelocity: LinearVelocity = this.maxSpeed
    ) = command("JoystickDriveAlongLine", this) {
        periodic {
            val lineAngle = angleSupplier()
            val currentPose = poseSupplier()
            val linePoint = closestPointSupplier()
            val translationToPose = linePoint.minus(currentPose.translation)
            val distanceToPose = translationToPose.norm.deadband(lineTolerance.asMeters)
            val driveToPointPower = min(abs(teleopDriveToPointController.calculate(distanceToPose, 0.0)), maxVelocity.asMetersPerSecond)

            val driveToPointVelocity = translationToPose.normalize() * driveToPointPower
            val teleopChassisSpeeds = getChassisVelocitiesFromJoystick().apply {
                // Limit joystick speeds to be along the line
                val modifiedTranslation = translation.rotateBy(-lineAngle)
                val lineCentricTranslation = Translation2d(modifiedTranslation.x, 0.0).rotateBy(lineAngle)
                vx = lineCentricTranslation.x
                vy = lineCentricTranslation.y
            }

            val currentHeading = headingSupplier()
            if (currentHeading == null) {
                val driveToPointChassisSpeeds = ChassisVelocities(driveToPointVelocity.x, driveToPointVelocity.y, 0.0)
                val wantedChassisSpeeds = driveToPointChassisSpeeds + teleopChassisSpeeds
                driveVelocity(wantedChassisSpeeds)
            } else {
                val wantedVelocity = teleopChassisSpeeds.translation + driveToPointVelocity
                driveAtAngle(currentHeading, wantedVelocity)
            }
        }
    }.onExit {
        Logger.recordOutput("Drive/AlongLine/line", *arrayOf<Translation2d>())
        Logger.recordOutput("Drive/AlongLine/closestPoint", Pose2d())
        stopDrive()
        println("Exited joystickDriveAlongLine")
    }

    /**
     * Drives the robot to the closest point along a line specified by [pointOne] and [pointTwo]
     *
     * @param pointOne The first line endpoint.
     * @param pointTwo The second line endpoint.
     * @param heading The wanted heading of the robot to align to.
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param maxVelocity The maximum velocity of the robot. The default value is [maxVelocity] from constants.
     *
     * @see driveToPointCmd
     * @see joystickDriveAlongLineSegment
     * @see joystickDriveAlongCircle
     */
    fun driveToLineCmd(
        pointOne: Translation2d,
        pointTwo: Translation2d,
        heading: Rotation2d,
        poseSupplier: () -> Pose2d = { pose },
        exitSupplier: ((Distance, Angle) -> Boolean)? = null,
        maxVelocity: LinearVelocity = this.maxSpeed
    ) = command("DriveToLine",this) {
        println("running driveToLine")
        val closestPoseOnLine = findClosestPointOnLine(pointOne, pointTwo, poseSupplier().translation).toPose2d(heading)
        Logger.recordOutput("Drive/ToPointOnLine/Points", *arrayOf(pointOne, pointTwo))
        Logger.recordOutput("Drive/ToPointOnLine/ClosestPose", closestPoseOnLine)

        if (exitSupplier == null) {
            await(driveToPointCmd(closestPoseOnLine, poseSupplier, maxVelocity = maxVelocity))
        } else {
            await(driveToPointCmd(closestPoseOnLine, poseSupplier, exitSupplier, maxVelocity))
        }
    }.onExit {
        Logger.recordOutput("Drive/ToPointOnLine/Points", *arrayOf<Translation2d>())
        Logger.recordOutput("Drive/ToPointOnLine/ClosestPose", *arrayOf<Pose2d>())
    }

    /**
     * Drives the robot along a path from Choreo. Uses the [pathTranslationController], and [pathThetaController] to control the robot.
     *
     * [exitSupplier] or interrupt the command to exit early. Does not stop the robot unless the path duration finishes.
     *
     * @param path The path to drive along
     * @param poseSupplier A function that returns the pose of the robot. The default value is the swerve odometry.
     * @param resetOdometry Whether to reset the odometry to the start of the path. The default value is false.
     * @param exitSupplier A function that returns true if the command should abort. The default value ends when the path duration finishes.
     */
    fun driveAlongChoreoPathCmd( // TODO: TEST THIS CUZ MAYBE NO WORK. Test other cmds too. WAIT FOR CHOREO 2027
        path: Trajectory<SwerveSample>,
        poseSupplier: () -> Pose2d = ::pose,
        resetOdometry: Boolean = false,
        exitSupplier: (Double, Transform2d) -> Boolean = { percentage, error -> percentage >= 1.0 }
    ) = command("DriveAlongChoreoPath", this) {
        println("Running DriveAlongChoreoPath")

        val totalTime = path.totalTime
        val timer = Timer()

        if (resetOdometry) {
            pose = path.getInitialPose(flipChoreoPaths).get()
            val pose = pose
            println("Resetting odometry. (${pose.translation.x}, ${pose.translation.y}, ${pose.rotation.degrees})")
        }

        Logger.recordOutput("Drive/Path/Name", path.name())
        Logger.recordOutput("Drive/Path/TotalTime", totalTime)

        timer.start()

        periodic {
            val t = min(timer.get() + LOOP_PERIOD, totalTime) //added one loop period to start moving 1 frame faster
            LoopLogger.record("DriveAlongPath time")
            val percentComplete = t / totalTime
            val currentPose = poseSupplier()
            LoopLogger.record("DriveAlongPath poseSupplier")
            val sample = path.sampleAt(t, flipChoreoPaths).get()
            LoopLogger.record("DriveAlongPath sampleAt")
            val pathPose = sample.pose
            val error = pathPose - currentPose
            LoopLogger.record("DriveAlongPath pathInfo")

            Logger.recordOutput("Drive/Path/Done %", percentComplete)

            if (exitSupplier(percentComplete, error)) { // Exit path?
                println("Finished driveAlongChoreoPath at ${(t / totalTime * 100.0).round(2)}% done")
                this.stop()
                return@periodic
            }

            // Keep running path
            val pathSpeeds = sample.chassisSpeeds
            val moduleForcesX = sample.moduleForcesX()
            val moduleForcesY = sample.moduleForcesY()

            // Calculate added power based on translation/rotation errors
            val translationError = pathPose.translation - currentPose.translation
            val translationErrorPower = translationError.normalize() * pathTranslationController.calculate(-translationError.norm, 0.0)
            val thetaErrorPower = pathThetaController.calculate(-error.rotation.radians, 0.0)

            // Add together path wanted speeds and translation/heading error speeds
            val appliedVelocities = pathSpeeds + ChassisVelocities(translationErrorPower.x, translationErrorPower.y, thetaErrorPower)

            LoopLogger.record("DriveAlongPath pid")
            setControl(
                pathFollowingDriveRequest
                    .withVelocity(appliedVelocities)
                        .withWheelForceFeedforwardsX(moduleForcesX)
                    .withWheelForceFeedforwardsY(moduleForcesY)
                    .withCenterOfRotation(centerOfRotation)
            )
            LoopLogger.record("DriveAlongPath setControl")

            // Log path data
            Logger.recordOutput("Drive/Path/Time", t)
            Logger.recordOutput("Drive/Path/ChassisVelocities", pathSpeeds)
            Logger.recordOutput("Drive/Path/AppliedVelocities", appliedVelocities)
            Logger.recordOutput("Drive/Path/Path Pose", pathPose)
            Logger.recordOutput("Drive/Path/Path Velocity", pathSpeeds.translation.norm.metersPerSecond)
            Logger.recordOutput("Drive/Path/Path Acceleration", hypot(sample.ax, sample.ay).metersPerSecondSquared)
            Logger.recordOutput("Drive/Path/Module Forces X", moduleForcesX)
            Logger.recordOutput("Drive/Path/Module Forces Y", moduleForcesY)
//            Logger.recordOutput("Drive/Path/Pose Error", error.translation.norm.meters)
            LoopLogger.record("DriveAlongPath logger")
        }

        // Stopped driving path. Apply final sample if we are at the end.
        val endTime = timer.get() + LOOP_PERIOD
        if (endTime / totalTime >= 1.0) {
            // If the final sample doesn't exist, apply zero speeds.
            val finalSample = path.getFinalSample(flipChoreoPaths).getOrNull() ?: zeroSwerveSample
            val finalChassisVelocities = finalSample.chassisSpeeds
            setControl(
                pathFollowingDriveRequest
                    .withVelocity(finalChassisVelocities)
                    .withCenterOfRotation(centerOfRotation)
            )

            // Log final applied path data
            Logger.recordOutput("Drive/Path/ChassisVelocities", finalChassisVelocities)
            Logger.recordOutput("Drive/Path/AppliedVelocities", finalChassisVelocities)
            Logger.recordOutput("Drive/Path/Path Velocity", finalChassisVelocities.translation.norm.metersPerSecond)
            Logger.recordOutput("Drive/Path/Path Acceleration", hypot(finalSample.ax, finalSample.ay).metersPerSecondSquared)
            Logger.recordOutput("Drive/Path/Module Forces X", finalSample.moduleForcesX())
            Logger.recordOutput("Drive/Path/Module Forces Y", finalSample.moduleForcesY())
        }
        Logger.recordOutput("Drive/Path/Time", endTime)
    }.onExit {
        // Runs when completed and when interrupted.
        Logger.recordOutput("Drive/Path/Path Pose", Pose2d())
        println("Exited driveToPoint")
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
     * @param beelineRadius The beeline radius is a distance where, under that range, an entry angle is no longer respected. Default value is 8 cm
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
        return Autopilot(APProfile(APConstraints(maxVelocity.asMetersPerSecond, maxAcceleration.asMetersPerSecondSquared, maxJerk.asMetersPerSecondCubed))
            .withErrorXY(xyTolerance).withErrorTheta(thetaTolerance).withBeelineRadius(beelineRadius)
        )
    }

    private val translationSysIdRoutine = SysIdRoutine(
        SysIdRoutine.Config(
            1.0.voltsPerSecond,
            7.0.volts,
            2.0.seconds
        ) { state: SysIdRoutineLog.State ->
            SignalLogger.writeString("SysID/Translation/SysIdTranslation_State", state.toString())
            Logger.recordOutput("SysID/Translation/SysIdTranslation_State", state.toString())
        },
        SysIdRoutine.SysIdMechanism({ output: Voltage ->
            modules.forEachIndexed { i, module ->
                Logger.recordOutput(
                    "SysID/Translation/motor${i}Position",
                    module.driveMotor.position.valueAsDouble + (Math.random() - 0.5) * 0.0001
                )
                Logger.recordOutput(
                    "SysID/Translation/motor${i}Velocity",
                    module.driveMotor.velocity.valueAsDouble + (Math.random() - 0.5) * 0.0001
                )
                Logger.recordOutput(
                    "SysID/Translation/motor${i}Volts Applied",
                    module.driveMotor.motorVoltage.valueAsDouble + (Math.random() - 0.5) * 0.0001
                )
            }
            setControl(SysIdSwerveTranslation().withVoltage(output))
        }, null, this)
    )

    private val rotationSysIdRoutine = SysIdRoutine(
        SysIdRoutine.Config(
            Units.Volts.of(Math.PI / 6).per(Units.Second),
            Math.PI.volts,
            5.0.seconds
        ) { state: SysIdRoutineLog.State ->
            SignalLogger.writeString("SysIdRotation_State", state.toString())
            Logger.recordOutput("SysIdRotation_State", state.toString())
        },
        SysIdRoutine.SysIdMechanism({ output: Voltage ->
            setControl(SysIdSwerveRotation().withRotationalRate(output.asVolts))
            SignalLogger.writeDouble("Rotational_Rate", output.asVolts + (Math.random() - 0.5) * 0.0001)
            Logger.recordOutput("Rotational_Rate", output.asVolts + (Math.random() - 0.5) * 0.0001)
            Logger.recordOutput("SysID/Rotation/yaw", gyro.yaw.valueAsDouble + (Math.random() - 0.5) * 0.0001)
            Logger.recordOutput("SysID/Rotation/yawRate", gyro.angularVelocityZWorld.valueAsDouble + (Math.random() - 0.5) * 0.0001)
        }, null, this)
    )

    private val steerSysIdRoutine = SysIdRoutine(
        SysIdRoutine.Config(
            1.0.voltsPerSecond,
            7.0.volts,
            10.0.seconds
        ) { state: SysIdRoutineLog.State ->
            SignalLogger.writeString("SysIdSteer_State", state.toString())
            Logger.recordOutput("SysIdSteer_State", state.toString())
        },
        SysIdRoutine.SysIdMechanism({ output: Voltage ->
            setControl(SysIdSwerveSteerGains().withVoltage(output))
        }, null, this)
    )

    fun sysIDTranslationAllCmd(): Command = translationSysIdRoutine.fullRoutineCommand("sysIDTranslationAll")
    fun sysIDRotationAllCmd(): Command = rotationSysIdRoutine.fullRoutineCommand("sysIDRotationAll")
    fun sysIDSteerAllCmd(): Command = steerSysIdRoutine.fullRoutineCommand("sysIDSteerAll")

    // SIM
//    var mapleSimDrivetrain: MapleSimCTRESwerveDrivetrain? = if (isReal || !useMapleSim) null else MapleSimCTRESwerveDrivetrain(150.0.pounds, 34.25.inches, 34.25.inches, pose, pigeon2.simState, *moduleConstants) TODO MAPLESIM

    /** Must be called periodically during sim for swerve sim to work */
    override fun updateSimState(dtSeconds: Double, supplyVoltage: Double) {
        if (isSim) {
//            if (mapleSimDrivetrain != null) { TODO MAPLESIM (whole if statement)
//                mapleSimDrivetrain!!.updateCTRE(dtSeconds, supplyVoltage.volts, *modules)
//            } else {
                super.updateSimState(dtSeconds, supplyVoltage)
//            }
        } else {
            DriverStationErrors.reportError("DriveIOCTRE.updateSim() called while robot is real", true)
            throw Error("DriveIOCTRE.updateSim() called while robot is real")
        }
    }

    override fun simulationPeriodic() {
        LoopLogger.record("Drive Sim periodic")
        updateSimState(LOOP_PERIOD, 12.0)
        updateSavedState()
//            if (mapleSimDrivetrain != null) { TODO MAPLESIM (whole if statement)
//                QuixVisionSim.updatePose(mapleSimDrivetrain!!.actualPoseInSimulationWorld)
//                Logger.recordOutput("Drive/MapleSim/ActualPose", mapleSimDrivetrain!!.actualPoseInSimulationWorld)
//            } else {
        QuixVisionSim.updatePose(pose)
//            }
        LoopLogger.record("Drive Sim periodic")
    }
}