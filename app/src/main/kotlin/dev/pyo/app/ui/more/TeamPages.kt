package dev.pyo.app.ui.more

import dev.pyo.app.ui.icons.Ph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.Member
import dev.pyo.app.data.Session
import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.PyoDialog
import dev.pyo.app.ui.components.PyoGhostButton
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Field
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.databases.ChoiceDialog
import dev.pyo.app.ui.databases.DbField
import dev.pyo.app.ui.databases.canAdmin
import dev.pyo.app.ui.databases.role
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Members and teams: invite, change roles, remove, and create or rename a
// team. Owners and admins change members. Only owners delete a team.

object MoreRoutes {
    const val MEMBERS = "more/members"
    const val TEAMS = "more/teams"
}

val Roles = listOf("owner", "admin", "developer", "viewer")

fun NavGraphBuilder.teamPages() {
    composable(MoreRoutes.MEMBERS) { MembersScreen() }
    composable(MoreRoutes.TEAMS) { TeamsScreen() }
}

@Composable
private fun MembersScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val actions = rememberActions()
    val admin = canAdmin(snap.role(team, snap.user.email))
    val members = snap.members.filter { it.teamId == team }.sortedWith(compareBy({ Roles.indexOf(it.role) }, { it.email.lowercase() }))
    var inviting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Member?>(null) }
    var removing by remember { mutableStateOf<Member?>(null) }

    Screen(
        title = "Members",
        subtitle = snap.team(team)?.name,
        onBack = { nav.popBackStack() },
    ) {
        item {
            Section("People", action = if (admin) "Invite" else null, onAction = { inviting = true }) {
                if (members.isEmpty()) Empty("No members yet")
                members.forEachIndexed { i, m ->
                    val pending = m.status != "active"
                    ListRow(
                        title = m.name.ifBlank { m.email },
                        tags = listOfNotNull(
                            m.email.takeIf { m.name.isNotBlank() && it.isNotBlank() },
                            humanize(m.role),
                            if (pending) "Invite pending" else m.joinedAt.takeIf { it > 0 }?.let { "Joined ${ago(it)}" },
                        ).map { it to Tone.Neutral }.ifEmpty { null },
                        leading = { StatusDot(if (pending) "pending" else "running") },
                        chevron = admin,
                        divider = i < members.lastIndex,
                        onClick = if (admin) ({ editing = m }) else null,
                    )
                }
            }
        }
        item {
            Text(
                "Owners can do everything. Admins manage members and settings. Developers deploy. Viewers only look.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (inviting) InviteDialog(onDismiss = { inviting = false }) { email, role ->
        inviting = false
        actions.run("inviteMember", buildJsonObject {
            put("id", Session.newId("mem"))
            put("teamId", team)
            put("email", email)
            put("role", role)
        }, success = "Invite sent to $email")
    }
    editing?.let { m ->
        val isSelf = m.email.equals(snap.user.email, ignoreCase = true)
        RoleDialog(
            member = m,
            canEdit = !isSelf,
            onDismiss = { editing = null },
            onRole = { role ->
                editing = null
                actions.run("updateMemberRole", buildJsonObject {
                    put("id", m.id)
                    put("role", role)
                }, success = "Role changed")
            },
            onRemove = {
                editing = null
                removing = m
            },
        )
    }
    removing?.let { m ->
        ConfirmDialog(
            title = if (m.status == "active") "Remove ${m.name.ifBlank { m.email }}?" else "Revoke the invite?",
            body = if (m.status == "active") "They lose access to this team. Their past changes stay." else "The invite link stops working.",
            confirm = if (m.status == "active") "Remove" else "Revoke",
            danger = true,
            onConfirm = {
                removing = null
                actions.run("removeMember", buildJsonObject { put("id", m.id) }, success = "Done")
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun InviteDialog(onDismiss: () -> Unit, onInvite: (email: String, role: String) -> Unit) {
    var email by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("developer") }
    var picking by remember { mutableStateOf(false) }
    val valid = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())
    PyoDialog(
        onDismiss = onDismiss,
        title = { Text("Invite someone") },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DbField("Email", email, { email = it })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Role: ${humanize(role)}", modifier = Modifier.weight(1f))
                    TextButton(onClick = { picking = true }) { Text("Change") }
                }
            }
        },
        confirmButton = {
            PyoButton(small = true, onClick = { onInvite(email.trim(), role) }, enabled = valid) { Text("Invite") }
        },
        dismissButton = { PyoGhostButton(small = true, onClick = onDismiss) { Text("Cancel") } },
    )
    if (picking) ChoiceDialog(
        title = "Role",
        options = Roles.map { it to humanize(it) },
        selected = role,
        onPick = { role = it; picking = false },
        onDismiss = { picking = false },
    )
}

@Composable
private fun RoleDialog(
    member: Member,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onRole: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var role by remember(member.id) { mutableStateOf(member.role) }
    var picking by remember { mutableStateOf(false) }
    PyoDialog(
        onDismiss = onDismiss,
        title = { Text(member.name.ifBlank { member.email }) },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Email", member.email.ifBlank { "None" }, divider = false)
                if (canEdit) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Role: ${humanize(role)}", modifier = Modifier.weight(1f))
                    TextButton(onClick = { picking = true }) { Text("Change") }
                }
                if (!canEdit) Tag("This is you")
            }
        },
        confirmButton = {
            if (canEdit && role != member.role) PyoButton(small = true, onClick = { onRole(role) }) { Text("Save role") }
        },
        dismissButton = {
            Row {
                if (canEdit) PyoGhostButton(small = true, onClick = onRemove) {
                    Text(if (member.status == "active") "Remove" else "Revoke", color = PyoColors.Red)
                }
                PyoGhostButton(small = true, onClick = onDismiss) { Text("Close", color = PyoColors.Muted) }
            }
        },
    )
    if (picking) ChoiceDialog(
        title = "Role",
        options = Roles.map { it to humanize(it) },
        selected = role,
        onPick = { role = it; picking = false },
        onDismiss = { picking = false },
    )
}

@Composable
private fun TeamsScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val actions = rememberActions()
    val current = snap.team(team)
    val owner = snap.role(team, snap.user.email) == "owner"
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var name by remember(current?.id) { mutableStateOf(current?.name.orEmpty()) }

    Screen(title = "Teams", onBack = { nav.popBackStack() }) {
        item {
            Section("Teams", action = "New", onAction = { creating = true }) {
                snap.teams.forEachIndexed { i, t ->
                    ListRow(
                        title = t.name.ifBlank { t.slug },
                        subtitle = if (t.id == team) "Open now" else null,
                        trailing = { if (t.id == team) Tag("Open") },
                        divider = i < snap.teams.lastIndex,
                    )
                }
            }
        }
        if (current != null) item {
            Section("This team") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Name", name, { name = it })
                    PyoButton(
                        onClick = {
                            actions.run("updateTeam", buildJsonObject {
                                put("id", current.id)
                                put("name", name.trim())
                            }, success = "Team renamed")
                        },
                        enabled = name.isNotBlank() && name.trim() != current.name && canAdmin(snap.role(team, snap.user.email)),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save name") }
                }
            }
        }
        if (owner && current != null) item {
            Section("Danger") {
                ListRow(
                    title = "Delete team",
                    subtitle = "Deletes its projects, services, databases and backups.",
                    icon = Ph.Trash,
                    divider = false,
                    onClick = { deleting = true },
                )
            }
        }
        item {
            Notice("Creating a team makes you its owner. Deleting one can't be undone.", PyoColors.Amber)
        }
    }

    if (creating) {
        var newName by remember { mutableStateOf("") }
        PyoDialog(
            onDismiss = { creating = false },
            title = { Text("New team") },
            content = { DbField("Name", newName, { newName = it }) },
            confirmButton = {
                PyoButton(small = true, 
                    onClick = {
                        creating = false
                        actions.run("createTeam", buildJsonObject {
                            put("id", Session.newId("team"))
                            put("name", newName.trim())
                        }, success = "Team created")
                    },
                    enabled = newName.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = { PyoGhostButton(small = true, onClick = { creating = false }) { Text("Cancel") } },
        )
    }
    if (deleting && current != null) ConfirmDialog(
        title = "Delete ${current.name}?",
        body = "Everything in the team is deleted, including its databases and backups. This can't be undone.",
        confirm = "Delete team",
        danger = true,
        onConfirm = {
            deleting = false
            actions.run("deleteTeam", buildJsonObject { put("id", current.id) }, success = "Team deleted", done = { nav.popBackStack() })
        },
        onDismiss = { deleting = false },
    )
}
