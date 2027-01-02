package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The names of licenses and of who wrote something are the same in every language. */
internal enum class License(val title: String, val file: String) {
    APACHE("Apache License 2.0", "licenses/apache_2.0.txt"),
    PLAY_SERVICES("Android Software Development Kit License", "licenses/play_services.txt"),
    ML_KIT("ML Kit Terms of Service", "licenses/ml_kit.txt"),
    CHECKER("MIT License", "licenses/checker_mit.txt"),
    OPEN_FONT("SIL Open Font License 1.1", "licenses/ibm_plex_sans.txt"),
}

/** Something in the app that others made. [groups] are the Maven groups it covers. A test checks that none is missing. */
internal class ThirdParty(val name: String, val by: String, val license: License, val groups: List<String> = emptyList())

internal val THIRD_PARTIES = listOf(
    ThirdParty("AndroidX and Jetpack Compose", "The Android Open Source Project", License.APACHE, listOf("androidx")),
    ThirdParty("Kotlin, kotlinx.coroutines and kotlinx.serialization", "JetBrains s.r.o. and contributors", License.APACHE, listOf("org.jetbrains")),
    ThirdParty("Guava", "The Guava Authors", License.APACHE, listOf("com.google.guava")),
    ThirdParty("Hilt and Dagger", "The Dagger Authors", License.APACHE, listOf("com.google.dagger")),
    ThirdParty("AutoService annotations", "Google LLC", License.APACHE, listOf("com.google.auto.service")),
    ThirdParty("Inject", "The JSR-330 Expert Group and the Eclipse Foundation", License.APACHE, listOf("javax.inject", "jakarta.inject")),
    ThirdParty("JSR-305 annotations", "The FindBugs project", License.APACHE, listOf("com.google.code.findbugs")),
    ThirdParty("Error Prone annotations", "The Error Prone Authors", License.APACHE, listOf("com.google.errorprone")),
    ThirdParty("J2ObjC annotations", "The J2ObjC Authors", License.APACHE, listOf("com.google.j2objc")),
    ThirdParty("Checker Framework annotations", "The Checker Framework developers", License.CHECKER, listOf("org.checkerframework")),
    ThirdParty("JSpecify", "The JSpecify Authors", License.APACHE, listOf("org.jspecify")),
    ThirdParty("Google Play services client libraries", "Google LLC", License.PLAY_SERVICES, listOf("com.google.android.gms", "com.google.android.odml")),
    ThirdParty("ML Kit", "Google LLC", License.ML_KIT, listOf("com.google.mlkit")),
    ThirdParty("Firebase Components and Google Data Transport", "Google LLC", License.APACHE, listOf("com.google.firebase", "com.google.android.datatransport")),
    ThirdParty("Material Icons", "Google", License.APACHE),
    ThirdParty("IBM Plex Sans", "IBM Corp.", License.OPEN_FONT),
)

/** What the app does with the user's data, what it doesn't promise, and whose work it contains. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    var license by rememberSaveable { mutableStateOf<License?>(null) }
    val context = LocalContext.current
    // A license starts at its top, not where the list was scrolled to.
    key(license) {
        BuiltInScreen(license?.title ?: stringResource(R.string.about), onBack = { if (license != null) license = null else onBack() }) {
            val shown = license
            if (shown != null) LicenseText(shown)
            else {
                Panel(stringResource(R.string.app_name)) { Paragraphs(stringResource(R.string.about_version, remember { context.versionName() }), stringResource(R.string.about_app)) }
                Section(R.string.privacy, R.string.privacy_records, R.string.privacy_ai, R.string.privacy_report, R.string.privacy_nano, R.string.privacy_receipts, R.string.privacy_notifications, R.string.privacy_assistant, R.string.privacy_copies, R.string.privacy_delete)
                Section(R.string.terms, R.string.terms_as_is, R.string.terms_advice, R.string.terms_ai, R.string.terms_names)
                Panel(stringResource(R.string.licenses)) {
                    Paragraphs(stringResource(R.string.licenses_text))
                    THIRD_PARTIES.forEach { ItemRow(it.name, details = "${it.by} · ${it.license.title}", onClick = { license = it.license }) }
                }
            }
        }
    }
}

@Composable
private fun Section(@StringRes title: Int, @StringRes vararg texts: Int) {
    Panel(stringResource(title)) { Paragraphs(*texts.map { stringResource(it) }.toTypedArray()) }
}

@Composable
private fun Paragraphs(vararg texts: String) {
    Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(10.dp)) {
        texts.forEach { Text(it, color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun LicenseText(license: License) {
    val assets = LocalContext.current.assets
    val text by produceState("", license) { value = withContext(Dispatchers.IO) { assets.open(license.file).bufferedReader().use { it.readText() } } }
    SelectionContainer { Text(text, color = palette.mutedInk, style = MaterialTheme.typography.bodySmall) }
}

internal fun Context.versionName(): String = try {
    packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
} catch (_: PackageManager.NameNotFoundException) {
    ""
}
