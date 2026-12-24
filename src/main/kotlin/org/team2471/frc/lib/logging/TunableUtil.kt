package org.team2471.frc.lib.logging

import org.wpilib.driverstation.DriverStationErrors
import org.wpilib.networktables.NetworkTable
import org.wpilib.networktables.NetworkTableInstance
import org.wpilib.telemetry.TelemetryTable
import org.wpilib.tunable.Selectable
import org.wpilib.tunable.Tunable
import org.wpilib.tunable.TunableConfig
import org.wpilib.tunable.TunableTable
import org.wpilib.tunable.Tunables


/**
 * Construct a [Tunable] from a [TelemetryTable]
 *
 * @param name The name of the tunable
 * @param initialValue The initial value of the tunable
 * @param persistent Whether the tunable should persist across reboots
 * @param tunableConfig Optional configuration of the tunable
 * @param onTune A callback to be called when the tunable is tuned
 */
fun <T> TelemetryTable.getTunable(name: String, initialValue: T, persistent: Boolean = false, tunableConfig: TunableConfig = TunableConfig(), onTune: (Tunable<T>) -> Unit = {}): Tunable<T> {
    val tunableTable = Tunables.getTable(this.path)
    return tunableTable.getTunable(name, initialValue, persistent, tunableConfig, onTune)
}

/**
 * Construct a [Tunable] from a [NetworkTable]
 *
 * @param name The name of the tunable
 * @param initialValue The initial value of the tunable
 * @param persistent Whether the tunable should persist across reboots
 * @param tunableConfig Optional configuration of the tunable
 * @param onTune A callback to be called when the tunable is tuned
 */
fun <T> NetworkTable.getTunable(name: String, initialValue: T, persistent: Boolean = false, tunableConfig: TunableConfig = TunableConfig(), onTune: (Tunable<T>) -> Unit = {}): Tunable<T> {
    val tunableTable = Tunables.getTable(this.path)
    return tunableTable.getTunable(name, initialValue, persistent, tunableConfig, onTune)
}

/**
 * Construct a [Tunable] from a [TunableTable]
 *
 * @param name The name of the tunable
 * @param initialValue The initial value of the tunable
 * @param persistent Whether the tunable should persist across reboots
 * @param tunableConfig Optional configuration of the tunable
 * @param onTune A callback to be called when the tunable is tuned
 */
fun <T> TunableTable.getTunable(name: String, initialValue: T, persistent: Boolean = false, tunableConfig: TunableConfig = TunableConfig(), onTune: (Tunable<T>) -> Unit = {}): Tunable<T> {
    try {
        val existingOnTune = tunableConfig.onTune
        var tunable: Tunable<T>? = null
        val config = tunableConfig
            .withProperty("persistent", persistent.toString())
            .withOnTune {
                existingOnTune?.run()
                tunable?.let(onTune)
            } // Configure persistence and onTune action

        val persistentValue = if (persistent) readPersistentValue(name, initialValue) else null

        val created = Tunable.createConfig(persistentValue ?: initialValue, config)
        tunable = created

        if (!this.publish(name, created)) { // Publish the tunable to the table
            DriverStationErrors.reportWarning("Failed to publish tunable ${this.path}$name", false)
        }
        return created
    } catch (e: Exception) {
        DriverStationErrors.reportError("Failed to create tunable $name: ${e.message}", e.stackTrace)
        throw e
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> TunableTable.readPersistentValue(name: String, initialValue: T): T? {
    if (initialValue == null) return null
    val entryPath = (path + name).replace(Regex("/+"), "/").removePrefix("/")
    val ntEntry = NetworkTableInstance.getDefault().getTable("Tunables").getEntry(entryPath)
    if (!ntEntry.exists()) return null

    val value = ntEntry.value.value ?: return null

    if (!initialValue::class.java.isInstance(value)) {
        DriverStationErrors.reportWarning("Persistent value type mismatch for $name (${ntEntry.name}): expected ${initialValue::class.java.simpleName}, got ${value::class.java.simpleName}", false)
        return null
    }
    return value as T
}

/**
 * Construct a [Tunable] from a [TelemetryTable]
 *
 * @param name The name of the tunable
 * @param getter Function to get the value of the tunable
 * @param setter Function to set the value of the tunable
 */
inline fun <reified T> TelemetryTable.getTunable(name: String, noinline getter: () -> T, noinline setter: (T) -> Unit): Tunable<T> {
    val tunableTable = Tunables.getTable(this.path)
    return tunableTable.getTunable(name, getter, setter)
}

/**
 * Construct a [Tunable] from a [TunableTable]
 *
 * @param name The name of the tunable
 * @param getter Function to get the value of the tunable
 * @param setter Function to set the value of the tunable
 */
inline fun <reified T> TunableTable.getTunable(name: String, noinline getter: () -> T, noinline setter: (T) -> Unit): Tunable<T> {
    val tunable = Tunable.create(getter, setter, T::class.java)
    if (!this.publish(name, tunable)) {
        DriverStationErrors.reportWarning("Failed to publish tunable ${this.path}$name", false)
    }
    return tunable
}

/**
 * Construct a [Tunable] from a [NetworkTable]
 *
 * @param name The name of the tunable
 * @param getter Function to get the value of the tunable
 * @param setter Function to set the value of the tunable
 */
inline fun <reified T> NetworkTable.getTunable(name: String, noinline getter: () -> T, noinline setter: (T) -> Unit): Tunable<T> {
    val tunableTable = Tunables.getTable(this.path)
    return tunableTable.getTunable(name, getter, setter)
}

/**
 * Publish a [Selectable]
 *
 * @param name The name of the selectable in the tunable tables
 */
fun <T> Selectable<T>.publish(name: String): Selectable<T> {
    Tunables.publish(name, this)
    return this
}

