package com.kbul.spicycrab.network

import com.kbul.spicycrab.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/** Label values per 100 g, as Open Food Facts has them. */
data class OffProduct(
    val code: String,
    val name: String,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
)

@Singleton
class OpenFoodFactsClient internal constructor(engine: HttpClientEngine) {

    @Inject constructor() : this(OkHttp.create())

    private val client = HttpClient(engine) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
        }
    }

    /** null when the barcode isn't in the database. */
    suspend fun product(code: String): Result<OffProduct?> = runCatching {
        require(code.length in 8..14 && code.all(Char::isDigit)) { "Not a product barcode: $code" }
        val resp = client.get("https://world.openfoodfacts.org/api/v2/product/$code.json") {
            url.parameters.append("fields", "product_name,brands,nutriments")
            // OFF asks API clients to identify themselves; app name and version only, no contact details.
            header(HttpHeaders.UserAgent, "SoloForge/${BuildConfig.VERSION_NAME} (Android)")
        }
        val raw = resp.bodyAsText()
        if (resp.status == HttpStatusCode.NotFound) return@runCatching null
        if (!resp.status.isSuccess()) error("Open Food Facts ${resp.status.value}: ${raw.take(400)}")
        parse(code, raw)
    }

    internal fun parse(code: String, raw: String): OffProduct? {
        val root = Json.parseToJsonElement(raw).jsonObject
        if (root["status"]?.jsonPrimitive?.intOrNull != 1) return null
        val product = root["product"]?.jsonObject ?: return null
        val n = product["nutriments"] as? JsonObject ?: JsonObject(emptyMap())
        // Values come as numbers or numeric strings depending on who entered them.
        fun num(key: String) = n[key]?.jsonPrimitive?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
        val kcal = num("energy-kcal_100g") ?: num("energy_100g")?.div(4.184) ?: return null
        val name = product["product_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val brand = product["brands"]?.jsonPrimitive?.contentOrNull?.substringBefore(',')?.trim().orEmpty()
        return OffProduct(
            code = code,
            name = listOf(brand, name).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { code },
            kcal = kcal,
            proteinG = num("proteins_100g") ?: 0.0,
            carbsG = num("carbohydrates_100g") ?: 0.0,
            fatG = num("fat_100g") ?: 0.0,
            fiberG = num("fiber_100g") ?: 0.0,
        )
    }
}
