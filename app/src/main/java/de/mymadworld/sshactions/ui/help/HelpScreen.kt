package de.mymadworld.sshactions.ui.help

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.about.AboutCard
import de.mymadworld.sshactions.ui.theme.AppTheme

/** Ein Abschnitt der Hilfe: Überschrift und Text aus strings.xml. */
private data class HelpSection(@StringRes val title: Int, @StringRes val text: Int)

/** Reihenfolge der Abschnitte auf der Seite. */
private val sections = listOf(
    HelpSection(R.string.help_start_title, R.string.help_start_text),
    HelpSection(R.string.help_hosts_title, R.string.help_hosts_text),
    HelpSection(R.string.help_keys_title, R.string.help_keys_text),
    HelpSection(R.string.help_actions_title, R.string.help_actions_text),
    HelpSection(R.string.help_groups_title, R.string.help_groups_text),
    HelpSection(R.string.help_run_title, R.string.help_run_text),
    HelpSection(R.string.help_lock_title, R.string.help_lock_text),
    HelpSection(R.string.help_widgets_title, R.string.help_widgets_text),
    HelpSection(R.string.help_hostkey_title, R.string.help_hostkey_text),
    HelpSection(R.string.help_backup_title, R.string.help_backup_text),
    HelpSection(R.string.help_settings_title, R.string.help_settings_text),
    HelpSection(R.string.help_trouble_title, R.string.help_trouble_text),
    HelpSection(R.string.help_codes_title, R.string.help_codes_text)
)

/** Seite „Hilfe“, erreichbar über das Menü ⋮ auf der actions-Seite. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    // Immer nur ein Abschnitt offen (Nummer in sections), null = alle zu
    var expandedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()

    // Nach dem Aufklappen dafür sorgen, dass die Überschrift sichtbar ist. Sie kann nach oben
    // verrutschen, wenn gleichzeitig ein langer Abschnitt darüber zuklappt.
    LaunchedEffect(expandedIndex) {
        val index = expandedIndex ?: return@LaunchedEffect
        withFrameNanos { }   // warten, bis die neue Anordnung berechnet ist
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        if (item == null || item.offset < 0) {
            listState.animateScrollToItem(index)
        }
    }

    Scaffold(
        topBar = {
            AppHeader(
                subtitle = stringResource(R.string.help_title),
                arrowLeft = true,
                onArrowClick = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
        ) {
            itemsIndexed(sections) { index, section ->
                HelpCard(
                    title = stringResource(section.title),
                    text = stringResource(section.text),
                    expanded = index == expandedIndex,
                    onClick = {
                        expandedIndex = if (expandedIndex == index) null else index
                    }
                )
            }
        }
    }
}

/** Aufklappbare Karte: Überschrift mit Pfeil (zu ▸, offen ▾), aufgeklappt der Text. */
@Composable
private fun HelpCard(
    title: String,
    text: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val arrowColor = AppTheme.colors.frame
    val arrowRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "arrow")

    val clickLabel = stringResource(if (expanded) R.string.cd_collapse else R.string.cd_expand)
    AboutCard(modifier = Modifier.clickable(onClickLabel = clickLabel, onClick = onClick)) {
        Row(
            modifier = Modifier.heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = AppTheme.colors.textDark,
                fontSize = 24.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            // Gezeichneter Pfeil wie bei den Gruppen (keine Icon-Bibliothek)
            Canvas(
                modifier = Modifier
                    .size(24.dp)
                    .rotate(arrowRotation)
            ) {
                val stroke = 4.dp.toPx()
                val left = size.width * 0.35f
                val right = size.width * 0.7f
                drawLine(arrowColor, Offset(left, size.height * 0.2f), Offset(right, size.height / 2), stroke, StrokeCap.Round)
                drawLine(arrowColor, Offset(right, size.height / 2), Offset(left, size.height * 0.8f), stroke, StrokeCap.Round)
            }
        }
        if (expanded) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = withMonospace(text),
                color = AppTheme.colors.textDark,
                fontSize = 18.sp,
                lineHeight = 25.sp
            )
        }
    }
}

/** Text zwischen Backticks (`sudo`) in Festbreitenschrift, die Backticks selbst entfallen. */
private fun withMonospace(text: String): AnnotatedString = buildAnnotatedString {
    text.split('`').forEachIndexed { i, part ->
        if (i % 2 == 1) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(part) }
        } else {
            append(part)
        }
    }
}
