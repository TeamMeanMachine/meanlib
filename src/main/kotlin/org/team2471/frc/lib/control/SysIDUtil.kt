package org.team2471.frc.lib.control

import org.team2471.frc.lib.commands.command
import org.team2471.frc.lib.units.seconds
import org.wpilib.command3.Command
//import org.wpilib.command3.sysid.SysIdRoutine
//import org.wpilib.units.measure.Time
//
///**
// * Returns a 4-part command that runs all [quasistatic] and [dynamic] tests with a [timeBetweenRoutines] delay between each test. (default 1s)
// *
// * 1. Runs FORWARD quasistatic
// * 2. Waits [timeBetweenRoutines]
// * 3. Runs REVERSE quasistatic
// * 4. Waits [timeBetweenRoutines]
// * 5. Runs FORWARD dynamic
// * 6. Waits [timeBetweenRoutines]
// * 7. Runs REVERSE dynamic
// */
//fun SysIdRoutine.fullRoutineCommand(name: String, timeBetweenRoutines: Time = 1.0.seconds): Command {
//    val routine = this
//    return command(name) {
//        println("Running SysID routine $name")
//        println("Running forward quasistatic")
//        await(routine.quasistatic(SysIdRoutine.Direction.FORWARD))
//        wait(timeBetweenRoutines)
//        println("Running reverse quasistatic")
//        await(routine.quasistatic(SysIdRoutine.Direction.REVERSE))
//        wait(timeBetweenRoutines)
//        println("Running forward dynamic")
//        await(routine.dynamic(SysIdRoutine.Direction.FORWARD))
//        wait(timeBetweenRoutines)
//        println("Running reverse dynamic")
//        await(routine.dynamic(SysIdRoutine.Direction.REVERSE))
//        println("Finished SysID routine $name")
//    }
//}