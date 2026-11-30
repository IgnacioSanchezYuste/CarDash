package com.cardash.data.obd

/**
 * Interpreta las respuestas de un adaptador ELM327 (OBD-II, modo 01 y 03). Tolerante con eco,
 * espacios, cabeceras, "SEARCHING..." y respuestas de varias centralitas. Nunca lanza.
 */
object ObdParser {

    /** Bytes de datos de la respuesta a "01 [pid]" (lo que va tras "41 [pid]"), o null si no hay. */
    fun pidBytes(pid: String, response: String): IntArray? = runCatching {
        val hex = clean(response)
        val marker = "41" + pid.uppercase()
        val index = hex.indexOf(marker)
        if (index < 0) return null
        val data = hex.substring(index + marker.length)
        val count = data.length / 2
        if (count == 0) return null
        IntArray(count) { data.substring(it * 2, it * 2 + 2).toInt(16) }
    }.getOrNull()

    fun rpm(response: String): Int? = pidBytes("0C", response)?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4 }

    fun speedKmh(response: String): Int? = pidBytes("0D", response)?.firstOrNull()

    fun coolantC(response: String): Int? = pidBytes("05", response)?.firstOrNull()?.minus(40)

    fun fuelLevelPercent(response: String): Int? = pidBytes("2F", response)?.firstOrNull()?.let { Math.round(it * 100f / 255f) }

    /** Caudal de aire (g/s), para estimar el consumo si el coche no da el PID 5E. */
    fun mafGramsPerSecond(response: String): Double? =
        pidBytes("10", response)?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 100.0 }

    /** Consumo instantáneo del motor (L/h), PID 5E. */
    fun fuelRateLitersPerHour(response: String): Double? =
        pidBytes("5E", response)?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 20.0 }

    /** Tensión de la batería con "AT RV" ("12.6V"). */
    fun voltage(response: String): Double? =
        Regex("""(\d{1,2}[.,]\d)\s*V""", RegexOption.IGNORE_CASE).find(response)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()

    /**
     * Códigos de avería del modo 03 ("43 01 33 02 40 00 00" → P0133, P0240). En CAN el primer
     * byte tras 43 es el número de códigos: se detecta porque deja un número impar de bytes.
     */
    fun troubleCodes(response: String): List<String> = runCatching {
        response.lines().flatMap { line ->
            val hex = clean(line)
            if (!hex.startsWith("43")) return@flatMap emptyList()
            var data = hex.substring(2)
            if ((data.length / 2) % 2 == 1) data = data.substring(2)
            data.chunked(4).filter { it.length == 4 && it != "0000" }.map(::decodeDtc)
        }.distinct()
    }.getOrDefault(emptyList())

    /** "0133" → "P0133". Los dos primeros bits indican el sistema: P motor, C chasis, B carrocería, U red. */
    fun decodeDtc(word: String): String {
        val first = word.substring(0, 1).toInt(16)
        val system = "PCBU"[first shr 2]
        val second = first and 0x3
        return "$system$second${word.substring(1)}"
    }

    /** Solo dígitos hexadecimales, sin eco ni prompts ("SEARCHING...", "BUS INIT", ">"). */
    fun clean(response: String): String =
        response.uppercase()
            .replace("SEARCHING...", "")
            .replace("BUS INIT...", "")
            .lines()
            .filterNot { it.contains("NO DATA") || it.contains("ERROR") || it.contains("UNABLE") || it.contains("?") }
            .joinToString("") { line -> line.substringAfter(':') }
            .filter { it in '0'..'9' || it in 'A'..'F' }

    /** Litros/hora a partir del caudal de aire: gasolina 14,7:1 y 745 g/L; diésel 14,5:1 y 832 g/L. */
    fun litersPerHourFromMaf(maf: Double, diesel: Boolean): Double {
        val afr = if (diesel) 14.5 else 14.7
        val density = if (diesel) 832.0 else 745.0
        return maf * 3600.0 / (afr * density)
    }
}
