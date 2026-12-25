package app.pellicule.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import app.pellicule.data.Media
import app.pellicule.data.VideoTrim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Poignée de la bande d'images : 20 dp de large, la barre blanche au milieu. */
@Composable
private fun TrimHandle() = Box(Modifier.size(20.dp, 60.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.size(8.dp, 60.dp).shadow(3.dp, RoundedCornerShape(4.dp)).background(Color.White, RoundedCornerShape(4.dp)))
}

/**
 * Couper une vidéo : une bande d'images de toute la vidéo, deux poignées pour le début et la fin, et en
 * grand l'image à l'endroit de la poignée qu'on déplace. Puis on enregistre une copie.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TrimScreen(vm: MainViewModel, m: Media) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val total = m.duration.coerceAtLeast(1L).toFloat()
    var range by remember { mutableStateOf(0f..total) }
    /** Moment montré en grand : la poignée déplacée en dernier. */
    var shownAt by remember { mutableFloatStateOf(0f) }
    var shownIsEnd by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var askLeave by remember { mutableStateOf(false) }

    // Lecture des images de la vidéo (une à la fois : MediaMetadataRetriever ne se partage pas entre fils)
    val retriever = remember { MediaMetadataRetriever() }
    val lock = remember { Mutex() }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(m.id) {
        withContext(Dispatchers.IO) { lock.withLock { runCatching { retriever.setDataSource(context, m.uri) }.onSuccess { ready = true } } }
    }
    DisposableEffect(Unit) {
        onDispose {
            // Libéré après la dernière image demandée (hors du fil d'affichage)
            vm.app.scope.launch(Dispatchers.IO) { lock.withLock { runCatching { retriever.release() } } }
        }
    }
    suspend fun frame(ms: Long, size: Int): Bitmap? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!ready) null else runCatching {
                retriever.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size)
            }.getOrNull()
        }
    }
    // Image en grand : chargée juste après le dernier mouvement (pas à chaque pixel déplacé)
    val big by produceState<Bitmap?>(null, shownAt, ready) {
        if (!ready) return@produceState
        delay(60)
        frame(shownAt.toLong(), 1280)?.let { value = it }
    }
    val strip by produceState<List<Bitmap>>(emptyList(), ready) {
        if (!ready) return@produceState
        val n = 8
        val out = ArrayList<Bitmap>()
        for (i in 0 until n) frame((total * (i + 0.5f) / n).toLong(), 160)?.let { out += it; value = out.toList() }
    }

    // Découpe en cours : l'écran reste allumé jusqu'au bout
    val view = androidx.compose.ui.platform.LocalView.current
    val cutting = progress >= 0f
    DisposableEffect(cutting) { view.keepScreenOn = cutting; onDispose { view.keepScreenOn = false } }

    val changed = range.start > 0f || range.endInclusive < total
    val tooShort = range.endInclusive - range.start < 1000f
    val quit = rememberLeave(vm)
    fun leave() { if (changed && progress < 0f) askLeave = true else quit() }
    androidx.activity.compose.BackHandler(vm.current === LocalScreen.current) { if (job == null) leave() }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        WorkBar("Couper", { leave() }, changed && !tooShort && job == null, {
                progress = 0f
                job = scope.launch {
                    runCatching { VideoTrim.trim(context, m, range.start.toLong(), range.endInclusive.toLong()) { progress = it } }
                        .onSuccess { folder -> vm.say("Copie coupée enregistrée dans « $folder »"); vm.repo.scheduleReload(0); quit() }
                        .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) vm.say(e.message ?: "Découpe impossible") }
                    progress = -1f; job = null
                }
        })
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val b = big
            if (b != null) Image(b.asImageBitmap(), "Image à ${formatDuration(shownAt.toLong())}", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            else CircularProgressIndicator(color = Color.White)
            Text((if (shownIsEnd) "Fin" else "Début") + " · " + formatDuration(shownAt.toLong()), color = Color.White, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).background(Color(0x99000000), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp))
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${formatDuration(range.start.toLong())} – ${formatDuration(range.endInclusive.toLong())}", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(if (tooShort) "au moins 1 s" else "(${formatDuration((range.endInclusive - range.start).toLong())})",
                    color = if (tooShort) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
            // Bande d'images de toute la vidéo, sous les poignées
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp).clip(RoundedCornerShape(12.dp))) {
                    strip.forEach { f -> Image(f.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).height(52.dp)) }
                }
                val state = remember(total) { androidx.compose.material3.RangeSliderState(0f, total, trackRange = 0f..total) }
                androidx.compose.runtime.SideEffect { state.endValue = range.endInclusive; state.startValue = range.start; state.endValue = range.endInclusive }
                RangeSlider(state, { r ->
                    if (r.start != range.start) { shownAt = r.start; shownIsEnd = false }
                    else if (r.endInclusive != range.endInclusive) { shownAt = r.endInclusive; shownIsEnd = true }
                    range = r
                },
                    startThumb = { TrimHandle() }, endThumb = { TrimHandle() },
                    // Sur les images : ce qui est écarté est assombri sur toute la hauteur, le passage gardé est encadré
                    track = {
                        Box(Modifier.fillMaxWidth().height(52.dp).drawBehind {
                            val a = size.width * range.start / total; val b = size.width * range.endInclusive / total
                            val shade = Color(0xB3000000); val line = 2.5.dp.toPx()
                            val r = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()); val none = androidx.compose.ui.geometry.CornerRadius.Zero
                            fun side(from: Float, to: Float, left: Boolean) = drawPath(androidx.compose.ui.graphics.Path().apply {
                                addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(from, 0f, to, size.height),
                                    topLeft = if (left) r else none, bottomLeft = if (left) r else none, topRight = if (left) none else r, bottomRight = if (left) none else r))
                            }, shade)
                            if (a > 0f) side(0f, a, true)
                            if (b < size.width) side(b, size.width, false)
                            drawRect(Color.White, Offset(a, 0f), Size(b - a, line)); drawRect(Color.White, Offset(a, size.height - line), Size(b - a, line))
                        })
                    },
                    // Les poignées sont au bord de l'écran : sans ça, les tirer déclencherait le geste « Retour » d'Android
                    modifier = Modifier.fillMaxWidth().systemGestureExclusion())
            }
            Text("Tire les deux poignées pour garder seulement ce passage. L'original n'est pas modifié.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
    if (progress >= 0f) Alert(
        onDismissRequest = {},
        title = { Text("Découpe…") },
        text = { Column { LinearProgressIndicator({ progress }, Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)); Text("${(progress * 100).toInt()} %") } },
        confirmButton = { TextButton(onClick = { job?.cancel() }) { Text("Annuler") } },
    )
    if (askLeave) Alert(
        onDismissRequest = { askLeave = false },
        title = { Text("Abandonner la découpe ?") },
        confirmButton = { TextButton(onClick = { askLeave = false; quit() }) { Text("Abandonner") } }, danger = true,
        dismissButton = { TextButton(onClick = { askLeave = false }) { Text("Continuer") } },
    )
}
