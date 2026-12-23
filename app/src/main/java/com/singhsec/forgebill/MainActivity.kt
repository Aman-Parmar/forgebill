package com.singhsec.forgebill

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.singhsec.forgebill.ui.theme.HammerBillTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HammerBillTheme { Scaffold(modifier = Modifier.fillMaxSize()) { p ->
            HomePlaceholder(Modifier.padding(p))
        } } }
    }
}

@Composable
fun HomePlaceholder(modifier: Modifier = Modifier) {
    Text("HammerBill", style = MaterialTheme.typography.headlineLarge, modifier = modifier)
}
