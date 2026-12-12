package app.shabbatsilent

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

const val SOURCE_URL = "https://github.com/alexschajer-cpu/shabbat-silent"
const val CONTACT_EMAIL = "alex@jigsawglobal.tech"
const val PRIVACY_URL = "$SOURCE_URL/blob/main/docs/privacy.md"

private class Library(val name: String, val by: String, val licence: String, val file: String, val url: String)

private val LIBRARIES = listOf(
    Library(
        "KosherJava Zmanim", "Copyright © Eliyahu Hershfeld",
        "GNU Lesser General Public License 2.1", "lgpl-2.1.txt", "https://github.com/KosherJava/zmanim",
    ),
    Library(
        "Android Jetpack (AndroidX, Compose, WorkManager)", "Copyright © The Android Open Source Project",
        "Apache License 2.0", "apache-2.0.txt", "https://developer.android.com/jetpack",
    ),
    Library(
        "Kotlin and kotlinx.coroutines", "Copyright © JetBrains s.r.o. and Kotlin contributors",
        "Apache License 2.0", "apache-2.0.txt", "https://kotlinlang.org",
    ),
    Library(
        "Source Serif 4 (font)", "Copyright © 2014 The Source Serif 4 Project Authors",
        "SIL Open Font License 1.1", "ofl-1.1.txt", "https://github.com/adobe-fonts/source-serif",
    ),
    Library(
        "Material icons", "Copyright © Google LLC",
        "Apache License 2.0", "apache-2.0.txt", "https://github.com/google/material-design-icons",
    ),
    Library(
        "Guava ListenableFuture, JSpecify", "Copyright © The Guava and JSpecify authors",
        "Apache License 2.0", "apache-2.0.txt", "https://github.com/google/guava",
    ),
)

/** Version, privacy in brief, contact, source and the licences of what the app uses. */
@Composable
fun AboutScreen(version: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val brand = LocalBrand.current
    var licenceFile by remember { mutableStateOf<String?>(null) }
    fun open(url: String) = context.openFirst(Intent(Intent.ACTION_VIEW, url.toUri()))

    Page("About", onDismiss) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(heroBrush())
                .border(1.dp, brand.heroBorder, RoundedCornerShape(24.dp)),
        ) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(ShabbatMode.MODE_ICON), contentDescription = null,
                    tint = brand.gold, modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.size(14.dp))
                Column {
                    Text("Shabbat Silent", style = MaterialTheme.typography.headlineSmall, color = brand.onHero)
                    if (version != null) {
                        Text("Version $version", style = MaterialTheme.typography.bodyMedium, color = brand.onHero.copy(alpha = 0.8f))
                    }
                }
            }
        }

        InfoCard(R.drawable.ic_shield, "Privacy",
            "Shabbat Silent has no internet access. Your location and settings stay on your phone and " +
                "are never sent anywhere. No accounts, ads or analytics.",
        ) { TextButton(onClick = { open(PRIVACY_URL) }) { Text("Privacy policy") } }
        InfoCard(R.drawable.ic_mode_candles, "Times",
            "Times are calculated on the phone from your location. Check them against your community's " +
                "calendar, and ask your rabbi if in doubt.",
        )
        InfoCard(R.drawable.ic_bell, "Contact", "Questions, problems or ideas are welcome.") {
            TextButton(onClick = {
                context.openFirst(Intent(Intent.ACTION_SENDTO, "mailto:$CONTACT_EMAIL".toUri()))
            }) { Text(CONTACT_EMAIL) }
        }
        InfoCard(R.drawable.ic_info, "Source code", "Shabbat Silent is open to inspect on GitHub.") {
            TextButton(onClick = { open(SOURCE_URL) }) { Text("View on GitHub") }
        }

        SectionLabel("Open-source licences")
        RowGroup(
            LIBRARIES.map { lib ->
                @Composable {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                        Text(lib.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${lib.by}. ${lib.licence}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            TextButton(onClick = { licenceFile = lib.file }) { Text("Licence") }
                            TextButton(onClick = { open(lib.url) }) { Text("Source") }
                        }
                    }
                }
            },
        )
    }

    licenceFile?.let { file -> LicenceText(file) { licenceFile = null } }
}

@Composable
private fun InfoCard(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    action: (@Composable () -> Unit)? = null,
) {
    AppCard {
        IconRow(icon) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) Box(Modifier.padding(start = 30.dp)) { action() }
    }
}

@Composable
private fun LicenceText(file: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember(file) {
        runCatching { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }
            .getOrDefault("Couldn't load the licence text.")
    }
    Page("Licence", onDismiss, action = "Close") {
        AppCard {
            Text(text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
    }
}
