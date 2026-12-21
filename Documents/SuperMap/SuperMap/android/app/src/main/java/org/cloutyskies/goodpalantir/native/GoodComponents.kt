package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import org.cloutyskies.goodpalantir.R


/**
 * Fades and lifts one block into place, a beat later for each index. Used on
 * the first cards of a page so a screen arrives instead of just appearing.
 */
@Composable
fun GoodStagger(index: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val wait = index.coerceIn(0, 8) * 45L
        if (wait > 0) delay(wait)
        progress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 18.dp.toPx()
        },
    ) {
        content()
    }
}

@Composable
fun GoodScreen(
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // The insets come from the phone itself: the status bar, the
                // notch/cutout on tall or centre-hole screens, the gesture bar
                // and the keyboard. Every screen gets the same bounds.
                .safeDrawingPadding(),
        ) {
            topBar()
            content()
            bottomBar()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)

/** Underline tabs, matching GoodSegmentedBar on the iPhone. */
@Composable
fun GoodSegmentedBar(
    items: List<String>,
    selection: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items.forEachIndexed { index, title ->
                val on = selection == index
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Min)
                        .clickable { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title,
                        fontSize = goodSp(14f),
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) GoodStyle.blue else GoodStyle.dim,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (on) GoodStyle.blue else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), thickness = 1.dp)
    }
}

@Composable
fun GoodTopBar(
    title: String,
    subtitle: String = "",
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    fontSize = goodSp(19f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = goodSp(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = { Row(verticalAlignment = Alignment.CenterVertically, content = leading) },
        actions = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) },
        // GoodScreen already keeps the top bar inside the safe area, so the bar
        // does not add the status-bar inset a second time.
        windowInsets = WindowInsets(0, 0, 0, 0),
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
fun GoodMark(size: Dp = 32.dp) {
    val context = LocalContext.current
    // The launcher icon is an adaptive icon (XML); painterResource can only
    // decode vector or raster drawables, so the icon is drawn into a bitmap
    // once here. This is the screen every launch and first-run setup opens on.
    val mark = remember {
        try {
            ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)?.toBitmap(192, 192)
        } catch (_: Exception) {
            null
        }
    }
    if (mark != null) {
        Image(
            bitmap = mark.asImageBitmap(),
            contentDescription = "Good Palantir",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size),
        )
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text("◉", fontSize = goodSp(20f), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun GoodBarButton(
    symbol: String,
    label: String,
    badge: Int = 0,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(44.dp)) {
        if (badge > 0) {
            BadgedBox(badge = { Badge { Text(if (badge > 9) "9+" else badge.toString()) } }) {
                Text(symbol, fontSize = goodSp(19f), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            }
        } else {
            Text(
                symbol,
                fontSize = goodSp(19f),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun GoodCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun GoodSectionTitle(title: String, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontSize = goodSp(16f),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (!trailing.isNullOrBlank()) {
            if (onTrailing != null) {
                TextButton(onClick = onTrailing) {
                    Text(trailing, fontSize = goodSp(13f))
                }
            } else {
                Text(trailing, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun GoodPill(text: String, color: Color = MaterialTheme.colorScheme.tertiary) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = goodSp(12f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun GoodPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
    ) {
        Text(text, fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun GoodSecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Text(text, fontSize = goodSp(14f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun GoodDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
}

@Composable
fun GoodEmptyLine(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = goodSp(14f),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}

@Composable
fun GoodLoadingBar(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LinearProgressIndicator(
            modifier = Modifier.width(56.dp).height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = goodSp(13f), fontWeight = FontWeight.Medium)
    }
}

@Composable
fun GoodSearchField(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        placeholder = { Text(placeholder, fontSize = goodSp(15f)) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty() && onClear != null) {
            { IconButton(onClick = onClear) { Icon(Icons.Rounded.Clear, contentDescription = "Clear") } }
        } else null,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = goodSp(15f)),
    )
}

@Composable
fun GoodTabBar(selectedId: String, onSelect: (GoodTabDefinition) -> Unit) {
    val tabs = GoodPrefs.tabDefinitions()
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        // GoodScreen already keeps the bottom bar above the gesture bar.
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        tabs.forEach { tab ->
            val on = tab.id == selectedId
            NavigationBarItem(
                selected = on,
                onClick = { onSelect(tab) },
                icon = { Text(tab.symbol, fontSize = goodSp(19f), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) },
                label = {
                    Text(
                        tab.barTitle,
                        fontSize = goodSp(10f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                alwaysShowLabel = true,
            )
        }
    }
}

/**
 * Links leave the app through Chrome Custom Tabs, keeping the Good Palantir
 * task one swipe away; a device without a Custom Tabs browser falls back to a
 * plain VIEW intent.
 */
fun openExternal(context: Context, url: String?, title: String = "") {
    val target = url?.trim().orEmpty()
    if (target.isEmpty()) return
    if (target.startsWith("http://") || target.startsWith("https://")) {
        // Every link stays inside Good Palantir: the in-app browser blocks
        // third-party cookies, asks consent banners to reject and drops ads.
        if (NativeScreenHost.openBrowser(target, title)) return
        try {
            val customTab = androidx.browser.customtabs.CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTab.launchUrl(context, Uri.parse(target))
            return
        } catch (_: Exception) {
            // Fall through to the plain browser intent.
        }
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        // No browser in this profile: leave the page as it is.
    }
}
