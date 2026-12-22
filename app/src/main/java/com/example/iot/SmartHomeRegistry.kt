package com.example.iot

import com.example.domain.model.RiskLevel

/**
 * Smart Home IoT Telemetry & Control Hub Model for FRIDAY AI.
 * Manages connected smart lights, smart locks, thermostats, security cameras, and energy meters.
 */
data class SmartDevice(
    val deviceId: String,
    val name: String,
    val room: String,
    val type: DeviceType,
    val state: DeviceState,
    val valueLabel: String,
    val batteryPercent: Int? = null
)

enum class DeviceType(val displayName: String) {
    LIGHT("Smart Light"),
    LOCK("Smart Lock"),
    THERMOSTAT("Thermostat"),
    CAMERA("Security Camera"),
    PLUG("Smart Outlet"),
    SPEAKER("Smart Speaker")
}

data class DeviceState(
    val isOn: Boolean = false,
    val brightnessPercent: Int = 100,
    val temperatureCelsius: Float = 22.0f,
    val locked: Boolean = true,
    val colorHex: String = "#00FFFF"
)

object SmartHomeRegistry {
    val initialDevices = listOf(
        SmartDevice(
            deviceId = "dev_living_light",
            name = "Living Room Hologram Light",
            room = "Living Room",
            type = DeviceType.LIGHT,
            state = DeviceState(isOn = true, brightnessPercent = 85, colorHex = "#00FFFF"),
            valueLabel = "85% Brightness · Cyan",
            batteryPercent = null
        ),
        SmartDevice(
            deviceId = "dev_front_door_lock",
            name = "Stark Secure Front Door",
            room = "Entrance",
            type = DeviceType.LOCK,
            state = DeviceState(locked = true),
            valueLabel = "Secured & Bolted",
            batteryPercent = 94
        ),
        SmartDevice(
            deviceId = "dev_lab_thermostat",
            name = "Laboratory Climate Control",
            room = "Tech Lab",
            type = DeviceType.THERMOSTAT,
            state = DeviceState(isOn = true, temperatureCelsius = 21.5f),
            valueLabel = "21.5 °C · Optimal",
            batteryPercent = null
        ),
        SmartDevice(
            deviceId = "dev_perimeter_cam",
            name = "Perimeter Security Feed",
            room = "Exterior",
            type = DeviceType.CAMERA,
            state = DeviceState(isOn = true),
            valueLabel = "Live Stream Active 4K",
            batteryPercent = 88
        ),
        SmartDevice(
            deviceId = "dev_kitchen_plug",
            name = "Espresso & Coffee Hub",
            room = "Kitchen",
            type = DeviceType.PLUG,
            state = DeviceState(isOn = false),
            valueLabel = "Standby (0.4W)",
            batteryPercent = null
        )
    )
}
