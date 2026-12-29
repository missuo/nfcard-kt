package nz.owo.nfcard.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import nz.owo.nfcard.ui.icons.CardBrand
import nz.owo.nfcard.ui.icons.CardPictures
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults

/** Every badge has the shape of a card, so that wide logos fit. */
private val BADGE_WIDTH = 60.dp
private val BADGE_HEIGHT = 40.dp
private val BADGE_SHAPE = RoundedCornerShape(8.dp)

/** The logo or short name of the card, or a general icon for unknown cards. */
@Composable
fun CardBadge(cardName: String) {
    val brand = CardBrand.fromName(cardName)
    if (brand == null) {
        val picture = remember(cardName) { CardPictures.find(cardName) }
        if (picture != null) LogoBadge(picture.resource, Color.White, picture.isWholeCard) else IconBadge(Icons.Rounded.Contactless)
        return
    }
    if (brand.logo != null) {
        LogoBadge(brand.logo, brand.logoBackground, brand.logoFills)
        return
    }

    val lines = brand.label.split('\n')
    val fontSize = minOf((BADGE_WIDTH - 10.dp) / lines.maxOf(::widthInEm), if (lines.size > 1) 13.dp else 17.dp)
    // The badge has a fixed size, so its text must not grow with the font size of the system
    val textSize = with(LocalDensity.current) { fontSize.toSp() }

    Box(
        modifier = Modifier
            .size(BADGE_WIDTH, BADGE_HEIGHT)
            .clip(BADGE_SHAPE)
            .background(brand.background)
            // The name is next to the badge
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = brand.label,
            color = brand.foreground,
            textAlign = TextAlign.Center,
            softWrap = false,
            style = TextStyle(
                fontSize = textSize,
                lineHeight = textSize * 1.15f,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

/** [fills] is true for a picture of the whole card, and false for a logo that needs some space around it. */
@Composable
private fun LogoBadge(@DrawableRes logo: Int, background: Color, fills: Boolean) {
    Image(
        painter = painterResource(logo),
        contentDescription = null,
        modifier = Modifier
            .size(BADGE_WIDTH, BADGE_HEIGHT)
            .clip(BADGE_SHAPE)
            .background(background)
            .border(1.dp, NFCardThemeDefaults.extendedColors.cardBorder, BADGE_SHAPE)
            .then(if (fills) Modifier else Modifier.padding(horizontal = 5.dp, vertical = 4.dp)),
        contentScale = if (fills) ContentScale.Crop else ContentScale.Fit,
    )
}

/** An icon in the same shape as the card badges. */
@Composable
fun IconBadge(
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.primary,
) {
    Box(
        modifier = Modifier
            .size(BADGE_WIDTH, BADGE_HEIGHT)
            .clip(BADGE_SHAPE)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
    }
}

/** Rough width of a line of bold text, relative to the font size. */
private fun widthInEm(line: String): Float = line.sumOf { char ->
    when {
        char.code > 0x2E80 -> 1.0
        char in "ijlt" -> 0.32
        char in "mwMW" -> 0.92
        char.isUpperCase() -> 0.70
        else -> 0.58
    }
}.toFloat()
