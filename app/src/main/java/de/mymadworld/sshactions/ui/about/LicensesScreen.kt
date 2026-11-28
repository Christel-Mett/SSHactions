package de.mymadworld.sshactions.ui.about

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.compose.ui.res.stringResource

/** Eine Lizenz: Name, Link und ggf. der vollständige Text. */
private data class LicenseInfo(val name: String, val url: String?, val content: String?)

/** Eine verwendete Bibliothek mit ihren Lizenzen. */
private data class LibraryInfo(
    val id: String,
    val name: String,
    val version: String,
    val licenses: List<LicenseInfo>
)

/**
 * Seite „Open-Source-Lizenzen“, erreichbar über die Seite „Über“.
 * Die Liste erzeugt das Gradle-Plugin AboutLibraries beim Bauen (res/raw/aboutlibraries.json).
 */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    // Datei im Hintergrund lesen (rund 70 KB), null = noch nicht geladen
    val libraries by produceState<List<LibraryInfo>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { loadLibraries(context) }
    }

    // Immer nur eine Karte offen, wie bei den Gruppen
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            AppHeader(
                subtitle = stringResource(R.string.licenses_title),
                arrowLeft = true,
                onArrowClick = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.licenses_intro),
                    color = AppTheme.colors.textDark,
                    fontSize = 18.sp,
                    lineHeight = 25.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            items(libraries.orEmpty(), key = { it.id }) { library ->
                LibraryCard(
                    library = library,
                    expanded = library.id == expandedId,
                    onClick = {
                        expandedId = if (expandedId == library.id) null else library.id
                    }
                )
            }
        }
    }
}

/** Karte einer Bibliothek: Name, Version und Lizenz; aufgeklappt zusätzlich der Lizenztext. */
@Composable
private fun LibraryCard(
    library: LibraryInfo,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val clickLabel = stringResource(if (expanded) R.string.cd_collapse else R.string.cd_expand)
    AboutCard(modifier = Modifier.clickable(onClickLabel = clickLabel, onClick = onClick)) {
        Text(
            text = library.name,
            color = AppTheme.colors.textDark,
            fontSize = 20.sp
        )
        val details = listOf(
            if (library.version.isNotEmpty()) stringResource(R.string.version, library.version) else "",
            library.licenses.joinToString(", ") { it.name }
        ).filter { it.isNotEmpty() }.joinToString(" · ")
        if (details.isNotEmpty()) {
            Text(text = details, color = AppTheme.colors.textMuted, fontSize = 16.sp)
        }

        if (expanded) {
            library.licenses.forEach { license ->
                Spacer(modifier = Modifier.height(10.dp))
                // Bei mehreren Lizenzen (z. B. JSch) jeweils den Namen darüber
                if (library.licenses.size > 1) {
                    Text(
                        text = license.name,
                        color = AppTheme.colors.textDark,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                when {
                    license.content != null -> Text(
                        text = license.content,
                        color = AppTheme.colors.textDark,
                        fontSize = 14.sp,
                        lineHeight = 19.sp
                    )
                    license.url != null -> LinkText(stringResource(R.string.licenses_link), license.url)
                    else -> Text(
                        text = stringResource(R.string.licenses_no_text),
                        color = AppTheme.colors.textMuted,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/** Liest die von AboutLibraries erzeugte Datei und sortiert die Bibliotheken nach Namen. */
private fun loadLibraries(context: Context): List<LibraryInfo> = runCatching {
    val text = context.resources.openRawResource(R.raw.aboutlibraries)
        .bufferedReader().use { it.readText() }
    val root = JSONObject(text)
    val licenseTable = root.optJSONObject("licenses") ?: JSONObject()
    val libraries = root.getJSONArray("libraries")

    (0 until libraries.length()).map { i ->
        val lib = libraries.getJSONObject(i)
        val id = lib.getString("uniqueId")
        val keys = lib.optJSONArray("licenses")
        val licenses = (0 until (keys?.length() ?: 0)).map { k ->
            val key = keys!!.getString(k)
            val entry = licenseTable.optJSONObject(key)
            LicenseInfo(
                name = entry?.optString("name").orEmpty().ifBlank { key },
                url = entry?.optString("url")?.takeIf { it.isNotBlank() },
                content = entry?.optString("content")?.trim()?.takeIf { it.isNotEmpty() }
            )
        }
        LibraryInfo(
            id = id,
            name = lib.optString("name").ifBlank { id },
            version = lib.optString("artifactVersion"),
            licenses = licenses
        )
    }.sortedBy { it.name.lowercase() }
}.getOrDefault(emptyList())
