package app.pellicule.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pellicule.data.Cleaner
import app.pellicule.data.Media
import app.pellicule.data.formatBytes

private fun CleanKind.icon(): ImageVector = when (this) {
    CleanKind.SIMILAR -> Icons.Rounded.BurstMode
    CleanKind.EXACT -> Icons.Rounded.ContentCopy
    CleanKind.BLURRY -> Icons.Rounded.BlurOn
    CleanKind.BIG_VIDEOS -> Icons.Rounded.VideoFile
    CleanKind.SCREENSHOTS -> Icons.Rounded.Screenshot
}

@Composable
private fun CleanKind.tint(): Color = when (this) {
    CleanKind.SIMILAR -> Tint.violet(); CleanKind.EXACT -> Tint.blue(); CleanKind.BLURRY -> Tint.teal(); CleanKind.BIG_VIDEOS -> Tint.orange(); CleanKind.SCREENSHOTS -> Tint.green()
}

/** Ce que la catégorie propose : groupes (semblables, copies) ou simple liste. */
private fun MainViewModel.CleanReport.groups(kind: CleanKind): List<Cleaner.Group>? = when (kind) {
    CleanKind.SIMILAR -> similar
    CleanKind.EXACT -> exact
    else -> null
}

private fun MainViewModel.CleanReport.list(kind: CleanKind): List<Media> = when (kind) {
    CleanKind.SIMILAR -> similar.flatMap { it.others }
    CleanKind.EXACT -> exact.flatMap { it.others }
    CleanKind.BLURRY -> blurry
    CleanKind.BIG_VIDEOS -> bigVideos
    CleanKind.SCREENSHOTS -> oldScreenshots
}

private fun count(n: Int, one: String, many: String) = "$n " + if (n > 1) many else one

/** « Nettoyer » : ce qui pourrait partir, par catégorie. */
@Composable
fun CleanScreen(vm: MainViewModel) {
    val c = MaterialTheme.colorScheme
    val report by vm.clean.collectAsState()
    val all by vm.repo.all.collectAsState()
    // Recalculé à chaque changement de la galerie (après une suppression, par exemple)
    LaunchedEffect(all) { vm.scanClean() }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = { BackButton(rememberLeave(vm)) },
            title = { Text("Nettoyer") },
        )
        val r = report
        if (r == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp)); return@Column }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomPad.current)) {
            item {
                val total = CleanKind.entries.sumOf { k -> r.list(k).sumOf { it.size } }
                Text(if (total > 0) "Jusqu'à ${formatBytes(total)} à libérer" else "Rien à nettoyer pour l'instant",
                    fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = c.onSurface, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp))
                Text("Rien n'est supprimé sans ton accord : tu revois chaque suggestion, puis tout passe par la corbeille (30 jours pour changer d'avis).",
                    fontSize = 15.sp, lineHeight = 21.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))
                if (r.analyzed < r.total) Text("Analyse des photos en cours (${r.analyzed} sur ${r.total}) : d'autres photos semblables ou floues apparaîtront ensuite.",
                    fontSize = 13.sp, lineHeight = 17.sp, color = c.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                Spacer(Modifier.height(18.dp))
            }
            items(CleanKind.entries.toList(), key = { it.name }) { k ->
                val items = r.list(k)
                val enabled = items.isNotEmpty()
                GroupRow(first = k.ordinal == 0, last = k == CleanKind.entries.last(), inset = 64.dp, onClick = if (enabled) ({ vm.push(Screen.CleanList(k)) }) else null) {
                    IconBadge(k.icon(), if (enabled) k.tint() else c.outline)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(k.title, color = if (enabled) c.onSurface else c.onSurfaceVariant)
                        Text(if (enabled) {
                            val what = when (k) {
                                CleanKind.SIMILAR, CleanKind.EXACT -> count(r.groups(k)!!.size, "groupe", "groupes") + " · " + count(items.size, "en trop", "en trop")
                                CleanKind.BIG_VIDEOS -> count(items.size, "vidéo", "vidéos")
                                else -> count(items.size, "photo", "photos")
                            }
                            "$what · ${formatBytes(items.sumOf { it.size })}"
                        } else k.hint, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                    }
                    if (enabled) Chevron()
                }
            }
        }
    }
}

/** Revue d'une catégorie : on coche ce qui part à la corbeille. */
@Composable
fun CleanListScreen(vm: MainViewModel, kind: CleanKind) {
    val c = MaterialTheme.colorScheme
    val report by vm.clean.collectAsState()
    val all by vm.repo.all.collectAsState()
    LaunchedEffect(all) { vm.scanClean() }
    val r = report
    val groups = r?.groups(kind)
    val items = r?.list(kind).orEmpty()
    // Semblables et copies : on propose déjà celles en trop ; le reste, c'est à toi de choisir
    val extra = if (groups != null) items.mapTo(HashSet()) { it.id } else emptySet<Long>()
    val chosen = (extra + vm.cleanTouched.keys).filterTo(HashSet()) { vm.cleanTouched[it] ?: (it in extra) }
    val picked = items.filter { it.id in chosen } + (groups?.map { it.keep }?.filter { it.id in chosen } ?: emptyList())
    fun toggle(m: Media) { vm.cleanTouched[m.id] = m.id !in chosen }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = { BackButton(rememberLeave(vm)) },
            title = { Text(kind.title) },
            actions = {
                if (groups == null && items.isNotEmpty()) TextButton(onClick = {
                    val on = picked.size != items.size
                    items.forEach { vm.cleanTouched[it.id] = on }
                }) { Text(if (picked.size == items.size) "Aucune" else "Tout cocher") }
            },
        )
        Text(kind.hint + if (groups != null) " Touche une photo pour changer ton choix, appui long pour la voir en grand." else " Appui long pour voir en grand.",
            fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        val behind = rememberBehind()
        val low = LocalBottomPad.current + if (picked.isNotEmpty()) 72.dp else 0.dp
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxSize().then(if (picked.isNotEmpty()) Modifier.glassSource(behind) else Modifier)) {
            when {
                r == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                items.isEmpty() -> EmptyState(kind.icon(), "Rien à nettoyer ici")
                groups != null -> LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = low)) {
                    items(groups, key = { it.keep.id }) { g ->
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(count(g.all.size, "photo", "photos") + " · " + formatBytes(g.all.sumOf { it.size }), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(g.all, key = { it.id }) { m ->
                                    Box(Modifier.size(150.dp).clip(RoundedCornerShape(18.dp)).combinedClickable(onClick = { toggle(m) }, onLongClick = { vm.open(g.all, m) })) {
                                        Thumb(m, selected = m.id in chosen, selecting = true, corner = 18)
                                        if (m.id == g.keep.id && m.id !in chosen) Surface(color = Color(0xB3000000), shape = RoundedCornerShape(50),
                                            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                                            Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.CheckCircle, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Gardée", color = Color.White, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> LazyVerticalGrid(GridCells.Adaptive(110.dp), contentPadding = PaddingValues(top = 4.dp, bottom = low),
                    horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(items, key = { it.id }) { m ->
                        Box(Modifier.combinedClickable(onClick = { toggle(m) }, onLongClick = { vm.open(items, m) })) {
                            Thumb(m, selected = m.id in chosen, selecting = true)
                            if (kind == CleanKind.BIG_VIDEOS) Text(formatBytes(m.size), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                lineHeight = 15.sp,
                                modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).background(Color(0x99000000), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                }
            }
            }
            if (picked.isNotEmpty()) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).widthIn(max = 520.dp).fillMaxWidth()
                .glass(behind, RoundedCornerShape(34.dp)).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(count(picked.size, "élément", "éléments"), fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
                    Text(formatBytes(picked.sumOf { it.size }), fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { vm.trash(picked) }) { Text("Mettre à la corbeille") }
            }
        }
    }
}
