package com.finnuen.quickrename.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finnuen.quickrename.RenameViewModel
import com.finnuen.quickrename.rename.CaseMode
import com.finnuen.quickrename.rename.RenameRecipe
import com.finnuen.quickrename.rename.SpaceMode

/**
 * The lower pane: every control that changes names, packed into single rows where it can be.
 *
 * The always-used controls (clear, prefix, suffix, format) are open. Everything that is
 * switched off or empty is a single collapsed row: numbers when its switch is off, find and
 * replace when nothing is being found, words to remove when none are listed, and advanced.
 * That keeps the pane short enough to see the preview above it without scrolling.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipePanel(vm: RenameViewModel, modifier: Modifier = Modifier) {
  val recipe = vm.recipe
  var advanced by remember { mutableStateOf(false) }
  var nameOpen by remember { mutableStateOf(true) }
  var findOpen by remember { mutableStateOf(recipe.find.isNotEmpty()) }
  var wordsOpen by remember { mutableStateOf(recipe.deleteWords.isNotEmpty()) }
  var showWords by remember { mutableStateOf(false) }
  var wordDraft by remember { mutableStateOf("") }
  var insertInto by remember { mutableStateOf<((String) -> Unit)?>(null) }
  val register: (((String) -> Unit) -> Unit) = { insert -> insertInto = insert }

  fun addDeleteWord() {
    val word = wordDraft.trim()
    if (word.isEmpty()) return
    vm.updateRecipe { it.copy(deleteWords = (it.deleteWords + word).distinct()) }
    wordDraft = ""
  }

  Column(
    modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 14.dp)
      .padding(bottom = 14.dp),
  ) {
    // The two switches that apply to the whole name, in the order they are thought about:
    // whether the extension is part of the name, then whether the old name is kept.
    CompactSwitchRow(
      label = "Include the format",
      checked = recipe.showFormat,
      note = if (recipe.showFormat) {
        "Find, replace and words to remove also touch the extension (.zip \u2192 .cbz)."
      } else {
        null
      },
      onChange = { value -> vm.updateRecipe { it.copy(showFormat = value) } },
    )
    CompactSwitchRow(
      label = "Clear the current name",
      checked = recipe.clearName,
      onChange = { value -> vm.updateRecipe { it.copy(clearName = value) } },
    )
    SectionDivider()

    // Numbers: the switch is the dropdown. Off, the section is one row; on, the fields open.
    Row(
      Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Numbers", style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.width(8.dp))
      if (!recipe.numbering.enabled) {
        Text(
          "Off",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.weight(1f))
      Switch(
        checked = recipe.numbering.enabled,
        onCheckedChange = { value ->
          vm.updateRecipe { it.copy(numbering = it.numbering.copy(enabled = value)) }
        },
      )
    }
    if (recipe.numbering.enabled) {
      TwoFields(
        left = {
          NumberStepper("Digits", recipe.numbering.digits, min = 1, max = 6) { value ->
            vm.updateRecipe { it.copy(numbering = it.numbering.copy(digits = value)) }
          }
        },
        right = {
          NumberStepper("Start at", recipe.numbering.start) { value ->
            vm.updateRecipe { it.copy(numbering = it.numbering.copy(start = value)) }
          }
        },
      )
      Spacer(Modifier.height(6.dp))
      TwoFields(
        left = {
          NumberStepper("Step", recipe.numbering.step, min = 1) { value ->
            vm.updateRecipe { it.copy(numbering = it.numbering.copy(step = value)) }
          }
        },
        right = {
          CompactField(
            label = "Separator",
            value = recipe.numbering.separator,
            placeholder = "_",
            onValueChange = { value ->
              vm.updateRecipe { it.copy(numbering = it.numbering.copy(separator = value)) }
            },
            onFocusInsert = register,
          )
        },
      )
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectChip("Before the name", !recipe.numbering.atEnd) {
          vm.updateRecipe { it.copy(numbering = it.numbering.copy(atEnd = false)) }
        }
        SelectChip("After the name", recipe.numbering.atEnd) {
          vm.updateRecipe { it.copy(numbering = it.numbering.copy(atEnd = true)) }
        }
      }
      Spacer(Modifier.height(2.dp))
      Hint(
        "Example: " + if (recipe.numbering.atEnd) {
          "photo${recipe.numbering.separator}${recipe.numbering.format(0)}.jpg"
        } else {
          "${recipe.numbering.format(0)}${recipe.numbering.separator}photo.jpg"
        },
      )
      Spacer(Modifier.height(4.dp))
    }
    SectionDivider()

    Expander(
      title = "Name",
      summary = nameSummary(recipe),
      expanded = nameOpen,
      onToggle = { nameOpen = !nameOpen },
      action = {
        Text(
          "Saved words",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .clickable { showWords = true }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        )
      },
    ) {
      TwoFields(
        left = {
          CompactField(
            label = "Prefix",
            value = recipe.prefix,
            placeholder = "Holiday_",
            onValueChange = { value -> vm.updateRecipe { it.copy(prefix = value) } },
            onFocusInsert = register,
          )
        },
        right = {
          CompactField(
            label = "Suffix",
            value = recipe.suffix,
            placeholder = "_final",
            onValueChange = { value -> vm.updateRecipe { it.copy(suffix = value) } },
            onFocusInsert = register,
          )
        },
      )
      Spacer(Modifier.height(4.dp))
    }
    SectionDivider()

    Expander(
      title = "Find and replace",
      summary = findSummary(recipe),
      expanded = findOpen,
      onToggle = { findOpen = !findOpen },
    ) {
      TwoFields(
        left = {
          CompactField(
            label = "Find",
            value = recipe.find,
            placeholder = "IMG_",
            onValueChange = { value -> vm.updateRecipe { it.copy(find = value) } },
            onFocusInsert = register,
          )
        },
        right = {
          CompactField(
            label = "Replace with",
            value = recipe.replace,
            placeholder = "",
            onValueChange = { value -> vm.updateRecipe { it.copy(replace = value) } },
            onFocusInsert = register,
          )
        },
      )
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectChip("Regex", recipe.regex) { vm.updateRecipe { it.copy(regex = !it.regex) } }
        SelectChip("Match case", recipe.caseSensitive) {
          vm.updateRecipe { it.copy(caseSensitive = !it.caseSensitive) }
        }
      }
      Spacer(Modifier.height(4.dp))
    }
    SectionDivider()

    Expander(
      title = "Words to remove",
      summary = wordsSummary(recipe),
      expanded = wordsOpen,
      onToggle = { wordsOpen = !wordsOpen },
    ) {
      if (recipe.deleteWords.isEmpty()) {
        Hint("A word listed here is deleted from every name.")
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          recipe.deleteWords.forEach { word ->
            RemovableChip(word) {
              vm.updateRecipe { it.copy(deleteWords = it.deleteWords - word) }
            }
          }
        }
      }
      Spacer(Modifier.height(8.dp))
      Row(verticalAlignment = Alignment.Bottom) {
        CompactField(
          label = "Add a word",
          value = wordDraft,
          modifier = Modifier.weight(1f),
          placeholder = "the word to drop",
          onValueChange = { wordDraft = it },
          onFocusInsert = register,
        )
        Spacer(Modifier.width(4.dp))
        IconButton(
          onClick = { addDeleteWord() },
          modifier = Modifier.size(36.dp),
          enabled = wordDraft.isNotBlank(),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "Add the word", modifier = Modifier.size(20.dp))
        }
      }
      Spacer(Modifier.height(4.dp))
    }
    SectionDivider()

    Expander(
      title = "Advanced",
      summary = "Case, spaces, folders, tokens",
      expanded = advanced,
      onToggle = { advanced = !advanced },
    ) {
      Caption("Letter case")
      Spacer(Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        CaseMode.entries.forEach { mode ->
          SelectChip(caseLabel(mode), recipe.caseMode == mode) {
            vm.updateRecipe { it.copy(caseMode = mode) }
          }
        }
      }
      Spacer(Modifier.height(10.dp))
      Caption("Spaces")
      Spacer(Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        SpaceMode.entries.forEach { mode ->
          SelectChip(spaceLabel(mode), recipe.spaceMode == mode) {
            vm.updateRecipe { it.copy(spaceMode = mode) }
          }
        }
      }
      Spacer(Modifier.height(10.dp))
      CompactSwitchRow(
        label = "Include subfolders",
        checked = vm.includeSubfolders,
        onChange = vm::updateIncludeSubfolders,
      )
      CompactSwitchRow(
        label = "Show hidden files",
        checked = vm.showHidden,
        note = "Names starting with a dot are included.",
        onChange = vm::updateShowHidden,
      )
      Spacer(Modifier.height(8.dp))
      Hint("{date} and {time} come from the file's own date; {name} is the edited name; {ext} is the extension without its dot.")
      Spacer(Modifier.height(4.dp))
    }
  }

  if (showWords) {
    SavedWordsSheet(
      words = vm.savedWords,
      onInsert = { word ->
        (insertInto ?: { wordDraft += it }).invoke(word)
      },
      onAdd = vm::addSavedWord,
      onRename = { old, new -> vm.replaceSavedWord(old, new) },
      onRemove = vm::removeSavedWord,
      onDismiss = { showWords = false },
    )
  }
}

/**
 * A section folded into one row. The summary is only shown while it is closed, because the
 * open section already shows the same thing and repeating it costs the line it saved.
 */
@Composable
private fun Expander(
  title: String,
  summary: String,
  expanded: Boolean,
  onToggle: () -> Unit,
  action: (@Composable () -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  Column {
    Row(
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onToggle)
        .padding(vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.width(8.dp))
      if (!expanded) {
        Text(
          summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      } else {
        Spacer(Modifier.weight(1f))
      }
      action?.invoke()
      Icon(
        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        contentDescription = if (expanded) "Collapse $title" else "Open $title",
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (expanded) {
      Spacer(Modifier.height(2.dp))
      content()
    }
  }
}

@Composable
private fun SectionDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(vertical = 1.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
  )
}

@Composable
private fun CompactSwitchRow(
  label: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  note: String? = null,
) {
  Row(
    Modifier
      .fillMaxWidth()
      .clickable { onChange(!checked) }
      .padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.bodyMedium)
      if (note != null) {
        Hint(note)
      }
    }
    Switch(checked = checked, onCheckedChange = onChange)
  }
}

@Composable
private fun Hint(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
  Surface(
    shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
  ) {
    Row(
      Modifier.padding(start = 8.dp, end = 2.dp, top = 1.dp, bottom = 1.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.labelMedium)
      IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
        Icon(
          Icons.Rounded.Close,
          contentDescription = "Remove $label",
          modifier = Modifier.size(14.dp),
        )
      }
    }
  }
}

private fun findSummary(recipe: RenameRecipe): String =
  if (recipe.find.isEmpty()) {
    "Off"
  } else {
    "\"${recipe.find}\" \u2192 \"${recipe.replace}\""
  }

private fun nameSummary(recipe: RenameRecipe): String = when {
  recipe.prefix.isEmpty() && recipe.suffix.isEmpty() -> "None"
  recipe.prefix.isNotEmpty() && recipe.suffix.isNotEmpty() ->
    "\"${recipe.prefix}\" \u2026 \"${recipe.suffix}\""
  recipe.prefix.isNotEmpty() -> "\"${recipe.prefix}\" \u2026"
  else -> "\u2026 \"${recipe.suffix}\""
}

private fun wordsSummary(recipe: RenameRecipe): String = when (recipe.deleteWords.size) {
  0 -> "None"
  1 -> "1 word"
  else -> "${recipe.deleteWords.size} words"
}

private fun caseLabel(mode: CaseMode): String = when (mode) {
  CaseMode.KEEP -> "Keep"
  CaseMode.UPPER -> "UPPER"
  CaseMode.LOWER -> "lower"
  CaseMode.TITLE -> "Title Case"
}

private fun spaceLabel(mode: SpaceMode): String = when (mode) {
  SpaceMode.KEEP -> "Keep"
  SpaceMode.TRIM -> "Trim ends"
  SpaceMode.COLLAPSE -> "Tighten"
  SpaceMode.UNDERSCORE -> "Underscores"
  SpaceMode.REMOVE -> "Remove"
}
