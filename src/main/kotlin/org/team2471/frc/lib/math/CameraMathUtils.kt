package org.team2471.frc.lib.math

import org.wpilib.math.linalg.MatBuilder
import org.wpilib.math.linalg.Matrix
import org.wpilib.math.numbers.N1
import org.wpilib.math.numbers.N3
import org.wpilib.math.util.Nat
import kotlin.math.*

/**
 * Utility class for performing various mathematical operations related to camera coordinates and
 * transformations. This class provides methods to convert between Cartesian coordinates and
 * bearing/elevation angles in both pinhole and spherical camera models, as well as methods to
 * convert between pixel coordinates and yaw/pitch angles.
 */
object CameraMathUtils {
    /**
     * Converts cartesian coordinates in camera frame to bearing/elevation that would be returned by a
     * pinhole camera model. X-forward, Y-left, Z-up.
     */
    fun cart2BEPinhole(cartesian: Matrix<N3, N1>): Pair<Double, Double> {
        val x: Double = cartesian.get(0, 0)
        val y: Double = cartesian.get(1, 0)
        val z: Double = cartesian.get(2, 0)

        val bearing = atan2(y, x)
        val elevation = atan2(z, x)

        // Negate bearing because camera returns +bearing to the right.
        return Pair(-bearing, elevation)
    }

    /**
     * Returns the camera-frame vector given the bearing and elevation in a pinhole model. X-forward,
     * Y-left, Z-up.
     */
    fun pinholeBE2Cart(bearing: Double, elevation: Double): Matrix<N3, N1> {
        // Negate bearing because camera +bearing is to the right.
        val x = 1.0
        val y = x * tan(-bearing)
        val z = x * tan(elevation)
        return MatBuilder.fill(Nat.N3(), Nat.N1(), x, y, z)
    }

    /**
     * Converts cartesian coordinates in camera frame to bearing/elevation in a spherical coordinate
     * system. X-forward, Y-left, Z-up.
     */
    fun cart2BESph(cartesian: Matrix<N3, N1>): Pair<Double, Double> {
        val x: Double = cartesian.get(0, 0)
        val y: Double = cartesian.get(1, 0)
        val z: Double = cartesian.get(2, 0)

        val bearing = atan2(y, x)
        val elevation = atan2(z, sqrt(x * x + y * y))

        return Pair(bearing, elevation)
    }

    /**
     * Converts bearing/elevation in a spherical coordinate system to cartesian coordinates.
     * X-forward, Y-left, Z-up.
     */
    fun beSph2Cart(bearing: Double, elevation: Double): Matrix<N3, N1> {
        val x = cos(bearing) * cos(elevation)
        val y = sin(bearing) * cos(elevation)
        val z = sin(elevation)
        return MatBuilder.fill(Nat.N3(), Nat.N1(), x, y, z)
    }

    /**
     * Converts X/Y pixels to yaw/pitch radians. +X right, +Y down. Estimtes camera center and focal
     * length from image size and FOV.
     */
    fun XYToYawPitchWithHeightAndFOV(
        x: Double,
        y: Double,
        imageWidth: Double,
        imageHeight: Double,
        fovWidth: Double,
        fovHeight: Double
    ): Pair<Double?, Double?> {
        val centerX = (imageWidth / 2.0) - 0.5
        val centerY = (imageHeight / 2.0) - 0.5
        val horizontalFocalLength = imageWidth / (2.0 * tan(fovWidth / 2.0))
        val verticalFocalLength = imageHeight / (2.0 * tan(fovHeight / 2.0))
        return XYToYawPitch(x, y, centerX, centerY, horizontalFocalLength, verticalFocalLength)
    }

    /** Converts X/Y pixels to yaw/pitch radians. +X right, +Y down.  */
    fun XYToYawPitch(
        x: Double,
        y: Double,
        centerX: Double,
        centerY: Double,
        horizontalFocalLength: Double,
        verticalFocalLength: Double
    ): Pair<Double, Double> {
        return Pair(
            atan((x - centerX) / horizontalFocalLength),
            -atan((y - centerY) / verticalFocalLength)
        )
    }

    /** Converts yaw/pitch radians to X/Y pixels. +X right, +Y down.  */
    fun yawPitchToXY(
        yaw: Double,
        pitch: Double,
        imageWidth: Double,
        imageHeight: Double,
        fovWidth: Double,
        fovHeight: Double
    ): Pair<Double, Double> {
        val centerX = (imageWidth / 2.0) - 0.5
        val centerY = (imageHeight / 2.0) - 0.5
        val horizontalFocalLength = imageWidth / (2.0 * tan(fovWidth / 2.0))
        val verticalFocalLength = imageHeight / (2.0 * tan(fovHeight / 2.0))
        return Pair(
            (tan(yaw) * horizontalFocalLength) + centerX,
            (tan(-pitch) * verticalFocalLength) + centerY
        )
    }
}
