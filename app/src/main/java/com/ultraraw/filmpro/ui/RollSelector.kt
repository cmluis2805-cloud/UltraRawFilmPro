package com.ultraraw.filmpro.ui

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun RollSelector() {
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf("All", "Negative", "Slide", "BW", "Cine")

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = "Roll Selector", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))
        categories.forEach { category ->
            Button(onClick = { selectedCategory = category }, modifier = Modifier.padding(vertical = 4.dp)) {
                Text(text = category)
            }
        }
        Text(text = "Selected: $selectedCategory", style = MaterialTheme.typography.bodyLarge)
    }
}
