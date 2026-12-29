package nz.owo.nfcard.ui

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.transit.CardInfoRegistry
import nz.owo.nfcard.R
import nz.owo.nfcard.ui.components.GroupedCard
import nz.owo.nfcard.ui.components.SectionCard
import nz.owo.nfcard.ui.icons.AppIcons
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val ext = NFCardThemeDefaults.extendedColors
    val versionName = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    } catch (_: Exception) {
        "1.0.0"
    }

    val openUrl: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: Exception) {
            // No browser installed
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // App identity header card
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    color = Color(0xFFFFC83D),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        // Launcher icons show the middle 72 of 108 units, so draw it 1.5 times as large
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.requiredSize(84.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.about_version_format, versionName),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = ext.divider)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Supported cards & documents
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupSectionLabel(stringResource(R.string.about_section_supported))
            GroupedCard {
                ExpandableSupportRow(
                    icon = Icons.Rounded.DirectionsTransit,
                    title = stringResource(R.string.about_supported_china_title),
                    summary = stringResource(R.string.about_supported_china_summary),
                    detail = stringResource(R.string.about_supported_china_detail),
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                ExpandableSupportRow(
                    icon = Icons.Rounded.Public,
                    title = stringResource(R.string.about_supported_intl_title),
                    summary = stringResource(R.string.about_supported_intl_summary),
                    detail = stringResource(R.string.about_supported_intl_detail) + "\n\n" + supportedCards(),
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                StaticInfoRow(
                    icon = Icons.Rounded.CreditCard,
                    title = stringResource(R.string.about_supported_bank_title),
                    subtitle = stringResource(R.string.about_supported_bank_summary),
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                StaticInfoRow(
                    icon = AppIcons.PassportFilled,
                    title = stringResource(R.string.about_supported_passport_title),
                    subtitle = stringResource(R.string.about_supported_passport_summary),
                )
            }
        }

        CardKeysSection()

        // Privacy & local storage
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupSectionLabel(stringResource(R.string.about_section_privacy))
            GroupedCard {
                StaticInfoRow(
                    icon = Icons.Rounded.CloudOff,
                    title = stringResource(R.string.about_privacy_offline_title),
                    subtitle = stringResource(R.string.about_privacy_offline_body),
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                StaticInfoRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.about_privacy_encrypted_title),
                    subtitle = stringResource(R.string.about_privacy_encrypted_body),
                )
            }
        }

        // Project & Author links
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupSectionLabel(stringResource(R.string.about_section_project))
            GroupedCard {
                LinkRow(
                    icon = AppIcons.GitHub,
                    title = stringResource(R.string.about_source_title),
                    subtitle = "missuo/nfcard-kt",
                    onClick = { openUrl("https://github.com/missuo/nfcard-kt") },
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                LinkRow(
                    icon = Icons.Rounded.Person,
                    title = stringResource(R.string.about_author_title),
                    subtitle = "Vincent Yang",
                    onClick = { openUrl("https://github.com/missuo") },
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                LinkRow(
                    icon = AppIcons.XBrand,
                    title = "X",
                    subtitle = "@missuo",
                    onClick = { openUrl("https://x.com/missuo") },
                )
            }
        }

        // Credits & Open Source License
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupSectionLabel(stringResource(R.string.about_section_credits))
            GroupedCard {
                LinkRow(
                    icon = Icons.Rounded.HistoryEdu,
                    title = stringResource(R.string.about_original_title),
                    subtitle = stringResource(R.string.about_original_subtitle),
                    onClick = { openUrl("https://github.com/sinpolib/nfcard") },
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                StaticInfoRow(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.about_open_source_title),
                    subtitle = stringResource(R.string.about_open_source_body),
                )
                HorizontalDivider(
                    color = ext.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                LinkRow(
                    icon = Icons.Rounded.Balance,
                    title = stringResource(R.string.about_license_title),
                    subtitle = stringResource(R.string.about_license_subtitle),
                    onClick = { openUrl("https://github.com/missuo/nfcard-kt/blob/main/LICENSE") },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

/** The cards of each region, in the language of the app. */
@Composable
private fun supportedCards(): String {
    val needsKey = stringResource(R.string.about_supported_needs_key)
    val configuration = LocalConfiguration.current
    return remember(configuration, needsKey) {
        Localizer.loadDefaultLocale()
        CardInfoRegistry.allCardsByRegion.joinToString("\n\n") { (region, cards) ->
            region.translatedName + "\n" + cards.distinctBy { it.name }
                .joinToString(", ") { if (it.keysRequired) "${it.name} ($needsKey)" else it.name }
        }
    }
}

@Composable
internal fun GroupSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ExpandableSupportRow(
    icon: ImageVector,
    title: String,
    summary: String,
    detail: String,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 40.dp, top = 10.dp),
            )
        }
    }
}

@Composable
private fun StaticInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp),
        )
    }
}
