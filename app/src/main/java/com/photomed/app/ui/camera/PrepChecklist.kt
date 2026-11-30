package com.photomed.app.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.photomed.app.align.isFaceZone
import com.photomed.app.data.GuideType
import com.photomed.app.data.Zone
import com.photomed.app.data.ZoneCategory
import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn

/**
 * Preparación de la toma y pudor (panel de expertos, recomendación 16): lista por zona antes de fotografiar y un texto
 * para explicar al paciente qué se fotografía y para qué. Se muestra una vez por expediente y zona en cada sesión.
 */
object PrepChecklist {
    private val shown = HashSet<String>()

    /** Zonas en las que el paciente se desviste: pudor, consentimiento verbal y aviso sonoro antes del disparo. */
    val SENSITIVE = setOf(GuideType.BREASTS, GuideType.GLUTES, GuideType.TORSO_FRONT, GuideType.TORSO_SIDE, GuideType.BACK, GuideType.LEGS)

    fun sensitive(zone: Zone) = zone.guide in SENSITIVE

    fun items(zone: Zone): List<String> = when {
        sensitive(zone) -> listOf(trn("Explique qué se fotografiará y para qué"), trn("Ofrezca bata o cubra lo que no se fotografía"),
            trn("Puerta cerrada; acompañante si el paciente lo desea"), trn("Sin joyas ni ropa en la zona"))
        zone.category == ZoneCategory.CAPILAR -> listOf(trn("Pelo seco y sin productos de peinado"), trn("Raya peinada como en la referencia"),
            trn("Luz cenital sin brillos en el cuero cabelludo"))
        zone.isFaceZone() || zone.guide == GuideType.EYE -> listOf(trn("Sin maquillaje, cremas ni joyas"), trn("Pelo recogido; frente y orejas despejadas"),
            trn("Sin gafas"), trn("Expresión neutra, salvo que el protocolo pida otra"))
        else -> listOf(trn("Sin joyas, relojes ni esmalte, salvo que sean el objetivo"), trn("Ropa fuera de la zona"), trn("Fondo neutro y luz uniforme"))
    }

    /** Texto para explicar al paciente (en lenguaje llano). */
    fun explanation(zone: Zone): String = tr("Le vamos a hacer unas fotos de «%1\$s» para su historia clínica y para ver cómo evoluciona con el " +
        "tratamiento. Se guardan en este dispositivo del centro, con sus datos, y no se comparten sin su permiso. Le diremos " +
        "antes de cada foto y puede pedir parar en cualquier momento.", zone.label)

    fun shouldShow(key: String) = key !in shown
    fun markShown(key: String) { shown += key }
}

@Composable
fun PrepChecklistCard(zone: Zone, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val items = remember(zone) { PrepChecklist.items(zone) }
    var checked by remember(zone) { mutableStateOf(setOf<Int>()) }
    var explain by remember(zone) { mutableStateOf(false) }
    Card(modifier.fillMaxWidth().padding(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Antes de fotografiar: %1\$s", zone.label), style = MaterialTheme.typography.titleMedium)
            items.forEachIndexed { i, it ->
                Row(Modifier.fillMaxWidth().toggleable(i in checked, role = Role.Checkbox) { c -> checked = if (c) checked + i else checked - i },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = i in checked, onCheckedChange = null)
                    Text(tr(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (explain) Text(PrepChecklist.explanation(zone), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { explain = !explain }) { Text(if (explain) tr("Ocultar explicación") else tr("Explicar al paciente")) }
                TextButton(onClick = onDone) { Text(tr("Listo")) }
            }
        }
    }
}
