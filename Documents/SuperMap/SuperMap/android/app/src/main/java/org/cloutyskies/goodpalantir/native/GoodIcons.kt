package org.cloutyskies.goodpalantir.native

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The bottom bar and All screens icons.
 *
 * Material core covers Home, Tools, Settings, PPN, Profile and Alerts; the
 * rest are drawn here so every tab has a real icon instead of a text glyph.
 */
object GoodIcons {
    private fun outline(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    private fun solid(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathBuilder = block,
            )
        }.build()

    val Maps: ImageVector by lazy {
        outline("GoodMaps") {
            moveTo(3.5f, 6.6f); lineTo(9f, 4.6f); lineTo(15f, 6.6f); lineTo(20.5f, 4.6f)
            lineTo(20.5f, 17.4f); lineTo(15f, 19.4f); lineTo(9f, 17.4f); lineTo(3.5f, 19.4f); close()
            moveTo(9f, 4.6f); lineTo(9f, 17.4f)
            moveTo(15f, 6.6f); lineTo(15f, 19.4f)
        }
    }

    val News: ImageVector by lazy {
        outline("GoodNews") {
            moveTo(4.5f, 5f); lineTo(19.5f, 5f); lineTo(19.5f, 19f); lineTo(4.5f, 19f); close()
            moveTo(8f, 9f); lineTo(16f, 9f)
            moveTo(8f, 12.5f); lineTo(16f, 12.5f)
            moveTo(8f, 16f); lineTo(12.6f, 16f)
        }
    }

    val Crime: ImageVector by lazy {
        outline("GoodCrime") {
            moveTo(12f, 3.2f); lineTo(19f, 5.9f); lineTo(19f, 11.4f)
            curveTo(19f, 15.6f, 16.2f, 18.9f, 12f, 20.8f)
            curveTo(7.8f, 18.9f, 5f, 15.6f, 5f, 11.4f)
            lineTo(5f, 5.9f); close()
            moveTo(12f, 8.2f); lineTo(12f, 12.6f)
            moveTo(12f, 15.8f); lineTo(12f, 15.9f)
        }
    }

    val Batman: ImageVector by lazy {
        solid("GoodBatman") {
            moveTo(12f, 4.6f); lineTo(13.5f, 9.1f); lineTo(20f, 6.8f); lineTo(16.6f, 12f)
            lineTo(20f, 17.2f); lineTo(13.4f, 14.9f); lineTo(12f, 19.6f); lineTo(10.6f, 14.9f)
            lineTo(4f, 17.2f); lineTo(7.4f, 12f); lineTo(4f, 6.8f); lineTo(10.5f, 9.1f); close()
        }
    }

    val ThielBot: ImageVector by lazy {
        solid("GoodThielBot") {
            moveTo(12f, 3f); lineTo(14.3f, 9.7f); lineTo(21f, 12f); lineTo(14.3f, 14.3f)
            lineTo(12f, 21f); lineTo(9.7f, 14.3f); lineTo(3f, 12f); lineTo(9.7f, 9.7f); close()
        }
    }

    val XPosts: ImageVector by lazy {
        outline("GoodXPosts") {
            moveTo(5.4f, 4.6f); lineTo(18.6f, 19.4f)
            moveTo(18.6f, 4.6f); lineTo(5.4f, 19.4f)
        }
    }

    val AllScreens: ImageVector by lazy {
        outline("GoodAllScreens") {
            moveTo(4f, 4f); lineTo(10.4f, 4f); lineTo(10.4f, 10.4f); lineTo(4f, 10.4f); close()
            moveTo(13.6f, 4f); lineTo(20f, 4f); lineTo(20f, 10.4f); lineTo(13.6f, 10.4f); close()
            moveTo(4f, 13.6f); lineTo(10.4f, 13.6f); lineTo(10.4f, 20f); lineTo(4f, 20f); close()
            moveTo(13.6f, 13.6f); lineTo(20f, 13.6f); lineTo(20f, 20f); lineTo(13.6f, 20f); close()
        }
    }
}

/** The real icon for a tab id, used by the bottom bar and the All screens grid. */
fun goodTabIcon(id: String): ImageVector = when (id) {
    "home" -> Icons.Rounded.Home
    "maps" -> GoodIcons.Maps
    "news" -> GoodIcons.News
    "crime" -> GoodIcons.Crime
    "batman" -> GoodIcons.Batman
    "thielbot" -> GoodIcons.ThielBot
    "ppn" -> Icons.Rounded.Person
    "tools" -> Icons.Rounded.Build
    "settings" -> Icons.Rounded.Settings
    "alerts" -> Icons.Rounded.Notifications
    "profile" -> Icons.Rounded.AccountCircle
    "xposts" -> GoodIcons.XPosts
    else -> GoodIcons.AllScreens
}
