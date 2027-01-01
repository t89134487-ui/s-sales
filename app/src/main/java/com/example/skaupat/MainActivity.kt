package com.example.skaupat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val stores = listOf("Helsinki", "Tampere", "Turku", "Oulu")
    var selected by remember { mutableStateOf(stores.first()) }
    var expanded by remember { mutableStateOf(false) }

    MaterialTheme {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("S-Kaupat sales", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(
                    value = selected,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Store") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier.menuAnchor()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    stores.forEach { store ->
                        DropdownMenuItem(text = { Text(store) }, onClick = { selected = store; expanded = false })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Showing sale items for $selected (placeholder)", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
