package com.finnuen.quickrename.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finnuen.quickrename.RenameViewModel
import com.finnuen.quickrename.SelectionKind

/**
 * The whole screen: a folder bar, the file list above, the tools below, and the one button
 * that renames. The split is draggable and remembered; the list scrolls on its own, so
 * working through the tools never loses the user's place in it.
 */
@Composable
fun RenameScreen(vm: RenameViewModel, onPickFolder: () -> Unit) {
  val context = LocalContext.current
  val snackbar = remember { SnackbarHostState() }
  var showFolders by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showSelect by remember { mutableStateOf(false) }
  var showSkipped by remember { mutableStateOf(false) }
  var splitArea by remember { mutableIntStateOf(1) }

  LaunchedEffect(vm.message) {
    val text = vm.message
    if (text != null) {
      vm.consumeMessage()
      snackbar.showSnackbar(text)
    }
  }

  // A Surface at the root, not a plain Box: it provides LocalContentColor, so every Text
  // without an explicit colour is readable. Without it they fall back to black and vanish
  // in dark mode.
  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
    contentColor = MaterialTheme.colorScheme.onBackground,
  ) {
    Box(Modifier.fillMaxSize()) {
    Column(
      Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.systemBars)
        .imePadding(),
    ) {
      TopBar(vm, onOpenFolders = { showFolders = true }, onOpenSettings = { showSettings = true })

      Column(
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .onSizeChanged { splitArea = it.height.coerceAtLeast(1) },
      ) {
        if (vm.toolsCollapsed) {
          FileListPane(vm, Modifier.weight(1f), onPickFolder, onSelect = { showSelect = true }, onOpen = vm::enterFolder)
          CollapsedToolsBar(onExpand = vm::toggleToolsCollapsed)
        } else {
          FileListPane(vm, Modifier.weight(vm.splitRatio), onPickFolder, onSelect = { showSelect = true }, onOpen = vm::enterFolder)
          DividerBar(
            onDrag = { delta -> vm.setSplit(vm.splitRatio + delta / splitArea.toFloat()) },
            onDragEnd = vm::commitSplit,
          )
          Column(
            Modifier
              .weight(1f - vm.splitRatio)
              .background(MaterialTheme.colorScheme.surfaceContainerLowest),
          ) {
            ToolsHeader(vm)
            RecipePanel(vm, Modifier.weight(1f))
          }
        }
      }

      Footer(vm, onShowSkipped = { showSkipped = true })
    }

      SnackbarHost(
        snackbar,
        Modifier
          .align(Alignment.BottomCenter)
          .padding(start = 12.dp, end = 12.dp, bottom = 84.dp),
      )
    }
  }

  if (showFolders) {
    FolderSheet(
      vm,
      onChooseFolder = onPickFolder,
      onDismiss = { showFolders = false },
    )
  }
  if (showSettings) {
    SettingsSheet(vm, onDismiss = { showSettings = false })
  }
  if (showSelect) {
    SelectionDialog(
      total = vm.selectableCount,
      selected = vm.selected.size,
      folderMode = vm.selectionMode == SelectionKind.FOLDERS,
      onAll = {
        vm.selectAll()
        showSelect = false
      },
      onNone = {
        vm.clearSelection()
        showSelect = false
      },
      onOdd = {
        vm.selectParity(odd = true)
        showSelect = false
      },
      onEven = {
        vm.selectParity(odd = false)
        showSelect = false
      },
      onRange = { positions ->
        vm.addSelectionAt(positions)
        showSelect = false
      },
      onDismiss = { showSelect = false },
    )
  }
  if (showSkipped) {
    SkippedNamesDialog(
      rows = vm.rows.filter { it.selected && it.problem != null && !it.unchanged },
      onDismiss = { showSkipped = false },
    )
  }
  vm.outcome?.let { outcome ->
    OutcomeDialog(outcome, onUndo = vm::undoLast, onDismiss = vm::consumeOutcome)
  }
  vm.pendingBatch?.takeIf { !it.finished && !vm.applying }?.let { batch ->
    PendingBatchDialog(
      batch,
      folderName = vm.folder?.name,
      onUndo = { vm.undoBatch(batch) },
      onKeep = vm::dismissPending,
    )
  }
  vm.updateVersion?.let { latest ->
    UpdateDialog(
      latest = latest,
      current = vm.version,
      onOpen = { openUrl(context, "https://github.com/finnuen/QuickRename/releases/latest") },
      onDismiss = vm::dismissUpdate,
    )
  }
}

@Composable
private fun TopBar(
  vm: RenameViewModel,
  onOpenFolders: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  var menu by remember { mutableStateOf(false) }
  val undoBatch = vm.pendingBatch ?: vm.lastBatch
  val colors = MaterialTheme.colorScheme

  Surface(color = colors.surface) {
    Row(
      Modifier
        .fillMaxWidth()
        .height(54.dp)
        .padding(start = 4.dp, end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (vm.canGoUp) {
        IconButton(onClick = vm::goUp, modifier = Modifier.size(40.dp)) {
          Icon(
            Icons.Rounded.ArrowBack,
            contentDescription = "Up one folder",
            modifier = Modifier.size(22.dp),
            tint = colors.onSurfaceVariant,
          )
        }
      }
      IconButton(onClick = onOpenFolders, modifier = Modifier.size(40.dp)) {
        Icon(
          Icons.Rounded.FolderOpen,
          contentDescription = "Folder",
          modifier = Modifier.size(22.dp),
          tint = colors.primary,
        )
      }
      Column(
        Modifier
          .weight(1f)
          .clickable(onClick = onOpenFolders)
          .padding(horizontal = 2.dp),
      ) {
        Text(
          vm.currentDirName.ifBlank { vm.folder?.name ?: "No folder" },
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          if (vm.folder == null) {
            "Tap to choose a folder"
          } else {
            val count = vm.selectableCount
            val noun = if (vm.selectionMode == SelectionKind.FOLDERS) "folders" else "files"
            "${if (count == 1) noun.dropLast(1) else "$count $noun"} \u00B7 ${vm.activeCount} to rename"
          },
          style = MaterialTheme.typography.labelSmall,
          color = colors.onSurfaceVariant,
          maxLines = 1,
        )
      }
      if (undoBatch != null && !vm.applying) {
        IconButton(onClick = vm::undoLast, modifier = Modifier.size(40.dp)) {
          Icon(
            Icons.Rounded.Undo,
            contentDescription = "Undo the last rename",
            modifier = Modifier.size(21.dp),
            tint = colors.onSurfaceVariant,
          )
        }
      }
      Box {
        IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
          Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = colors.onSurfaceVariant)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
          DropdownMenuItem(
            text = { Text("Choose files") },
            leadingIcon = if (vm.selectionMode == SelectionKind.FILES) {
              { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else {
              null
            },
            enabled = vm.selected.isEmpty() || vm.selectionMode == SelectionKind.FILES,
            onClick = {
              menu = false
              vm.switchSelection(SelectionKind.FILES)
            },
          )
          DropdownMenuItem(
            text = { Text("Choose folders") },
            leadingIcon = if (vm.selectionMode == SelectionKind.FOLDERS) {
              { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else {
              null
            },
            enabled = vm.selected.isEmpty() || vm.selectionMode == SelectionKind.FOLDERS,
            onClick = {
              menu = false
              vm.switchSelection(SelectionKind.FOLDERS)
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Change folder\u2026") },
            onClick = {
              menu = false
              onOpenFolders()
            },
          )
          DropdownMenuItem(
            text = { Text("Clear the list") },
            enabled = vm.folder != null,
            onClick = {
              menu = false
              vm.clearList()
            },
          )
          DropdownMenuItem(
            text = { Text("Undo last rename") },
            enabled = undoBatch != null && !vm.applying,
            onClick = {
              menu = false
              vm.undoLast()
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Settings and updates\u2026") },
            onClick = {
              menu = false
              onOpenSettings()
            },
          )
        }
      }
    }
  }
}

@Composable
private fun DividerBar(onDrag: (Float) -> Unit, onDragEnd: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Box(
    Modifier
      .fillMaxWidth()
      .height(20.dp)
      .pointerInput(Unit) {
        detectVerticalDragGestures(
          onDragEnd = onDragEnd,
          onDragCancel = onDragEnd,
          onVerticalDrag = { change, amount ->
            change.consume()
            onDrag(amount)
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier
        .width(52.dp)
        .height(4.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(colors.outlineVariant),
    )
  }
}

@Composable
private fun ToolsHeader(vm: RenameViewModel) {
  Row(
    Modifier
      .fillMaxWidth()
      .padding(start = 14.dp, end = 4.dp, top = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Caption("Tools")
    Spacer(Modifier.weight(1f))
    Text(
      "Reset",
      style = MaterialTheme.typography.labelMedium,
      color = if (vm.recipe.isEmpty) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
      } else {
        MaterialTheme.colorScheme.primary
      },
      modifier = Modifier
        .clickable(enabled = !vm.recipe.isEmpty, onClick = vm::resetRecipe)
        .padding(horizontal = 8.dp, vertical = 4.dp),
    )
    IconAction(Icons.Rounded.KeyboardArrowDown, "Collapse the tools", vm::toggleToolsCollapsed)
  }
}

@Composable
private fun CollapsedToolsBar(onExpand: () -> Unit) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth().clickable(onClick = onExpand),
  ) {
    Row(
      Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Caption("Tools")
      Spacer(Modifier.width(8.dp))
      Text(
        "Prefix, numbers, find and replace",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.weight(1f))
      Icon(
        Icons.Rounded.KeyboardArrowUp,
        contentDescription = "Open the tools",
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun Footer(vm: RenameViewModel, onShowSkipped: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val active = vm.activeCount
  val blocked = vm.blockedCount
  val unchanged = vm.rows.count { it.selected && it.unchanged }
  val folderSelection = vm.selectionMode == SelectionKind.FOLDERS
  val noun = if (folderSelection) "folder" else "file"
  val nouns = if (folderSelection) "folders" else "files"

  val headline = when {
    vm.applying -> "Renaming\u2026"
    active > 0 -> if (active == 1) "1 $noun ready" else "$active $nouns ready"
    vm.selected.isEmpty() -> "No $nouns selected"
    else -> "Nothing to change"
  }

  val details = buildList {
    if (blocked > 0) add("$blocked skipped: that name is taken or not allowed")
    if (unchanged > 0) add("$unchanged ${if (unchanged == 1) "keeps its name" else "keep their name"}")
    if (blocked == 0 && unchanged == 0 && active == 0 && vm.selected.isEmpty()) {
      add("Tick rows above, or use Select\u2026")
    }
    if (blocked == 0 && unchanged == 0 && active > 0 && !folderSelection && !vm.recipe.showFormat) {
      add("The extension is kept")
    }
  }.joinToString(" \u00B7 ")

  Surface(color = colors.surfaceContainer, shadowElevation = 8.dp) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
      if (vm.applying) {
        LinearProgressIndicator(
          progress = { vm.progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.height(6.dp))
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(headline, style = MaterialTheme.typography.titleSmall)
          if (details.isNotEmpty()) {
            Text(
              if (blocked > 0) "$details \u00B7 tap" else details,
              style = MaterialTheme.typography.labelSmall,
              color = if (blocked > 0) colors.error else colors.onSurfaceVariant,
              modifier = if (blocked > 0) {
                Modifier.clickable(onClick = onShowSkipped)
              } else {
                Modifier
              },
            )
          }
        }
        TextButton(
          onClick = vm::undoLast,
          enabled = !vm.applying && (vm.pendingBatch != null || vm.lastBatch != null),
        ) {
          Text("Undo")
        }
        Spacer(Modifier.width(4.dp))
        Button(
          onClick = vm::renameSelected,
          enabled = active > 0 && !vm.applying,
        ) {
          Text(
            when {
              vm.applying -> "Renaming\u2026"
              active == 1 -> "Rename 1 $noun"
              else -> "Rename $active $nouns"
            },
          )
        }
      }
    }
  }
}

private fun openUrl(context: Context, url: String) {
  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
