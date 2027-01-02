package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R

/**
 * Shows the current engine on a button. Tapping it opens a Material 3 Expressive menu of the [options], with a check on
 * the [selected] one. Picking an engine closes the menu and passes the choice to [onEngineSelect]. [label] gives the
 * text of each engine, and [menuOpen] says whether the menu is showing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <E> EngineButton(
    selected: E,
    options: List<E>,
    label: @Composable (E) -> String,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onEngineSelect: (E) -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onMenuOpenChange(true) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label(selected),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
            )
        }
        DropdownMenuPopup(
            expanded = menuOpen,
            onDismissRequest = { onMenuOpenChange(false) },
        ) {
            DropdownMenuGroup(
                shapes = MenuDefaults.groupShape(0, 1),
                contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
            ) {
                options.forEachIndexed { index, option ->
                    CheckableDropdownMenuItem(
                        text = { Text(label(option)) },
                        checked = option == selected,
                        onCheckedChange = {
                            onMenuOpenChange(false)
                            onEngineSelect(option)
                        },
                        shapes = MenuDefaults.itemShape(index, options.size),
                    )
                }
            }
        }
    }
}
