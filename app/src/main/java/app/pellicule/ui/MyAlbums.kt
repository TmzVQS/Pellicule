package app.pellicule.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pellicule.data.Media
import app.pellicule.data.UserAlbum
import kotlinx.coroutines.delay

/** Les photos d'un album qui existent encore (supprimées entre-temps : ignorées). */
fun UserAlbum.present(byId: Map<Long, Media>): List<Media> = items.mapNotNull { byId[it] }

/** Nom d'un album : nouveau ou renommé. */
@Composable
fun AlbumNameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    // Nom actuel tout sélectionné : on tape le nouveau directement ; clavier ouvert d'emblée
    var name by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initial, androidx.compose.ui.text.TextRange(0, initial.length))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LaunchedEffect(Unit) { delay(250); runCatching { focus.requestFocus() } }
            OutlinedTextField(name, { name = it }, label = { Text("Nom de l'album") }, modifier = Modifier.focusRequester(focus))
        },
        confirmButton = { Button(enabled = name.text.isNotBlank(), onClick = { onDone(name.text.trim()) }) { Text(confirm) } },
    )
}

/** « Ajouter à un album » : un album existant, ou un nouveau. */
@Composable
fun AddToAlbumDialog(vm: MainViewModel, items: List<Media>, onDismiss: () -> Unit) {
    val albums by vm.app.albums.all.collectAsState()
    var creating by remember { mutableStateOf(albums.isEmpty()) }
    if (creating) {
        AlbumNameDialog("Nouvel album", "", "Créer", onDismiss) { name -> vm.createAlbum(name, items); onDismiss() }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter à un album") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                item {
                    GroupRow(first = true, last = albums.isEmpty(), inset = 64.dp, side = 0.dp, onClick = { creating = true }) {
                        IconBadge(Icons.Rounded.Add, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Text("Nouvel album", color = MaterialTheme.colorScheme.primary)
                    }
                }
                items(albums, key = { it.id }) { a ->
                    GroupRow(first = false, last = a === albums.last(), inset = 64.dp, side = 0.dp, onClick = { vm.addToAlbum(a.id, items); onDismiss() }) {
                        IconBadge(Icons.Rounded.PhotoAlbum, Tint.violet())
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name)
                            Text("${a.items.size} élément${if (a.items.size > 1) "s" else ""}", fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
    )
}

/** Un album à soi : ses photos ; on peut en retirer, le renommer ou le supprimer (les photos restent). */
@Composable
fun MyAlbumScreen(vm: MainViewModel, albumId: String, onMove: (List<Media>, Boolean) -> Unit, onLock: (List<Media>) -> Unit) {
    val albums by vm.app.albums.all.collectAsState()
    val all by vm.repo.all.collectAsState()
    val album = albums.firstOrNull { it.id == albumId }
    val last = remember { arrayOfNulls<UserAlbum>(1) }
    // Album supprimé (ici ou ailleurs) : on revient en arrière
    LaunchedEffect(album == null) { if (album == null && vm.current == Screen.MyAlbum(albumId)) vm.back() }
    // L'écran glisse encore vers la sortie : il garde ce qu'il montrait
    val shown = album?.also { last[0] = it } ?: last[0] ?: return
    val byId = remember(all) { all.orEmpty().associateBy { it.id } }
    val items = remember(shown, byId) { shown.present(byId) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    SetScreen(vm, shown.name, if (all == null) null else items, onMove, onLock,
        empty = "Album vide : dans Photos, sélectionne des photos (appui long), puis « Plus » › Ajouter à un album.",
        onRemoveFromAlbum = { vm.removeFromAlbum(albumId, it) },
        actions = {
            MoreMenu(listOf(MenuItem("Renommer", Icons.Rounded.Edit) { renaming = true }, MenuItem("Supprimer l'album", Icons.Rounded.Delete, danger = true) { deleting = true }), "Options de l'album")
        })
    if (renaming) AlbumNameDialog("Renommer l'album", shown.name, "Renommer", { renaming = false }) { vm.renameAlbum(albumId, it); renaming = false }
    if (deleting) Alert(
        onDismissRequest = { deleting = false },
        title = { Text("Supprimer « ${shown.name} » ?") },
        text = { Text("Seul l'album est supprimé : les photos restent dans la galerie.") },
        confirmButton = { TextButton(onClick = { deleting = false; vm.deleteAlbum(albumId) }) { Text("Supprimer") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annuler") } }, danger = true,
    )
}

/** Tuile d'un album à soi dans l'écran Albums (couverture : sa première photo encore là). */
@Composable
fun MyAlbumCard(vm: MainViewModel, a: UserAlbum, byId: Map<Long, Media>) {
    val present = remember(a, byId) { a.present(byId) }
    AlbumTile(present.firstOrNull(), a.name, present.size, onClick = { vm.push(Screen.MyAlbum(a.id)) })
}

/** Grande tuile arrondie : couverture, nom et nombre dessous. */
@Composable
fun AlbumTile(cover: Media?, name: String, count: Int, onClick: () -> Unit, badge: @Composable BoxScope.() -> Unit = {}, action: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerHigh).clickable(onClickLabel = "Ouvrir $name", onClick = onClick), contentAlignment = Alignment.Center) {
            if (cover != null) Thumb(cover, false, false, Modifier.fillMaxSize(), bare = true) else Icon(Icons.Rounded.PhotoAlbum, null, tint = c.onSurfaceVariant, modifier = Modifier.size(44.dp))
            badge()
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 6.dp, top = 6.dp)) {
                Text(name, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$count", fontSize = 14.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
            }
            action?.invoke()
        }
    }
}
