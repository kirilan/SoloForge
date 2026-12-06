package com.kbul.spicycrab.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFoodFactsClientTest {

    private val client = OpenFoodFactsClient(MockEngine { respond("") })

    @Test
    fun parsesPer100gValuesIncludingNumericStrings() {
        val p = client.parse(
            "3017620422003",
            """{"status":1,"product":{"product_name":"Nutella","brands":"Ferrero, Nutella",
               "nutriments":{"energy-kcal_100g":539,"proteins_100g":"6.3","carbohydrates_100g":57.5,"fat_100g":30.9}}}""",
        )!!
        assertEquals("Ferrero Nutella", p.name)
        assertEquals(539.0, p.kcal, 0.0)
        assertEquals(6.3, p.proteinG, 0.0)
        assertEquals(0.0, p.fiberG, 0.0)
    }

    @Test
    fun kilojoulesOnlyAreConverted() {
        val p = client.parse("12345678", """{"status":1,"product":{"nutriments":{"energy_100g":418.4}}}""")!!
        assertEquals(100.0, p.kcal, 0.01)
        assertEquals("12345678", p.name)
    }

    @Test
    fun missingProductOrEnergyIsNotFound() {
        assertNull(client.parse("12345678", """{"status":0}"""))
        assertNull(client.parse("12345678", """{"status":1,"product":{"product_name":"x","nutriments":{}}}"""))
    }

    @Test
    fun http404IsNotFoundAndNonDigitsNeverLeaveTheDevice() = runBlocking {
        var calls = 0
        val c = OpenFoodFactsClient(MockEngine { calls++; respond("""{"status":0}""", HttpStatusCode.NotFound) })
        assertNull(c.product("12345678").getOrThrow())
        assertTrue(c.product("../etc/passwd").isFailure)
        assertEquals(1, calls)
        assertFalse(c.product("1234").isSuccess)
    }
}
