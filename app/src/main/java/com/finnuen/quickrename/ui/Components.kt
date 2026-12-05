package com.finnuen.quickrename.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Small caption used above fields and section titles. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
  Text(
    text.uppercase(),
    modifier = modifier,
    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/**
 * A text field sized for the tools pane. `onFocusInsert` hands the focused field's own
 * insert function upward, so a saved word lands at the caret of the field being edited
 * instead of at the end of some other field.
 */
@Composable
fun CompactField(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  keyboardType: KeyboardType = KeyboardType.Text,
  enabled: Boolean = true,
  onValueChange: (String) -> Unit,
  onFocusInsert: (((word: String) -> Unit) -> Unit)? = null,
) {
  var text by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
  // Only follow changes made elsewhere (Reset, a saved word inserted by another field):
  // while the user types the values already agree, so the caret does not jump.
  LaunchedEffect(value) {
    if (text.text != value) text = TextFieldValue(value, TextRange(value.length))
  }
  var focused by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme

  Column(modifier) {
    Caption(label)
    Spacer(Modifier.height(2.dp))
    BasicTextField(
      value = text,
      onValueChange = { next ->
        text = next
        onValueChange(next.text)
      },
      singleLine = true,
      enabled = enabled,
      textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
      cursorBrush = SolidColor(colors.primary),
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 34.dp)
        .onFocusChanged { focus ->
          focused = focus.isFocused
          if (focus.isFocused && onFocusInsert != null) {
            onFocusInsert { word ->
              val at = text.selection.start.coerceIn(0, text.text.length)
              val next = text.text.substring(0, at) + word + text.text.substring(at)
              text = TextFieldValue(next, TextRange(at + word.length))
              onValueChange(next)
            }
          }
        },
      decorationBox = { inner ->
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (enabled) colors.surfaceContainerLow else colors.surfaceContainer,
          border = BorderStroke(
            1.dp,
            if (focused) colors.primary else colors.outlineVariant.copy(alpha = 0.8f),
          ),
        ) {
          Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (text.text.isEmpty() && placeholder.isNotEmpty()) {
              Text(
                placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            inner()
          }
        }
      },
    )
  }
}

/**
 * A number field with a decrement and an increment button inside its own box, so a value can
 * be nudged without the keyboard. The arrows clamp at [min] and [max]; typed digits outside
 * the range are ignored until they become valid.
 */
@Composable
fun NumberStepper(
  label: String,
  value: Int,
  modifier: Modifier = Modifier,
  min: Int = 0,
  max: Int = 999999,
  onChange: (Int) -> Unit,
) {
  var text by remember { mutableStateOf(value.toString()) }
  LaunchedEffect(value) {
    if (text != value.toString()) text = value.toString()
  }
  val colors = MaterialTheme.colorScheme

  Column(modifier) {
    Caption(label)
    Spacer(Modifier.height(2.dp))
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = colors.surfaceContainerLow,
      border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.8f)),
    ) {
      Row(
        Modifier
          .fillMaxWidth()
          .heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StepArrow(
          glyph = "<",
          description = "Decrease $label",
          enabled = value > min,
        ) { onChange((value - 1).coerceAtLeast(min)) }
        BasicTextField(
          value = text,
          onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(6)
            text = digits
            digits.toIntOrNull()?.let { parsed ->
              if (parsed in min..max) onChange(parsed)
            }
          },
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = colors.onSurface,
            textAlign = TextAlign.Center,
          ),
          cursorBrush = SolidColor(colors.primary),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(1f),
        )
        StepArrow(
          glyph = ">",
          description = "Increase $label",
          enabled = value < max,
        ) { onChange((value + 1).coerceAtMost(max)) }
      }
    }
  }
}

@Composable
private fun StepArrow(
  glyph: String,
  description: String,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(32.dp)
      .clickable(enabled = enabled, onClick = onClick)
      .clearAndSetSemantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      glyph,
      style = MaterialTheme.typography.titleMedium,
      color = if (enabled) {
        MaterialTheme.colorScheme.primary
      } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
      },
    )
  }
}

@Composable
fun SelectChip(
  label: String,
  selected: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
    modifier = modifier,
  )
}

@Composable
fun IconAction(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  description: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  androidx.compose.material3.IconButton(onClick = onClick, modifier = modifier.size(34.dp)) {
    Icon(
      icon,
      contentDescription = description,
      modifier = Modifier.size(19.dp),
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** Lays two compact fields side by side with a small gap. */
@Composable
fun TwoFields(left: @Composable () -> Unit, right: @Composable () -> Unit) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Box(Modifier.weight(1f)) { left() }
    Box(Modifier.weight(1f)) { right() }
  }
}
