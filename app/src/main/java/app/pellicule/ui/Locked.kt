package app.pellicule.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.pellicule.PelliculeApp
import app.pellicule.vault.Vault
import app.pellicule.vault.VaultItem
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import javax.crypto.Cipher

private fun canUseBiometric(context: android.content.Context) =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

/** Demande l'empreinte pour valider [cipher] ; [onOk] reçoit le chiffreur authentifié. */
private fun askBiometric(activity: FragmentActivity, title: String, cipher: Cipher, onOk: (Cipher) -> Unit) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            result.cryptoObject?.cipher?.let(onOk)
        }
    })
    prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setNegativeButtonText("Utiliser le code")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build(), BiometricPrompt.CryptoObject(cipher))
}

@Composable
fun LockedScreen(vm: MainViewModel) {
    val app = LocalContext.current.applicationContext as PelliculeApp
    val state by app.vault.state.collectAsState()
    // Contenu privé : ni capture d'écran, ni aperçu dans les applis récentes
    val window = (LocalContext.current as? android.app.Activity)?.window
    val open = state is Vault.State.Unlocked
    androidx.compose.runtime.DisposableEffect(open) {
        if (open) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    when (val s = state) {
        Vault.State.NotSetUp -> VaultIntro(vm, app.vault)
        Vault.State.Locked -> VaultLocked(vm, app.vault)
        is Vault.State.Unlocked -> VaultContent(vm, app.vault, s.items)
    }
}

@Composable
private fun VaultIntro(vm: MainViewModel, vault: Vault) {
    val c = MaterialTheme.colorScheme
    var creating by remember { mutableStateOf(false) }
    if (creating) { PinSetup(vault) { creating = false }; return }
    val leave = rememberLeave(vm)
    Column(Modifier.fillMaxSize()) {
        TopAppBar(navigationIcon = { BackButton(leave) }, title = {})
        Column(Modifier.weight(1f).align(Alignment.CenterHorizontally).widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            IconBadge(Icons.Rounded.Shield, Tint.teal(), 84.dp)
            Spacer(Modifier.height(20.dp))
            Text("Dossier verrouillé", fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            MenuCard {
                listOf(
                    Triple(Icons.Rounded.Lock, Tint.blue(), "Tes photos et vidéos privées, chiffrées (AES-256), protégées par un code et ton empreinte."),
                    Triple(Icons.Rounded.VisibilityOff, Tint.violet(), "Elles disparaissent de la chronologie, des albums, des autres applis et des sauvegardes."),
                    Triple(Icons.Rounded.Warning, Tint.orange(), "Attention : sans le code, impossible de les récupérer. Et désinstaller Pellicule efface le dossier."),
                ).forEach { (icon, tint, text) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(icon, tint)
                        Spacer(Modifier.width(14.dp))
                        Text(text, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Text("Créer le dossier verrouillé") }
            TextButton(onClick = leave) { Text("Plus tard") }
        }
    }
}

/** Choix du code (deux fois), puis proposition d'empreinte. */
@Composable
private fun PinSetup(vault: Vault, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    BackHandler { onCancel() }
    PinPad(
        title = if (first == null) "Choisis un code (4 à 12 chiffres)" else "Confirme le code",
        error = error, busy = busy, minLength = 4,
        onSubmit = { pin ->
            if (first == null) { first = pin; error = null }
            else if (pin != first) { first = null; error = "Les deux codes sont différents. Recommence." }
            else { busy = true; scope.launch { vault.create(pin); busy = false } }
        },
        onCancel = onCancel,
    )
}

@Composable
private fun VaultLocked(vm: MainViewModel, vault: Vault) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf(vault.waitMs()) }
    var forgot by remember { mutableStateOf(false) }
    fun bio() {
        val cipher = vault.bioDecryptCipher()
        if (cipher == null) {
            // L'empreinte a changé depuis l'activation : Android a invalidé la clé, on repasse au code
            if (!vault.biometricEnabled) error = "Empreinte modifiée : utilise ton code."
            return
        }
        if (activity != null) askBiometric(activity, "Ouvrir le dossier verrouillé", cipher) { ok -> scope.launch { vault.unlockWithBiometric(ok) } }
    }
    LaunchedEffect(Unit) { if (vault.biometricEnabled && canUseBiometric(context)) bio() }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait = vault.waitMs() } }
    PinPad(
        onCancel = rememberLeave(vm),
        title = "Code du dossier verrouillé",
        error = if (wait > 0) "Trop d'essais. Réessaie dans ${(wait + 999) / 1000} s." else error,
        busy = busy || wait > 0, minLength = 4,
        onSubmit = { pin ->
            busy = true
            scope.launch {
                val ok = vault.unlock(pin)
                busy = false
                if (!ok) { wait = vault.waitMs(); error = "Code incorrect" + (vault.failures().let { if (it in 3..4) " ($it essais)" else "" }) }
            }
        },
        extra = {
            if (vault.biometricEnabled && canUseBiometric(context)) IconButton(onClick = { bio() }) { Icon(Icons.Rounded.Fingerprint, "Empreinte", tint = MaterialTheme.colorScheme.primary) }
        },
        footer = {
            TextButton(onClick = { forgot = true }) { Text("Code oublié ?") }
        },
    )
    if (forgot) {
        var confirm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text("Code oublié") },
            text = {
                Column {
                    Text("Sans le code, personne ne peut déchiffrer le dossier : c'est ce qui le protège. Tu peux seulement le supprimer avec tout son contenu, puis en créer un nouveau.\n\nTape SUPPRIMER pour confirmer.")
                    OutlinedTextField(confirm, { confirm = it }, modifier = Modifier.padding(top = 14.dp))
                }
            },
            confirmButton = {
                val ready = confirm.trim().equals("SUPPRIMER", ignoreCase = true)
                DangerButton("Supprimer le dossier", Icons.Rounded.Delete, Modifier.fillMaxWidth().alpha(if (ready) 1f else .4f), enabled = ready) { forgot = false; vault.destroy() }
            },
        )
    }
}

/** Pavé numérique : points pour les chiffres tapés, validation par ✓. */
@Composable
private fun PinPad(
    title: String,
    error: String?,
    busy: Boolean,
    minLength: Int,
    onSubmit: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
) {
    val c = MaterialTheme.colorScheme
    var pin by remember(title) { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(navigationIcon = { if (onCancel != null) BackButton(onCancel) }, title = {})
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.Lock, null, tint = c.primary, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(12.dp))
                Text(title, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.height(16.dp).semantics { contentDescription = "${pin.length} chiffres tapés" }) {
                    repeat(pin.length.coerceAtLeast(4)) { i -> Box(Modifier.size(14.dp).clip(CircleShape).then(if (i < pin.length) Modifier.background(c.primary) else Modifier.border(1.7.dp, c.outline, CircleShape))) }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) { if (busy && error == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else if (error != null) Text(error, color = c.error, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(12.dp))
                val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓")
                keys.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.padding(vertical = 7.dp)) {
                        row.forEach { k ->
                            val enabled = !busy && when (k) { "⌫" -> pin.isNotEmpty(); "✓" -> pin.length >= minLength; else -> pin.length < 12 }
                            val src = remember { MutableInteractionSource() }
                            Box(Modifier.size(76.dp).press(src).clip(CircleShape).background(when { k == "✓" && enabled -> c.primary; k == "✓" || k == "⌫" -> Color.Transparent; else -> c.surfaceContainerLowest })
                                .clickable(src, LocalIndication.current, enabled, role = Role.Button) {
                                    when (k) { "⌫" -> pin = pin.dropLast(1); "✓" -> { onSubmit(pin); pin = "" }; else -> pin += k }
                                }, contentAlignment = Alignment.Center) {
                                when (k) {
                                    "⌫" -> Icon(Icons.AutoMirrored.Rounded.Backspace, "Effacer", tint = if (enabled) c.onSurface else c.outline)
                                    "✓" -> Icon(Icons.Rounded.Check, "Valider", Modifier.size(32.dp), tint = if (enabled) c.onPrimary else c.outline)
                                    else -> Text(k, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium, color = if (enabled) c.onSurface else c.outline)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { extra(); footer() }
            }
        }
    }
}

@Composable
private fun VaultContent(vm: MainViewModel, vault: Vault, items: List<VaultItem>) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(setOf<String>()) }
    val leave = rememberLeave(vm)
    var busy by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var changingPin by remember { mutableStateOf(false) }
    var bioOn by remember { mutableStateOf(vault.biometricEnabled) }
    val chosen = items.filter { it.id in selected }
    val images = items.filter { !it.isVideo }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }
    viewer?.let { start -> PelliculeTheme(true) { VaultImageViewer(vm, vault, images, start) { viewer = null } }; return }

    Box(Modifier.fillMaxSize()) {
        SelectionFrame(selected.size, { selected = emptySet() }, actions = {
            listOf(BarAction(Icons.Rounded.Unarchive, "Remettre dans la galerie") {
                scope.launch {
                    busy = "Retour dans la galerie…"
                    val out = runCatching { vault.export(chosen) }
                    busy = null
                    out.onSuccess { vm.say(if (it > 1) "$it éléments remis dans la galerie" else "$it élément remis dans la galerie"); vm.repo.scheduleReload(0) }
                        .onFailure { vm.say(it.message ?: "Erreur") }
                    selected = emptySet()
                }
            }, BarAction(Icons.Rounded.Delete, "Supprimer", c.error) { confirmDelete = true })
        }, bar = {
            TopAppBar(navigationIcon = { BackButton(leave) }, title = { BarTitle("Dossier verrouillé", if (items.isEmpty()) null else "${items.size} élément" + if (items.size > 1) "s" else "") }, actions = {
                IconButton(onClick = { vault.lockNow() }) { Icon(Icons.Rounded.LockOpen, "Verrouiller") }
                MoreMenu(listOfNotNull(
                    MenuItem("Verrouiller maintenant", Icons.Rounded.Lock) { vault.lockNow() },
                    MenuItem("Changer le code", Icons.Rounded.Password) { changingPin = true },
                    if (canUseBiometric(context)) MenuItem(if (bioOn) "Désactiver l'empreinte" else "Ouvrir avec l'empreinte", Icons.Rounded.Fingerprint) {
                        if (bioOn) { vault.disableBiometric(); bioOn = false }
                        else {
                            val cipher = vault.bioEncryptCipher()
                            if (cipher != null && activity != null) askBiometric(activity, "Activer l'empreinte", cipher) { ok ->
                                bioOn = vault.enableBiometric(ok)
                                vm.say(if (bioOn) "Empreinte activée" else "Activation impossible")
                            }
                        }
                    } else null,
                ))
            })
        }) { pad ->
            if (items.isEmpty()) EmptyState(Icons.Rounded.Shield, "Le dossier verrouillé est vide",
                "Dans Photos ou un album, sélectionne des photos (appui long), puis « Plus » › Dossier verrouillé.")
            else LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad),
                horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(items, key = { it.id }) { item ->
                    val isSel = item.id in selected
                    Box(Modifier.aspectRatio(1f).background(c.surfaceContainerHigh)
                        .combinedClickable(onLongClick = { selected = selected + item.id }) {
                            when {
                                selected.isNotEmpty() -> selected = if (isSel) selected - item.id else selected + item.id
                                !item.isVideo -> viewer = images.indexOf(item)
                                else -> scope.launch {
                                    busy = "Déchiffrement…"
                                    runCatching { vault.decryptForOpening(item) }.onSuccess { f ->
                                        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", f)
                                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, item.mime)
                                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { vm.say("Aucune appli pour lire cette vidéo") }
                                    }.onFailure { vm.say(it.message ?: "Fichier illisible") }
                                    busy = null
                                }
                            }
                        }) {
                        val thumb by produceState<ImageBitmap?>(null, item.id) {
                            value = vault.thumb(item)?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }
                        }
                        thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(if (isSel) Modifier.padding(8.dp).clip(RoundedCornerShape(14.dp)) else Modifier)) }
                        if (item.isVideo) Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
                        if (isSel) Icon(Icons.Rounded.CheckCircle, "Sélectionné", tint = c.primary, modifier = Modifier.align(Alignment.TopStart).padding(4.dp).background(Color.White, CircleShape))
                    }
                }
            }
        }
        busy?.let { Busy(it) }
    }
    if (confirmDelete) Alert(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Supprimer définitivement ?") },
        text = { Text((if (chosen.size > 1) "Ces ${chosen.size} éléments seront supprimés" else "Cet élément sera supprimé") + " pour de bon (le dossier verrouillé n'a pas de corbeille).") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; scope.launch { vault.delete(chosen); selected = emptySet() } }) { Text("Supprimer") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } }, danger = true,
    )
    if (changingPin) {
        var old by remember { mutableStateOf("") }
        var new by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { changingPin = false },
            title = { Text("Changer le code") },
            text = {
                Column {
                    OutlinedTextField(old, { old = it.filter(Char::isDigit).take(12) }, label = { Text("Code actuel") },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    OutlinedTextField(new, { new = it.filter(Char::isDigit).take(12) }, label = { Text("Nouveau code (4 à 12 chiffres)") },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    err?.let { Text(it, color = c.error, fontSize = 15.sp, modifier = Modifier.padding(start = 16.dp, top = 10.dp)) }
                }
            },
            confirmButton = { Button(enabled = old.length >= 4 && new.length >= 4, onClick = {
                scope.launch { if (vault.changePin(old, new)) { changingPin = false; vm.say("Code changé") } else err = "Code actuel incorrect" }
            }) { Text("Changer") } },
        )
    }
}

/** Photos du dossier verrouillé, affichées sans jamais être écrites en clair. */
@Composable
private fun VaultImageViewer(vm: MainViewModel, vault: Vault, images: List<VaultItem>, start: Int, onClose: () -> Unit) {
    BackHandler { onClose() }
    androidx.compose.runtime.DisposableEffect(Unit) { vm.immersive = true; onDispose { vm.immersive = false } }
    val behind = rememberBehind()
    val pager = rememberPagerState(start.coerceIn(0, (images.size - 1).coerceAtLeast(0))) { images.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize().glassSource(behind), key = { images[it].id }) { i ->
            val bytes by produceState<ByteArray?>(null, images[i].id) { value = runCatching { vault.read(images[i]) }.getOrNull() }
            val b = bytes
            if (b == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
            else AsyncImage(b, images[i].name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIcon(behind, Icons.AutoMirrored.Rounded.ArrowBack, "Retour", onClose)
            Box(Modifier.weight(1f).padding(start = 10.dp, end = 58.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.glass(behind, CircleShape).heightIn(min = 44.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(images.getOrNull(pager.currentPage)?.name ?: "", fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
            }
        }
    }
}
