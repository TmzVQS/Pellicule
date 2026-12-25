package app.pellicule.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pellicule.ai.Person
import app.pellicule.data.Media
import app.pellicule.data.MediaRepo
import app.pellicule.data.Timeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- Éléments communs

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String? = null) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = c.outline, modifier = Modifier.size(60.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = c.onSurface)
        if (text != null) Text(text, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp).widthIn(max = 420.dp))
    }
}

/** Bouton rond « Retour » d'une barre. */
@Composable
fun BackButton(onClick: () -> Unit) = IconButton(onClick = onClick) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }

/** Titre d'une barre, avec une petite ligne dessous. */
@Composable
fun BarTitle(text: String, detail: String? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
        if (detail != null) Text(detail, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Fait déborder une rangée qui défile jusqu'aux bords de l'écran, dans une grille en retrait de [side]. */
fun Modifier.bleed(side: Dp) = layout { m, cons ->
    val s = side.roundToPx()
    val p = m.measure(cons.copy(minWidth = 0, maxWidth = cons.maxWidth + 2 * s))
    layout(cons.maxWidth, p.height) { p.place(-s, 0) }
}

@Composable
private fun navPad() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Barre du haut pendant une sélection : la croix et le nombre. */
@Composable
fun SelectionTop(count: Int, onClear: () -> Unit) {
    TopAppBar(modifier = Modifier.background(MaterialTheme.colorScheme.background), title = { Text("$count sélectionné" + if (count > 1) "s" else "") },
        navigationIcon = { IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Annuler la sélection") } })
}

/**
 * Écran où l'on peut sélectionner : [bar] en haut (ou rien si le titre défile avec la grille) ; pendant une sélection,
 * le nombre en haut et les actions dans une barre flottante en bas. [content] reçoit la place à laisser en bas.
 */
@Composable
fun SelectionFrame(count: Int, onClear: () -> Unit, actions: () -> List<BarAction>, more: () -> List<MenuItem> = { emptyList() }, bar: (@Composable () -> Unit)? = null, content: @Composable (Dp) -> Unit) {
    val selecting = count > 0
    val behind = rememberBehind()
    val nav = navPad()
    val pad = LocalBottomPad.current.let { if (selecting) maxOf(it, nav + 88.dp) else it }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (bar != null) { if (selecting) SelectionTop(count, onClear) else bar() }
            Box(Modifier.weight(1f).fillMaxWidth().then(if (selecting) Modifier.glassSource(behind) else Modifier)) { content(pad) }
        }
        if (selecting) {
            if (bar == null) SelectionTop(count, onClear)
            ActionBar(behind, actions(), Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(nav, 10.dp)), more())
        }
    }
}

/** Sélection de photos de la galerie : partager, favori, supprimer, et le reste (albums, dossiers, dossier verrouillé) dans « Plus ». */
@Composable
fun GallerySelection(vm: MainViewModel, all: List<Media>, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit,
                     onRemoveFromAlbum: ((List<Media>) -> Unit)? = null, bar: (@Composable () -> Unit)? = null, content: @Composable (Dp) -> Unit) {
    val context = LocalContext.current
    val selection by vm.selection.collectAsState()
    var addingTo by remember { mutableStateOf<List<Media>?>(null) }
    addingTo?.let { AddToAlbumDialog(vm, it) { addingTo = null } }
    val items = remember(all, selection) { if (selection.isEmpty()) emptyList() else all.filter { it.id in selection } }
    SelectionFrame(selection.size, vm::clearSelection, actions = {
        val loved = items.isNotEmpty() && items.all { it.favorite }
        listOf(
            BarAction(Icons.Rounded.Share, "Partager") { share(context, items) },
            BarAction(if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori") { vm.favorite(items, on = !items.all { it.favorite }) },
            BarAction(Icons.Rounded.Delete, "Supprimer") { vm.trash(items) },
        )
    }, more = {
        listOfNotNull(
            MenuItem("Tout sélectionner", Icons.Rounded.DoneAll) { vm.select(all.map { it.id }, true) },
            MenuItem("Ajouter à un album", Icons.Rounded.PhotoAlbum) { addingTo = items },
            onRemoveFromAlbum?.let { MenuItem("Retirer de l'album", Icons.Rounded.RemoveCircleOutline) { it(items) } },
            MenuItem("Déplacer vers un dossier", Icons.Rounded.DriveFileMove) { onMove(items, true) },
            MenuItem("Copier vers un dossier", Icons.Rounded.ContentCopy) { onMove(items, false) },
            MenuItem("Dossier verrouillé", Icons.Rounded.Lock) { onLock(items) },
        )
    }, bar = bar, content = content)
}

/** Choix du dossier d'arrivée (déplacer ou copier), ou nouveau dossier. */
@Composable
fun AlbumPicker(vm: MainViewModel, move: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val all by vm.repo.all.collectAsState()
    val albums = remember(all) { MediaRepo.albums(all.orEmpty()) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (move) "Déplacer vers" else "Copier vers") },
        text = {
            if (creating) OutlinedTextField(name, { name = it }, label = { Text("Nom du nouveau dossier") }, supportingText = { Text("Il sera créé dans « Pictures ».") })
            else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    GroupRow(first = true, last = albums.isEmpty(), inset = 78.dp, side = 0.dp, onClick = { creating = true }) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text("Nouveau dossier", color = MaterialTheme.colorScheme.primary)
                    }
                }
                items(albums, key = { it.id }) { a ->
                    GroupRow(first = false, last = a === albums.last(), inset = 78.dp, side = 0.dp, onClick = { onPick(a.relativePath) }) {
                        Thumb(a.cover, false, false, Modifier.size(48.dp), corner = 12, bare = true)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${a.count} élément${if (a.count > 1) "s" else ""}", fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (creating) Button(onClick = { onPick("Pictures/" + name.trim().replace("/", "-")) },
                enabled = name.isNotBlank()) { Text(if (move) "Déplacer" else "Copier") }
        },
        dismissButton = if (creating) ({ TextButton(onClick = { creating = false }) { Text("Choisir un dossier existant") } }) else null,
    )
}

// ---------------------------------------------------------------- Photos (chronologie)

@Composable
fun PhotosScreen(vm: MainViewModel, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit) {
    val all0 by vm.repo.all.collectAsState()
    val hidden by vm.store.hiddenAlbums.collectAsState()
    val columns by vm.store.columns.collectAsState()
    val selection by vm.selection.collectAsState()
    val showMemories by vm.store.memories.collectAsState()
    val index by vm.app.indexer.state.collectAsState()
    val all = remember(all0, hidden) { all0.orEmpty().filter { it.bucketId !in hidden } }
    val today = rememberToday()
    val memories = remember(all, showMemories, today) { if (showMemories) Timeline.memories(all, { it.date }) else emptyMap() }
    val state = vm.gridState(Screen.Photos)
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val settings: @Composable () -> Unit = { IconButton(onClick = { vm.push(Screen.Settings) }) { Icon(Icons.Rounded.Settings, "Réglages") } }
    GallerySelection(vm, all, onMove, onLock) { pad ->
        when {
            all0 == null -> Column { ScreenTitle("Photos") { settings() }; LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) }
            all.isEmpty() -> Column {
                ScreenTitle("Photos") { settings() }
                if (all0.isNullOrEmpty()) EmptyState(Icons.Rounded.PhotoLibrary, "Aucune photo pour l'instant", "Les photos et vidéos du téléphone apparaîtront ici.")
                else EmptyState(Icons.Rounded.VisibilityOff, "Tous tes dossiers sont masqués", "Tes photos sont toujours là : onglet Albums, touche ••• sur un dossier pour le montrer ici.")
            }
            else -> {
                MediaGrid(all, selection, columns, onColumns = vm.store::setColumns, onOpen = { vm.open(all, it) },
                    onToggle = vm::toggle, onSelect = vm::select, state = state, bottomPadding = pad,
                    header = {
                        Column {
                            ScreenTitle("Photos") { settings() }
                            if (index.running && index.total > 0) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = c.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Analyse des photos : ${index.done} / ${index.total}", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                            }
                            Memories(memories) { list -> vm.open(list, list.first()) }
                        }
                    })
                val limit = with(LocalDensity.current) { 48.dp.roundToPx() }
                val far by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > limit } }
                if (selection.isEmpty()) MiniBar("Photos", far, onTop = { scope.launch { state.scrollToItem(0) } }) { settings() }
            }
        }
    }
}

// ---------------------------------------------------------------- Albums

@Composable
fun AlbumsScreen(vm: MainViewModel) {
    val c = MaterialTheme.colorScheme
    val all0 by vm.repo.all.collectAsState()
    val all = all0.orEmpty()
    val hidden by vm.store.hiddenAlbums.collectAsState()
    val people by vm.people.collectAsState()
    val places by vm.places.collectAsState()
    val albums = remember(all) { MediaRepo.albums(all) }
    val myAlbums by vm.app.albums.all.collectAsState()
    val byId = remember(all) { all.associateBy { it.id } }
    var creatingAlbum by remember { mutableStateOf(false) }
    if (creatingAlbum) AlbumNameDialog("Nouvel album", "", "Créer", { creatingAlbum = false }) { name ->
        creatingAlbum = false
        vm.push(Screen.MyAlbum(vm.createAlbum(name, emptyList())))
    }
    val state = vm.gridState(Screen.Albums)
    val scope = rememberCoroutineScope()
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(state = state, columns = GridCells.Adaptive(150.dp), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomPad.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = full) { Box(Modifier.bleed(16.dp)) { ScreenTitle("Albums") } }
            // Raccourcis
            val favs = all.count { it.favorite }; val vids = all.count { it.isVideo }; val shots = all.count { it.isScreenshot }
            item { Shortcut(Icons.Rounded.Favorite, Tint.pink(), "Favoris", favs) { vm.push(Screen.Collection(CollectionKind.FAVORITES)) } }
            item { Shortcut(Icons.Rounded.Videocam, Tint.violet(), "Vidéos", vids) { vm.push(Screen.Collection(CollectionKind.VIDEOS)) } }
            item { Shortcut(Icons.Rounded.Screenshot, Tint.blue(), "Captures d'écran", shots) { vm.push(Screen.Collection(CollectionKind.SCREENSHOTS)) } }
            item { Shortcut(Icons.Rounded.Lock, Tint.teal(), "Dossier verrouillé") { vm.push(Screen.Locked) } }
            item { Shortcut(Icons.Rounded.CleaningServices, Tint.orange(), "Nettoyer") { vm.push(Screen.Clean) } }
            item { Shortcut(Icons.Rounded.Delete, Tint.gray(), "Corbeille") { vm.push(Screen.Trash) } }
            if (people.isNotEmpty()) item(span = full) {
                Column {
                    SectionTitle("Personnes") { TextButton(onClick = { vm.push(Screen.People) }) { Text("Tout voir") } }
                    LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(people.take(20), key = { it.id }) { p -> PersonBubble(vm, p) { vm.push(Screen.PersonPhotos(p)) } }
                    }
                }
            }
            if (places.isNotEmpty()) item(span = full) {
                Column {
                    SectionTitle("Lieux") { TextButton(onClick = { vm.push(Screen.Map) }) { Icon(Icons.Rounded.Map, null, Modifier.size(19.dp)); Spacer(Modifier.width(6.dp)); Text("Carte") } }
                    PlacesRow(vm, places)
                }
            }
            item(span = full) {
                Column {
                    SectionTitle("Mes albums") { TextButton(onClick = { creatingAlbum = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(19.dp)); Spacer(Modifier.width(4.dp)); Text("Nouvel album") } }
                    if (myAlbums.isEmpty()) Text("Rassemble des photos sans les déplacer ni les copier : sélectionne-les (appui long), puis « Plus » › Ajouter à un album.",
                        fontSize = 14.sp, lineHeight = 19.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            items(myAlbums, key = { "mine-" + it.id }) { a -> MyAlbumCard(vm, a, byId) }
            item(span = full) { SectionTitle("Dossiers") }
            items(albums, key = { it.id }) { a ->
                val off = a.id in hidden
                AlbumTile(a.cover, a.name, a.count, onClick = { vm.push(Screen.Album(a.id, a.name)) }, badge = {
                    if (off) Icon(Icons.Rounded.VisibilityOff, "Masqué de la chronologie", tint = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).background(Color(0x80000000), CircleShape).padding(6.dp).size(18.dp))
                }) {
                    MoreMenu(listOf(MenuItem(if (off) "Montrer dans la chronologie" else "Masquer de la chronologie", if (off) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff) { vm.store.toggleHidden(a.id) }),
                        "Options de l'album", tint = c.onSurfaceVariant)
                }
            }
        }
        val far by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 } }
        MiniBar("Albums", far, onTop = { scope.launch { state.animateScrollToItem(0) } })
    }
}

/** Raccourci : pastille, nombre, nom. */
@Composable
private fun Shortcut(icon: ImageVector, tint: Color, label: String, count: Int? = null, onClick: () -> Unit) {
    SoftCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint)
            Spacer(Modifier.weight(1f))
            if (count != null) Text("$count", fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OneLine(label, TextStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant), max = 16.sp)
    }
}

/** Les villes, en cartes qui défilent de côté. */
@Composable
private fun PlacesRow(vm: MainViewModel, places: List<Pair<String, List<Media>>>) {
    LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(places.take(30), key = { it.first }) { (city, list) ->
            PhotoTile(list.first(), city, Modifier.size(148.dp), "${list.size} photo" + if (list.size > 1) "s" else "") { vm.push(Screen.Place(city)) }
        }
    }
}

/** Photo arrondie avec son nom écrit dessus, en bas. */
@Composable
private fun PhotoTile(m: Media, name: String, modifier: Modifier, detail: String? = null, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick)) {
        Thumb(m, false, false, Modifier.fillMaxSize(), square = false, bare = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color(0xB3000000)))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            OneLine(name, TextStyle(color = Color.White, fontWeight = FontWeight.Bold), max = 16.sp)
            if (detail != null) Text(detail, color = Color.White.copy(alpha = .85f), fontSize = 13.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
fun PersonBubble(vm: MainViewModel, p: Person, size: Int = 72, onClick: () -> Unit) {
    val face by produceState<ImageBitmap?>(null, p.coverFace) {
        value = withContext(Dispatchers.IO) { vm.app.indexer.faceThumb(p.coverFace)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    }
    Column(Modifier.width((size + 8).dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            val f = face
            if (f != null) Image(f, p.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) else Icon(Icons.Rounded.Person, null)
        }
        Text(p.name ?: "${p.count} photos", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            fontWeight = FontWeight.Medium, lineHeight = 17.sp, color = if (p.name == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Grille d'un ensemble de photos (album, favoris, lieu, personne, chose, résultats), avec un titre. */
@Composable
fun SetScreen(vm: MainViewModel, title: String, items: List<Media>?, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit,
              empty: String = "Rien ici", onRemoveFromAlbum: ((List<Media>) -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    val selection by vm.selection.collectAsState()
    val columns by vm.store.columns.collectAsState()
    val here = LocalScreen.current
    val state = remember(here) { vm.gridState(here) }
    val leave = rememberLeave(vm)
    GallerySelection(vm, items.orEmpty(), onMove, onLock, onRemoveFromAlbum, bar = {
        TopAppBar(navigationIcon = { BackButton(leave) }, title = { BarTitle(title, items?.let { "${it.size} élément${if (it.size > 1) "s" else ""}" }) }, actions = { actions() })
    }) { pad ->
        when {
            items == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            items.isEmpty() -> EmptyState(Icons.Rounded.PhotoLibrary, empty)
            else -> MediaGrid(items, selection, columns, onColumns = vm.store::setColumns, onOpen = { vm.open(items, it) }, onToggle = vm::toggle,
                onSelect = vm::select, state = state, bottomPadding = pad)
        }
    }
}

/** Personnes : toutes, avec la possibilité de les nommer ou de les masquer. */
@Composable
fun PeopleScreen(vm: MainViewModel) {
    val people by vm.people.collectAsState()
    val state = remember { vm.gridState(Screen.People) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(navigationIcon = { BackButton(rememberLeave(vm)) }, title = { Text("Personnes") })
        if (people.isEmpty()) EmptyState(Icons.Rounded.Person, "Personne pour l'instant", "Les visages apparaissent au fil de l'analyse des photos.")
        else LazyVerticalGrid(state = state, columns = GridCells.Adaptive(104.dp), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = LocalBottomPad.current), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            items(people, key = { it.id }) { p -> Box(contentAlignment = Alignment.TopCenter) { PersonBubble(vm, p, size = 96) { vm.push(Screen.PersonPhotos(p)) } } }
        }
    }
}

/** Photos d'une personne : nommer (le même nom réunit deux groupes), masquer. */
@Composable
fun PersonScreen(vm: MainViewModel, p: Person, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit) {
    val all by vm.repo.all.collectAsState()
    val version by vm.app.indexer.version.collectAsState()
    val items by produceState<List<Media>?>(null, all, version) {
        value = withContext(Dispatchers.IO) { val ids = vm.app.indexer.mediaOfPerson(p); all.orEmpty().filter { it.id in ids } }
    }
    var naming by remember { mutableStateOf(false) }
    val leave = rememberLeave(vm)
    SetScreen(vm, p.name ?: "Sans nom", items, onMove, onLock) {
        IconButton(onClick = { naming = true }) { Icon(Icons.Rounded.Edit, if (p.name == null) "Nommer" else "Renommer") }
        MoreMenu(listOf(
            MenuItem(if (p.name == null) "Nommer" else "Renommer", Icons.Rounded.Edit) { naming = true },
            MenuItem("Masquer cette personne", Icons.Rounded.VisibilityOff) { vm.app.indexer.setHidden(p, true); leave() },
        ))
    }
    if (naming) {
        // Nom actuel tout sélectionné : taper le remplace (au lieu de s'ajouter devant)
        var name by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(p.name ?: "", androidx.compose.ui.text.TextRange(0, (p.name ?: "").length))) }
        val focus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Qui est-ce ?") },
            text = {
                LaunchedEffect(Unit) { delay(250); runCatching { focus.requestFocus() } }
                OutlinedTextField(name, { name = it }, label = { Text("Nom") },
                    supportingText = { Text("Donne le même nom à deux groupes pour les réunir.") },
                    modifier = Modifier.focusRequester(focus))
            },
            confirmButton = { Button(onClick = { naming = false; vm.app.indexer.rename(p, name.text); leave() }) { Text("Enregistrer") } },
        )
    }
}

// ---------------------------------------------------------------- Recherche

@Composable
fun SearchScreen(vm: MainViewModel) {
    val c = MaterialTheme.colorScheme
    val s by vm.search.collectAsState()
    val people by vm.people.collectAsState()
    val places by vm.places.collectAsState()
    val things by vm.things.collectAsState()
    val ai by vm.store.ai.collectAsState()
    val index by vm.app.indexer.state.collectAsState()
    val home = vm.gridState(Screen.Search)
    val results = s.results
    val grid = if (results != null) vm.gridState(MainViewModel.RESULTS) else home
    // Le grand titre laisse la place dès qu'on descend ; le champ reste toujours sous la main
    val top by remember(grid) { derivedStateOf { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset < 8 } }
    Column(Modifier.fillMaxSize().imePadding()) {
        AnimatedVisibility(top) { ScreenTitle("Recherche") }
        OutlinedTextField(s.query, { vm.setQuery(it) }, placeholder = { OneLine("Ex. : plage, chien, Lyon, juillet 2025…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = if (s.query.isNotEmpty()) ({ IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Rounded.Cancel, "Effacer") } }) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), shape = SearchShape,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (top) 0.dp else 8.dp, bottom = 8.dp))
        if (s.searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
        if (results != null) {
            if (results.isEmpty() && !s.searching) EmptyState(Icons.Rounded.Search, "Aucun résultat",
                if (ai) "Essaie un autre mot (un objet, un lieu, une date…)." else "Active l'analyse dans les réglages pour chercher par le contenu des photos.")
            else MediaGrid(results, emptySet(), 4, onColumns = null, onOpen = { vm.open(results, it) }, onToggle = {}, onSelect = { _, _ -> },
                state = grid, grouped = false)
            return@Column
        }
        val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        LazyVerticalGrid(state = home, columns = GridCells.Adaptive(150.dp), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomPad.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ai && index.running) item(span = full) {
                SoftCard {
                    Text("Analyse en cours : ${index.done} sur ${index.total} photos. La recherche par le contenu s'améliore au fur et à mesure.",
                        fontSize = 14.sp, lineHeight = 19.sp, color = c.onSurfaceVariant)
                    LinearProgressIndicator({ if (index.total > 0) index.done.toFloat() / index.total else 0f }, Modifier.fillMaxWidth().padding(top = 10.dp))
                }
            }
            if (people.isNotEmpty()) item(span = full) {
                Column {
                    SectionTitle("Personnes") { TextButton(onClick = { vm.push(Screen.People) }) { Text("Tout voir") } }
                    LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(people.take(20), key = { it.id }) { p -> PersonBubble(vm, p) { vm.push(Screen.PersonPhotos(p)) } }
                    }
                }
            }
            if (places.isNotEmpty()) item(span = full) { Column { SectionTitle("Lieux"); PlacesRow(vm, places) } }
            if (things.isNotEmpty()) {
                item(span = full) { SectionTitle("Choses") }
                items(things, key = { it.first.label }) { (t, list) -> PhotoTile(list.first(), "${t.emoji} ${t.label}", Modifier.fillMaxWidth().height(118.dp)) { vm.push(Screen.ThingPhotos(t)) } }
            }
            if (!ai) item(span = full) {
                EmptyState(Icons.Rounded.AutoAwesome, "Recherche par le contenu désactivée", "Tu peux toujours chercher par lieu, album, nom ou date. Pour le reste, active l'analyse dans les réglages.")
            }
        }
    }
}

// ---------------------------------------------------------------- Corbeille

@Composable
fun TrashScreen(vm: MainViewModel) {
    val c = MaterialTheme.colorScheme
    val trash by vm.repo.trash.collectAsState()
    val selection by vm.selection.collectAsState()
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var forever by remember { mutableStateOf<List<Media>?>(null) }
    val state = remember { vm.gridState(Screen.Trash) }
    val leave = rememberLeave(vm)
    LaunchedEffect(Unit) { vm.refreshTrash() }
    val items = trash
    SelectionFrame(selection.size, vm::clearSelection, actions = {
        val chosen = items.orEmpty().filter { it.id in selection }
        listOf(BarAction(Icons.Rounded.Restore, "Restaurer") { vm.restore(chosen) },
            BarAction(Icons.Rounded.DeleteForever, "Supprimer définitivement", c.error) {
                // Avec « Gestion des médias », Android ne demande plus rien : c'est à nous de le faire
                if (app.pellicule.data.MediaOps.canManageMedia(context)) forever = chosen else vm.deleteForever(chosen)
            })
    }, bar = {
        TopAppBar(navigationIcon = { BackButton(leave) }, title = { Text("Corbeille") },
            actions = { if (!items.isNullOrEmpty()) TextButton(onClick = { confirm = true }) { Text("Vider") } })
    }) { pad ->
        when {
            items == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            items.isEmpty() -> EmptyState(Icons.Rounded.Delete, "La corbeille est vide", "Les éléments sont supprimés pour de bon après 30 jours.")
            else -> MediaGrid(items, selection, 4, onColumns = null, onOpen = { vm.toggle(it.id) }, onToggle = vm::toggle, onSelect = vm::select,
                state = state, grouped = false, bottomPadding = pad, header = {
                    Text("Les éléments sont supprimés pour de bon après 30 jours. Touche ceux que tu veux restaurer.", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp))
                })
        }
    }
    forever?.let { list ->
        Alert(
            onDismissRequest = { forever = null },
            title = { Text("Supprimer définitivement ?") },
            text = { Text(if (list.size > 1) "Ces ${list.size} éléments seront supprimés pour de bon." else "Cet élément sera supprimé pour de bon.") },
            confirmButton = { TextButton(onClick = { forever = null; vm.deleteForever(list) }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { forever = null }) { Text("Annuler") } }, danger = true,
        )
    }
    if (confirm) Alert(
        onDismissRequest = { confirm = false },
        title = { Text("Vider la corbeille ?") },
        text = { Text(items.orEmpty().size.let { n -> if (n > 1) "Ces $n éléments seront supprimés pour de bon." else "Cet élément sera supprimé pour de bon." }) },
        confirmButton = { TextButton(onClick = { confirm = false; vm.deleteForever(items.orEmpty()) }) { Text("Vider") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annuler") } }, danger = true,
    )
}
