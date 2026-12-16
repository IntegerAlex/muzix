package com.muzix.app.ui.components

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Vector icons missing from `material-icons-core` (the only icon artifact the
 * build has). Built with the same `materialIcon` helpers the Material set uses,
 * so no extra dependency is needed.
 */
internal object MuzixIcons {

    /** Arrow into a tray: add to downloads. */
    val Download: ImageVector by lazy {
        materialIcon(name = "Muzix.Download") {
            materialPath {
                moveTo(12f, 3f)
                verticalLineTo(13.17f)
                lineTo(8.41f, 9.59f)
                lineTo(7f, 11f)
                lineTo(12f, 16f)
                lineTo(17f, 11f)
                lineTo(15.59f, 9.59f)
                lineTo(13f, 13.17f)
                verticalLineTo(3f)
                close()
                moveTo(5f, 18f)
                horizontalLineTo(19f)
                verticalLineTo(20f)
                horizontalLineTo(5f)
                close()
            }
        }
    }

    /** Eighth note: artwork fallback and empty states. */
    val MusicNote: ImageVector by lazy {
        materialIcon(name = "Muzix.MusicNote") {
            materialPath {
                moveTo(12f, 3f)
                verticalLineTo(13.55f)
                curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2f, -0.55f)
                curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f)
                reflectiveCurveToRelative(1.79f, 4f, 4f, 4f)
                reflectiveCurveToRelative(4f, -1.79f, 4f, -4f)
                verticalLineTo(7f)
                horizontalLineToRelative(4f)
                verticalLineTo(3f)
                horizontalLineToRelative(-6f)
                close()
            }
        }
    }
}
