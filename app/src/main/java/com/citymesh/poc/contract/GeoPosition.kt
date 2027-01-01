package com.citymesh.poc.contract

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A position fix. See SPEC §7.7.
 *
 * @property latE7 latitude in degrees × 10⁷.
 * @property lonE7 longitude in degrees × 10⁷.
 * @property accuracyM radius in metres that contains the real position with about 68 % probability.
 */
data class GeoPosition(
    val latE7: Int,
    val lonE7: Int,
    val accuracyM: Int,
) {
    /** Distance to [other] in metres on a sphere (haversine). */
    fun distanceM(other: GeoPosition): Int {
        val lat1 = Math.toRadians(latE7 / E7)
        val lat2 = Math.toRadians(other.latE7 / E7)
        val halfLat = (lat2 - lat1) / 2
        val halfLon = Math.toRadians((other.lonE7.toLong() - lonE7) / E7) / 2
        val h = sin(halfLat).pow(2) + cos(lat1) * cos(lat2) * sin(halfLon).pow(2)
        return (2 * EARTH_RADIUS_M * asin(sqrt(h.coerceAtMost(1.0)))).roundToInt()
    }

    /** `lat=<deg>;lon=<deg>;accM=<n>`, as in the CSV and the result file. */
    fun describe(): String = "lat=${degrees(latE7)};lon=${degrees(lonE7)};accM=$accuracyM"

    /** Conversions. */
    companion object {
        private const val E7 = 1e7
        private const val EARTH_RADIUS_M = 6_371_000.0

        /** From degrees, as Android reports them. */
        fun ofDegrees(
            latitude: Double,
            longitude: Double,
            accuracyM: Int,
        ): GeoPosition = GeoPosition((latitude * E7).roundToInt(), (longitude * E7).roundToInt(), accuracyM)

        /** Reads the detail of a LOCATION event; null if it has no position. */
        fun parse(detail: String): GeoPosition? {
            val values = detail.split(';').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            return ofDegrees(
                latitude = values["lat"]?.toDoubleOrNull() ?: return null,
                longitude = values["lon"]?.toDoubleOrNull() ?: return null,
                accuracyM = values["accM"]?.toIntOrNull() ?: return null,
            )
        }

        private fun degrees(valueE7: Int): String = "%.7f".format(Locale.ROOT, valueE7 / E7)
    }
}
