package org.team2471.frc.lib.localization

import org.littletonrobotics.junction.Logger
import org.photonvision.targeting.PhotonTrackedTarget
import org.team2471.frc.lib.environment.isSim
import org.team2471.frc.lib.logging.LoopLogger
import org.team2471.frc.lib.math.CameraMathUtils
import org.team2471.frc.lib.vision.PipelineVisionPacket
import org.team2471.frc.lib.vision.QuixVisionCamera
import org.team2471.frc.lib.vision.QuixVisionSim
import org.wpilib.fields.Field
import org.wpilib.fields.FieldTag
import org.wpilib.math.geometry.*
import org.wpilib.math.interpolation.TimeInterpolatableBuffer
import org.wpilib.math.kinematics.ChassisVelocities
import org.wpilib.system.Timer
import java.util.*
import kotlin.jvm.optionals.getOrNull
import kotlin.math.*

/**
 *  Class that handles combining vision, Quest, and odometry data into a single pose estimate. Inspired by Team 604's QuixSwerveLocalizer
 *
 *  Swerve odometry measurements are treated as relative pose sources with no latency. Measurements get continuously added onto each other.
 *
 *  Quest measurements are treated as an "absolute relative" pose source and correct for odometry drift. They offset the estimated pose by the difference between Quest pose change and odometry pose change.
 *
 *  Particle filter and single tag measurements are used as absolute pose sources. They offset the estimated pose by the camera estimate
 */
class PoseLocalizer(val field: Field, val cameras: List<QuixVisionCamera>) {
    val allTargets: Array<FieldTag> = field.getTags().toTypedArray()
    private val networkTable = NTManager()

    private val tagsToTrack = HashSet<Int>()
    private val singleTagTagsToTrack = HashSet<FieldTag>()

    private var doSingleTagCalculation = true
    private var doTrigTagsCalculation = true

    // Buffer of poses so we can get the interpolated pose at the time of a vision measurement.
    private val bufferHistorySeconds = 10.0
    /** Buffer of only the swerve odometry pose. */
    val odometryPoseBuffer = TimeInterpolatableBuffer.createBuffer<Pose2d>(bufferHistorySeconds)
    /** Buffer of swerve odometry and single tag pose. */
    val singleTagOdometryBuffer = TimeInterpolatableBuffer.createBuffer<Pose2d>(bufferHistorySeconds)
    /** Buffer of swerve odometry and multi trig tag pose. */
    val trigTagsOdometryBuffer = TimeInterpolatableBuffer.createBuffer<Pose2d>(bufferHistorySeconds)
    /** Buffer of the swerve odometry and ParticleFilter vision measurements. */
    val particleOdometryBuffer = TimeInterpolatableBuffer.createBuffer<Pose2d>(bufferHistorySeconds)

    /** Buffer of chassis speeds so we can get the interpolated chassis speed at the time of a vision measurement. */
    private val chassisSpeedsBuffer = TimeInterpolatableBuffer.createBuffer<ChassisVelocities>(bufferHistorySeconds)


    // ID of the current measurement. Used to sync between Robot and Particle Filter.
    private var currentId = 0

    // Map of {id: time}
    private val idToTimeMap = HashMap<Int, Double>()

    // Map of {time: Pair<NTOdometryMeasurement, NTVisionMeasurement>}
    private val timeToMeasurementMap = TreeMap<Double, Measurement>()

    // ID of the last measurement that was updated.
    private var lastUpdatedId = -1

    // Latest raw localization estimate from Particle Filter.
    private var latestRawEstimate = PoseEstimate()

    // Measurements within |kMutableTimeBuffer| of the current time are not considered final.
    // This gives us a chance to associate new vision measurements with past interpolated odometry measurements.
    private val kMutableTimeBuffer = 0.05 // seconds

    private var lastOdometryUpdateTime = 0.0

    /** Only Swerve odometry. No adjustments. */
    val odometryPose: Pose2d
        get() = odometryPoseBuffer.internalBuffer.lastEntry()?.value ?: Pose2d()
    /** Pose that only uses the closest Apriltag to correct itself. Used for precision but needs good tag visibility. */
    val singleTagPose: Pose2d
        get() = singleTagOdometryBuffer.internalBuffer.lastEntry()?.value ?: Pose2d()
    /** Pose that uses a single camera with multiple visible Apriltags to correct itself.*/
    val trigTagsPose: Pose2d
        get() = trigTagsOdometryBuffer.internalBuffer.lastEntry()?.value ?: Pose2d()
    /** Pose from the particle filter, used for full field localization but can be jittery. */
    val pose: Pose2d
        get() = particleOdometryBuffer.internalBuffer.lastEntry()?.value ?: Pose2d()

    /** Lastest estimate from the particle filter, before latency compensation. */
    val rawPose: Pose2d
        get() = latestRawEstimate.pose ?: Pose2d()

    val latestChassisSpeeds: ChassisVelocities
        get() = chassisSpeedsBuffer.internalBuffer.lastEntry()?.value ?: ChassisVelocities()


    fun resetPose(pose: Pose2d) {
        clearAllBuffers()

        val currentTime = Timer.getTimestamp()
        odometryPoseBuffer.addSample(currentTime, pose)
        singleTagOdometryBuffer.addSample(currentTime, pose)
        trigTagsOdometryBuffer.addSample(currentTime, pose)
        particleOdometryBuffer.addSample(currentTime, pose)
        lastOdometryUpdateTime = currentTime

        timeToMeasurementMap[currentTime] = Measurement(pose) // Using odometry pose for the particle filter odometry reference
    }

    fun resetRotation(rotation: Rotation2d) {
        val storedRawOdomTranslation = odometryPose.translation
        val storedSingleTagTranslation = singleTagPose.translation
        val storedTrigTagsTranslation = trigTagsPose.translation
        val storedVisionOdometryTranslation = pose.translation

        clearAllBuffers()

        val currentTime = Timer.getTimestamp()
        odometryPoseBuffer.addSample(currentTime, Pose2d(storedRawOdomTranslation, rotation))
        singleTagOdometryBuffer.addSample(currentTime, Pose2d(storedSingleTagTranslation, rotation))
        trigTagsOdometryBuffer.addSample(currentTime, Pose2d(storedTrigTagsTranslation, rotation))
        particleOdometryBuffer.addSample(currentTime, Pose2d(storedVisionOdometryTranslation, rotation))
        lastOdometryUpdateTime = currentTime

        timeToMeasurementMap[currentTime] = Measurement(Pose2d(storedRawOdomTranslation, rotation)) // Using odometry pose for the particle filter odometry reference
    }

    private fun clearAllBuffers() {
        odometryPoseBuffer.clear()
        singleTagOdometryBuffer.clear()
        trigTagsOdometryBuffer.clear()
        particleOdometryBuffer.clear()
        timeToMeasurementMap.clear()
        idToTimeMap.clear()
    }

    /**
     * Uses the latest pose estimate over NetworkTables and replays the latest odometry on top of it. For [particleOdometryBuffer] only
     */
    fun updateWithLatestPoseEstimate() {
        val startTimestamp = Timer.getMonotonicTimestamp()
        networkTable.updateInputs()
        LoopLogger.record("After nt updateInputs")

        val estimate = networkTable.latestPoseEstimate

        // Save for plotting/debugging purposes.
        latestRawEstimate = estimate

        // Only incorporate estimate if it is new.
        if (idToTimeMap.isEmpty() || estimate.id == lastUpdatedId || idToTimeMap[estimate.id] == null || estimate.pose == null) {
            Logger.recordOutput("Localizer/UpdateWithLatestPoseEstimate seconds", (Timer.getMonotonicTimestamp() - startTimestamp))
            Logger.recordOutput("Localizer/visionCorrection (m)", 0.0)
            return
        }
        lastUpdatedId = estimate.id

        // Save the pose before correction.
        val preCorrectionPose = this.pose

        val visionEstimateTime: Double = idToTimeMap[estimate.id]!!
        if (particleOdometryBuffer.internalBuffer.firstKey() > visionEstimateTime) {
//            println("vision measurement is too far in the past")
            return
        }
        val odometryAtEstimateTime = particleOdometryBuffer.getSample(visionEstimateTime).getOrNull()
        if (odometryAtEstimateTime == null) {
            println("odometryAtEstimateTime is null")
            return
        }
        particleOdometryBuffer.internalBuffer.correctFutureSamples(odometryAtEstimateTime, estimate.pose, visionEstimateTime)

        Logger.recordOutput("Localizer/UpdateWithLatestPoseEstimate seconds", (Timer.getMonotonicTimestamp() - startTimestamp))

        // Log magnitude of correction
        val postCorrectionPose = this.pose
        Logger.recordOutput("Localizer/visionCorrection (m)", postCorrectionPose.minus(preCorrectionPose).translation.norm)
    }

    fun update(odometryMeasurement: OdometryMeasurement, visionPackets: List<PipelineVisionPacket>, chassisVelocities: ChassisVelocities, wheelSlipFactor: Double = 0.0) {
        LoopLogger.record("PoseLocalizer.update()")
        networkTable.publishCameras(cameras)
        LoopLogger.record("NT publishCameras()")

        val currentTime = Timer.getTimestamp()

        val odomMeasurementPose = odometryMeasurement.robotPose
        val odometryTimestamp = odometryMeasurement.dataTimestamp

        val poseDelta = odomMeasurementPose.minus(odometryPose)

        // Add odometry pose delta to all buffers that use it
        val currOdomPose = odometryPose.plus(poseDelta)
        val currSingleTagPose = singleTagPose.plus(poseDelta)
        val currTrigTagsPose = trigTagsPose.plus(poseDelta)
        val currVisionPose = pose.plus(poseDelta)

        odometryPoseBuffer.addSample(odometryTimestamp, currOdomPose)
        singleTagOdometryBuffer.addSample(odometryTimestamp, currSingleTagPose)
        trigTagsOdometryBuffer.addSample(odometryTimestamp, currTrigTagsPose)
        particleOdometryBuffer.addSample(odometryTimestamp, currVisionPose)

        lastOdometryUpdateTime = odometryTimestamp

        chassisSpeedsBuffer.addSample(odometryTimestamp, chassisVelocities)

        timeToMeasurementMap[odometryTimestamp] = Measurement(currOdomPose) // Using odometry pose for the particle filter odometry reference

        LoopLogger.record("Added odom samples")

        for (cameraID in visionPackets.indices) {
            val detectedTags = ArrayList<Translation3d>()
            val vision = visionPackets[cameraID]

            val measurementTime = vision.captureTimestamp
            if (measurementTime > 0.0) {
                Logger.recordOutput("Localizer/measurementLatency[$cameraID]", currentTime - measurementTime)
            }

            if (!vision.hasTargets) {
                val array = arrayOf<Translation3d>()
                Logger.recordOutput<Translation3d>("Localizer/detectedTags[$cameraID]", *array)
                continue
            }

            if (odometryPoseBuffer.internalBuffer.firstKey() > measurementTime) {
//                println("camera measurement is too far in the past")
                continue
            }

            // Merge with the existing measurement if it already exists.
            var existingMeasurement = timeToMeasurementMap.get(measurementTime)

            // If there is no existing measurement, create a new one by interpolating pose.
            if (existingMeasurement == null) {
//                println("measurementTime: $measurementTime  lastQuestTimestamp: ${lastQuestMeasurement?.dataTimestamp}")
                existingMeasurement = Measurement(odometryPoseBuffer.getSample(measurementTime).get())
                timeToMeasurementMap[measurementTime] = existingMeasurement
            }

            // Set vision uncertainty based on chassis speeds.
            // The fast we are moving, the more uncertain we are.
            // TODO: Tune
            val interpolatedChassisSpeeds = chassisSpeedsBuffer.getSample(measurementTime).get()
            val pixelSigma: Double = max(
                100.0,
                5.0
                        + 10.0 * hypot(interpolatedChassisSpeeds.vx, interpolatedChassisSpeeds.vy)
                        + 20.0 * abs(interpolatedChassisSpeeds.omega)
            )
            existingMeasurement.setVisionUncertainty(pixelSigma * (1.0 - wheelSlipFactor))

            if (vision.targets != null) {
                for (target in vision.targets) {
                    if (tagsToTrack.contains(target.getFiducialId())) {
                        // Use AprilTag corners.
                        val detectedCorners= target.getDetectedCorners()
                        if (detectedCorners.isEmpty()) {
                            println("Camera: $cameraID sees tags but no tag corners! Upload a 3D camera calibration or select the correct resolution inside PV GUI.")
                        }
                        for (cornerID in detectedCorners.indices) {
                            existingMeasurement.addVisionMeasurement(
                                cameraID,
                                target.getFiducialId(),
                                cornerID,
                                detectedCorners[cornerID]
                            )
                        }
                        if (target.getFiducialId() <= allTargets.size) {
//                            detectedTags.add(Pose3d(this.pose).transformBy(cameras[cameraID].transform).translation)
                            detectedTags.add(allTargets[target.getFiducialId() - 1].pose.translation)
                        }
                    }
                }
            }
            Logger.recordOutput<Translation3d>("Localizer/detectedTags[$cameraID]", *detectedTags.toTypedArray())
        }
        LoopLogger.record("After camera for loop")
        publishImmutableEntries()
        LoopLogger.record("pubImmutableEntries()")
        if (doSingleTagCalculation) {
            computeSingleTagPose()
        }
        if (doTrigTagsCalculation) {
            computeTrigTagsPose()
        }
        LoopLogger.record("PoseLocalizer.update()")
    }

    /** Handles NT publishing, ID finalization, and cleanup.  */
    private fun publishImmutableEntries() {
        val currentTime = Timer.getTimestamp()

        // Times are in ascending order.
        val iterator = timeToMeasurementMap.entries.iterator()
        while (iterator.hasNext()) { // Iterator loop
            val entry = iterator.next()
            val time = entry.key

            // Entries within |kMutableTimeBuffer| of the current time are not considered final.
            // Once we reach this point we are done.
            if (currentTime - time < kMutableTimeBuffer) {
                break
            }

            // Entries older than |kMutableTimeBuffer| are considered immutable.
            // Assign them an ID and publish them.
            networkTable.publishMeasurement(entry.value, currentId)
            iterator.remove()

            idToTimeMap[currentId] = time
            currentId += 1
        }
    }

    // Do single-tag 3D-distance + angle based localization
    // Based on
    // https://github.com/Mechanical-Advantage/RobotCode2025Public/blob/c2bb0e79c466be33074577d51243258ec3d39f44/src/main/java/org/littletonrobotics/frc2025/RobotState.java#L194
    private fun computeSingleTagPose() {
        LoopLogger.record("computeSingleTagPose()")

        if (singleTagTagsToTrack.isEmpty()) {
            Logger.recordOutput("Localizer/DetectedSingleTag", *arrayOf<Translation2d>())
            return
        }

        val tagID = determineClosestTagID(this.pose)

        // Get latest measurement from either camera with a target.
        var latestTimestamp = 0.0
        var latestTarget: PhotonTrackedTarget? = null
        var cam: QuixVisionCamera? = null
        for (camera in cameras) {
            val measurement = camera.latestMeasurement
            if (measurement.captureTimestamp <= latestTimestamp) {
                continue
            }

            if (measurement.targets != null) {
                for (target in measurement.targets) {
                    if (target.fiducialId != tagID) {
                        continue
                    }
                    latestTimestamp = measurement.captureTimestamp
                    latestTarget = target
                    cam = camera
                }
            }
        }

        if (latestTarget == null || cam == null) {
            Logger.recordOutput("Localizer/DetectedSingleTag", *arrayOf<Translation2d>())
            return
        }
        if (odometryPoseBuffer.internalBuffer.firstKey() > latestTimestamp) {
            Logger.recordOutput("Localizer/DetectedSingleTag", *arrayOf<Translation2d>())
//            println("single tag result is too far in the past")
            return
        }

        // Compute single tag pose
        val interpolatedPose = odometryPoseBuffer.getSample(latestTimestamp).get()
        val interpolatedRotation = interpolatedPose.rotation
        val distance = latestTarget.bestCameraToTarget.translation.norm
        val robotToCam = cam.transform
        val camToTagTranslation = Pose3d(Translation3d.ZERO, Rotation3d(0.0, Math.toRadians(-latestTarget.getPitch()), Math.toRadians(-latestTarget.getYaw())))
            .transformBy(Transform3d(Translation3d(distance, 0.0, 0.0), Rotation3d.ZERO)).translation
            .rotateBy(Rotation3d(robotToCam.rotation.getX(), robotToCam.rotation.getY(), 0.0)).toTranslation2d()

        if (camToTagTranslation.norm < 1e-6) {
//            println("camToTagTranslation was equal to 0")
//            println("distance: ${distance}")
//            println("robotToCam: ${robotToCam.translation.norm}")
            return
        }
        val camToTagRotation = interpolatedRotation.plus(robotToCam.rotation.toRotation2d().plus(camToTagTranslation.angle.get()))

        val tagPose2d = allTargets[latestTarget.fiducialId - 1].pose.toPose2d()
        if (tagPose2d == null) {
            Logger.recordOutput("Localizer/DetectedSingleTag", *arrayOf<Translation2d>())
            return
        }

        val fieldToCameraTranslation = Pose2d(tagPose2d.translation, camToTagRotation.plus(Rotation2d.PI))
            .transformBy(Transform2d(camToTagTranslation.norm, 0.0, Rotation2d.ZERO)).translation
        val cameraPose = Pose3d.ZERO.transformBy(robotToCam)
        var robotPose = Pose2d(fieldToCameraTranslation, interpolatedRotation.plus(cameraPose.toPose2d().rotation))
            .transformBy(Transform2d(cameraPose.toPose2d(), Pose2d.ZERO))
        // Use gyro angle at time for robot rotation
        robotPose = Pose2d(robotPose.translation, interpolatedRotation)

        Logger.recordOutput("Swerve/SingleTagPoseRaw", robotPose)


        val odometryAtEstimateTime = singleTagOdometryBuffer.getSample(latestTimestamp).getOrNull()
        if (odometryAtEstimateTime == null) {
            println("single tag odometryAtEstimateTime is null")
            Logger.recordOutput("Localizer/DetectedSingleTag", *arrayOf<Translation2d>())
            return
        }
        // Update single tag buffer
        singleTagOdometryBuffer.internalBuffer.correctFutureSamples(odometryAtEstimateTime, robotPose, latestTimestamp)

        Logger.recordOutput("Localizer/DetectedSingleTag", *arrayOf(tagPose2d.translation))
        LoopLogger.record("computeSingleTagPose()")
    }

    // Compute field pose using least squares ray intersection from multiple tags. Code from Team 704.
    private fun computeTrigTagsPose() {
        // Get latest measurement from the camera with the most targets from the allowed set.
        var latestTimestamp = 0.0
        var cam: QuixVisionCamera? = null
        var validTargets: ArrayList<PhotonTrackedTarget>? = null

        val activeTags = singleTagTagsToTrack.map { it.id }

        for (camera in cameras) {
            val measurement = camera.latestMeasurement
            if (!measurement.hasTargets) {
                continue
            }

            // Collect all targets from allowed set
            val cameraTargets = ArrayList<PhotonTrackedTarget>()
            if (measurement.targets != null) {
                for (target in measurement.targets) {
                    if (activeTags.contains(target.getFiducialId())) {
                        cameraTargets.add(target)
                    }
                }
            }

            // Use this camera if it has enough valid targets
            val numTargets = cameraTargets.size.toDouble()
            if (numTargets >= 2) {
                if (validTargets == null || numTargets > validTargets.size || (numTargets == validTargets.size.toDouble() && measurement.captureTimestamp > latestTimestamp)) {
                    latestTimestamp = measurement.captureTimestamp
                    cam = camera
                    validTargets = cameraTargets
                }
            }
        }

        // Need at least 2 tags for triangulation
        if (validTargets == null) {
            return
        }

        if (cam == null) {
            Logger.recordOutput("Localizer/DetectedTrigTags", *arrayOf<Translation2d>())
            return
        }

        // Get interpolated pose and rotation at measurement time
        val interpolatedPose: Pose2d = odometryPoseBuffer.getSample(latestTimestamp).get()
        val interpolatedRotation = interpolatedPose.rotation
        val robotToCam: Transform3d = cam.transform
        val robotToFieldRotation = Rotation3d(0.0, 0.0, interpolatedRotation.radians)

        // Collect tag positions and ray angles
        val tagPositions = ArrayList<Translation2d>()
        val rayAngles = ArrayList<Double?>()

        for (target in validTargets) {
            // Get tag position (tag ID is 1-indexed, array is 0-indexed)
            val tagPos: Translation2d = allTargets[target.fiducialId - 1].pose.toPose2d().translation

            // Convert yaw/pitch to 3D direction vector in camera frame
            val dirCam = CameraMathUtils.pinholeBE2Cart(Math.toRadians(target.getYaw()), Math.toRadians(target.getPitch()))

            // Transform: camera frame → robot frame → field frame
            val dirRobot: Translation3d = Translation3d(dirCam.get(0, 0), dirCam.get(1, 0), dirCam.get(2, 0)).rotateBy(robotToCam.getRotation())
            val dirField = dirRobot.rotateBy(robotToFieldRotation)

            // Project to 2D and compute ray angle
            val alpha = atan2(dirField.y, dirField.x)

            tagPositions.add(tagPos)
            rayAngles.add(alpha)
        }

        // Least squares ray intersection: find C that minimizes sum of squared distances to all rays
        // For each ray i: normal n_i = (-sin(alpha_i), cos(alpha_i))
        // Solve: A * C = b, where A = sum(n_i * n_i^T), b = sum(n_i * (p_i dot n_i))
        var a00 = 0.0
        var a01 = 0.0
        var a11 = 0.0 // A matrix (symmetric)
        var b0 = 0.0
        var b1 = 0.0 // b vector

        for (i in tagPositions.indices) {
            val p = tagPositions.get(i)
            val alpha: Double = rayAngles.get(i)!!

            // Normal to ray (perpendicular direction)
            val nx = -sin(alpha)
            val ny = cos(alpha)

            // p dot n
            val pDotN = p.getX() * nx + p.getY() * ny

            // Accumulate A = sum(n * n^T)
            a00 += nx * nx
            a01 += nx * ny
            a11 += ny * ny

            // Accumulate b = sum(n * (p dot n))
            b0 += nx * pDotN
            b1 += ny * pDotN
        }

        // Solve 2x2 system: C = A^(-1) * b
        val det = a00 * a11 - a01 * a01

        // Guard against degenerate case (all rays nearly parallel)
        if (abs(det) < 1e-6) {
            return
        }

        // Camera position in field frame
        val cameraFieldPosition = Translation2d((a11 * b0 - a01 * b1) / det, (a00 * b1 - a01 * b0) / det)

        // Transform camera position to robot pose
        val cameraPose: Pose3d = Pose3d.ZERO.transformBy(robotToCam)
        var robotPose = Pose2d(cameraFieldPosition, interpolatedRotation.plus(cameraPose.toPose2d().rotation)).transformBy(Transform2d(cameraPose.toPose2d(), Pose2d.ZERO))
        // Use gyro angle for robot rotation
        robotPose = Pose2d(robotPose.translation, interpolatedRotation)

        Logger.recordOutput("Swerve/TrigPoseRaw", robotPose)
        Logger.recordOutput("Swerve/TrigPoseTagCount", validTargets.size)

        // Calibration
//        val rawCameraPose = Pose3d(robotPose).transformBy(robotToCam);
//        Logger.recordOutput("Swerve/RawCameraPose", rawCameraPose);
//        val blueCalibrationPose = Pose3d(1.547, 4.0, 0.0, Rotation3d.ZERO)
//        val calculatedRobotToCameraT = rawCameraPose.minus(blueCalibrationPose)
//        val calculatedRobotToCameraRotation = calculatedRobotToCameraT.rotation
//        println("" +
//                "${calculatedRobotToCameraRotation.measureX.asDegrees}, " +
//                "${calculatedRobotToCameraRotation.measureY.asDegrees}, " +
//                "${calculatedRobotToCameraRotation.measureZ.asDegrees}"
//        )

        // Replay odometry on top of latest estimate
        val odometryAtEstimateTime = trigTagsOdometryBuffer.getSample(latestTimestamp).getOrNull()
        if (odometryAtEstimateTime == null) {
            println("trig tags odometryAtEstimateTime is null")
            Logger.recordOutput("Localizer/DetectedTrigTags", *arrayOf<Translation2d>())
            return
        }
        trigTagsOdometryBuffer.internalBuffer.correctFutureSamples(odometryAtEstimateTime, robotPose, latestTimestamp)
    }

    fun determineClosestTagID(robotPose: Pose2d): Int {
        // Define tag indices
        val targetedTags = singleTagTagsToTrack

        // Evaluate each canidate
        var closestTagID = 0 // Is this the right initial value?
        var closestTagDist = Double.POSITIVE_INFINITY
        var closestTagPose = Pose2d()
        targetedTags.forEach {
            val tag: Pose2d = it.pose.toPose2d()
            val tagDist: Double = tag.translation.getDistance(robotPose.translation)

            if (tagDist < closestTagDist) {
                closestTagID = it.id
                closestTagDist = tagDist
                closestTagPose = it.pose.toPose2d()
            }
        }
        Logger.recordOutput("closest tag pose", closestTagPose)
        return closestTagID
    }

    init {
        println("Created PoseLocalizer with field '${field.name}' (${allTargets.size} targets) and ${cameras.size} cameras")

        if (isSim) {
            QuixVisionSim.setTargets(allTargets)
        }

        networkTable.publishField(field)

        trackAllTags()
        setSingleTagTagsToTrack(*allTargets)

    }

    fun trackAllTags() {
        tagsToTrack.clear()
        for (tag in allTargets) {
            tagsToTrack.add(tag.id)
        }
    }

    fun unTrackTags(vararg ids: Int) {
        ids.forEach { tagsToTrack.remove(it) }
    }

    fun disableSingleTagCalculation() {
        doSingleTagCalculation = false
    }
    fun enableSingleTagCalculation() {
        doSingleTagCalculation = true
    }

    fun disableTrigTagsCalculation() {
        doTrigTagsCalculation = false
    }
    fun enableTrigTagsCalculation() {
        doTrigTagsCalculation = true
    }

    fun setSingleTagTagsToTrack(vararg tags: FieldTag) {
        singleTagTagsToTrack.clear()
        singleTagTagsToTrack.addAll(tags)
    }

    data class OdometryMeasurement(val robotPose: Pose2d, val dataTimestamp: Double)

    /**
     *  Corrects the pose at [timestamp] and replays all later motion on top of the correction.
     *
     *  Each sample at or after [timestamp] keeps its movement relative to [reference], but that movement
     *  now starts from [corrected]. This stays accurate when the correction changes the heading.
     *
     *  @param reference The buffer's current, usually interpolated, pose at [timestamp].
     *  @param corrected The pose the robot should have had at [timestamp].
     *  @param timestamp The time of the measurement. In seconds.
     *
     *  @see NavigableMap.tailMap
     */
    fun NavigableMap<Double, Pose2d>.correctFutureSamples(reference: Pose2d, corrected: Pose2d, timestamp: Double) {
        if (reference == corrected) return
        this[timestamp] = reference
        tailMap(timestamp, true).replaceAll { _, pose -> corrected.plus(pose.minus(reference)) }
    }
}