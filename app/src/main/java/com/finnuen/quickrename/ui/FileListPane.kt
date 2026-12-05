package com.finnuen.quickrename.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finnuen.quickrename.RenameViewModel
import com.finnuen.quickrename.rename.PlanRow
import com.finnuen.quickrename.rename.SortMode

@Composable
fun FileListPane(
  vm: RenameViewModel,
  modifier: Modifier,
  onChooseFolder: () -> Unit,
) {
  val rows = vm.rows
  val listState = rememberLazyListState()
  val reorderable = rememberReorderableList(
    source = rows,
    idOf = { it.file.id },
    listState = listState,
    onCommit = vm::reorderTo,
  )
  var sortOpen by remember { mutableStateOf(false) }

  Column(modifier.fillMaxWidth()) {
    Row(
      Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Caption("Preview")
      Spacer(Modifier.width(6.dp))
      Text(
        "${vm.selected.size} of ${rows.size}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.weight(1f))
      if (rows.isNotEmpty()) {
        TextButton(
          onClick = { if (vm.selected.size == rows.size) vm.clearSelection() else vm.selectAll() },
          contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
          Text(
            if (vm.selected.size == rows.size) "None" else "All",
            style = MaterialTheme.typography.labelMedium,
          )
        }
        Box {
          TextButton(
            onClick = { sortOpen = true },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
          ) {
            Text(
              sortLabel(vm.sortMode) + " \u25BE",
              style = MaterialTheme.typography.labelMedium,
            )
          }
          DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
            SORTS.forEach { (label, mode) ->
              DropdownMenuItem(
                text = { Text(label) },
                onClick = {
                  sortOpen = false
                  vm.applySort(mode)
                },
              )
            }
          }
        }
      }
      IconAction(Icons.Outlined.Refresh, "Refresh", vm::refreshFolder)
    }

    if (rows.isEmpty()) {
      EmptyList(vm, onChooseFolder)
    } else {
      LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(reorderable.items, key = { _, row -> row.file.id }) { _, row ->
          FileRow(
            row = row,
            onToggle = { vm.toggleSelected(row.file.id) },
            rowModifier = reorderableRow(reorderable.drag, row.file.id),
            handleModifier = Modifier.dragHandle(reorderable.drag, row.file.id),
          )
        }
      }
    }
  }
}

@Composable
private fun FileRow(
  row: PlanRow,
  onToggle: () -> Unit,
  rowModifier: Modifier,
  handleModifier: Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val problem = row.problem != null && !row.unchanged
  val errorBar = colors.error.copy(alpha = 0.9f)
  val targetColor = when {
    row.unchanged -> colors.onSurfaceVariant
    row.selected -> colors.onSurface
    else -> colors.onSurfaceVariant
  }
  val labelColor = colors.onSurfaceVariant.copy(alpha = 0.7f)
  val newName = when {
    row.problem != null -> AnnotatedString(row.target)
    !row.unchanged && row.selected ->
      highlight(row.file.fullName, row.target, colors.primaryContainer.copy(alpha = 0.55f))
    else -> AnnotatedString(row.target)
  }

  Row(
    rowModifier
      .fillMaxWidth()
      // A red edge instead of a red row: the list keeps one navy surface, and the colour
      // still says which rows are skipped.
      .drawBehind {
        if (problem) {
          drawRect(color = errorBar, size = Size(width = 3.dp.toPx(), height = size.height))
        }
      }
      .clickable(onClick = onToggle)
      .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = row.selected,
      onCheckedChange = null,
      modifier = Modifier.size(30.dp),
    )
    Spacer(Modifier.width(6.dp))
    Column(Modifier.weight(1f)) {
      NameLine(
        label = "Current",
        name = AnnotatedString(row.file.fullName),
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
        color = colors.onSurfaceVariant,
        labelColor = labelColor,
      )
      NameLine(
        label = "New",
        name = newName,
        style = MaterialTheme.typography.bodyMedium,
        color = targetColor,
        labelColor = labelColor,
      )
    }
    Icon(
      Icons.Rounded.DragHandle,
      contentDescription = "Drag to reorder",
      modifier = handleModifier.padding(4.dp).size(20.dp),
      tint = colors.onSurfaceVariant.copy(alpha = 0.55f),
    )
  }
}

/**
 * One named line of a row. The label column is fixed width so the current and new names
 * start at the same place, even when one of them is empty or very long.
 */
@Composable
private fun NameLine(
  label: String,
  name: AnnotatedString,
  style: TextStyle,
  color: Color,
  labelColor: Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
      color = labelColor,
      maxLines = 1,
      modifier = Modifier.width(LABEL_WIDTH),
    )
    Text(
      name,
      style = style,
      color = color,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun EmptyList(vm: RenameViewModel, onChooseFolder: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Column(
    Modifier
      .fillMaxSize()
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      Icons.Rounded.FolderOpen,
      contentDescription = null,
      modifier = Modifier.size(40.dp),
      tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
    )
    Spacer(Modifier.size(10.dp))
    Text(
      if (vm.folder == null) "No folder yet" else "This folder has nothing to rename",
      style = MaterialTheme.typography.titleSmall,
    )
    Spacer(Modifier.size(4.dp))
    Text(
      if (vm.folder == null) {
        "Pick a folder and QuickRename lists its files. Nothing is renamed until you press the button."
      } else {
        "If you expected files here, try Include subfolders or Show hidden in Advanced."
      },
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
      textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    Spacer(Modifier.size(12.dp))
    Button(onClick = onChooseFolder) { Text("Choose folder") }
  }
}

private val LABEL_WIDTH = 52.dp

private val SORTS = listOf(
  "Name, A \u2192 Z" to SortMode.NAME_ASC,
  "Name, Z \u2192 A" to SortMode.NAME_DESC,
  "Newest first" to SortMode.DATE_DESC,
  "Oldest first" to SortMode.DATE_ASC,
  "Largest first" to SortMode.SIZE_DESC,
  "Smallest first" to SortMode.SIZE_ASC,
)

private fun sortLabel(mode: SortMode): String = when (mode) {
  SortMode.NAME_ASC -> "A\u2192Z"
  SortMode.NAME_DESC -> "Z\u2192A"
  SortMode.DATE_DESC -> "Newest"
  SortMode.DATE_ASC -> "Oldest"
  SortMode.SIZE_DESC -> "Largest"
  SortMode.SIZE_ASC -> "Smallest"
  SortMode.MANUAL -> "Manual"
}

/** Highlights the part of the target that the recipe changed, without moving the text. */
private fun highlight(old: String, new: String, color: Color): AnnotatedString {
  val limit = minOf(old.length, new.length)
  var prefix = 0
  while (prefix < limit && old[prefix] == new[prefix]) prefix++
  var suffix = 0
  while (suffix < limit - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
  val end = new.length - suffix
  if (prefix >= end) return AnnotatedString(new)
  return buildAnnotatedString {
    append(new.substring(0, prefix))
    pushStyle(SpanStyle(background = color))
    append(new.substring(prefix, end))
    pop()
    append(new.substring(end))
  }
}
