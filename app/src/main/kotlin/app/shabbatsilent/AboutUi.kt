package app.shabbatsilent

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
        "Guava ListenableFuture, JSpecify", "Copyright © The Guava and JSpecify authors",
        "Apache License 2.0", "apache-2.0.txt", "https://github.com/google/guava",
    ),
)

/** Version, privacy in brief, source and the licences of the libraries the app uses. */
@Composable
fun AboutScreen(version: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var licenceFile by remember { mutableStateOf<String?>(null) }
    fun open(url: String) = context.openFirst(Intent(Intent.ACTION_VIEW, url.toUri()))

    licenceFile?.let { file -> LicenceText(file) { licenceFile = null } }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("About", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Shabbat Silent ${version ?: ""}".trim(), fontWeight = FontWeight.SemiBold)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Privacy", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Shabbat Silent has no internet access. Your location and settings stay on " +
                                "your phone and are never sent anywhere. No accounts, ads or analytics.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = { open(PRIVACY_URL) }) { Text("Privacy policy") }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Times", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Times are calculated on the phone from your location. Check them against " +
                                "your community's calendar, and ask your rabbi if in doubt.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Contact", fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = {
                            context.openFirst(Intent(Intent.ACTION_SENDTO, "mailto:$CONTACT_EMAIL".toUri()))
                        }) { Text(CONTACT_EMAIL) }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Source code", fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { open(SOURCE_URL) }) { Text("View on GitHub") }
                    }

                    Text("Open-source licences", fontWeight = FontWeight.SemiBold)
                    LIBRARIES.forEach { lib ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(lib.name, style = MaterialTheme.typography.bodyMedium)
                            Text("${lib.by}. ${lib.licence}.", style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { licenceFile = lib.file }) { Text("Licence") }
                                TextButton(onClick = { open(lib.url) }) { Text("Source") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenceText(file: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember(file) {
        runCatching { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }
            .getOrDefault("Couldn't load the licence text.")
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Licence", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                )
            }
        }
    }
}
