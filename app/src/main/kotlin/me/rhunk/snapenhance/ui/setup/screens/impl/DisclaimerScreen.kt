package me.rhunk.snapenhance.ui.setup.screens.impl

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rhunk.snapenhance.ui.setup.screens.SetupScreen

class DisclaimerScreen : SetupScreen() {
    @SuppressLint("ApplySharedPref")
    @Composable
    override fun Content() {
        Icon(
            imageVector = Icons.Rounded.PriorityHigh,
            contentDescription = null,
            modifier = Modifier
                .padding(16.dp)
                .size(40.dp),
        )

        DialogText(if (java.util.Locale.getDefault().language == "fr")
            "Bienvenue dans Luna Snap. Ce module indépendant modifie le fonctionnement de Snapchat. Son utilisation peut entraîner un blocage du compte. Aucun réglage ne supprime ce risque."
        else "Welcome to Luna Snap. This independent module changes how Snapchat works. Using it may result in an account lock. No setting eliminates that risk.")

        Column (
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = {
                    goNext()
                }
            ) {
                Text("OK", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}