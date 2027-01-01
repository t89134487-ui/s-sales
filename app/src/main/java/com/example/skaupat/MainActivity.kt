package com.example.skaupat

import android.os.Bundle
import android.text.Html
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
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Store(val name: String, val id: String, val cookie: String)
data class SaleProduct(val id: String, val name: String, val price: String)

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
        Store("Prisma Lielahti", "697940575", "s-kaupat-selected-store=697940575"),
        Store("Prisma Kaleva noutolokero", "517609418", "s-kaupat-selected-store=517609418")
    )
    var selected by remember { mutableStateOf(stores.first()) }
    var expanded by remember { mutableStateOf(false) }
    var sales by remember { mutableStateOf<List<SaleProduct>>(emptyList()) }
    var message by remember { mutableStateOf("Tap Load sales to find discounted products.") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun fetchSales(store: Store): List<SaleProduct> = withContext(Dispatchers.IO) {
        val url = URL("https://www.s-kaupat.fi/hakutulokset?label=DISCOUNTED")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.setRequestProperty("Cookie", store.cookie)
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("S-Kaupat returned HTTP $code.")
            }
            parseSaleProducts(body)
        } finally {
            conn.disconnect()
        }
    }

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
                            "No sale products could be read from the response."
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

private fun parseSaleProducts(html: String): List<SaleProduct> {
    val scripts = Regex(
        "<script\\b[^>]*>(.*?)</script\\s*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    val products = linkedMapOf<String, SaleProduct>()

    for (match in scripts.findAll(html)) {
        val content = match.groupValues[1].trim()
        for (root in parseScriptJson(content)) {
            collectSaleProducts(root, products)
        }
    }

    return products.values.take(200)
}

private fun parseScriptJson(content: String): List<Any> {
    val parsed = try {
        when {
            content.startsWith("{") -> JSONObject(content)
            content.startsWith("[") -> JSONArray(content)
            else -> null
        }
    } catch (_: JSONException) {
        null
    }
    if (parsed != null) return listOf(parsed)

    val start = content.indexOfFirst { it == '{' || it == '[' }
    if (start < 0) return emptyList()
    val end = findJsonEnd(content, start)
    if (end <= start) return emptyList()

    val candidate = content.substring(start, end + 1)
    return try {
        listOf(if (content[start] == '{') JSONObject(candidate) else JSONArray(candidate))
    } catch (_: JSONException) {
        emptyList()
    }
}

private fun findJsonEnd(text: String, start: Int): Int {
    val stack = ArrayDeque<Char>()
    var inString = false
    var escaped = false

    for (index in start until text.length) {
        val char = text[index]
        if (inString) {
            when {
                escaped -> escaped = false
                char == '\\' -> escaped = true
                char == '"' -> inString = false
            }
            continue
        }
        when (char) {
            '"' -> inString = true
            '{' -> stack.addLast('}')
            '[' -> stack.addLast(']')
            '}', ']' -> {
                if (stack.isEmpty() || stack.removeLast() != char) return -1
                if (stack.isEmpty()) return index
            }
        }
    }
    return -1
}

private fun collectSaleProducts(value: Any, products: MutableMap<String, SaleProduct>) {
    when (value) {
        is JSONObject -> {
            val name = value.firstString("name", "productName", "displayName")
            val price = value.findPrice()
            val type = value.opt("@type")
            val isSchemaProduct = type is String && type.equals("Product", ignoreCase = true) ||
                type is JSONArray && (0 until type.length()).any {
                    type.optString(it).equals("Product", ignoreCase = true)
                }
            val isProduct = isSchemaProduct ||
                value.has("productId") || value.has("gtin") || value.has("gtin13") ||
                value.has("sku") || value.has("productName")

            if (isProduct && !name.isNullOrBlank() && !price.isNullOrBlank()) {
                val cleanName = Html.fromHtml(name, Html.FROM_HTML_MODE_COMPACT).toString().trim()
                if (cleanName.isNotEmpty()) {
                    val id = value.firstString("productId", "sku", "gtin", "gtin13")
                        ?: "$cleanName|$price"
                    products.putIfAbsent(id, SaleProduct(id, cleanName, price))
                }
            }

            val keys = value.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val child = value.opt(key)
                if (child is JSONObject || child is JSONArray) {
                    collectSaleProducts(child, products)
                }
            }
        }
        is JSONArray -> {
            for (index in 0 until value.length()) {
                val child = value.opt(index)
                if (child is JSONObject || child is JSONArray) {
                    collectSaleProducts(child, products)
                }
            }
        }
    }
}

private fun JSONObject.firstString(vararg names: String): String? {
    for (name in names) {
        val value = opt(name)
        if (value is String && value.isNotBlank()) return value
    }
    return null
}

private fun JSONObject.findPrice(): String? {
    for (key in arrayOf("price", "currentPrice", "sellingPrice", "formattedPrice")) {
        val value = opt(key)
        when (value) {
            is String -> if (value.isNotBlank()) return value
            is Number -> return "$value €"
            is JSONObject -> {
                val nested = value.firstString("formattedValue", "formatted", "amount", "value")
                if (nested != null) return nested
                val amount = value.opt("amount") ?: value.opt("value")
                if (amount is Number) return "$amount €"
            }
        }
    }
    val offers = opt("offers")
    if (offers is JSONObject) return offers.firstString("price", "lowPrice")
    if (offers is JSONArray && offers.length() > 0) {
        val first = offers.opt(0)
        if (first is JSONObject) return first.firstString("price", "lowPrice")
    }
    return null
}
