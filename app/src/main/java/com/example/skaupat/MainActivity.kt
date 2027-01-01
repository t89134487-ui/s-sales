package com.example.skaupat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONException
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

data class Store(val name: String, val id: String)
data class SaleProduct(val id: String, val name: String, val price: String)

private const val SALE_PAGE_SIZE = 48
private const val MAX_SALE_PRODUCTS = 200

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val stores = listOf(
        Store("Prisma Lielahti", "697940575"),
        Store("Prisma Kaleva noutolokero", "517609418")
    )
    var selected by remember { mutableStateOf(stores.first()) }
    var expanded by remember { mutableStateOf(false) }
    var sales by remember { mutableStateOf<List<SaleProduct>>(emptyList()) }
    var message by remember { mutableStateOf("Tap Load sales to find discounted products.") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    MaterialTheme {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("S-Kaupat sales", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(
                    value = selected.name,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Store") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier.menuAnchor()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    stores.forEach { store ->
                        DropdownMenuItem(text = { Text(store.name) }, onClick = {
                            selected = store
                            expanded = false
                        })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val store = selected
                loading = true
                sales = emptyList()
                message = "Loading discounted products..."
                scope.launch {
                    try {
                        sales = fetchSales(store)
                        message = if (sales.isEmpty()) {
                            "No discounted products found in this store."
                        } else {
                            "${sales.size} discounted products"
                        }
                    } catch (e: Exception) {
                        message = "Could not load sales: ${e.message ?: "unknown error"}"
                    } finally {
                        loading = false
                    }
                }
            }, enabled = !loading) { Text(if (loading) "Loading..." else "Load sales") }
            Spacer(Modifier.height(12.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sales, key = { it.id }) { product ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(product.name, style = MaterialTheme.typography.titleMedium)
                        if (product.price.isNotBlank()) {
                            Text(product.price, style = MaterialTheme.typography.bodyLarge)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

private data class ProductPage(
    val total: Int,
    val pageSize: Int,
    val products: List<SaleProduct>
)

private suspend fun fetchSales(store: Store): List<SaleProduct> = withContext(Dispatchers.IO) {
    val products = linkedMapOf<String, SaleProduct>()
    var offset = 0
    var total = MAX_SALE_PRODUCTS

    while (offset < total && offset < MAX_SALE_PRODUCTS) {
        val page = fetchSalePage(store, offset)
        page.products.forEach { products.putIfAbsent(it.id, it) }
        total = page.total

        if (page.products.isEmpty() || page.pageSize <= 0) break
        offset += page.pageSize
    }

    products.values.take(MAX_SALE_PRODUCTS)
}

private fun fetchSalePage(store: Store, offset: Int): ProductPage {
    val connection = URL("https://api.s-kaupat.fi/").openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("Accept-Language", "fi")
        connection.setRequestProperty("x-client-name", "skaupat-web")
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")

        val request = JSONObject()
            .put("operationName", "RemoteFilteredProducts")
            .put("query", discountedProductsQuery(store.id, offset))
        connection.outputStream.bufferedWriter(Charsets.UTF_8).use {
            it.write(request.toString())
        }

        val status = connection.responseCode
        val responseStream = if (status in 200..299) connection.inputStream else connection.errorStream
        val responseBody = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val response = try {
            JSONObject(responseBody)
        } catch (error: JSONException) {
            throw IllegalStateException("S-Kaupat returned a non-JSON response (HTTP $status).", error)
        }

        graphQlError(response)?.let {
            throw IllegalStateException("S-Kaupat API error (HTTP $status): $it")
        }
        if (status !in 200..299) {
            throw IllegalStateException("S-Kaupat API returned HTTP $status.")
        }

        val storeData = response.optJSONObject("data")?.optJSONObject("store")
            ?: throw IllegalStateException("S-Kaupat response did not include the selected store.")
        val productList = storeData.optJSONObject("products")
            ?: throw IllegalStateException("S-Kaupat response did not include a product list.")
        val items = productList.optJSONArray("productListItems")
            ?: throw IllegalStateException("S-Kaupat product list had an unexpected format.")

        val parsedProducts = buildList {
            for (index in 0 until items.length()) {
                val product = items.optJSONObject(index)?.optJSONObject("product") ?: continue
                val name = product.stringValue("name") ?: continue

                val pricing = product.optJSONObject("pricing")
                val price = formatPrice(pricing?.opt("campaignPrice"))
                    ?: formatPrice(pricing?.opt("currentPrice"))
                    ?: formatPrice(product.opt("price"))
                    ?: continue
                val id = product.stringValue("ean")
                    ?: product.stringValue("id")
                    ?: "$name|$price"
                add(SaleProduct(id, name, price))
            }
        }

        val pageSize = productList.optInt("limit", SALE_PAGE_SIZE).takeIf { it > 0 }
            ?: SALE_PAGE_SIZE
        val total = productList.optInt("total", offset + items.length())
        return ProductPage(total, pageSize, parsedProducts)
    } finally {
        connection.disconnect()
    }
}

private fun discountedProductsQuery(storeId: String, offset: Int): String = """
    query RemoteFilteredProducts {
      store(id: ${JSONObject.quote(storeId)}) {
        products(
          queryString: ""
          from: $offset
          limit: $SALE_PAGE_SIZE
          filters: [{ key: "labels", value: ["DISCOUNTED"] }]
        ) {
          total
          from
          limit
          productListItems {
            product {
              id
              ean
              name
              price
              pricing {
                currentPrice
                campaignPrice
              }
            }
          }
        }
      }
    }
""".trimIndent()

private fun graphQlError(response: JSONObject): String? {
    val errors = response.optJSONArray("errors") ?: return null
    val messages = (0 until errors.length()).mapNotNull { index ->
        errors.optJSONObject(index)?.stringValue("message")
    }
    if (messages.isNotEmpty()) return messages.joinToString("; ")
    return if (errors.length() > 0) "The API rejected the product query." else null
}

private fun formatPrice(value: Any?): String? = when (value) {
    null, JSONObject.NULL -> null
    is Number -> NumberFormat.getCurrencyInstance(Locale("fi", "FI")).format(value.toDouble())
    is String -> value.trim().takeIf { it.isNotEmpty() }?.let {
        if (it.contains("€")) it else "$it €"
    }
    is JSONObject -> {
        value.stringValue("formattedValue")
            ?: value.stringValue("formatted")
            ?: formatPrice(value.opt("amount") ?: value.opt("value"))
    }
    else -> null
}

private fun JSONObject.stringValue(key: String): String? = when (val value = opt(key)) {
    null, JSONObject.NULL -> null
    is String -> value.trim().takeIf { it.isNotEmpty() }
    is Number -> value.toString()
    else -> null
}
