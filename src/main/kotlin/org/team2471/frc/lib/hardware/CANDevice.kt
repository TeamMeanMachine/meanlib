package org.team2471.frc.lib.hardware

import com.ctre.phoenix6.CANBus
import com.ctre.phoenix6.hardware.CANcoder
import org.wpilib.hardware.bus.CANPort

data class CANDevice(val id: Int, val bus: CANBus) {
    val port: CANPort
        get() = when (bus.name) {
            "can_s0" -> CANPort.CAN_S0
            "can_s1" -> CANPort.CAN_S1
            "can_s2" -> CANPort.CAN_S2
            "can_s3" -> CANPort.CAN_S3
            "can_s4" -> CANPort.CAN_S4
            else -> throw IllegalArgumentException("Invalid CANBus type")
        }

    constructor(id: Int, port: CANPort) : this(id, CANBus(port))

    companion object {
        // Helper constructors to create CANDevice instances using infix notation
        infix fun Int.bus(bus: CANBus): CANDevice {
            return CANDevice(this, bus)
        }
        infix fun Int.bus(bus: CANPort): CANDevice {
            return CANDevice(this, bus)
        }
    }
}


