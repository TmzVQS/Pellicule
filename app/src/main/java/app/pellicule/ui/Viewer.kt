package app.pellicule.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import app.pellicule.data.Geocoder
import app.pellicule.data.Media
import app.pellicule.data.MediaOps
import app.pellicule.data.MotionPhoto
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

fun share(context: Context, items: List<Media>) {
    if (items.isEmpty()) return
    val uris = items.map { it.uri }
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    intent.type = when {
        items.all { it.isVideo } -> "video/*"
        items.none { it.isVideo } -> if (items.size == 1) items.first().mime else "image/*"
        else -> "*/*"
    }
    intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(intent, "Partager")) }.onFailure {
        android.widget.Toast.makeText(context, "Trop d'éléments à partager d'un coup : recommence avec moins de photos.", android.widget.Toast.LENGTH_LONG).show()
    }
}

private fun openWith(context: Context, m: Media) = runCatching {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(m.uri, m.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Ouvrir avec"))
}

private fun useAs(context: Context, m: Media) = runCatching {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(m.uri, m.mime)
        .putExtra("mimeType", m.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Utiliser comme"))
}

@Composable
fun ViewerScreen(vm: MainViewModel, items0: List<Media>, start: Int, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = remember(items0) { mutableStateListOf<Media>().apply { addAll(items0) } }
    val leave = rememberLeave(vm)
    if (items.isEmpty()) { LaunchedEffect(Unit) { leave() }; return }
    val pager = rememberPagerState(start.coerceIn(0, items.lastIndex)) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf(false) }
    var addingTo by remember { mutableStateOf(false) }
    var slideshow by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val all by vm.repo.all.collectAsState()
    val current = items.getOrNull(pager.currentPage) ?: items.last()
    // Favori à jour (après le changement, l'index d'Android est relu)
    val live = all?.firstOrNull { it.id == current.id } ?: current
    /** Fichier venu d'une autre appli, hors de la galerie : pas de favori, corbeille ni album. */
    val inGallery = live.id >= 0

    val behind = rememberBehind()
    LaunchedEffect(slideshow, pager.currentPage) {
        if (!slideshow) return@LaunchedEffect
        chrome = false
        delay(4000)
        if (pager.currentPage < items.lastIndex) pager.animateScrollToPage(pager.currentPage + 1) else slideshow = false
    }

    // Diaporama : l'écran reste allumé
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(slideshow) { view.keepScreenOn = slideshow; onDispose { view.keepScreenOn = false } }

    fun removeCurrent() {
        val i = pager.currentPage
        items.removeAt(i)
        if (items.isEmpty()) leave()
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (1f - abs(dragY) / 1200f).coerceIn(0.3f, 1f)))) {
        HorizontalPager(pager, Modifier.fillMaxSize().then(if (chrome) Modifier.glassSource(behind) else Modifier).graphicsLayer { translationY = dragY }, key = { items[it].id }, beyondViewportPageCount = 1) { i ->
            val m = items[i]
            if (m.isVideo) VideoPage(m, active = i == pager.currentPage, onChrome = { chrome = it; slideshow = false })
            else PhotoPage(m, active = i == pager.currentPage, onTap = { chrome = !chrome; slideshow = false },
                onDrag = { dragY = it }, onDismiss = leave)
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // Voile léger en haut : l'heure et la batterie restent lisibles sur une photo claire
                Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent))))
                // En haut : retour, date et dossier, menu
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassIcon(behind, Icons.AutoMirrored.Rounded.ArrowBack, "Retour", leave)
                    Box(Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Column(Modifier.glass(behind, RoundedCornerShape(50)).heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            val day = if (inGallery) SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRENCH).format(Date(live.date)).replaceFirstChar { it.uppercase() } else live.name
                            val detail = if (inGallery) SimpleDateFormat("HH:mm", Locale.FRENCH).format(Date(live.date)) + " · " + live.bucket else "Hors de la galerie"
                            if (inGallery) OneLine(day, TextStyle(fontWeight = FontWeight.SemiBold), max = 15.sp)
                            else Text(day, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            Text(detail, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    MoreMenu(listOfNotNull(
                        MenuItem("Diaporama", Icons.Rounded.Slideshow) { slideshow = true }.takeIf { inGallery },
                        MenuItem("Ajouter à un album", Icons.Rounded.PhotoAlbum) { addingTo = true }.takeIf { inGallery },
                        MenuItem("Déplacer vers un dossier", Icons.Rounded.DriveFileMove) { onMove(listOf(live), true) }.takeIf { inGallery },
                        MenuItem("Copier vers un dossier", Icons.Rounded.ContentCopy) { onMove(listOf(live), false) }.takeIf { inGallery },
                        MenuItem("Dossier verrouillé", Icons.Rounded.Lock) { onLock(listOf(live)) }.takeIf { inGallery },
                        MenuItem("Utiliser comme (fond d'écran, contact…)", Icons.Rounded.Wallpaper) { useAs(context, live) }.takeIf { !live.isVideo },
                        MenuItem("Ouvrir avec…", Icons.AutoMirrored.Rounded.OpenInNew) { openWith(context, live) },
                    )) { open -> GlassIcon(behind, Icons.Rounded.MoreHoriz, "Plus", open) }
                }
                // En bas : les actions
                ActionBar(behind, listOfNotNull(
                    BarAction(Icons.Rounded.Share, "Partager") { share(context, listOf(live)) },
                    if (!live.isVideo) BarAction(Icons.Rounded.Edit, "Modifier") { vm.push(Screen.Editor(live)) }
                    else BarAction(Icons.Rounded.ContentCut, "Couper") { vm.push(Screen.Trim(live)) },
                    if (inGallery) BarAction(if (live.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori", if (live.favorite) Color(0xFFFF5C6C) else Color.Unspecified) {
                        vm.ask({ MediaOps.favoriteRequest(context, listOf(live.uri), !live.favorite) }) { }
                    } else null,
                    BarAction(Icons.Rounded.Info, "Infos") { info = true },
                    if (inGallery) BarAction(Icons.Rounded.Delete, "Supprimer") {
                        vm.ask({ MediaOps.trashRequest(context, listOf(live.uri)) }) { ok ->
                            if (ok) { vm.say("Mis à la corbeille", "Annuler") { vm.restore(listOf(live)) }; removeCurrent() }
                        }
                    } else null,
                ), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 6.dp))
            }
        }
    }
    if (info) InfoSheet(vm, live) { info = false }
    if (addingTo) AddToAlbumDialog(vm, listOf(live)) { addingTo = false }
}

/** Photo : pincer pour zoomer, double-toucher, glisser vers le bas pour fermer ; photo animée lisible. */
@Composable
private fun PhotoPage(m: Media, active: Boolean, onTap: () -> Unit, onDrag: (Float) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var playingMotion by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    /** Déplacement possible : jusqu'aux bords de la photo agrandie, jamais au-delà (sinon on ne voit plus que du noir). */
    fun clamp(o: Offset, sc: Float): Offset {
        if (box.width == 0 || sc <= 1f) return Offset.Zero
        val (w, h) = box.width.toFloat() to box.height.toFloat()
        val iw = m.width.takeIf { it > 0 }?.toFloat() ?: w
        val ih = m.height.takeIf { it > 0 }?.toFloat() ?: h
        val fit = minOf(w / iw, h / ih)
        val maxX = maxOf(0f, (iw * fit * sc - w) / 2f)
        val maxY = maxOf(0f, (ih * fit * sc - h) / 2f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
    LaunchedEffect(active) { if (!active) { scale = 1f; offset = Offset.Zero; playingMotion = false } }
    val motionOffset by produceState<Long?>(null, m.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(m.uri)?.use { s ->
                    val head = ByteArray(196_608); var n = 0
                    while (n < head.size) { val r = s.read(head, n, head.size - n); if (r < 0) break; n += r }
                    MotionPhoto.videoOffset(head.copyOf(n), m.size)
                }
            }.getOrNull()
        }
    }
    Box(Modifier.fillMaxSize()
        .onSizeChanged { box = it }
        .pointerInput(m.id) {
            detectTapGestures(onTap = { onTap() }, onDoubleTap = { tap ->
                if (scale > 1f) { scale = 1f; offset = Offset.Zero }
                else { scale = 2.5f; offset = clamp((Offset(size.width / 2f, size.height / 2f) - tap) * 1.5f, 2.5f) }
            })
        }
        .pointerInput(m.id) {
            // Zoom et déplacement ; à l'échelle 1, un glissement vertical ferme la photo
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var vertical = 0f
                var closing = false
                do {
                    val event = awaitPointerEvent()
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    // Doigts levés : pas de centre (Offset.Unspecified) ; le prendre donnerait un décalage
                    // « NaN » et la photo ne serait plus dessinée du tout (écran noir)
                    val centroid = event.calculateCentroid()
                    if ((event.changes.size >= 2 || scale > 1f) && centroid.isSpecified) {
                        val c = centroid - Offset(size.width / 2f, size.height / 2f)
                        val newScale = (scale * zoom).coerceIn(1f, 8f)
                        val next = if (newScale == 1f) Offset.Zero else clamp((offset + c) * (newScale / scale) - c + pan, newScale)
                        // Un doigt, au bord de la photo agrandie, vers l'extérieur : on laisse passer à la photo voisine
                        val atEdge = event.changes.size == 1 && zoom == 1f && abs(pan.x) > abs(pan.y) && pan.x != 0f && next.x == offset.x
                        offset = next
                        scale = newScale
                        if (!atEdge) event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } else if (event.changes.size == 1 && scale == 1f) {
                        vertical += pan.y
                        if (!closing && abs(vertical) > 40 && abs(pan.y) > abs(pan.x)) closing = true
                        if (closing) { onDrag(vertical); event.changes.forEach { it.consume() } }
                    }
                } while (event.changes.any { it.pressed })
                if (closing) { if (abs(vertical) > 260) onDismiss(); onDrag(0f) }
            }
        }) {
        val layer = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }
        AsyncImage(
            model = ImageRequest.Builder(context).data(m.uri).size(2400).build(),
            contentDescription = m.name, contentScale = ContentScale.Fit, modifier = layer,
        )
        // Version plus nette par-dessus quand on zoome fort : elle n'apparaît qu'une fois prête,
        // la photo reste affichée en dessous pendant le chargement (pas d'écran noir)
        var sharp by remember { mutableStateOf(false) }
        if (scale > 2.2f) sharp = true
        if (!active) sharp = false
        if (sharp && active) AsyncImage(
            model = ImageRequest.Builder(context).data(m.uri).size(4096).build(),
            contentDescription = null, contentScale = ContentScale.Fit, modifier = layer,
        )
        val off = motionOffset
        if (off != null && active) {
            if (playingMotion) MotionVideo(m, off) { playingMotion = false }
            Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp).clip(RoundedCornerShape(50))
                .background(Color(0x99000000)).clickable { playingMotion = !playingMotion }.heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (playingMotion) Icons.Rounded.Pause else Icons.Rounded.MotionPhotosOn, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (playingMotion) "Arrêter" else "Photo animée", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Vidéo d'une photo animée : extraite du JPEG dans le cache, lue en boucle. */
@Composable
private fun MotionVideo(m: Media, offset: Long, onEnd: () -> Unit) {
    val context = LocalContext.current
    val file by produceState<File?>(null, m.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(context.cacheDir, "animee-${m.id}.mp4")
                val tmp = File(f.path + ".tmp")
                if (!f.exists()) context.contentResolver.openInputStream(m.uri)!!.use { s ->
                    var skip = offset
                    while (skip > 0) { val k = s.skip(skip); if (k <= 0) break; skip -= k }
                    tmp.outputStream().use { s.copyTo(it) }
                    tmp.renameTo(f) // entière seulement (sinon, coupée en route, elle restait illisible)
                }
                f
            }.getOrNull()
        }
    }
    val f = file ?: return
    val player = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE; volume = 0f } }
    DisposableEffect(f) {
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(f))); player.prepare()
        onDispose { player.release(); f.delete() }
    }
    androidx.lifecycle.compose.LifecycleStartEffect(f) { player.play(); onStopOrDispose { player.pause() } }
    AndroidView({ PlayerView(it).apply { this.player = player; useController = false } }, Modifier.fillMaxSize().clickable { onEnd() })
}

/** Vidéo : lecteur avec commandes ; lecture quand la page est affichée, pause sinon. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoPage(m: Media, active: Boolean, onChrome: (Boolean) -> Unit) {
    // Page voisine (préparée d'avance par le carrousel) : juste la vignette, sans lecteur ni décodeur vidéo
    if (!active) {
        AsyncImage(ImageRequest.Builder(LocalContext.current).data(m.uri).size(1080).build(), m.name,
            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 74.dp))
        return
    }
    ActiveVideo(m, onChrome)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ActiveVideo(m: Media, onChrome: (Boolean) -> Unit) {
    val context = LocalContext.current
    // Met en pause la musique en cours, et se met en pause si les écouteurs sont débranchés
    val player = remember(m.id) {
        ExoPlayer.Builder(context).setHandleAudioBecomingNoisy(true).setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
            .setUsage(androidx.media3.common.C.USAGE_MEDIA).setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(), true).build()
    }
    DisposableEffect(m.id) {
        player.setMediaItem(MediaItem.fromUri(m.uri)); player.prepare()
        onDispose { player.release() }
    }
    LaunchedEffect(Unit) { player.playWhenReady = true }
    // Appli quittée ou écran éteint : la vidéo s'arrête (elle continuait, son compris)
    androidx.lifecycle.compose.LifecycleStartEffect(m.id) { onStopOrDispose { player.pause() } }
    AndroidView({ PlayerView(it).apply {
        this.player = player
        // L'écran ne s'éteint pas pendant la lecture
        player.addListener(object : Player.Listener { override fun onIsPlayingChanged(playing: Boolean) { keepScreenOn = playing } })
        controllerShowTimeoutMs = 2500
        setShowNextButton(false); setShowPreviousButton(false)
        // Les barres de Pellicule apparaissent et disparaissent avec les commandes du lecteur
        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> onChrome(v == android.view.View.VISIBLE) })
    } }, Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 74.dp)) // barre de lecture au-dessus de nos actions
}

/** Détails : date, nom, emplacement, taille, définition, appareil, réglages, lieu. */
@Composable
private fun InfoSheet(vm: MainViewModel, m: Media, onClose: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val details by produceState<app.pellicule.data.Details?>(null, m.id) { value = MediaOps.details(context, m) }
    val city by produceState<String?>(null, details) {
        val d = details
        value = if (d?.lat != null && d.lon != null) withContext(Dispatchers.Default) {
            vm.app.geocoder.nearest(d.lat, d.lon, maxKm = 80.0)?.let { "${it.name}, ${Geocoder.countryName(it.country)}" }
        } else null
    }
    // Texte lu dans la photo, à copier
    val text by produceState<String?>(null, m.id) { value = withContext(Dispatchers.IO) { if (m.id < 0) null else runCatching { vm.app.indexer.textOf(m.id) }.getOrNull() } }
    AlertDialog(onDismissRequest = onClose, title = {
        Text(SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.FRENCH).format(Date(m.date)).replaceFirstChar { it.uppercase() })
    }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            @Composable fun line(k: String, v: String?) {
                if (v.isNullOrBlank()) return
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(k)
                    Spacer(Modifier.width(16.dp))
                    Text(v, Modifier.weight(1f), color = c.onSurfaceVariant, fontSize = 16.sp, lineHeight = 21.sp, textAlign = TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            MenuCard(inset = 16.dp) {
                line("Nom", m.name)
                line("Album", m.relativePath.trimEnd('/').ifBlank { m.bucket })
                val mp = if (m.width > 0 && m.height > 0) " · %.1f Mpx".format(Locale.FRENCH, m.width * m.height / 1_000_000.0) else ""
                line("Taille", app.pellicule.data.formatBytes(m.size) + (if (m.width > 0) " · ${m.width} × ${m.height}" else "") + if (!m.isVideo) mp else "")
                if (m.isVideo) line("Durée", formatDuration(m.duration))
            }
            val d = details
            val settings = listOfNotNull(d?.aperture, d?.exposure, d?.iso, d?.focal).joinToString(" · ").ifBlank { null }
            if (d?.camera != null || d?.lens != null || settings != null) MenuCard(inset = 16.dp) {
                line("Appareil", d?.camera)
                line("Objectif", d?.lens)
                line("Réglages", settings)
            }
            if (d?.lat != null && d.lon != null) MenuCard(inset = 16.dp) { line("Lieu", (city?.plus("\n") ?: "") + "%.5f, %.5f".format(Locale.ROOT, d.lat, d.lon)) }
            else if (!m.isVideo && d != null) MenuCard(inset = 16.dp) { line("Lieu", "Aucune position enregistrée dans cette photo") }
            text?.takeIf { it.isNotBlank() }?.let { t ->
                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                SoftCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Texte dans la photo", modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Texte de la photo", t))
                            vm.say("Texte copié")
                        }) { Text("Copier") }
                    }
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.text.selection.SelectionContainer { Text(t, fontSize = 15.sp, lineHeight = 21.sp, color = c.onSurfaceVariant) }
                }
            }
        }
    })
}
