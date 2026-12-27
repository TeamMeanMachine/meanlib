package org.team2471.frc.lib.vision

import org.team2471.frc.lib.vision.photonVision.PhotonVisionCamera
import org.photonvision.estimation.TargetModel
import org.photonvision.simulation.VisionSystemSim
import org.photonvision.simulation.VisionTargetSim
import org.team2471.frc.lib.environment.isReal
import org.wpilib.fields.FieldTag
import org.wpilib.math.geometry.Pose2d
import org.wpilib.smartdashboard.Field2d

object QuixVisionSim {
    private val m_visionSim = VisionSystemSim("main")

    fun addCamera(camera: PhotonVisionCamera) {
        m_visionSim.addCamera(camera.cameraSim, camera.transform)
        println("vision sim has ${m_visionSim.cameraSims.size} cameras")
    }

    fun resetSimPose(pose: Pose2d) {
        m_visionSim.resetRobotPose(pose)
    }

    fun updatePose(pose: Pose2d) {
        m_visionSim.update(pose)
    }

    fun setTargets(tags: Array<FieldTag>) {
        if (!isReal) {
            tags.forEach {
                m_visionSim.addVisionTargets("apriltag", VisionTargetSim(it.pose, TargetModel.kAprilTag36h11, it.id))
            }
        }
    }

    val simField: Field2d
        get() = m_visionSim.debugField
}
