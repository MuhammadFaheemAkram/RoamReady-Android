package co.bitfuse.roamready.feature.tripdetail

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.designsystem.component.EmptyState
import co.bitfuse.roamready.core.designsystem.component.InlineError
import co.bitfuse.roamready.core.designsystem.component.LoadingState
import co.bitfuse.roamready.core.designsystem.component.OfflineBanner
import co.bitfuse.roamready.domain.model.TripMember
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TripDetailRoute(onClosed: () -> Unit, viewModel: TripDetailViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                // The Android share sheet: WhatsApp, email, a message... the friend taps the link.
                is TripDetailEffect.Share -> context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, effect.text),
                        "Invite to the trip",
                    ),
                )
                is TripDetailEffect.OpenMaps -> try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, effect.url.toUri()))
                } catch (missing: ActivityNotFoundException) {
                    snackbar.showSnackbar("No app can open maps on this phone.")
                }
                is TripDetailEffect.Message -> snackbar.showSnackbar(effect.text)
                TripDetailEffect.Closed -> onClosed()
            }
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        TripDetailScreen(uiState, viewModel, Modifier.padding(padding))
    }
}

@Composable
fun TripDetailScreen(state: TripDetailUiState, actions: TripDetailViewModel?, modifier: Modifier = Modifier) {
    TripDialogs(state, actions)
    Column(modifier = modifier.fillMaxSize()) {
        if (!state.isOnline) OfflineBanner()
        if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            state.isLoading -> LoadingState(message = "Loading the trip…")
            state.isMissing -> EmptyState(title = "This trip is gone", message = "It was deleted, or you're no longer in it.")
            else -> TripContent(state, actions)
        }
    }
}

@Composable
private fun TripContent(state: TripDetailUiState, actions: TripDetailViewModel?) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Section {
                Text(state.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(state.cityName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(listOfNotNull(state.datesText, state.timingText).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                Text(state.routeText, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.canEdit) {
                        OutlinedButton(onClick = { actions?.editDates() }) { Text(if (state.startDate == null) "Set dates" else "Change dates") }
                    }
                    OutlinedButton(onClick = { actions?.openInMaps(null) }) { Text("Open in Maps") }
                }
            }
        }
        if (state.errorMessage != null) {
            item { InlineError(state.errorMessage, onDismiss = { actions?.dismissError() }) }
        }
        if (state.canEdit) {
            item {
                Section {
                    Text("Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.isOnline) "The server proposes; you decide." else "Planning needs a connection. Everything else works offline.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { actions?.optimize(null) }, enabled = state.isOnline && !state.isWorking) {
                            Text("Optimize route")
                        }
                        OutlinedButton(
                            onClick = { actions?.splitDays() },
                            enabled = state.isOnline && state.dayCount > 0 && !state.isWorking,
                        ) { Text("Split into days") }
                    }
                }
            }
        }
        for (section in state.sections) {
            item(key = "section-${section.title}") { DayCard(section, state.canEdit, actions) }
        }
        item { PeopleCard(state, actions) }
        item { ActivityCard(state, actions) }
    }
}

@Composable
private fun DayCard(section: DaySection, canEdit: Boolean, actions: TripDetailViewModel?) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(section.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                section.routeText?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            if (section.dayIndex != null && section.stops.isNotEmpty()) {
                TextButton(onClick = { actions?.openInMaps(section.dayIndex) }) { Text("Maps") }
            }
        }
        section.stops.forEach { stop ->
            stop.legText?.let { Text("↓ $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = stop.isVisited, onCheckedChange = { actions?.setVisited(stop.stopId, it) }, enabled = canEdit)
                Column(modifier = Modifier.weight(1f)) {
                    Text(stop.name, fontWeight = FontWeight.SemiBold)
                    stop.note?.let { Text("“$it”", style = MaterialTheme.typography.bodySmall) }
                }
                if (canEdit) {
                    TextButton(onClick = { actions?.chooseDay(stop) }) { Text(stop.dayIndex?.let { "Day $it" } ?: "Day") }
                    TextButton(onClick = { actions?.editNote(stop) }) { Text("Note") }
                }
            }
        }
    }
}

@Composable
private fun PeopleCard(state: TripDetailUiState, actions: TripDetailViewModel?) {
    Section {
        Text("People", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (state.members.isEmpty()) Text("Just you (shared trips list everyone here).", style = MaterialTheme.typography.bodySmall)
        state.members.forEach { member ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable(enabled = state.isOwner && member.role != "OWNER") { actions?.manageMember(member) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(member.name, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                Text(member.role.lowercase().replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (state.isOwner) {
            OutlinedButton(onClick = { actions?.startInvite() }, enabled = state.isOnline, modifier = Modifier.fillMaxWidth()) {
                Text("Invite people")
            }
        } else {
            OutlinedButton(onClick = { actions?.requestLeave() }, enabled = state.isOnline, modifier = Modifier.fillMaxWidth()) {
                Text("Leave trip")
            }
        }
    }
}

@Composable
private fun ActivityCard(state: TripDetailUiState, actions: TripDetailViewModel?) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Activity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { actions?.refreshActivity() }) { Text("Refresh") }
        }
        state.activityMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        state.activity.forEach { line ->
            Text(line.text)
            Text(line.timeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    Card {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

// ---------------------------------------------------------------------- dialogs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDialogs(state: TripDetailUiState, actions: TripDetailViewModel?) {
    val dismiss = { actions?.dismissDialog() ?: Unit }
    when (val dialog = state.dialog) {
        null -> Unit
        TripDialog.Dates -> {
            // The picker works in UTC-midnight millis; the dates are plain calendar days.
            val picker = rememberDateRangePickerState(
                initialSelectedStartDateMillis = state.startDate?.toUtcMillis(),
                initialSelectedEndDateMillis = state.endDate?.toUtcMillis(),
            )
            DatePickerDialog(
                onDismissRequest = dismiss,
                confirmButton = {
                    TextButton(
                        onClick = { actions?.setDates(picker.selectedStartDateMillis, picker.selectedEndDateMillis) },
                        enabled = picker.selectedStartDateMillis != null,
                    ) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        if (state.startDate != null) TextButton(onClick = { actions?.clearDates() }) { Text("No dates") }
                        TextButton(onClick = dismiss) { Text("Cancel") }
                    }
                },
            ) {
                DateRangePicker(state = picker, modifier = Modifier.height(480.dp), title = { Text("Trip dates (in the city)", Modifier.padding(16.dp)) })
            }
        }
        is TripDialog.Day -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Which day for ${dialog.stopName}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (day in 1..state.dayCount) {
                        TextButton(onClick = { actions?.setDay(dialog.stopId, day) }) {
                            Text(if (dialog.current == day) "Day $day ✓" else "Day $day")
                        }
                    }
                    TextButton(onClick = { actions?.setDay(dialog.stopId, null) }) { Text("Not scheduled") }
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
        is TripDialog.Note -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Note for ${dialog.stopName}") },
            text = {
                OutlinedTextField(
                    value = dialog.text,
                    onValueChange = { actions?.onNoteChanged(it) },
                    label = { Text("e.g. Book tickets online") },
                )
            },
            confirmButton = { TextButton(onClick = { actions?.saveNote() }) { Text("Save") } },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
        is TripDialog.Optimize -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("A shorter route") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(dialog.savedText, fontWeight = FontWeight.Bold)
                    Text(dialog.afterText)
                    dialog.proposal.orderNames.forEachIndexed { index, name -> Text("${index + 1}. $name") }
                }
            },
            confirmButton = { TextButton(onClick = { actions?.applyProposal() }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = dismiss) { Text("Keep my order") } },
        )
        is TripDialog.Split -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Split into days") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dialog.proposal.days.forEachIndexed { index, names ->
                        Text("Day ${index + 1}", fontWeight = FontWeight.Bold)
                        Text(if (names.isEmpty()) "A free day" else names.joinToString(" → "))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actions?.applyProposal() }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
        TripDialog.Invite -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Invite people") },
            text = { Text("Make a link and share it. Anyone with it can join (up to 5 people, for 7 days).") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { actions?.createInvite("EDITOR") }) { Text("Link for editors (can change the trip)") }
                    TextButton(onClick = { actions?.createInvite("VIEWER") }) { Text("Link for viewers (can only look)") }
                    TextButton(onClick = dismiss) { Text("Cancel") }
                }
            },
        )
        is TripDialog.Member -> MemberDialog(dialog.member, actions, dismiss)
        TripDialog.Leave -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Leave \"${state.title}\"?") },
            text = { Text("The trip disappears from your phones. The others keep it; an invite brings you back.") },
            confirmButton = { TextButton(onClick = { actions?.leave() }) { Text("Leave") } },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MemberDialog(member: TripMember, actions: TripDetailViewModel?, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(member.name) },
        text = { Text("Now: ${member.role.lowercase()}. Editors change the trip; viewers only look.") },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (member.role != "EDITOR") TextButton(onClick = { actions?.changeRole(member, "EDITOR") }) { Text("Make editor") }
                if (member.role != "VIEWER") TextButton(onClick = { actions?.changeRole(member, "VIEWER") }) { Text("Make viewer") }
                TextButton(onClick = { actions?.removeMember(member) }) { Text("Remove from the trip") }
                TextButton(onClick = dismiss) { Text("Cancel") }
            }
        },
    )
}

private fun String.toUtcMillis(): Long = LocalDate.parse(this).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
