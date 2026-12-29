package nz.owo.nfcard.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object AppIcons {

    /** Outlined passport booklet with emblem and title bar (24dp, matches Material Outlined). */
    val PassportOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "PassportOutlined",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Booklet outline
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 2.75f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 4.75f)
                verticalLineTo(19.25f)
                arcTo(2f, 2f, 0f, false, true, 18f, 21.25f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 19.25f)
                verticalLineTo(4.75f)
                arcTo(2f, 2f, 0f, false, true, 6f, 2.75f)
                close()
            }
            // Globe circle
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
            ) {
                moveTo(15.2f, 10.2f)
                arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 10.2f)
                arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 10.2f)
                close()
            }
            // Equator & meridian
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(9f, 10.2f)
                horizontalLineTo(15f)
                moveTo(12f, 7.1f)
                verticalLineTo(13.3f)
            }
            // Bottom title bar
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(9f, 16.8f)
                horizontalLineTo(15f)
            }
        }.build()
    }

    /** Filled passport booklet with punched-out globe and bar (24dp, matches Material Rounded). */
    val PassportFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "PassportFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                // Outer booklet
                moveTo(6f, 2f)
                horizontalLineTo(18f)
                arcTo(2.2f, 2.2f, 0f, false, true, 20.2f, 4.2f)
                verticalLineTo(19.8f)
                arcTo(2.2f, 2.2f, 0f, false, true, 18f, 22f)
                horizontalLineTo(6f)
                arcTo(2.2f, 2.2f, 0f, false, true, 3.8f, 19.8f)
                verticalLineTo(4.2f)
                arcTo(2.2f, 2.2f, 0f, false, true, 6f, 2f)
                close()

                // Cutout globe ring (outer radius 3.6)
                moveTo(15.6f, 10.2f)
                arcTo(3.6f, 3.6f, 0f, true, false, 8.4f, 10.2f)
                arcTo(3.6f, 3.6f, 0f, true, false, 15.6f, 10.2f)
                close()

                // Inner dot to form a crisp globe ring (radius 2.0)
                moveTo(14f, 10.2f)
                arcTo(2f, 2f, 0f, true, true, 10f, 10.2f)
                arcTo(2f, 2f, 0f, true, true, 14f, 10.2f)
                close()

                // Cutout title bar at bottom
                moveTo(9f, 16.3f)
                horizontalLineTo(15f)
                arcTo(0.85f, 0.85f, 0f, false, true, 15f, 18f)
                horizontalLineTo(9f)
                arcTo(0.85f, 0.85f, 0f, false, true, 9f, 16.3f)
                close()
            }
        }.build()
    }

    /** Universal ICAO Doc 9303 electronic passport biometric chip symbol. */
    val EPassportChip: ImageVector by lazy {
        ImageVector.Builder(
            name = "EPassportChip",
            defaultWidth = 36.dp,
            defaultHeight = 24.dp,
            viewportWidth = 36f,
            viewportHeight = 24f,
        ).apply {
            // Outer rounded rectangle
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 4f)
                horizontalLineTo(31f)
                arcTo(2f, 2f, 0f, false, true, 33f, 6f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 31f, 20f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 18f)
                verticalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 5f, 4f)
                close()
            }
            // Left and right horizontal bars
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
            ) {
                moveTo(3f, 12f)
                horizontalLineTo(12.2f)
                moveTo(23.8f, 12f)
                horizontalLineTo(33f)
            }
            // Central biometric circle
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
            ) {
                moveTo(21.8f, 12f)
                arcTo(3.8f, 3.8f, 0f, true, true, 14.2f, 12f)
                arcTo(3.8f, 3.8f, 0f, true, true, 21.8f, 12f)
                close()
            }
        }.build()
    }

    /** GitHub Invertocat mark (24dp). */
    val GitHub: ImageVector by lazy {
        ImageVector.Builder(
            name = "GitHub",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(12f, 2f)
                curveTo(6.477f, 2f, 2f, 6.484f, 2f, 12.017f)
                curveTo(2f, 16.442f, 4.865f, 20.197f, 8.839f, 21.522f)
                curveTo(9.339f, 21.612f, 9.521f, 21.305f, 9.521f, 21.04f)
                curveTo(9.521f, 20.803f, 9.512f, 20.015f, 9.508f, 19.179f)
                curveTo(6.726f, 19.785f, 6.139f, 17.997f, 6.139f, 17.997f)
                curveTo(5.684f, 16.839f, 5.029f, 16.532f, 5.029f, 16.532f)
                curveTo(4.121f, 15.91f, 5.098f, 15.923f, 5.098f, 15.923f)
                curveTo(6.101f, 15.993f, 6.629f, 16.955f, 6.629f, 16.955f)
                curveTo(7.521f, 18.487f, 8.97f, 18.045f, 9.541f, 17.788f)
                curveTo(9.631f, 17.141f, 9.889f, 16.7f, 10.175f, 16.449f)
                curveTo(7.954f, 16.197f, 5.62f, 15.337f, 5.62f, 11.495f)
                curveTo(5.62f, 10.401f, 6.01f, 9.506f, 6.649f, 8.805f)
                curveTo(6.546f, 8.552f, 6.203f, 7.532f, 6.747f, 6.154f)
                curveTo(6.747f, 6.154f, 7.586f, 5.885f, 9.497f, 7.181f)
                curveTo(10.295f, 6.959f, 11.15f, 6.848f, 12f, 6.844f)
                curveTo(12.85f, 6.848f, 13.705f, 6.959f, 14.505f, 7.181f)
                curveTo(16.414f, 5.885f, 17.252f, 6.154f, 17.252f, 6.154f)
                curveTo(17.798f, 7.532f, 17.454f, 8.552f, 17.352f, 8.805f)
                curveTo(17.992f, 9.506f, 18.38f, 10.401f, 18.38f, 11.495f)
                curveTo(18.38f, 15.347f, 16.042f, 16.193f, 13.816f, 16.441f)
                curveTo(14.175f, 16.751f, 14.494f, 17.362f, 14.494f, 18.298f)
                curveTo(14.494f, 19.639f, 14.482f, 20.72f, 14.482f, 21.04f)
                curveTo(14.482f, 21.307f, 14.662f, 21.617f, 15.17f, 21.52f)
                curveTo(19.141f, 20.193f, 22f, 16.44f, 22f, 12.017f)
                curveTo(22f, 6.484f, 17.523f, 2f, 12f, 2f)
                close()
            }
        }.build()
    }

    /** Clean X social mark (24dp). */
    val XBrand: ImageVector by lazy {
        ImageVector.Builder(
            name = "XBrand",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18.244f, 2.25f)
                horizontalLineTo(21.552f)
                lineTo(14.325f, 10.51f)
                lineTo(22.827f, 21.75f)
                horizontalLineTo(16.17f)
                lineTo(10.956f, 14.933f)
                lineTo(4.99f, 21.75f)
                horizontalLineTo(1.68f)
                lineTo(9.41f, 12.915f)
                lineTo(1.254f, 2.25f)
                horizontalLineTo(8.08f)
                lineTo(12.793f, 8.481f)
                lineTo(18.244f, 2.25f)
                close()
                moveTo(17.083f, 19.77f)
                horizontalLineTo(18.916f)
                lineTo(7.084f, 4.126f)
                horizontalLineTo(5.117f)
                lineTo(17.083f, 19.77f)
                close()
            }
        }.build()
    }
}

/**
 * Picks a domain-accurate icon for a scanned NFC card based on its localized or canonical name.
 */
fun cardCategoryIcon(cardName: String): ImageVector {
    val lower = cardName.lowercase()
    return when {
        "quickpass" in lower || "debit" in lower || "credit" in lower ||
            "闪付" in lower || "閃付" in lower || "借记" in lower ||
            "储蓄" in lower || "儲蓄" in lower || "信用" in lower ||
            "贷记" in lower || "貸記" in lower || "hyundai" in lower || "现代" in lower || "現代" in lower ->
            Icons.Rounded.CreditCard

        "edy" in lower || "nanaco" in lower || "waon" in lower ||
            "k-cash" in lower || "flashpay" in lower || "cepas" in lower ->
            Icons.Rounded.AccountBalanceWallet

        else -> Icons.Rounded.DirectionsTransit
    }
}
