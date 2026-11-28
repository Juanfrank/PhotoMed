package com.photomed.app.ui.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.photomed.app.i18n.tr

/** Pantalla de desbloqueo: tapa toda la app hasta que se confirma el bloqueo del dispositivo. */
@Composable
fun LockScreen() {
    val activity = LocalContext.current as? android.app.Activity
    LaunchedEffect(Unit) { activity?.let { AppPrivacy.authenticate(it) {} } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Icon(Icons.Default.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Text(tr("PhotoMed está bloqueada"), style = MaterialTheme.typography.titleLarge)
            Text(tr("Desbloquee con la huella, el rostro o el PIN del dispositivo."), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { activity?.let { AppPrivacy.authenticate(it) {} } }) { Text(tr("Desbloquear")) }
        }
    }
}
