package com.cardash.data.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ObdParserTest {

    @Test
    fun `rpm velocidad y temperatura con y sin espacios`() {
        assertEquals(1726, ObdParser.rpm("41 0C 1A F8\r\r"))
        assertEquals(1726, ObdParser.rpm("410C1AF8"))
        assertEquals(87, ObdParser.speedKmh("SEARCHING...\r41 0D 57"))
        assertEquals(90, ObdParser.coolantC("41 05 82"))
    }

    @Test
    fun `combustible caudal de aire y consumo`() {
        assertEquals(50, ObdParser.fuelLevelPercent("41 2F 80"))
        assertEquals(6.5, ObdParser.mafGramsPerSecond("41 10 02 8A")!!, 0.001)
        assertEquals(5.0, ObdParser.fuelRateLitersPerHour("41 5E 00 64")!!, 0.001)
        // ~6,5 g/s de aire en gasolina ≈ 2,1 L/h
        assertEquals(2.14, ObdParser.litersPerHourFromMaf(6.5, diesel = false), 0.01)
    }

    @Test
    fun `tension de la bateria`() {
        assertEquals(12.6, ObdParser.voltage("12.6V")!!, 0.001)
        assertEquals(14.1, ObdParser.voltage("14,1 V\r>")!!, 0.001)
        assertNull(ObdParser.voltage("?"))
    }

    @Test
    fun `respuestas sin datos o de otro pid devuelven null`() {
        assertNull(ObdParser.rpm("NO DATA"))
        assertNull(ObdParser.rpm("41 0D 57"))
        assertNull(ObdParser.rpm("UNABLE TO CONNECT"))
    }

    @Test
    fun `codigos de averia en formato clasico y CAN`() {
        assertEquals(listOf("P0133", "P0240"), ObdParser.troubleCodes("43 01 33 02 40 00 00"))
        // CAN: el primer byte es el número de códigos
        assertEquals(listOf("P0133", "C0240"), ObdParser.troubleCodes("43 02 01 33 42 40"))
        assertEquals(emptyList<String>(), ObdParser.troubleCodes("43 00 00 00 00 00 00"))
        assertEquals("U0100", ObdParser.decodeDtc("C100"))
        assertEquals("B1234", ObdParser.decodeDtc("9234"))
    }
}
