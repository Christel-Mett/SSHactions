package de.mymadworld.sshactions.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R

/** Seite „Über SSH actions“, erreichbar über das Menü ⋮ auf der actions-Seite. */
@Composable
fun AboutScreen(
    onOpenLicenses: () -> Unit,
    onBack: () -> Unit,
    // Von außen übergeben, damit die Kopie unter der Lizenzseite an derselben Stelle steht
    scrollState: ScrollState = rememberScrollState()
) {
    Scaffold(
        topBar = {
            AppHeader(
                subtitle = stringResource(R.string.about_title),
                arrowLeft = true,
                onArrowClick = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(top = 12.dp, bottom = 24.dp)
        ) {
            AppInfoCard()

            Section(stringResource(R.string.about_author_title)) {
                BodyText("Christel-Mett")
            }

            Section(stringResource(R.string.about_contact_title)) {
                BodyText(stringResource(R.string.about_contact_hint))
                LinkText(stringResource(R.string.about_contact_issues), AppLinks.ISSUES_URL)
                LinkText(stringResource(R.string.about_contact_repo), AppLinks.REPO_URL)
                EmailText(AppLinks.CONTACT_EMAIL)
            }

            Section(stringResource(R.string.about_license_title)) {
                BodyText(stringResource(R.string.about_license_text))
                LinkText(stringResource(R.string.about_license_link), AppLinks.LICENSE_URL)
            }

            Section(stringResource(R.string.about_privacy_title)) {
                BodyText(stringResource(R.string.about_privacy_text))
            }

            Section(stringResource(R.string.about_thanks_title)) {
                BodyText(stringResource(R.string.about_thanks_text))
            }

            LicensesCard(onClick = onOpenLicenses)
        }
    }
}

/** Oberste Karte: App-Symbol, Name, Version und Kurzbeschreibung. */
@Composable
private fun AppInfoCard() {
    val context = LocalContext.current
    val icon = remember { appIcon(context) }
    val version = remember { appVersion(context) }

    AboutCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column {
                Text(
                    text = "SSH actions",
                    color = AppTheme.colors.textDark,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                if (version != null) {
                    Text(
                        text = stringResource(R.string.version, version),
                        color = AppTheme.colors.textMuted,
                        fontSize = 18.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        BodyText(stringResource(R.string.about_description))
    }
}

/** Überschrift wie auf der Einstellungsseite, darunter eine Karte mit dem Inhalt. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        text = title,
        color = AppTheme.colors.textDark,
        fontSize = 22.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp)
    )
    AboutCard(content = content)
}

/** Karte im Stil der App: Fläche surface, Rahmen 6 dp frame, Ecken 14 dp. Auch für die Lizenzseite. */
@Composable
internal fun AboutCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .clip(shape)
            .border(width = 6.dp, color = AppTheme.colors.frame, shape = shape)
            .background(AppTheme.colors.surface, shape = shape)
            .then(modifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, color = AppTheme.colors.textDark, fontSize = 18.sp, lineHeight = 25.sp)
}

/** Unterstrichener Text, öffnet die Adresse im Browser. Auch für die Lizenzseite. */
@Composable
internal fun LinkText(label: String, url: String) {
    val context = LocalContext.current
    TappableText(label = label, clickLabel = stringResource(R.string.cd_open_link)) {
        openInBrowser(context, url)
    }
}

/** E-Mail-Adresse als unterstrichener Text, öffnet die E-Mail-App mit Empfänger und Betreff. */
@Composable
private fun EmailText(address: String) {
    val context = LocalContext.current
    // Betreff „SSH actions <Version>“, Version aus dem Build (Debug: z. B. 1.0-debug)
    val subject = stringResource(R.string.about_email_subject, appVersion(context).orEmpty()).trim()
    TappableText(label = address, clickLabel = stringResource(R.string.cd_write_email)) {
        writeEmail(context, address, subject)
    }
}

/**
 * Unterstrichener, antippbarer Text mit mindestens 48 dp Höhe.
 * clickLabel ist für TalkBack („Doppeltippen zum …“).
 */
@Composable
private fun TappableText(label: String, clickLabel: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)              // ausreichend groß zum Antippen
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            color = AppTheme.colors.textDark,
            fontSize = 18.sp,
            textDecoration = TextDecoration.Underline
        )
    }
}

/**
 * Öffnet die Adresse im Browser. Bewusst per startActivity und Abfangen statt vorheriger Abfrage
 * (resolveActivity): Die Abfrage sähe ab Android 11 ohne <queries> im Manifest keinen Browser.
 */
private fun openInBrowser(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
    }
}

/** Öffnet die E-Mail-App mit Empfänger und Betreff; ohne E-Mail-App ein Hinweis (wie openInBrowser). */
private fun writeEmail(context: Context, address: String, subject: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address?subject=${Uri.encode(subject)}")).apply {
        // zusätzlich als Extras, weil manche E-Mail-Apps die Angaben aus der mailto-Adresse nicht übernehmen
        putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
        putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.about_no_email_app, Toast.LENGTH_SHORT).show()
    }
}

/** Eintrag „Open-Source-Lizenzen“ mit gezeichnetem Pfeil ▸ rechts. */
@Composable
private fun LicensesCard(onClick: () -> Unit) {
    val arrowColor = AppTheme.colors.frame
    Spacer(modifier = Modifier.height(14.dp))
    AboutCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.about_open_source_licenses),
                color = AppTheme.colors.textDark,
                fontSize = 24.sp,
                modifier = Modifier.weight(1f)
            )
            Canvas(modifier = Modifier.size(width = 16.dp, height = 26.dp)) {
                val stroke = 5.dp.toPx()
                val left = stroke / 2
                val right = size.width - stroke / 2
                val top = stroke / 2
                val bottom = size.height - stroke / 2
                drawLine(arrowColor, Offset(left, top), Offset(right, size.height / 2), stroke, StrokeCap.Round)
                drawLine(arrowColor, Offset(right, size.height / 2), Offset(left, bottom), stroke, StrokeCap.Round)
            }
        }
    }
}

/** App-Symbol aus dem Launcher-Symbol, als Bild für Compose. */
private fun appIcon(context: Context) = runCatching {
    context.packageManager.getApplicationIcon(context.packageName)
        .toBitmap(width = 192, height = 192)
        .asImageBitmap()
}.getOrNull()

/** Versionsname aus dem Build (versionName in app/build.gradle.kts). */
private fun appVersion(context: Context): String? = runCatching {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, 0)
    }
    info.versionName
}.getOrNull()
