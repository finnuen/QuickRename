package com.finnuen.quickrename.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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

/**
 * The saved-word list, kept as a sheet over the tools pane so the list and the fields stay
 * visible behind it. Tap inserts at the caret of the field that was last focused; the sheet
 * closes once it has, because the user's next move is to look at the preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedWordsSheet(
  words: List<String>,
  onInsert: (String) -> Unit,
  onAdd: (String) -> Unit,
  onRename: (String, String) -> Unit,
  onRemove: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var draft by remember { mutableStateOf("") }
  var editing by remember { mutableStateOf<String?>(null) }
  var editText by remember { mutableStateOf("") }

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
      Text("Saved words", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(2.dp))
      Text(
        "Tap one to put it where the cursor is. They are kept between launches.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(10.dp))
      Row(verticalAlignment = Alignment.Bottom) {
        CompactField(
          label = "New word",
          value = draft,
          modifier = Modifier.weight(1f),
          placeholder = "e.g. IMG_",
          onValueChange = { draft = it },
        )
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            onAdd(draft)
            draft = ""
          },
          enabled = draft.isNotBlank(),
          contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Text("Save")
        }
      }
      Spacer(Modifier.height(10.dp))
      if (words.isEmpty()) {
        Text(
          "No saved words yet. Save the pieces you type often — a prefix, a project code, a word you always delete.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(
          Modifier
            .heightIn(max = 340.dp)
            .verticalScroll(rememberScrollState()),
        ) {
          words.forEach { word ->
            if (editing == word) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                CompactField(
                  label = "Rename word",
                  value = editText,
                  modifier = Modifier.weight(1f),
                  onValueChange = { editText = it },
                )
                IconButton(
                  onClick = {
                    onRename(word, editText)
                    editing = null
                  },
                  enabled = editText.isNotBlank(),
                ) {
                  Icon(Icons.Rounded.Check, contentDescription = "Keep the new word")
                }
                TextButton(onClick = { editing = null }) { Text("Cancel") }
              }
            } else {
              Row(
                Modifier
                  .fillMaxWidth()
                  .clickable {
                    onInsert(word)
                    onDismiss()
                  }
                  .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  word,
                  modifier = Modifier.weight(1f),
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                  onClick = {
                    editing = word
                    editText = word
                  },
                  modifier = Modifier.size(36.dp),
                ) {
                  Icon(
                    Icons.Outlined.Edit,
                    contentDescription = "Rename $word",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { onRemove(word) }, modifier = Modifier.size(36.dp)) {
                  Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Delete $word",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onDismiss) { Text("Done") }
      }
    }
  }
}
