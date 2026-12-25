package app.pellicule

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.pellicule.data.Media
import app.pellicule.ui.AlbumPicker
import app.pellicule.ui.AlbumsScreen
import app.pellicule.ui.Busy
import app.pellicule.ui.Button
import app.pellicule.ui.CleanListScreen
import app.pellicule.ui.CleanScreen
import app.pellicule.ui.CollectionKind
import app.pellicule.ui.EditorScreen
import app.pellicule.ui.FloatingTabs
import app.pellicule.ui.IconBadge
import app.pellicule.ui.LocalBottomPad
import app.pellicule.ui.LocalScreen
import app.pellicule.ui.LockedScreen
import app.pellicule.ui.MainViewModel
import app.pellicule.ui.MapScreen
import app.pellicule.ui.Messages
import app.pellicule.ui.MyAlbumScreen
import app.pellicule.ui.PelliculeTheme
import app.pellicule.ui.PeopleScreen
import app.pellicule.ui.PersonScreen
import app.pellicule.ui.PhotosScreen
import app.pellicule.ui.Screen
import app.pellicule.ui.SearchScreen
import app.pellicule.ui.SetScreen
import app.pellicule.ui.SettingsScreen
import app.pellicule.ui.SideTabs
import app.pellicule.ui.SoftCurve
import app.pellicule.ui.TextButton
import app.pellicule.ui.TrashScreen
import app.pellicule.ui.TrimScreen
import app.pellicule.ui.ViewerScreen
import app.pellicule.ui.glassSource
import app.pellicule.ui.isDark
import app.pellicule.ui.rememberBehind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Accès aux photos : complet, limité à une sélection (Android 14), ou refusé. */
enum class Access { FULL, PARTIAL, NONE }

class MainActivity : FragmentActivity() {

    private val vm: MainViewModel by viewModels()
    private var access by mutableStateOf(Access.NONE)

    private fun readAccess(): Access {
        fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= 33 && has(Manifest.permission.READ_MEDIA_IMAGES) -> Access.FULL
            Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.PARTIAL
            Build.VERSION.SDK_INT < 33 && has(Manifest.permission.READ_EXTERNAL_STORAGE) -> Access.FULL
            else -> Access.NONE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        access = readAccess()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val theme by vm.store.theme.collectAsState()
            val dark = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
            // Heure et batterie en blanc sur les écrans noirs (photo en grand, retouche), même en clair
            val white = dark || vm.current.onBlack || vm.immersive
            LaunchedEffect(white) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = androidx.activity.SystemBarStyle.auto(clear, clear) { white }
                enableEdgeToEdge(bars, bars)
            }
            PelliculeTheme(dark) { Root(vm, access) { access = readAccess(); vm.repo.scheduleReload(0) } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) intent.data?.let { vm.openExternal(it, intent.type) }
    }

    override fun onStart() {
        super.onStart()
        if (vm.store.autoCheckUpdates.value) vm.app.updater.checkIfDue()
    }

    override fun onResume() {
        super.onResume()
        val before = access
        access = readAccess()
        if (access != before || access != Access.NONE) vm.repo.scheduleReload(0)
        vm.app.updater.onAppVisible()
    }

    override fun onStop() {
        vm.app.updater.onAppHidden()
        super.onStop()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Root(vm: MainViewModel, access: Access, onAccessChanged: () -> Unit) {
    val permissions = if (Build.VERSION.SDK_INT >= 34) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, Manifest.permission.ACCESS_MEDIA_LOCATION)
    else if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.ACCESS_MEDIA_LOCATION)
    var refused by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        onAccessChanged()
        refused = r.values.none { it }
    }
    if (access == Access.NONE) {
        val context = LocalContext.current
        AccessScreen(refused, onAsk = { launcher.launch(permissions) }, onSettings = {
            // Après deux refus, Android ne repose plus la question : il faut passer par ses réglages
            context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.packageName, null)))
        })
        return
    }

    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val snackbar = remember { SnackbarHostState() }
    // Android 13 et plus : la notification d'avancement de l'analyse demande l'accord, demandé une seule
    // fois, quand l'analyse démarre (refusé : l'analyse continue quand même, sans notification visible)
    val indexing by vm.app.indexer.state.collectAsState()
    val bgIndex by vm.store.bgIndex.collectAsState()
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    androidx.compose.runtime.LaunchedEffect(indexing.running, bgIndex) {
        if (Build.VERSION.SDK_INT >= 33 && indexing.running && bgIndex && !vm.store.askedNotifications &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            vm.store.askedNotifications = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val tab by vm.tab.collectAsState()
    val selection by vm.selection.collectAsState()
    val request by vm.request.collectAsState()
    var picker by remember { mutableStateOf<Pair<List<Media>, Boolean>?>(null) }
    var locking by remember { mutableStateOf(false) }

    // Confirmations demandées par Android (corbeille, favori, déplacement…)
    val sender = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val req = vm.request.value
        vm.requestHandled()
        req?.onDone?.invoke(r.resultCode == android.app.Activity.RESULT_OK)
    }
    // Appli en arrière-plan (on l'a quittée pendant un chiffrement) : Android ignorerait la demande, elle attend le retour
    LaunchedEffect(request) { request?.let { lifecycle.lifecycle.currentStateFlow.first { s -> s.isAtLeast(Lifecycle.State.RESUMED) }; runCatching { sender.launch(IntentSenderRequest.Builder(it.sender).build()) }.onFailure { vm.requestHandled() } } }
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm.messages.collect { m ->
                launch {
                    val r = snackbar.showSnackbar(m.text, m.actionLabel,
                        duration = if (m.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) m.action?.invoke()
                }
            }
        }
    }
    BackHandler { if (!vm.back()) (context as? android.app.Activity)?.moveTaskToBack(true) }

    val onMove: (List<Media>, Boolean) -> Unit = { items, move -> picker = items to move }
    val onLock: (List<Media>) -> Unit = { items ->
        if (vm.app.vault.state.value is app.pellicule.vault.Vault.State.Unlocked) vm.lock(items) { locking = it }
        else { vm.say("Ouvre d'abord le dossier verrouillé, puis recommence"); vm.push(Screen.Locked) }
    }
    val current = vm.current
    val isRoot = current == Screen.Photos || current == Screen.Search || current == Screen.Albums
    val c = MaterialTheme.colorScheme
    val behind = rememberBehind()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val typing = WindowInsets.isImeVisible
    val partial = access == Access.PARTIAL && isRoot

    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val wide = maxWidth >= 840.dp
        val tabs = isRoot && !wide && !typing && selection.isEmpty()
        Row(Modifier.fillMaxSize()) {
            if (wide && !current.onBlack) SideTabs(vm, tab)
            // Un écran ouvert arrive de la droite et repart par là ; une photo s'ouvre en fondu
            AnimatedContent(Place(vm.stack.size, current), Modifier.weight(1f).fillMaxHeight().then(if (tabs) Modifier.glassSource(behind) else Modifier), label = "écran", transitionSpec = {
                val t = tween<IntOffset>(320, easing = SoftCurve)
                when {
                    targetState.depth > initialState.depth -> (if (targetState.screen is Screen.Viewer) fadeIn(tween(200)) + scaleIn(tween(240, easing = SoftCurve), .94f) togetherWith ExitTransition.KeepUntilTransitionsFinished
                        else slideInHorizontally(t) { it } togetherWith slideOutHorizontally(t) { -it / 4 }).apply { targetContentZIndex = targetState.depth.toFloat() }
                    targetState.depth < initialState.depth -> (if (initialState.screen is Screen.Viewer) EnterTransition.None togetherWith fadeOut(tween(200)) + scaleOut(tween(240, easing = SoftCurve), .92f)
                        else slideInHorizontally(t) { -it / 4 } togetherWith slideOutHorizontally(t) { it }).apply { targetContentZIndex = targetState.depth.toFloat() }
                    else -> EnterTransition.None togetherWith ExitTransition.None
                }.using(null)
            }) { place ->
                val root = place.depth == 1 && !place.screen.onBlack
                CompositionLocalProvider(LocalScreen provides place.screen, LocalBottomPad provides if (root && !wide) nav + (if (access == Access.PARTIAL) 148.dp else 88.dp) else nav + 24.dp) {
                    Box(Modifier.fillMaxSize().then(if (place.screen is Screen.Viewer) Modifier else Modifier.background(c.background)).then(if (root) Modifier.statusBarsPadding() else Modifier)) {
                        ScreenContent(vm, place.screen, onMove, onLock)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(nav, 10.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            if (partial && selection.isEmpty() && !typing) Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 520.dp).fillMaxWidth().shadow(8.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).background(if (isDark()) c.surfaceContainerHigh else c.surfaceContainerLowest)
                .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pellicule ne voit que les photos que tu as choisies.", fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { launcher.launch(permissions) }) { Text("Modifier") }
            }
            if (tabs) FloatingTabs(vm, tab, behind)
        }
        // Au-dessus de la barre d'onglets, ou de la barre d'actions d'une photo
        val low = isRoot && !typing && !wide || current is Screen.Viewer
        Messages(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = if (typing) 8.dp else nav + if (low) 84.dp else 16.dp))
        if (locking) Busy("Chiffrement…")
    }
    picker?.let { (items, move) ->
        AlbumPicker(vm, move, onDismiss = { picker = null }) { path ->
            picker = null
            if (move) vm.move(items, path) else vm.copy(items, path)
        }
    }
}

/** Où l'on est : la profondeur (pour le sens de l'animation) et l'écran. Comparé par identité : la liste d'une visionneuse peut être très longue. */
private class Place(val depth: Int, val screen: Screen) {
    override fun equals(other: Any?) = other is Place && other.depth == depth && other.screen === screen
    override fun hashCode() = depth * 31 + System.identityHashCode(screen)
}

/** Écrans toujours sombres, en plein écran. */
private val Screen.onBlack get() = this is Screen.Viewer || this is Screen.Editor || this is Screen.Trim

@Composable
private fun ScreenContent(vm: MainViewModel, current: Screen, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit) {
    val all by vm.repo.all.collectAsState()
    when (current) {
        Screen.Photos -> PhotosScreen(vm, onMove, onLock)
        Screen.Search -> SearchScreen(vm)
        Screen.Albums -> AlbumsScreen(vm)
        is Screen.Album -> SetScreen(vm, current.name, remember(all, current) { all?.filter { it.bucketId == current.bucketId } }, onMove, onLock)
        is Screen.Collection -> SetScreen(vm, current.kind.title, remember(all, current) { all?.filter {
            when (current.kind) {
                CollectionKind.FAVORITES -> it.favorite
                CollectionKind.VIDEOS -> it.isVideo
                CollectionKind.SCREENSHOTS -> it.isScreenshot
                CollectionKind.CAMERA -> it.isCamera
            }
        } }, onMove, onLock, empty = if (current.kind == CollectionKind.FAVORITES) "Pas encore de favoris : touche le cœur sur une photo." else "Rien ici")
        is Screen.Place -> {
            val places by vm.places.collectAsState()
            SetScreen(vm, current.city, places.firstOrNull { it.first == current.city }?.second ?: emptyList(), onMove, onLock)
        }
        Screen.People -> PeopleScreen(vm)
        is Screen.PersonPhotos -> PersonScreen(vm, current.person, onMove, onLock)
        is Screen.ThingPhotos -> {
            val items by produceState<List<Media>?>(null, all) { value = withContext(Dispatchers.Default) { vm.app.search.thing(current.thing, all.orEmpty()) } }
            SetScreen(vm, current.thing.label, items, onMove, onLock)
        }
        is Screen.SearchResults -> SearchScreen(vm)
        Screen.Trash -> TrashScreen(vm)
        Screen.Locked -> LockedScreen(vm)
        Screen.Settings -> SettingsScreen(vm)
        is Screen.Viewer -> PelliculeTheme(true) { ViewerScreen(vm, current.items, current.start, onMove, onLock) }
        is Screen.Editor -> PelliculeTheme(true) { EditorScreen(vm, current.media) }
        is Screen.Trim -> PelliculeTheme(true) { TrimScreen(vm, current.media) }
        is Screen.MyAlbum -> MyAlbumScreen(vm, current.id, onMove, onLock)
        Screen.Map -> MapScreen(vm)
        is Screen.MapPhotos -> {
            val set = remember(current) { current.ids.toHashSet() }
            val items = remember(all, current) { all?.filter { it.id in set } }
            // Titre : les lieux de ces photos (le groupe peut en réunir plusieurs, selon le zoom)
            val places by vm.places.collectAsState()
            val cities = remember(places, current) { places.filter { (_, list) -> list.any { it.id in set } }.map { it.first } }
            val title = when (cities.size) {
                0 -> "Sur la carte"
                1 -> cities[0]
                2 -> "${cities[0]} et ${cities[1]}"
                else -> "${cities[0]}, ${cities[1]} et ${cities.size - 2} autre${if (cities.size > 3) "s" else ""} lieu${if (cities.size > 3) "x" else ""}"
            }
            SetScreen(vm, title, items, onMove, onLock)
        }
        Screen.Clean -> CleanScreen(vm)
        is Screen.CleanList -> CleanListScreen(vm, current.kind)
    }
}

@Composable
private fun AccessScreen(refused: Boolean, onAsk: () -> Unit, onSettings: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(32.dp))
            IconBadge(Icons.Rounded.PhotoLibrary, c.primary, 88.dp)
            Spacer(Modifier.height(24.dp))
            Text("Bienvenue dans Pellicule", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text("Pour afficher tes photos et vidéos, Android demande ton accord. Autorise aussi la position des photos pour les ranger par lieu.\n\n" +
                "Tes photos ne quittent jamais le téléphone : tout est analysé dessus, sans compte ni cloud.",
                fontSize = 16.sp, lineHeight = 22.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
            if (refused) {
                Spacer(Modifier.height(24.dp))
                Text("Android ne pose plus la question ? Autorise « Photos et vidéos » dans les réglages de Pellicule.",
                    fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
                TextButton(onClick = onSettings) { Text("Ouvrir les réglages") }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAsk, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) { Text("Autoriser") }
    }
}
