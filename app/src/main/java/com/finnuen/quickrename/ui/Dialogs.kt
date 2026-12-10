package com.finnuen.quickrename.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finnuen.quickrename.BatchOutcome
import com.finnuen.quickrename.RenameViewModel
import com.finnuen.quickrename.data.RenameBatch
import com.finnuen.quickrename.rename.PlanRow

/**
 * The folder list. Choosing goes through the system folder picker, which returns a grant
 * the app keeps; a recent folder is only a shortcut to a grant that already exists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSheet(vm: RenameViewModel, onChooseFolder: () -> Unit, onDismiss: () -> Unit) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .navigationBarsPadding()
        .padding(bottom = 16.dp),
    ) {
      Text("Folder", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(2.dp))
      Text(
        "QuickRename can only see and rename inside the folder you pick here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      Button(
        onClick = {
          onDismiss()
          onChooseFolder()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Choose a folder\u2026")
      }

      if (vm.recentFolders.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Caption("Recent")
        Spacer(Modifier.height(4.dp))
        Column(
          Modifier
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState()),
        ) {
          vm.recentFolders.forEach { ref ->
            Row(
              Modifier
                .fillMaxWidth()
                .clickable {
                  onDismiss()
                  vm.openRecent(ref)
                }
                .padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.width(10.dp))
              Text(
                ref.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              IconButton(onClick = { vm.forgetRecent(ref.uri) }, modifier = Modifier.size(34.dp)) {
                Icon(
                  Icons.Rounded.Close,
                  contentDescription = "Forget ${ref.name}",
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      if (vm.folder != null) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            "Open: ${vm.folder?.name}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          TextButton(
            onClick = {
              vm.clearList()
              onDismiss()
            },
          ) {
            Text("Close the list")
          }
        }
      }
    }
  }
}

@Composable
fun OutcomeDialog(outcome: BatchOutcome, onUndo: () -> Unit, onDismiss: () -> Unit) {
  val renamed = outcome.renamed
  val undone = outcome.undone
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        when {
          undone && renamed == 0 -> "Nothing put back"
          undone && renamed == 1 -> "1 item put back"
          undone -> "$renamed items put back"
          renamed == 0 && outcome.failures.isNotEmpty() -> "Nothing renamed"
          renamed == 1 -> "1 item renamed"
          else -> "$renamed items renamed"
        },
      )
    },
    text = {
      Column {
        if (outcome.failures.isNotEmpty()) {
          Text(
            if (undone) "${outcome.failures.size} could not be put back:" else "${outcome.failures.size} did not rename:",
            style = MaterialTheme.typography.bodyMedium,
          )
          Spacer(Modifier.height(4.dp))
          Column(
            Modifier
              .heightIn(max = 170.dp)
              .verticalScroll(rememberScrollState()),
          ) {
            outcome.failures.forEach { failure ->
              Text(
                "\u2022 ${failure.name}: ${failure.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
              Spacer(Modifier.height(2.dp))
            }
          }
          Spacer(Modifier.height(8.dp))
        }
        Text(
          when {
            undone && renamed > 0 -> "Their earlier names are back; nothing else in the folder was touched."
            undone -> "Nothing in the folder was changed."
            renamed > 0 -> "Undo puts everything this batch changed back where it was."
            else -> "Nothing in the folder was changed."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      if (renamed > 0 && !undone) {
        TextButton(
          onClick = {
            onDismiss()
            onUndo()
          },
        ) { Text("Undo") }
      } else {
        TextButton(onClick = onDismiss) { Text("OK") }
      }
    },
    dismissButton = {
      if (renamed > 0 && !undone) {
        TextButton(onClick = onDismiss) { Text("Keep") }
      }
    },
  )
}

/** Every selected file the recipe cannot rename, with the reason, on demand. */
@Composable
fun SkippedNamesDialog(rows: List<PlanRow>, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(if (rows.size == 1) "1 name skipped" else "${rows.size} names skipped")
    },
    text = {
      Column {
        Text(
          "These selected files will not be renamed:",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.heightIn(min = 72.dp, max = 320.dp)) {
          items(rows, key = { it.file.id }) { row ->
            Column(Modifier.padding(vertical = 4.dp)) {
              Text(row.file.fullName, style = MaterialTheme.typography.bodyMedium)
              Text(
                row.problem.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
  )
}

@Composable
fun SelectionDialog(
  total: Int,
  selected: Int,
  folderMode: Boolean,
  onAll: () -> Unit,
  onNone: () -> Unit,
  onOdd: () -> Unit,
  onEven: () -> Unit,
  onRange: (Set<Int>) -> Unit,
  onDismiss: () -> Unit,
) {
  var field by remember { mutableStateOf("") }
  val positions = remember(field, total) { parsePositions(field, total) }
  val nouns = if (folderMode) "folders" else "files"

  fun run(action: () -> Unit) {
    action()
    onDismiss()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Select") },
    text = {
      Column {
        Text(
          "$selected of $total $nouns selected.",
          style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        // A 2×2 grid of slim buttons: two bulk actions on top, the two parity picks below.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SlimButton(
            label = if (folderMode) "All folders" else "All files",
            modifier = Modifier.weight(1f),
            enabled = total > 0,
          ) { run(onAll) }
          SlimButton(
            label = "Deselect all",
            modifier = Modifier.weight(1f),
            enabled = selected > 0,
          ) { run(onNone) }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SlimButton(
            label = "Odd",
            modifier = Modifier.weight(1f),
            enabled = total > 0,
          ) { run(onOdd) }
          SlimButton(
            label = "Even",
            modifier = Modifier.weight(1f),
            enabled = total > 0,
          ) { run(onEven) }
        }
        Spacer(Modifier.height(14.dp))
        Text(
          "Or add a range of positions \u2014 1-3, 7.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          CompactField(
            label = "Positions",
            value = field,
            modifier = Modifier.weight(1f),
            placeholder = if (total > 0) "1-$total" else "Nothing here",
            onValueChange = { field = it },
          )
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = {
              onRange(positions)
              onDismiss()
            },
            enabled = positions.isNotEmpty(),
          ) {
            Text(if (positions.isEmpty()) "Add" else "Add ${positions.size}")
          }
        }
        Spacer(Modifier.height(4.dp))
        Text(
          "Positions count the $nouns in this folder, in the order shown.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}

/** A half-width action for the Select dialog: short enough that the label stays one line. */
@Composable
private fun SlimButton(
  label: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    modifier = modifier
      .height(34.dp)
      .clickable(enabled = enabled, onClick = onClick),
    shape = RoundedCornerShape(8.dp),
    color = androidx.compose.ui.graphics.Color.Transparent,
    border = BorderStroke(
      1.dp,
      if (enabled) colors.outline else colors.outlineVariant.copy(alpha = 0.5f),
    ),
  ) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
      Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.5f),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** Shown at launch when a batch was written down but never marked finished. */
@Composable
fun PendingBatchDialog(
  batch: RenameBatch,
  folderName: String?,
  onUndo: () -> Unit,
  onKeep: () -> Unit,
) {
  val count = batch.items.size
  AlertDialog(
    onDismissRequest = onKeep,
    title = { Text("The last rename did not finish") },
    text = {
      Text(
        "QuickRename was closed while renaming $count ${if (count == 1) "item" else "items"}" +
          (folderName?.let { " in $it" } ?: "") +
          ". Undo puts back the ones it got to; anything renamed since is left alone.",
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          onUndo()
        },
      ) { Text("Undo") }
    },
    dismissButton = { TextButton(onClick = onKeep) { Text("Keep the names") } },
  )
}

@Composable
fun UpdateDialog(latest: String, current: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Version $latest is available") },
    text = {
      Text(
        "This is $current. The download page has the new APK and what changed; " +
          "install it over this one and the app keeps its settings.",
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          onDismiss()
          onOpen()
        },
      ) { Text("Open download page") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } },
  )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: RenameViewModel, onDismiss: () -> Unit) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .navigationBarsPadding()
        .padding(bottom = 20.dp),
    ) {
      Text("Settings", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(12.dp))
      Caption("Appearance")
      Spacer(Modifier.height(4.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ThemeMode.entries.forEach { mode ->
          SelectChip(
            label = when (mode) {
              ThemeMode.SYSTEM -> "System"
              ThemeMode.LIGHT -> "Light"
              ThemeMode.DARK -> "Dark"
            },
            selected = vm.themeMode == mode,
          ) { vm.setTheme(mode) }
        }
      }

      Spacer(Modifier.height(18.dp))
      Caption("About")
      Spacer(Modifier.height(4.dp))
      Text(
        "QuickRename ${vm.version}",
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        "Every file is renamed through the folder's own provider; the app has no storage permission of its own.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(10.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { vm.checkForUpdates(manual = true) }, enabled = !vm.checkingUpdate) {
          Text(if (vm.checkingUpdate) "Checking\u2026" else "Check for updates")
        }
        Spacer(Modifier.width(10.dp))
        Text(
          vm.updateVersion?.let { "Version $it is ready" } ?: "Checked once a day at launch",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.height(10.dp))
      Text(
        "A failure is written to quickrename.log in the app's own folder, not sent anywhere.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onDismiss) { Text("Done") }
      }
    }
  }
}
