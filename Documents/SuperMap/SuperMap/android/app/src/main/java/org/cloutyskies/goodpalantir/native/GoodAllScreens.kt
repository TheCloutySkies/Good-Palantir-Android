package org.cloutyskies.goodpalantir.native

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlin.math.min

/**
 * The app's own bottom bar: up to four customizable side tabs around a fixed,
 * raised center All screens button, matching GoodAppTabBar.swift.
 */
@Composable
fun GoodTabBar(selectedId: String, onSelect: (GoodTabDefinition) -> Unit) {
    val tabs = GoodPrefs.sideTabDefinitions()
    val left = tabs.take(2)
    val right = tabs.drop(2).take(2)
    var showAll by remember { mutableStateOf(false) }
    val panel = MaterialTheme.colorScheme.surfaceContainer
    val line = MaterialTheme.colorScheme.outlineVariant

    Box(Modifier.fillMaxWidth().height(80.dp)) {
        // The bar itself sits under the raised center button.
        Surface(
            color = panel,
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(64.dp),
        ) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                Row(
                    modifier = Modifier.fillMaxWidth().height(63.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SideSlot(left.getOrNull(0), selectedId, onSelect, Modifier.weight(1f))
                    SideSlot(left.getOrNull(1), selectedId, onSelect, Modifier.weight(1f))
                    Spacer(Modifier.width(78.dp))
                    SideSlot(right.getOrNull(0), selectedId, onSelect, Modifier.weight(1f))
                    SideSlot(right.getOrNull(1), selectedId, onSelect, Modifier.weight(1f))
                }
            }
        }
        // The All screens button, raised above the bar.
        Column(
            modifier = Modifier.align(Alignment.TopCenter).width(78.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(panel)
                    .border(1.dp, line, CircleShape)
                    .clickable { showAll = true },
                contentAlignment = Alignment.Center,
            ) {
                GoodMark(size = 36.dp)
            }
            Text(
                "All",
                fontSize = goodSp(9.5f),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }

    if (showAll) {
        GoodAllScreens(
            selectedId = selectedId,
            onClose = { showAll = false },
            onOpen = { tab ->
                showAll = false
                onSelect(tab)
            },
        )
    }
}

@Composable
private fun SideSlot(
    tab: GoodTabDefinition?,
    selectedId: String,
    onSelect: (GoodTabDefinition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val on = tab != null && tab.id == selectedId
    val tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier.fillMaxHeight().clickable(enabled = tab != null) { if (tab != null) onSelect(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (tab != null) {
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = goodTabIcon(tab.id),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                tab.barTitle,
                fontSize = goodSp(10f),
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * All screens: every app flows out of the raised center button into a frosted
 * card grid. The page behind goes out of focus (a real blur on Android 12 and
 * up, a dark scrim on older phones), then the cards spring in from the bottom
 * one after another, like GoodAllScreensSheet.swift.
 *
 * Edit shows the iPhone's tools: reorder with the arrows, Bar puts an app on
 * the bottom bar (up to four side tabs) and Hide keeps it out of the grid.
 */
@Composable
fun GoodAllScreens(
    selectedId: String?,
    onClose: () -> Unit,
    onOpen: (GoodTabDefinition) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var appeared by remember { mutableStateOf(false) }
    val visible = GoodPrefs.visibleAppDefinitions()
    val hidden = GoodPrefs.hiddenAppDefinitions()
    val onBar = GoodPrefs.sideTabs
    val barFull = onBar.size >= GoodPrefs.MAX_SIDE_TABS
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    LaunchedEffect(Unit) { appeared = true }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(Unit) {
            if (window != null) {
                try {
                    window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                    window.setDimAmount(0f)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.setBackgroundBlurRadius(46)
                    }
                } catch (_: Exception) {
                    // A window that refuses the blur still gets the scrim below.
                }
            }
            onDispose { }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (blurSupported) 0.34f else 0.72f)),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "GOOD PALANTIR",
                            fontSize = goodSp(10f),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "All screens",
                            fontSize = goodSp(21f),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    TextButton(onClick = { editing = !editing }) {
                        Text(
                            if (editing) "Done" else "Edit",
                            fontSize = goodSp(13f),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close all screens")
                    }
                }
                if (editing) {
                    Text(
                        "Use the arrows to reorder. Bar adds an app to the bottom bar (${onBar.size}/${GoodPrefs.MAX_SIDE_TABS}); Hide keeps it out of this grid.",
                        fontSize = goodSp(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                ) {
                    itemsIndexed(visible, key = { _, tab -> "app-${tab.id}" }) { index, tab ->
                        AllScreensCard(
                            tab = tab,
                            index = index,
                            lastIndex = visible.lastIndex,
                            appeared = appeared,
                            selected = tab.id == selectedId,
                            editing = editing,
                            hidden = false,
                            onBar = tab.id in onBar,
                            barFull = barFull,
                            onClick = { onOpen(tab) },
                            onMove = { delta -> GoodPrefs.moveApp(tab.id, delta) },
                            onBarToggle = { GoodPrefs.toggleSideTab(tab.id) },
                            onHideToggle = { GoodPrefs.toggleHiddenApp(tab.id) },
                        )
                    }
                    if (editing && hidden.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "hidden-head") {
                            Text(
                                "Hidden apps",
                                fontSize = goodSp(11f),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            )
                        }
                        itemsIndexed(hidden, key = { _, tab -> "hidden-${tab.id}" }) { index, tab ->
                            AllScreensCard(
                                tab = tab,
                                index = index,
                                lastIndex = hidden.lastIndex,
                                appeared = appeared,
                                selected = tab.id == selectedId,
                                editing = true,
                                hidden = true,
                                onBar = tab.id in onBar,
                                barFull = barFull,
                                onClick = { onOpen(tab) },
                                onMove = { delta -> GoodPrefs.moveApp(tab.id, delta) },
                                onBarToggle = { GoodPrefs.toggleSideTab(tab.id) },
                                onHideToggle = { GoodPrefs.toggleHiddenApp(tab.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllScreensCard(
    tab: GoodTabDefinition,
    index: Int,
    lastIndex: Int,
    appeared: Boolean,
    selected: Boolean,
    editing: Boolean,
    hidden: Boolean,
    onBar: Boolean,
    barFull: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
    onBarToggle: () -> Unit,
    onHideToggle: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(appeared) {
        if (!appeared) return@LaunchedEffect
        delay(min(index, 12) * 22L)
        progress.animateTo(
            1f,
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow),
        )
    }
    val shape = RoundedCornerShape(18.dp)
    val tint = when (tab.id) {
        "crime" -> GoodStyle.red
        "thielbot" -> GoodStyle.violet
        "batman" -> GoodStyle.blue
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = Modifier
            .graphicsLayer {
                val v = progress.value
                val s = 0.35f + 0.65f * v
                scaleX = s
                scaleY = s
                translationY = (1f - v) * 90.dp.toPx()
                alpha = v
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clip(shape)
            .background(
                when {
                    selected -> MaterialTheme.colorScheme.primaryContainer
                    hidden -> MaterialTheme.colorScheme.surfaceContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = !editing) { onClick() }
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = goodTabIcon(tab.id),
            contentDescription = null,
            tint = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else tint,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            tab.barTitle,
            fontSize = goodSp(10.5f),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (editing) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EditChip("‹", enabled = index > 0) { onMove(-1) }
                EditChip("›", enabled = index < lastIndex) { onMove(1) }
            }
            Spacer(Modifier.height(4.dp))
            EditChip(
                text = when {
                    onBar -> "On bar"
                    barFull -> "Full"
                    else -> "Bar"
                },
                enabled = onBar || !barFull,
                active = onBar,
            ) { onBarToggle() }
            Spacer(Modifier.height(4.dp))
            EditChip(text = if (hidden) "Show" else "Hide", active = hidden) { onHideToggle() }
        }
    }
}

@Composable
private fun EditChip(
    text: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                when {
                    !enabled -> Color.Transparent
                    active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = goodSp(9f),
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                active -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
