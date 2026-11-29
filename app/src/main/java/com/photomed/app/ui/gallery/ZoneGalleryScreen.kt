package com.photomed.app.ui.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.photomed.app.ui.compare.Timeline
import com.photomed.app.ui.components.ConfirmDialog
import com.photomed.app.ui.components.rememberGalleryDelete
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.photomed.app.data.Expediente
import com.photomed.app.data.Photo
import com.photomed.app.data.Zone
import com.photomed.app.ui.LocalRepository
import com.photomed.app.ui.components.EmptyState
import com.photomed.app.ui.components.SectionHeader
import com.photomed.app.ui.formatDateTime
import com.photomed.app.ui.formatDayHeader
import com.photomed.app.ui.theme.Md3Spacing
import com.photomed.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ZoneGalleryScreen(
    expId: String,
    zone: Zone,
    onBack: () -> Unit,
    onCamera: () -> Unit,
    /** Comparar: con selección múltiple recibe los nombres elegidos (vacío = selección automática). */
    onCompare: (List<String>) -> Unit,
    onPhoto: (Photo) -> Unit,
) {
    val repo = LocalRepository.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var exp by remember { mutableStateOf<Expediente?>(null) }
    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    /** Selección múltiple (mantener pulsado para empezar); vacía = modo normal. */
    var selection by rememberSaveable { mutableStateOf(listOf<String>()) }
    val selecting = selection.isNotEmpty()
    var confirmDelete by remember { mutableStateOf(false) }
    var shareMenu by remember { mutableStateOf(false) }
    var pendingShare by remember { mutableStateOf<Pair<List<com.photomed.app.data.Photo>, Boolean>?>(null) }
    var pendingDelete by remember { mutableStateOf<List<com.photomed.app.data.Photo>>(emptyList()) }
    val galleryDelete = rememberGalleryDelete { ok ->
        val del = pendingDelete; pendingDelete = emptyList()
        // tras aceptar: se completa el borrado (Android 10) y se limpian los datos privados
        if (ok && del.isNotEmpty()) scope.launch { withContext(Dispatchers.IO) { runCatching { repo.deletePhotos(del) } }; reload++ }
        if (ok) { selection = emptyList(); reload++ }
    }
    BackHandler(enabled = selecting) { selection = emptyList() }

    var confirmed by remember { mutableStateOf(emptySet<String>()) }
    var treatments by remember { mutableStateOf(emptyList<com.photomed.app.data.Treatment>()) }
    LaunchedEffect(expId, zone, reload) {
        // Lectura en IO con variables locales; el estado de Compose se actualiza en el hilo principal.
        val (e, list) = withContext(Dispatchers.IO) {
            val e = repo.getExpediente(expId)
            e to e?.let { repo.photos(it, zone) }.orEmpty().reversed()
        }
        exp = e; photos = list
        // insignias (recomendación 35): trazos confirmados y día desde el tratamiento
        val (conf, tr0) = withContext(Dispatchers.IO) {
            list.filter { com.photomed.app.align.ConfirmedTraces.confirmedLocally(context, it.uri.toString()) }.map { it.key }.toSet() to
                runCatching { repo.treatments(expId) }.getOrDefault(emptyList())
        }
        confirmed = conf; treatments = tr0
        // Quitar de la selección las fotos que ya no existen.
        val keys = photos.orEmpty().map { it.key }.toSet()
        selection = selection.filter { it in keys }
    }
    // Función (no valor capturado): siempre lee la selección vigente al pulsar.
    fun selectedPhotos() = photos.orEmpty().filter { it.key in selection }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selecting) TopAppBar(
                title = { Text(if (selection.size == 1) tr("%1\$d seleccionada", selection.size) else tr("%1\$d seleccionadas", selection.size)) },
                navigationIcon = { IconButton(onClick = { selection = emptyList() }) { Icon(Icons.Default.Close, tr("Cancelar selección")) } },
                actions = {
                    IconButton(onClick = { selection = photos.orEmpty().map { it.key } }) { Icon(Icons.Default.SelectAll, tr("Seleccionar todas")) }
                    IconButton(onClick = { onCompare(selectedPhotos().map { it.displayName }) }, enabled = selection.size >= 2) {
                        Icon(Icons.Default.Compare, tr("Comparar seleccionadas"))
                    }
                    pendingShare?.let { (list, anon) ->
                        IdentifiableNotice(onDismiss = { pendingShare = null }) { cover ->
                            pendingShare = null
                            scope.launch { if (!sharePhotos(context, list, anon, coverEyes = cover)) snackbar.showSnackbar(tr("Algunas fotografías no se pudieron compartir")) }
                        }
                    }
                    Box {
                        IconButton(onClick = { shareMenu = true }) { Icon(Icons.Default.Share, tr("Compartir seleccionadas")) }
                        DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                            listOf(true to tr("Compartir sin datos del paciente"), false to tr("Compartir con datos del paciente")).forEach { (anon, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    shareMenu = false
                                    val list = selectedPhotos()
                                    if (list.any { com.photomed.app.align.Deidentify.identifiable(it.zone) }) pendingShare = list to anon
                                    else scope.launch { if (!sharePhotos(context, list, anon)) snackbar.showSnackbar(tr("Algunas fotografías no se pudieron compartir")) }
                                })
                            }
                        }
                    }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, tr("Eliminar seleccionadas")) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) else TopAppBar(
                title = {
                    Column {
                        Text(zone.label)
                        Text(exp?.patientName.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Atrás")) } },
                actions = {
                    if ((photos?.size ?: 0) >= 2) IconButton(onClick = { onCompare(emptyList()) }) { Icon(Icons.Default.Compare, tr("Comparar")) }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (!selecting) ExtendedFloatingActionButton(
                onClick = onCamera,
                icon = { Icon(Icons.Default.CameraAlt, null) },
                text = { Text(tr("Tomar foto")) },
            )
        }
    ) { padding ->
        val list = photos ?: return@Scaffold
        if (list.isEmpty()) {
            Column(Modifier.padding(padding)) {
                HintCard(zone, Modifier.padding(Md3Spacing.marginCompact))
                EmptyState(
                    icon = Icons.Default.AddAPhoto,
                    title = tr("Sin fotografías de esta zona"),
                    body = tr("La cámara mostrará el contorno y las líneas de referencia de %1\$s.", zone.label.lowercase()),
                    actionLabel = tr("Tomar la primera"),
                    actionIcon = Icons.Default.CameraAlt,
                    onAction = onCamera,
                )
            }
            return@Scaffold
        }
        val first = list.last().takenAt
        val byDay = list.groupBy { TimeUnit.MILLISECONDS.toDays(it.takenAt + java.util.TimeZone.getDefault().getOffset(it.takenAt)) }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Md3Spacing.marginCompact, Md3Spacing.s2, Md3Spacing.marginCompact, 96.dp),
            horizontalArrangement = Arrangement.spacedBy(Md3Spacing.s1),
            verticalArrangement = Arrangement.spacedBy(Md3Spacing.s1),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (selecting) Text(tr("Toque para añadir o quitar fotos. Compare 2 o más (máx. %1\$d).", Timeline.MAX_PHOTOS),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else HintCard(zone)
            }
            byDay.forEach { (_, dayPhotos) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val days = TimeUnit.MILLISECONDS.toDays(dayPhotos.first().takenAt - first)
                    val t0 = dayPhotos.first().takenAt
                    val tx = com.photomed.app.data.Treatments.lastBefore(treatments, t0, zone)
                    SectionHeader(formatDayHeader(t0) + (tx?.let { tr(" · día %1\$d tras %2\$s", com.photomed.app.data.Treatments.dayN(it, t0), it.product) }
                        ?: if (days > 0) tr(" · día %1\$d", days) else tr(" · basal")))
                }
                items(dayPhotos, key = { it.key }) { photo ->
                    val isSel = photo.key in selection
                    val ex = com.photomed.app.data.FacialExpression.ofFileName(photo.displayName)
                    val desc = tr("Fotografía del %1\$s", formatDateTime(photo.takenAt)) +
                        (if (ex != com.photomed.app.data.FacialExpression.NEUTRAL) ", ${ex.label}" else "")
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(MaterialTheme.shapes.small)
                            .combinedClickable(
                                onClickLabel = if (selecting) (if (isSel) tr("Quitar de la selección") else tr("Añadir a la selección")) else tr("Ver"),
                                onLongClickLabel = tr("Seleccionar"),
                                onLongClick = { if (!isSel) selection = selection + photo.key },
                                onClick = {
                                    if (selecting) selection = if (isSel) selection - photo.key else selection + photo.key
                                    else onPhoto(photo)
                                },
                            )
                            .semantics { if (selecting) selected = isSel },
                    ) {
                        AsyncImage(com.photomed.app.ui.thumbModel(LocalContext.current, photo.uri, photo.zone), desc, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().then(if (isSel) Modifier.padding(10.dp).clip(MaterialTheme.shapes.small) else Modifier))
                        // expresión de la foto (arrugas dinámicas)
                        if (ex != com.photomed.app.data.FacialExpression.NEUTRAL) Text(ex.label.substringBefore(" ("),
                            color = Color.White, style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                                .background(Color(0xAA000000), MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp, vertical = 1.dp))
                        if (photo.key in confirmed) Icon(Icons.Filled.CheckCircle, tr("Trazos confirmados"), tint = Color.White,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp).background(Color(0x99000000), CircleShape))
                        if (selecting) {
                            Icon(
                                if (isSel) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                                tint = if (isSel) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                    .background(if (isSel) MaterialTheme.colorScheme.surface else Color(0x55000000), CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) DeleteSelectionDialog(selection.size, onDismiss = { confirmDelete = false }) {
        confirmDelete = false
        val list = selectedPhotos()
        pendingDelete = list
        scope.launch { galleryDelete(withContext(Dispatchers.IO) { repo.deletePhotos(list) }) }
    }
}

@Composable
private fun DeleteSelectionDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) = ConfirmDialog(
    title = if (count == 1) tr("¿Eliminar %1\$d fotografía?", count) else tr("¿Eliminar %1\$d fotografías?", count),
    text = tr("Se eliminarán de la galería del teléfono y del expediente."),
    confirmLabel = tr("Eliminar"),
    icon = Icons.Default.Delete,
    onDismiss = onDismiss,
    onConfirm = onConfirm,
)

@Composable
private fun HintCard(zone: Zone, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Md3Spacing.s4), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Lightbulb, null, Modifier.size(20.dp))
            Spacer(Modifier.size(Md3Spacing.s3))
            Text(zone.hint, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
