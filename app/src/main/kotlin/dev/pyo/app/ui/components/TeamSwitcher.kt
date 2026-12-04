package dev.pyo.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.launch

/** The team on screen and its Pyo, with a menu to open another team. Used as a tab's title. */
@Composable
fun TeamSwitcher() {
    val session = LocalSession.current
    val snap = snapshot()
    val current = teamId()
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val team = snap.team(current)
    Box {
        Row(
            Modifier.clickable { open = true }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(team?.name ?: "Team", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(session.account.label, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted, maxLines = 1)
            }
            Icon(Icons.Outlined.UnfoldMore, "Switch team", tint = PyoColors.Faint, modifier = Modifier.padding(start = 4.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = PyoColors.CardRaised) {
            snap.teams.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t.name) },
                    trailingIcon = { if (t.id == current) Icon(Icons.Outlined.Check, null, tint = PyoColors.Text) },
                    onClick = {
                        open = false
                        scope.launch { session.openTeam(t.id) }
                    },
                )
            }
        }
    }
}
