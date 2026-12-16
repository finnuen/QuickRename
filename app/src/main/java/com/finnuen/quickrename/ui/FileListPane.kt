package com.finnuen.quickrename.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Folder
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finnuen.quickrename.RenameViewModel
import com.finnuen.quickrename.rename.PlanFile
import com.finnuen.quickrename.rename.PlanRow
import com.finnuen.quickrename.rename.SortMode
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun FileListPane(
  vm: RenameViewModel,
  modifier: Modifier,
  onChooseFolder: () -> Unit,
  onSelect: () -> Unit,
  onOpen: (PlanFile) -> Unit,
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

  // The number beside a checkbox is its position among rows of the same kind, so the Select
  // dialog's range and odd/even picks agree with the visible numbers. Folders sort first, so
  // each kind counts from 1 in the order shown.
  val positions: Map<String, Int> = remember(rows) {
    var folder = 0
    var file = 0
    buildMap {
      rows.forEach { row ->
        if (row.file.isDirectory) put(row.file.id, ++folder) else put(row.file.id, ++file)
      }
    }
  }

  // Drag-select: a long press picks the row up and every selectable row the finger passes over
  // joins or leaves the selection as one contiguous range. The range is always rebuilt from
  // the snapshot taken at the press, so sliding back restores the rows the finger has left.
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current
  var dragActive by remember { mutableStateOf(false) }
  var pointerY by remember { mutableFloatStateOf(0f) }
  var anchorIndex by remember { mutableIntStateOf(-1) }
  var hoverIndex by remember { mutableIntStateOf(-1) }
  var dragTarget by remember { mutableStateOf(true) }
  var preDrag by remember { mutableStateOf<Set<String>>(emptySet()) }
  var clickSuppressed by remember { mutableStateOf(false) }
  var hasMoved by remember { mutableStateOf(false) }
  val edgePx = with(density) { 56.dp.toPx() }
  val maxScrollPx = with(density) { 18.dp.toPx() }
  val handleGuardPx = with(density) { 40.dp.toPx() }

  fun indexAt(y: Float): Int? {
    val info = listState.layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return null
    val clamped = y.coerceIn(
      info.viewportStartOffset.toFloat(),
      (info.viewportEndOffset - 1).toFloat(),
    )
    visible.firstOrNull { clamped >= it.offset && clamped < it.offset + it.size }
      ?.let { return it.index }
    return visible.minByOrNull { abs(it.offset + it.size / 2f - clamped) }?.index
  }

  fun applyRange(hover: Int) {
    val anchor = anchorIndex
    if (anchor < 0) return
    val next = preDrag.toMutableSet()
    for (index in min(anchor, hover)..max(anchor, hover)) {
      val file = vm.rows.getOrNull(index)?.file ?: continue
      if (!vm.isSelectable(file)) continue
      if (dragTarget) next.add(file.id) else next.remove(file.id)
    }
    vm.setSelection(next)
  }

  fun beginDrag(index: Int) {
    val file = vm.rows.getOrNull(index)?.file ?: return
    if (!vm.isSelectable(file)) return
    preDrag = vm.selected
    anchorIndex = index
    hoverIndex = index
    dragTarget = file.id !in preDrag
    vm.setSelection(if (dragTarget) preDrag + file.id else preDrag - file.id)
    clickSuppressed = true
    hasMoved = false
    dragActive = true
    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
  }

  // The tap that ends a drag-select must not also toggle the row, so the row click stays
  // muted briefly after the finger lifts.
  LaunchedEffect(dragActive) {
    if (!dragActive) {
      delay(180)
      clickSuppressed = false
    }
  }

  // Holding the finger near an edge scrolls the list; the same pointer is re-hit-tested on
  // every frame, so rows that arrive under it join the range without any further movement.
  LaunchedEffect(dragActive) {
    while (dragActive) {
      if (hasMoved) {
        val info = listState.layoutInfo
        val top = info.viewportStartOffset.toFloat()
        val bottom = info.viewportEndOffset.toFloat()
        val y = pointerY
        val delta = when {
          y < top + edgePx ->
            -(((top + edgePx - y) / edgePx).coerceIn(0f, 1f)) * maxScrollPx
          y > bottom - edgePx ->
            (((y - (bottom - edgePx)) / edgePx).coerceIn(0f, 1f)) * maxScrollPx
          else -> 0f
        }
        if (delta != 0f) {
          listState.scrollBy(delta)
          val hit = indexAt(pointerY)
          if (hit != null && hit != hoverIndex) {
            hoverIndex = hit
            applyRange(hit)
          }
        }
      }
      withFrameNanos { }
    }
  }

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
          onClick = onSelect,
          contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
          Text("Select\u2026", style = MaterialTheme.typography.labelMedium)
        }
      }
      if (rows.isNotEmpty()) {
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
      LazyColumn(
        state = listState,
        // While a selection drag is running the list must not also scroll under the finger;
        // our own auto-scroll handles the edges. The flag is what stops the scroll gesture
        // from stealing the first move and cancelling the range.
        userScrollEnabled = !dragActive,
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
              onDragStart = { offset ->
                // The right-hand handle is for reordering; a press there must not start a
                // selection drag as well.
                if (offset.x <= size.width - handleGuardPx) {
                  indexAt(offset.y)?.let { index ->
                    pointerY = offset.y
                    beginDrag(index)
                  }
                }
              },
              onDrag = { change, _ ->
                if (dragActive) {
                  change.consume()
                  hasMoved = true
                  pointerY = change.position.y
                  val hit = indexAt(pointerY)
                  if (hit != null && hit != hoverIndex) {
                    hoverIndex = hit
                    applyRange(hit)
                  }
                }
              },
              onDragEnd = {
                dragActive = false
                anchorIndex = -1
                hoverIndex = -1
              },
              onDragCancel = {
                dragActive = false
                anchorIndex = -1
                hoverIndex = -1
              },
            )
          },
      ) {
        itemsIndexed(reorderable.items, key = { _, row -> row.file.id }) { _, row ->
          val selectable = vm.isSelectable(row.file)
          FileRow(
            row = row,
            position = positions[row.file.id],
            selectable = selectable,
            onToggle = {
              if (!clickSuppressed) vm.toggleSelected(row.file.id)
            },
            onOpen = { onOpen(row.file) },
            rowModifier = reorderableRow(reorderable.drag, row.file.id),
            handleModifier = Modifier.dragHandle(reorderable.drag, row.file.id),
          )
        }
      }
    }
  }
}

/**
 * One row: its kind's position, a checkbox and the current/new names. A folder row opens when
 * tapped; the checkbox selects it for renaming instead. When the other kind is ticked the
 * checkbox dims and stops taking taps, so it cannot switch the batch's kind.
 */
@Composable
private fun FileRow(
  row: PlanRow,
  position: Int?,
  selectable: Boolean,
  onToggle: () -> Unit,
  onOpen: () -> Unit,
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
      .clickable(enabled = selectable || row.file.isDirectory) {
        if (row.file.isDirectory) onOpen() else onToggle()
      }
      .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      position?.toString().orEmpty(),
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = colors.onSurfaceVariant.copy(alpha = if (selectable) 0.75f else 0.35f),
      textAlign = TextAlign.End,
      maxLines = 1,
      modifier = Modifier.width(28.dp),
    )
    // A disabled checkbox does not consume touches, so without the overlay a tap on a
    // folder's dimmed checkbox would fall through to the row and open the folder.
    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
      Checkbox(
        checked = row.selected,
        onCheckedChange = if (selectable) {
          { onToggle() }
        } else {
          null
        },
        enabled = selectable,
        modifier = Modifier.size(30.dp),
      )
      if (!selectable) {
        // Consume the tap without adding a focusable "button" for a screen reader.
        Box(
          Modifier
            .matchParentSize()
            .pointerInput(Unit) { detectTapGestures { } },
        )
      }
    }
    Spacer(Modifier.width(6.dp))
    // The folder icon is what says "this row opens"; files leave the space blank so the
    // names stay aligned.
    Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) {
      if (row.file.isDirectory) {
        Icon(
          Icons.Rounded.Folder,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = colors.primary.copy(alpha = 0.85f),
        )
      }
    }
    Spacer(Modifier.width(4.dp))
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
    if (row.file.isDirectory) {
      Icon(
        Icons.Rounded.ChevronRight,
        contentDescription = "Open folder",
        modifier = Modifier.size(18.dp),
        tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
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
      if (vm.folder == null) "No folder yet" else "Nothing in this folder",
      style = MaterialTheme.typography.titleSmall,
    )
    Spacer(Modifier.size(4.dp))
    Text(
      if (vm.folder == null) {
        "Pick a folder and QuickRename lists its files and subfolders. Nothing is renamed until you press the button."
      } else {
        "This folder has no files or subfolders to rename."
      },
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
      textAlign = TextAlign.Center,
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
