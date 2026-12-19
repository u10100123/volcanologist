package com.volcanologist.app.ble

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Verified Storz & Bickel Volcano Hybrid BLE GATT constants and codecs.
 *
 * Reference implementations verified against:
 * - SavageNL/home-assistant-volcano-hybrid (volcano_ble.py)
 * - firsttris/reactive-volcano-app (devices/volcano/protocol.ts)
 *
 * Base UUID suffix "5354-4f52-5a26-4249434b454c" spells ASCII "STORZ&BICKEL".
 */
object VolcanoBleConstants {

    const val DEVICE_NAME_PREFIX = "S&B VOLCANO"
    const val MIN_TEMP_C = 40
    const val MAX_TEMP_C = 230
    private const val MAX_VALID_TEMP_C = 653.6

    // Primary Control Service (10110000-...)
    val SERVICE_CONTROL_UUID: UUID = UUID.fromString("10110000-5354-4f52-5a26-4249434b454c")
    val CHAR_CURRENT_TEMP_UUID: UUID = UUID.fromString("10110001-5354-4f52-5a26-4249434b454c")
    val CHAR_TARGET_TEMP_UUID: UUID = UUID.fromString("10110003-5354-4f52-5a26-4249434b454c")
    val CHAR_LED_BRIGHTNESS_UUID: UUID = UUID.fromString("10110005-5354-4f52-5a26-4249434b454c")
    val CHAR_AUTO_OFF_TIME_UUID: UUID = UUID.fromString("1011000c-5354-4f52-5a26-4249434b454c")
    val CHAR_SHUT_OFF_UUID: UUID = UUID.fromString("1011000d-5354-4f52-5a26-4249434b454c")
    val CHAR_HEATER_ON_UUID: UUID = UUID.fromString("1011000f-5354-4f52-5a26-4249434b454c")
    val CHAR_HEATER_OFF_UUID: UUID = UUID.fromString("10110010-5354-4f52-5a26-4249434b454c")
    val CHAR_PUMP_ON_UUID: UUID = UUID.fromString("10110013-5354-4f52-5a26-4249434b454c")
    val CHAR_PUMP_OFF_UUID: UUID = UUID.fromString("10110014-5354-4f52-5a26-4249434b454c")

    // Status & Device Info Service (10100000-...)
    val SERVICE_STATUS_UUID: UUID = UUID.fromString("10100000-5354-4f52-5a26-4249434b454c")
    val CHAR_PRJ1V_STATUS_UUID: UUID = UUID.fromString("1010000c-5354-4f52-5a26-4249434b454c")
    val CHAR_PRJ2V_STATUS_UUID: UUID = UUID.fromString("1010000d-5354-4f52-5a26-4249434b454c")
    val CHAR_PRJ3V_STATUS_UUID: UUID = UUID.fromString("1010000e-5354-4f52-5a26-4249434b454c")
    val CHAR_FIRMWARE_VERSION_UUID: UUID = UUID.fromString("10100005-5354-4f52-5a26-4249434b454c")
    val CHAR_SERIAL_NUMBER_UUID: UUID = UUID.fromString("10100008-5354-4f52-5a26-4249434b454c")

    // Standard Bluetooth Client Characteristic Configuration Descriptor (CCCD)
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // PRJSTAT1 bitmasks (1010000c)
    const val MASK_PRJ1_ACTUATOR_FAULT = 0x0010 // 16
    const val MASK_PRJ1_HEATER_ON = 0x0020      // 32
    const val MASK_PRJ1_AUTO_SHUTDOWN = 0x0200  // 512
    const val MASK_PRJ1_TEMP_REACHED = 0x0400   // 1024
    const val MASK_PRJ1_PUMP_ON = 0x2000        // 8192

    data class Prj1Status(
        val rawRegister: Int,
        val heaterOn: Boolean,
        val pumpOn: Boolean,
        val atTemperature: Boolean,
        val autoShutdownArmed: Boolean,
        val actuatorFault: Boolean,
    )

    /**
     * Encodes target temperature in Celsius as 4-byte Little-Endian uint32 in 0.1°C units.
     * Example: 180°C -> 1800 -> [0x08, 0x07, 0x00, 0x00].
     */
    fun encodeTargetTemperature(tempCelsius: Int): ByteArray {
        val clamped = tempCelsius.coerceIn(MIN_TEMP_C, MAX_TEMP_C)
        val rawTenths = clamped * 10
        return ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(rawTenths)
            .array()
    }

    /**
     * Encodes heater/pump on or off command byte ([1] for ON characteristic, [0] for OFF characteristic).
     */
    fun encodeToggleCommand(on: Boolean): ByteArray = byteArrayOf(if (on) 0x01 else 0x00)

    /**
     * Decodes temperature characteristic (Little-Endian uint16 or uint32 in 0.1°C).
     * Returns null for invalid startup sentinel values.
     */
    fun decodeTemperature(bytes: ByteArray): Double? {
        if (bytes.isEmpty()) return null
        val raw = decodeUnsignedLittleEndian(bytes)
        val celsius = raw / 10.0
        if (celsius < 0.0 || celsius >= MAX_VALID_TEMP_C) return null
        return (celsius * 10.0).roundToInt() / 10.0
    }

    fun decodePrj1Status(bytes: ByteArray): Prj1Status {
        val reg = decodeUnsignedLittleEndian(bytes)
        return Prj1Status(
            rawRegister = reg,
            heaterOn = (reg and MASK_PRJ1_HEATER_ON) != 0,
            pumpOn = (reg and MASK_PRJ1_PUMP_ON) != 0,
            atTemperature = (reg and MASK_PRJ1_TEMP_REACHED) != 0,
            autoShutdownArmed = (reg and MASK_PRJ1_AUTO_SHUTDOWN) != 0,
            actuatorFault = (reg and MASK_PRJ1_ACTUATOR_FAULT) != 0,
        )
    }

    fun decodeAscii(bytes: ByteArray): String =
        bytes.toString(Charsets.UTF_8).trimEnd('\u0000', ' ')

    private fun decodeUnsignedLittleEndian(bytes: ByteArray): Int {
        var result = 0
        val count = minOf(bytes.size, 4)
        for (i in 0 until count) {
            result = result or ((bytes[i].toInt() and 0xFF) shl (8 * i))
        }
        return result
    }
}
