package org.cloutyskies.goodpalantir.native

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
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

    val ChevronLeft: ImageVector by lazy {
        outline("GoodChevronLeft") {
            moveTo(14.5f, 5.5f); lineTo(8f, 12f); lineTo(14.5f, 18.5f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        outline("GoodChevronRight") {
            moveTo(9.5f, 5.5f); lineTo(16f, 12f); lineTo(9.5f, 18.5f)
        }
    }

    /** ellipsis.circle: a ring with three dots (stroke, so the Icon tint keeps both). */
    val EllipsisCircle: ImageVector by lazy {
        ImageVector.Builder(
            name = "GoodEllipsisCircle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                pathBuilder = {
                    moveTo(12f, 3.6f); curveTo(16.6f, 3.6f, 20.4f, 7.4f, 20.4f, 12f)
                    curveTo(20.4f, 16.6f, 16.6f, 20.4f, 12f, 20.4f)
                    curveTo(7.4f, 20.4f, 3.6f, 16.6f, 3.6f, 12f)
                    curveTo(3.6f, 7.4f, 7.4f, 3.6f, 12f, 3.6f); close()
                },
            )
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                pathBuilder = {
                    moveTo(7.6f, 12f); lineTo(7.7f, 12f)
                    moveTo(11.95f, 12f); lineTo(12.05f, 12f)
                    moveTo(16.3f, 12f); lineTo(16.4f, 12f)
                },
            )
        }.build()
    }

    /** folder.fill */
    val Folder: ImageVector by lazy {
        solid("GoodFolder") {
            moveTo(3.4f, 6.2f); lineTo(9.2f, 6.2f); lineTo(10.9f, 8.4f); lineTo(20.6f, 8.4f)
            lineTo(20.6f, 18.4f); lineTo(3.4f, 18.4f); close()
        }
    }

    /** doc.text: a page with lines. */
    val DocText: ImageVector by lazy {
        outline("GoodDocText") {
            moveTo(6f, 3.6f); lineTo(14f, 3.6f); lineTo(18f, 7.6f); lineTo(18f, 20.4f); lineTo(6f, 20.4f); close()
            moveTo(14f, 3.6f); lineTo(14f, 7.6f); lineTo(18f, 7.6f)
            moveTo(8.8f, 12f); lineTo(15.2f, 12f)
            moveTo(8.8f, 15.4f); lineTo(15.2f, 15.4f)
        }
    }

    /** link */
    val LinkIcon: ImageVector by lazy {
        outline("GoodLink") {
            moveTo(10.2f, 13.8f); curveTo(11.5f, 15.1f, 13.6f, 15.1f, 14.9f, 13.8f)
            lineTo(17.4f, 11.3f); curveTo(18.7f, 10f, 18.7f, 7.9f, 17.4f, 6.6f)
            curveTo(16.1f, 5.3f, 14f, 5.3f, 12.7f, 6.6f); lineTo(11.4f, 7.9f)
            moveTo(13.8f, 10.2f); curveTo(12.5f, 8.9f, 10.4f, 8.9f, 9.1f, 10.2f)
            lineTo(6.6f, 12.7f); curveTo(5.3f, 14f, 5.3f, 16.1f, 6.6f, 17.4f)
            curveTo(7.9f, 18.7f, 10f, 18.7f, 11.3f, 17.4f); lineTo(12.6f, 16.1f)
        }
    }

    /** photo */
    val Photo: ImageVector by lazy {
        outline("GoodPhoto") {
            moveTo(4f, 5.4f); lineTo(20f, 5.4f); lineTo(20f, 18.6f); lineTo(4f, 18.6f); close()
            moveTo(8.2f, 10.4f); lineTo(8.3f, 10.4f)
            moveTo(5.6f, 16.6f); lineTo(10.2f, 12.2f); lineTo(13.6f, 15.2f); lineTo(16.2f, 12.8f); lineTo(19f, 16.4f)
        }
    }

    /** tag */
    val Tag: ImageVector by lazy {
        outline("GoodTag") {
            moveTo(4.2f, 4.2f); lineTo(11f, 4.2f); lineTo(19.8f, 13f); lineTo(13f, 19.8f); lineTo(4.2f, 11f); close()
            moveTo(7.9f, 7.9f); lineTo(8f, 7.9f)
        }
    }

    /** clock */
    val ClockIcon: ImageVector by lazy {
        outline("GoodClock") {
            moveTo(12f, 3.6f); curveTo(16.6f, 3.6f, 20.4f, 7.4f, 20.4f, 12f)
            curveTo(20.4f, 16.6f, 16.6f, 20.4f, 12f, 20.4f)
            curveTo(7.4f, 20.4f, 3.6f, 16.6f, 3.6f, 12f)
            curveTo(3.6f, 7.4f, 7.4f, 3.6f, 12f, 3.6f); close()
            moveTo(12f, 7.4f); lineTo(12f, 12.2f); lineTo(15.4f, 14.2f)
        }
    }

    /** flag */
    val FlagIcon: ImageVector by lazy {
        outline("GoodFlag") {
            moveTo(6f, 20.4f); lineTo(6f, 4.4f); lineTo(17.6f, 4.4f); lineTo(15.2f, 8.6f)
            lineTo(17.6f, 12.8f); lineTo(6f, 12.8f)
        }
    }

    /** camera */
    val CameraIcon: ImageVector by lazy {
        outline("GoodCamera") {
            moveTo(4f, 8.2f); lineTo(8.2f, 8.2f); lineTo(9.4f, 6f); lineTo(14.6f, 6f); lineTo(15.8f, 8.2f)
            lineTo(20f, 8.2f); lineTo(20f, 18.6f); lineTo(4f, 18.6f); close()
            moveTo(12f, 10.6f); curveTo(13.9f, 10.6f, 15.5f, 12.2f, 15.5f, 14.1f)
            curveTo(15.5f, 16f, 13.9f, 17.6f, 12f, 17.6f)
            curveTo(10.1f, 17.6f, 8.5f, 16f, 8.5f, 14.1f)
            curveTo(8.5f, 12.2f, 10.1f, 10.6f, 12f, 10.6f); close()
        }
    }

    /** globe: the web search symbol. */
    val Globe: ImageVector by lazy {
        outline("GoodGlobe") {
            moveTo(12f, 3.4f); curveTo(16.75f, 3.4f, 20.6f, 7.25f, 20.6f, 12f)
            curveTo(20.6f, 16.75f, 16.75f, 20.6f, 12f, 20.6f)
            curveTo(7.25f, 20.6f, 3.4f, 16.75f, 3.4f, 12f)
            curveTo(3.4f, 7.25f, 7.25f, 3.4f, 12f, 3.4f); close()
            moveTo(3.8f, 12f); lineTo(20.2f, 12f)
            moveTo(12f, 3.6f); curveTo(14.6f, 6.2f, 15.9f, 9.1f, 15.9f, 12f)
            curveTo(15.9f, 14.9f, 14.6f, 17.8f, 12f, 20.4f)
            curveTo(9.4f, 17.8f, 8.1f, 14.9f, 8.1f, 12f)
            curveTo(8.1f, 9.1f, 9.4f, 6.2f, 12f, 3.6f); close()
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


/** Named icons for the iOS-style screens (SF Symbol equivalents). */
fun goodIcon(name: String): ImageVector = when (name) {
    "folder" -> GoodIcons.Folder
    "chevronLeft" -> GoodIcons.ChevronLeft
    "chevronRight" -> GoodIcons.ChevronRight
    "ellipsis" -> GoodIcons.EllipsisCircle
    "plus" -> Icons.Rounded.Add
    "plusCircle" -> Icons.Rounded.AddCircle
    "search" -> Icons.Rounded.Search
    "sparkles" -> GoodIcons.ThielBot
    "doc" -> GoodIcons.DocText
    "trash" -> Icons.Rounded.Delete
    "link" -> GoodIcons.LinkIcon
    "lock" -> Icons.Rounded.Lock
    "pencil" -> Icons.Rounded.Edit
    "close" -> Icons.Rounded.Close
    "check" -> Icons.Rounded.Check
    "person" -> Icons.Rounded.Person
    "photo" -> GoodIcons.Photo
    "email" -> Icons.Rounded.Email
    "send" -> Icons.Rounded.Send
    "bell" -> Icons.Rounded.Notifications
    "tag" -> GoodIcons.Tag
    "clock" -> GoodIcons.ClockIcon
    "flag" -> GoodIcons.FlagIcon
    "camera" -> GoodIcons.CameraIcon
    "warning" -> Icons.Rounded.Warning
    "info" -> Icons.Rounded.Info
    "share" -> Icons.Rounded.Share
    "pin" -> Icons.Rounded.Place
    "globe" -> GoodIcons.Globe
    "refresh" -> Icons.Rounded.Refresh
    "up" -> Icons.Rounded.KeyboardArrowUp
    "down" -> Icons.Rounded.KeyboardArrowDown
    "star" -> Icons.Rounded.Star
    else -> GoodIcons.AllScreens
}
