package nz.owo.nfcard.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nz.owo.nfcard.R
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val ext = NFCardThemeDefaults.extendedColors
    val versionName = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    } catch (e: Exception) {
        "1.0.0"
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            // App name & version
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "v$versionName",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.about_description),
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 22.sp,
            )

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = ext.splitter)
            Spacer(modifier = Modifier.height(16.dp))

            // Credits
            SectionTitle(stringResource(R.string.about_credits_title))
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.about_credits_body),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp,
            )
            LinkButtonWithIcon(
                icon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = "sinpolib/nfcard",
                url = "https://github.com/sinpolib/nfcard",
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Author
            SectionTitle(stringResource(R.string.about_author_title))
            Spacer(modifier = Modifier.height(8.dp))
            LinkButtonWithIcon(
                icon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = "Vincent Yang",
                url = "https://github.com/missuo",
            )
            LinkButtonWithIcon(
                icon = { Text("𝕏", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                text = "@m1ssuo",
                url = "https://x.com/m1ssuo",
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Source code
            SectionTitle(stringResource(R.string.about_source_title))
            Spacer(modifier = Modifier.height(8.dp))
            LinkButtonWithIcon(
                icon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = "missuo/nfcard-kt",
                url = "https://github.com/missuo/nfcard-kt",
            )

            Spacer(modifier = Modifier.height(16.dp))

            // License
            SectionTitle(stringResource(R.string.about_license_title))
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.about_license_body),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun LinkButtonWithIcon(
    icon: @Composable () -> Unit,
    text: String,
    url: String,
) {
    val context = LocalContext.current
    TextButton(
        onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = text, fontSize = 14.sp)
        }
    }
}
