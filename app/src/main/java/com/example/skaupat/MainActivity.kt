package com.example.skaupat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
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

data class Store(val name: String, val id: String, val cookie: String)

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
    var result by remember { mutableStateOf("Not loaded") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun fetchSales(store: Store): String = withContext(Dispatchers.IO) {
        val url = URL("https://www.s-kaupat.fi/hakutulokset?label=DISCOUNTED")
        val conn = url.openConnection() as HttpURLConnection
        conn.setRequestProperty("Cookie", store.cookie)
        conn.setRequestProperty("User-Agent", "Mozilla/5.0")
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        val code = conn.responseCode
        val body = conn.inputStream.bufferedReader().readText()
        conn.disconnect()
        "HTTP $code, ${body.length} chars"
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
                        DropdownMenuItem(text = { Text(store.name) }, onClick = { selected = store; expanded = false })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                loading = true
                scope.launch {
                    result = try { fetchSales(selected) } catch (e: Exception) { "Error: ${e.message}" }
                    loading = false
                }
            }, enabled = !loading) { Text(if (loading) "Loading..." else "Load sales") }
            Spacer(Modifier.height(12.dp))
            Text(result)
        }
    }
}
