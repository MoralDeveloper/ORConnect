package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import java.time.ZoneId

// Space between the search field and the list, and between a radio button and its label.
private val TimeZoneSectionGap = 16.dp
private val TimeZoneRadioGap = 16.dp

// The list scrolls inside the dialog. Its height is capped so the dialog still fits a landscape window.
private val TimeZoneListMaxHeight = 280.dp
private val TimeZoneRowMinHeight = 56.dp

/**
 * The dialog opened by the arrow on the Date and time row. It lists the time zones the date and time tool can report,
 * with Auto first, which uses the device's own zone. Picking a zone saves it and closes the dialog.
 */
@Composable
fun DateTimeZoneDialog(
    selectedZone: String?,
    onZoneSelect: (String?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.date_time)) },
        text = {
            DateTimeZoneContent(
                selectedZone = selectedZone,
                onZoneSelect = { zone ->
                    onZoneSelect(zone)
                    onDismissRequest()
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

/**
 * The search field and the list of zones. [selectedZone] is null when Auto is selected. The field keeps its own text,
 * which starts as [initialQuery] and accepts only letters. The list keeps the zones whose letters contain that text,
 * ignoring case, so "newyork" finds America/New_York. Auto is always listed first. Tapping a row passes its zone to
 * [onZoneSelect], or null for Auto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateTimeZoneContent(
    selectedZone: String?,
    onZoneSelect: (String?) -> Unit,
    initialQuery: String = "",
) {
    val searchState = rememberTextFieldState(initialText = initialQuery)
    val query = searchState.text.toString()
    val zones = remember { ZoneId.getAvailableZoneIds().sorted() }
    val matching = remember(zones, query) { zones.filter { it.lettersOnly().contains(query, ignoreCase = true) } }
    Column {
        OutlinedTextField(
            state = searchState,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            label = { Text(stringResource(R.string.search_time_zones)) },
            labelPosition = TextFieldLabelPosition.Inside(),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = LettersOnly,
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            shape = OutlinedTextFieldDefaults.roundedShape,
        )
        Spacer(Modifier.height(TimeZoneSectionGap))
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = TimeZoneListMaxHeight)) {
            item {
                TimeZoneRow(
                    label = stringResource(R.string.auto_time_zone),
                    selected = selectedZone == null,
                    onSelect = { onZoneSelect(null) },
                )
            }
            items(matching, key = { it }) { zone ->
                TimeZoneRow(
                    label = zone,
                    selected = zone == selectedZone,
                    onSelect = { onZoneSelect(zone) },
                )
            }
        }
    }
}

/** Rejects any change that would leave a character other than an ASCII letter, as zone ids are ASCII. */
private val LettersOnly = InputTransformation {
    if (asCharSequence().any { it !in 'a'..'z' && it !in 'A'..'Z' }) revertAllChanges()
}

/** The zone id without its separators, so "New_York" becomes "NewYork" and can be matched by letters alone. */
private fun String.lettersOnly(): String = filter { it in 'a'..'z' || it in 'A'..'Z' }

/** One zone as a radio row. The whole row is the tap target, and the radio button only shows the state. */
@Composable
private fun TimeZoneRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TimeZoneRowMinHeight)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(TimeZoneRadioGap))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun DateTimeZoneContentPreview() {
    AIChatTheme {
        Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
            DateTimeZoneContent(
                selectedZone = "America/New_York",
                onZoneSelect = {},
                initialQuery = "newyork",
            )
        }
    }
}
