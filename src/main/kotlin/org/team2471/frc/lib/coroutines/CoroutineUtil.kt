package org.team2471.frc.lib.coroutines

import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import org.team2471.frc.lib.commands.PeriodicScope
import org.team2471.frc.lib.environment.LOOP_PERIOD
import org.wpilib.driverstation.DriverStationErrors
import org.wpilib.system.Timer
import org.wpilib.system.Watchdog
import kotlin.time.Duration.Companion.seconds


/**
 * Runs the provided [body] of code periodically per [period] seconds.
 *
 * The provided [body] loop will continue to loop until [PeriodicScope.stop] is called, or an exception is thrown.
 * Note that if [PeriodicScope.stop] is called the body will continue to run to the end of the loop. If your
 * intention is to exit the code early, insert a return after calling [PeriodicScope.stop].
 *
 * The [period] parameter defaults to [org.team2471.frc.lib.environment.LOOP_PERIOD] seconds.
 *
 * If the [body] takes longer than the [period] to complete, a warning is printed. This can
 * be disabled by setting the [watchOverrun] parameter to false.
 */
suspend inline fun periodicSuspend(
    period: Double = LOOP_PERIOD,
    watchOverrun: Boolean = false,
    crossinline body: PeriodicScope.() -> Unit
) {
    val scope = PeriodicScope()

    val watchdog = if (watchOverrun) {
        Watchdog(period) { DriverStationErrors.reportWarning("Periodic loop overrun", true) }
    } else {
        null
    }

    while (true) {
        watchdog?.reset()
        val dt = measureTimeMonotonic {
            body(scope)
        }
        if (scope.isDone) break
        val remainder = period - dt
        if (remainder <= 0.0) {
            yield()
        } else {
            delay(remainder)
        }
    }
}

/**
 * Executes the given block and returns elapsed time in seconds.
 */
inline fun measureTimeMonotonic(body: () -> Unit): Double {
    val start = Timer.getMonotonicTimestamp()
    body()
    return Timer.getMonotonicTimestamp() - start
}

/**
 * Suspends the coroutine for [time] seconds.
 *
 * @see kotlinx.coroutines.delay
 */
suspend inline fun delay(time: Double) = delay(time.seconds)
