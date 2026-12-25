package app.pellicule.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* La barre d'onglets flottante (téléphone), la colonne de gauche (grand écran), les barres d'actions, et le verre dépoli qui va avec. */

val Tab.icon: ImageVector get() = when (this) { Tab.PHOTOS -> Icons.Rounded.Photo; Tab.SEARCH -> Icons.Rounded.Search; Tab.ALBUMS -> Icons.Rounded.PhotoLibrary }
val Tab.label: String get() = when (this) { Tab.PHOTOS -> "Photos"; Tab.SEARCH -> "Recherche"; Tab.ALBUMS -> "Albums" }

/** L'écran où l'on se trouve. Pendant l'animation de sortie, il n'est déjà plus celui du dessus. */
val LocalScreen = compositionLocalOf<Screen> { Screen.Photos }

/** « Retour » de cet écran-ci : sans effet s'il est déjà en train de partir (deux touchers rapprochés). */
@Composable
fun rememberLeave(vm: MainViewModel): () -> Unit {
    val here = LocalScreen.current
    return remember(vm, here) { { if (vm.current === here) vm.back() } }
}

// ---------------------------------------------------------------------- verre

private val canBlur = android.os.Build.VERSION.SDK_INT >= 31

/** Ce qui se voit à travers le verre, et où c'est posé. */
@Stable
class Behind(val layer: GraphicsLayer) { var at by mutableStateOf(Offset.Zero) }

@Composable
fun rememberBehind(): Behind { val l = rememberGraphicsLayer(); return remember(l) { Behind(l) } }

fun Modifier.glassSource(b: Behind): Modifier = if (!canBlur) this else onGloballyPositioned { b.at = it.positionInRoot() }.drawWithContent {
    b.layer.record { this@drawWithContent.drawContent() }
    drawLayer(b.layer)
}

/** Verre dépoli : le contenu derrière, flouté (Android 12 et plus), sous un voile de la couleur des cartes. */
@Composable
fun Modifier.glass(source: Behind, shape: Shape): Modifier {
    val dark = isDark()
    val veil = if (dark) Color(0xFF28282B) else Color.White
    val blur = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return shadow(if (dark) 6.dp else 14.dp, shape, ambientColor = Color.Black.copy(.35f), spotColor = Color.Black.copy(.35f)).clip(shape)
        .onGloballyPositioned { at = it.positionInRoot() }
        .drawBehind {
            if (canBlur) {
                val r = 18.dp.toPx()
                blur.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                blur.record { translate(source.at.x - at.x, source.at.y - at.y) { drawLayer(source.layer) } }
                drawRect(if (dark) Color.Black else Color.White); drawLayer(blur)
            }
            drawRect(veil.copy(alpha = if (!canBlur) .97f else if (dark) .68f else .82f))
        }
        .border(.5.dp, if (dark) Color.White.copy(alpha = .14f) else Color.Black.copy(alpha = .06f), shape)
}

/** Bouton rond en verre, posé sur une photo. */
@Composable
fun GlassIcon(source: Behind, icon: ImageVector, label: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(Modifier.size(48.dp).press(src).glass(source, CircleShape).clickable(src, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------------------------------------------------------------- barres flottantes

/** Icône et petit nom dessous (le nom rapetisse plutôt que d'être coupé). */
@Composable
private fun IconAndName(icon: ImageVector, name: String, color: Color, iconColor: Color = color) {
    Column(Modifier.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(24.dp), tint = iconColor)
        BasicText(name, maxLines = 1, softWrap = false, style = TextStyle(color = color, fontWeight = FontWeight.SemiBold),
            autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.sp, stepSize = .5.sp), modifier = Modifier.height(15.dp))
    }
}

/** Une action d'une barre flottante. */
class BarAction(val icon: ImageVector, val label: String, val tint: Color = Color.Unspecified, val onClick: () -> Unit)

/** Barre d'actions flottante en verre (visionneuse, sélection), avec un « ••• » pour le reste. */
@Composable
fun ActionBar(source: Behind, actions: List<BarAction>, modifier: Modifier = Modifier, more: List<MenuItem> = emptyList()) {
    val c = MaterialTheme.colorScheme
    @Composable fun RowScope.item(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
        val src = remember { MutableInteractionSource() }
        Box(Modifier.weight(1f).fillMaxHeight().press(src).clip(RoundedCornerShape(50)).clickable(src, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            IconAndName(icon, label, c.onSurface, if (tint == Color.Unspecified) c.onSurface else tint)
        }
    }
    Row(modifier.padding(horizontal = 12.dp).widthIn(max = 480.dp).fillMaxWidth().height(62.dp).glass(source, RoundedCornerShape(50)).padding(4.dp)) {
        actions.forEach { item(it.icon, it.label, it.tint, it.onClick) }
        if (more.isNotEmpty()) Box(Modifier.weight(1f)) { MoreMenu(more) { open -> Row(Modifier.fillMaxSize()) { item(Icons.Rounded.MoreHoriz, "Plus", Color.Unspecified, open) } } }
    }
}

/** Les trois onglets, dans une capsule de verre. */
@Composable
fun FloatingTabs(vm: MainViewModel, tab: Tab, source: Behind, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.padding(horizontal = 12.dp).widthIn(max = 360.dp).fillMaxWidth().height(62.dp).glass(source, RoundedCornerShape(50)).padding(4.dp)) {
        Tab.entries.forEach { t ->
            val on = t == tab
            val src = remember { MutableInteractionSource() }
            val bg by animateColorAsState(if (on) Color(0xFF767680).copy(alpha = if (isDark()) .30f else .13f) else Color.Transparent, label = "onglet")
            Box(Modifier.weight(1f).fillMaxHeight().press(src).clip(RoundedCornerShape(50)).background(bg).selectable(on, src, null, role = Role.Tab) { vm.selectTab(t) }, contentAlignment = Alignment.Center) {
                IconAndName(t.icon, t.label, if (on) c.primary else c.onSurface)
            }
        }
    }
}

/** Grand écran (tablette, pliant ouvert) : les onglets dans une colonne à gauche. */
@Composable
fun SideTabs(vm: MainViewModel, tab: Tab) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxHeight().width(232.dp).background(c.surfaceContainerLow).statusBarsPadding().padding(horizontal = 12.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Pellicule", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
        Tab.entries.forEach { t ->
            val on = tab == t
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) c.surfaceContainerHigh else Color.Transparent)
                .selectable(on, role = Role.Tab) { vm.selectTab(t) }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(t.icon, null, Modifier.size(23.dp), tint = c.primary); Spacer(Modifier.width(12.dp))
                Text(t.label, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/** Message court : une capsule posée au-dessus de la barre. */
@Composable
fun Messages(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    SnackbarHost(state, modifier) { data ->
        val v = data.visuals
        Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp).shadow(12.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).background(if (isDark()) c.surfaceContainerHighest else Color.White)
            .heightIn(min = 52.dp).padding(start = 20.dp, end = if (v.actionLabel != null) 8.dp else 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(v.message, color = c.onSurface, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f, fill = false))
            v.actionLabel?.let { a ->
                Spacer(Modifier.width(12.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { data.performAction() }.background(c.primary.copy(alpha = .12f)).heightIn(min = 40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(a, color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}

/** Barre du haut des écrans de retouche : la croix (et [actions]), le titre au milieu s'il a la place, et le bouton qui enregistre. */
@Composable
fun WorkBar(title: String, onClose: () -> Unit, canSave: Boolean, onSave: () -> Unit, actions: @Composable () -> Unit = {}) {
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val roomy = conf.screenWidthDp / conf.fontScale >= 380
    TopAppBar(centered = true, navigationIcon = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Fermer") }; actions() }
    }, title = {
        if (roomy) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OneLine(title)
            OneLine("L'original est gardé", TextStyle(fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurfaceVariant), max = 12.sp)
        }
    }, actions = {
        TextButton(onClick = onSave, modifier = Modifier.semantics { contentDescription = "Enregistrer une copie" }, enabled = canSave) { Text("Enregistrer") }
    })
}

/** Voile et petite carte pendant une opération (chiffrement…). */
@Composable
fun Busy(label: String) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(if (isDark()) c.surfaceContainerHigh else Color.White).padding(horizontal = 32.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(14.dp))
            Text(label, color = c.onSurface, fontWeight = FontWeight.Medium)
        }
    }
}
