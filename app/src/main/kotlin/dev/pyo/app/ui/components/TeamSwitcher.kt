package dev.pyo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pyo.app.ui.databases.role
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.more.MoreRoutes
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.launch

/**
 * The team on screen, as the dashboard's sidebar switcher shows it: the
 * team's initial on a disc, its name and a caret, in one pill. The account
 * it belongs to is in the menu's heading. Used as a tab's title.
 */
@Composable
fun TeamSwitcher() {
    val session = LocalSession.current
    val nav = LocalNav.current
    val snap = snapshot()
    val current = teamId()
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val team = snap.team(current)
    Box {
        Row(
            Modifier
                .height(44.dp)
                .clip(CircleShape)
                .background(if (open) PyoColors.Accent else PyoColors.Card)
                .border(1.dp, if (open) PyoColors.Input else PyoColors.Border, CircleShape)
                .clickable(role = Role.Button) { open = true }
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamAvatar(team?.name ?: "?", size = 30)
            Spacer(Modifier.width(9.dp))
            Text(
                team?.name ?: "Team",
                style = MaterialTheme.typography.titleMedium,
                color = PyoColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Ph.CaretUpDown,
                contentDescription = "Switch team",
                tint = PyoColors.Muted,
                modifier = Modifier.padding(start = 5.dp).size(14.dp),
            )
        }
        PyoMenu(expanded = open, onDismiss = { open = false }) {
            PyoMenuLabel("Teams", trailing = session.account.label)
            snap.teams.forEach { t ->
                PyoMenuItem(
                    text = t.name,
                    leading = { TeamAvatar(t.name) },
                    hint = snap.role(t.id, snap.user.email)?.let { humanize(it) },
                    current = t.id == current,
                    onClick = {
                        open = false
                        scope.launch { session.openTeam(t.id) }
                    },
                )
            }
            PyoMenuSeparator()
            PyoMenuItem(
                text = "Create team",
                leading = { QuietIcon(Ph.Plus) },
                onClick = { open = false; nav.navigate(MoreRoutes.TEAMS) },
            )
            PyoMenuItem(
                text = "Team settings",
                leading = { QuietIcon(Ph.Gear) },
                onClick = { open = false; nav.navigate(MoreRoutes.TEAMS) },
            )
        }
    }
}

/** A quiet menu icon, centred where a team's disc would be. */
@Composable
private fun QuietIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = PyoColors.Muted, modifier = Modifier.size(15.dp))
    }
}
