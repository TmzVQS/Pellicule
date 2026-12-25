package app.pellicule.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pellicule.BuildConfig
import app.pellicule.data.MediaOps
import app.pellicule.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai by vm.store.ai.collectAsState()
    val memories by vm.store.memories.collectAsState()
    val bgIndex by vm.store.bgIndex.collectAsState()
    val auto by vm.store.autoCheckUpdates.collectAsState()
    val update by vm.app.updater.state.collectAsState()
    val index by vm.app.indexer.state.collectAsState()
    val version by vm.app.indexer.version.collectAsState()
    val all by vm.repo.all.collectAsState()
    val indexed by produceState(0, version, index.running) { value = withContext(Dispatchers.IO) { vm.app.indexer.indexedCount() } }
    var confirmClear by remember { mutableStateOf(false) }
    val manage = MediaOps.canManageMedia(context)
    val theme by vm.store.theme.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(navigationIcon = { BackButton(rememberLeave(vm)) }, title = { Text("Réglages") })
        LazyColumn(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 720.dp), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomPad.current)) {
            item {
                GroupLabel("Apparence", Modifier.padding(top = 0.dp))
                Segmented(listOf("system" to "Système", "light" to "Clair", "dark" to "Sombre"), theme) { vm.store.setTheme(it) }
            }
            item {
                GroupLabel("Ordinateur")
                // DomoTech garde l'identifiant de l'ancien Entrepôt
                val domotech = remember { context.packageManager.getLaunchIntentForPackage("app.entrepot") }
                MenuCard {
                    MenuRow(Icons.Rounded.Computer, Tint.blue(), if (domotech != null) "Ouvrir DomoTech" else "Installer DomoTech") {
                        if (domotech != null) runCatching { context.startActivity(domotech) }
                        else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/TmzVQS/DomoTech/releases/latest"))) }
                    }
                }
                Footnote("DomoTech copie tes photos et vidéos sur ton ordinateur, par le Wi-Fi de la maison, dès qu'une photo est prise. " +
                    "Elles sont chiffrées sur le téléphone avec ton mot de passe : sur l'ordinateur, personne ne peut les voir sans lui.")
            }
            item {
                GroupLabel("Analyse sur le téléphone")
                MenuCard(inset = 16.dp) {
                    SwitchRow("Recherche par le contenu, personnes et choses",
                        "Les photos sont analysées par des modèles d'IA intégrés à Pellicule. Rien ne quitte le téléphone.", ai) { on ->
                        vm.store.setAi(on)
                        if (on) vm.startIndexing() else { vm.stopAllIndexing(); vm.refreshInsights() }
                    }
                    if (ai) SwitchRow("Continuer appli fermée", "Notification discrète, sans son, avec l'avancement", bgIndex) { on ->
                        vm.store.setBgIndex(on)
                        if (on) vm.startIndexing() else vm.stopAllIndexing()
                    }
                    if (ai) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        val total = all.orEmpty().size
                        Text(if (index.running) "Analyse en cours : ${index.done} sur ${index.total}" else "$indexed sur $total photos et vidéos analysées", fontSize = 16.sp, lineHeight = 21.sp)
                        if (total > 0) LinearProgressIndicator({ (if (index.running) index.done.toFloat() / index.total.coerceAtLeast(1) else indexed.toFloat() / total).coerceIn(0f, 1f) },
                            Modifier.fillMaxWidth().padding(top = 10.dp))
                        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { vm.startIndexing() }, enabled = !index.running) { Text("Analyser maintenant") }
                            DangerButton("Effacer l'analyse", Icons.Rounded.Delete, small = true) { confirmClear = true }
                        }
                    }
                }
                if (ai) Footnote(if (bgIndex) "Elle continue quand Pellicule est fermé, à un rythme ménagé (pause si le téléphone chauffe, arrêt si la batterie est faible), avec une notification pour suivre où elle en est. Les nouvelles photos sont analysées au fur et à mesure."
                    else "Elle avance quand Pellicule est ouvert, et sinon quand le téléphone charge. Les nouvelles photos sont analysées au fur et à mesure.")
            }
            item {
                GroupLabel("Affichage")
                MenuCard(inset = 16.dp) { SwitchRow("Souvenirs", "« Il y a 1 an » en haut de la chronologie", memories) { vm.store.setMemories(it) } }
                Footnote("Pour masquer un dossier de la chronologie (autocollants, captures d'une appli…) : Albums › ••• sur le dossier.")
            }
            // Android 12 et plus : sur Android 11, la confirmation reste obligatoire
            if (Build.VERSION.SDK_INT >= 31) item {
                GroupLabel("Suppression et favoris")
                MenuCard {
                    MenuRow(Icons.Rounded.PermMedia, Tint.violet(), "Gestion des médias", value = if (manage) "Autorisée" else null) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:${context.packageName}"))) }
                    }
                }
                Footnote(if (manage) "Plus de confirmation à chaque suppression ou favori."
                    else "Android demande une confirmation à chaque suppression ou favori. Touche ici pour autoriser Pellicule à le faire directement.")
            }
            item {
                GroupLabel("Mises à jour de Pellicule")
                MenuCard(inset = 16.dp) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Version ${BuildConfig.VERSION_NAME}")
                            Text(when (val u = update) {
                                Updater.State.UpToDate -> "Pellicule est à jour."
                                is Updater.State.Error -> "Vérification impossible : ${u.message}"
                                is Updater.State.Available -> u.note ?: "Version ${u.release.version} disponible"
                                else -> "Depuis les versions publiées sur GitHub"
                            }, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(10.dp))
                        when (val u = update) {
                            Updater.State.Checking, Updater.State.Installing -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            is Updater.State.Downloading -> Text("${(u.progress * 100).toInt()} %", color = c.primary)
                            is Updater.State.Available -> Button(onClick = { vm.installUpdate(u.release) }) { Text("Installer") }
                            else -> TextButton(onClick = vm::checkUpdate) { Text("Rechercher") }
                        }
                    }
                    // Où en est l'installation : barre et pourcentage, puis confirmation d'Android
                    when (val u = update) {
                        is Updater.State.Downloading -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text("Téléchargement de la version ${u.release.version} : ${(u.progress * 100).toInt()} %", fontSize = 13.sp, lineHeight = 17.sp, color = c.primary)
                            LinearProgressIndicator({ u.progress }, Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                        Updater.State.Installing -> Text("Installation… confirme dans la fenêtre d'Android si elle s'affiche.", fontSize = 13.sp, lineHeight = 17.sp, color = c.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        else -> {}
                    }
                    // Ce qu'apporte la mise à jour (toutes les versions depuis celle installée)
                    (update as? Updater.State.Available)?.release?.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text("Ce qu'apporte la mise à jour", fontWeight = FontWeight.SemiBold)
                            Text(notes.replace(Regex("(?m)^- "), "• "), fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    SwitchRow("Vérifier à l'ouverture", null, auto) { vm.store.setAutoCheckUpdates(it) }
                }
                Footnote("Pellicule ne contient ni publicité ni pistage. Pellicule n'envoie jamais tes photos nulle part : l'analyse (contenu, visages, " +
                    "lieux) se fait entièrement sur le téléphone. Internet ne sert qu'à vérifier et télécharger les mises à jour de Pellicule (sur GitHub).\n\n" +
                    "Modèles et données : MobileCLIP (Apple), YuNet (MIT) et SFace (Apache 2.0) d'OpenCV, villes GeoNames (CC BY 4.0), fond de carte Natural Earth (domaine public), lecture du texte PaddleOCR (Apache 2.0).", Modifier.padding(top = 14.dp))
            }
        }
    }
    if (confirmClear) Alert(
        onDismissRequest = { confirmClear = false },
        title = { Text("Effacer l'analyse ?") },
        text = { Text("Personnes (et leurs noms), lieux et recherche par le contenu seront effacés. Les photos ne sont pas touchées. L'analyse recommencera si elle reste activée.") },
        confirmButton = { TextButton(onClick = {
            confirmClear = false
            scope.launch { vm.stopAllIndexing(); vm.app.indexer.clear(); vm.refreshInsights() }
        }) { Text("Effacer") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annuler") } }, danger = true,
    )
}
