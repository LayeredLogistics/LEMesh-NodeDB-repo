package us.lemesh.nodedb.data

import java.util.Locale

object TemperatureUtils {

    fun celsiusToFahrenheit(celsius: Float): Float = (celsius * 9f / 5f) + 32f

    fun celsiusToFahrenheit(celsius: Double): Double = (celsius * 9.0 / 5.0) + 32.0

    fun formatFahrenheit(celsius: Float): String =
        String.format(Locale.US, "%.1f°F", celsiusToFahrenheit(celsius))

    fun formatFahrenheit(celsius: Double): String =
        String.format(Locale.US, "%.1f°F", celsiusToFahrenheit(celsius))
}
