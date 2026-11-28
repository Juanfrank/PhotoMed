package com.photomed.app.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.photomed.app.data.Protocol
import com.photomed.app.data.Zone
import com.photomed.app.i18n.tr
import com.photomed.app.ui.LocalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cierre de la sesión (panel de expertos, recomendación 24): por zona, fotos pedidas y tomadas, las que quedaron
 * por debajo del umbral de coincidencia y las saltadas; desde aquí, Comparar o repetir.
 */
object SessionSummary {
    data class Row(val zone: Zone, val expected: Int, val taken: Int, val belowThreshold: Int) {
        val missing: Int get() = (expected - taken).coerceAtLeast(0)
    }

    /** Zonas y número de fotos pedidas: las del protocolo (sumando pasos de la misma zona) o una por zona de la secuencia. */
    fun expected(protocol: Protocol?, sequence: List<Zone>): List<Pair<Zone, Int>> = when {
        protocol != null -> protocol.steps.groupBy { it.zone }.map { (z, s) -> z to s.sumOf { it.count } }
        else -> sequence.distinct().map { it to 1 }
    }

    /**
     * [shots]: zona y estado de coincidencia guardado en cada foto de la sesión (`Status`; null si no se registró).
     * Las zonas tomadas fuera de lo pedido se añaden al final.
     */
    fun rows(expected: List<Pair<Zone, Int>>, shots: List<Pair<Zone, String?>>): List<Row> {
        val byZone = shots.groupBy({ it.first }, { it.second })
        val listed = expected.map { (z, n) -> z }.toSet()
        return expected.map { (z, n) -> row(z, n, byZone[z].orEmpty()) } +
            byZone.filterKeys { it !in listed }.map { (z, st) -> row(z, 0, st) }
    }

    private fun row(z: Zone, n: Int, st: List<String?>) = Row(z, n, st.size, st.count { it != null && it != "MATCH" })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionSummaryScreen(expId: String, since: Long, protocol: Protocol?, sequence: List<Zone>,
                         onDone: () -> Unit, onCompare: (Zone) -> Unit, onRetake: (Zone) -> Unit) {
    val repo = LocalRepository.current
    val rows by produceState<List<SessionSummary.Row>?>(null, expId, since) {
        value = withContext(Dispatchers.IO) {
            val photos = repo.getExpediente(expId)?.let { repo.photos(it) }.orEmpty().filter { it.takenAt >= since }
            SessionSummary.rows(SessionSummary.expected(protocol, sequence),
                photos.map { p -> p.zone to runCatching { repo.readInfo(p)?.conditions?.get("Status") }.getOrNull() })
        }
    }
    androidx.activity.compose.BackHandler(onBack = onDone)
    Scaffold(topBar = { TopAppBar(title = { Text(protocol?.let { tr("Sesión terminada · %1\$s", it.name) } ?: tr("Sesión terminada")) }) },
        bottomBar = {
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(tr("Volver al expediente")) }
        }) { pad ->
        val list = rows ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val taken = list.sumOf { it.taken }; val missing = list.sumOf { it.missing }; val low = list.sumOf { it.belowThreshold }
                Text(listOfNotNull(if (taken == 1) tr("1 foto") else tr("%1\$d fotos", taken),
                    missing.takeIf { it > 0 }?.let { if (it == 1) tr("1 saltada") else tr("%1\$d saltadas", it) },
                    low.takeIf { it > 0 }?.let { if (it == 1) tr("1 bajo el umbral") else tr("%1\$d bajo el umbral", it) }).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium)
            }
            items(list, key = { it.zone.id }) { r ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (icon, tint) = when {
                            r.taken == 0 -> Icons.Default.RemoveCircleOutline to MaterialTheme.colorScheme.error
                            r.missing > 0 || r.belowThreshold > 0 -> Icons.Default.Warning to MaterialTheme.colorScheme.tertiary
                            else -> Icons.Default.CheckCircle to MaterialTheme.colorScheme.primary
                        }
                        Icon(icon, null, Modifier.size(22.dp), tint = tint)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(r.zone.label, style = MaterialTheme.typography.bodyLarge)
                            Text(listOfNotNull(
                                if (r.expected > 0) tr("%1\$d de %2\$d", r.taken, r.expected) else tr("%1\$d (fuera de lo previsto)", r.taken),
                                r.belowThreshold.takeIf { it > 0 }?.let { tr("%1\$d bajo el umbral (se alinean en Comparar)", it) },
                                if (r.taken == 0) tr("saltada") else null).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (r.taken == 0 || r.missing > 0) TextButton(onClick = { onRetake(r.zone) }) { Text(tr("Tomar")) }
                        else TextButton(onClick = { onCompare(r.zone) }) { Text(tr("Comparar")) }
                    }
                }
            }
        }
    }
}
