package tesler.will.hottubmanager.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tesler.will.hottubmanager.domain.model.IntervalUnit
import tesler.will.hottubmanager.domain.model.TaskSpec
import tesler.will.hottubmanager.domain.model.formatIntervalLabel

@Composable
fun EditTaskIntervalDialog(
    spec: TaskSpec,
    currentAmount: Int,
    currentUnit: IntervalUnit,
    onDismiss: () -> Unit,
    onSave: (Int, IntervalUnit) -> Unit
) {
    var amountText by remember(spec.taskType, currentAmount) {
        mutableStateOf(currentAmount.coerceIn(1, 365).toString())
    }
    var selectedUnit by remember(spec.taskType, currentUnit) {
        mutableStateOf(currentUnit)
    }

    val parsedAmount = amountText.toIntOrNull()?.takeIf { it in 1..365 }
    val isDifferentFromDefault =
        parsedAmount != spec.intervalAmount || selectedUnit != spec.intervalUnit

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Edit Schedule Interval")
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Repeat Every",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedAmount ?: 1) - 1).coerceAtLeast(1)
                            amountText = next.toString()
                        },
                        enabled = (parsedAmount ?: 1) > 1
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease interval")
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            val digits = input.filter(Char::isDigit).take(3)
                            amountText = digits
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.SemiBold
                        ),
                        isError = parsedAmount == null,
                        modifier = Modifier.width(88.dp)
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedAmount ?: 0) + 1).coerceAtMost(365)
                            amountText = next.toString()
                        },
                        enabled = (parsedAmount ?: 0) < 365
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase interval")
                    }
                }

                Text(
                    text = "Unit",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IntervalUnit.entries.forEach { unit ->
                        val chipLabel = unit.pluralLabel.replaceFirstChar(Char::uppercase)
                        FilterChip(
                            selected = selectedUnit == unit,
                            onClick = { selectedUnit = unit },
                            label = { Text(chipLabel) }
                        )
                    }
                }

                if (parsedAmount != null) {
                    Text(
                        text = "Schedule: ${formatIntervalLabel(parsedAmount, selectedUnit)} (Default: ${spec.intervalLabel})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Enter a number between 1 and 365.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isDifferentFromDefault) {
                    TextButton(
                        onClick = {
                            amountText = spec.intervalAmount.toString()
                            selectedUnit = spec.intervalUnit
                        }
                    ) {
                        Text("Reset to Default (${spec.intervalLabel})")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amount = parsedAmount ?: return@TextButton
                    onSave(amount, selectedUnit)
                },
                enabled = parsedAmount != null
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
