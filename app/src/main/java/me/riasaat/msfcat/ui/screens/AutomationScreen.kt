package me.riasaat.msfcat.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.riasaat.msfcat.data.ArtifactKind
import me.riasaat.msfcat.data.RcScript
import me.riasaat.msfcat.data.Workflow
import me.riasaat.msfcat.data.WorkflowRunState
import me.riasaat.msfcat.data.WorkflowStep
import me.riasaat.msfcat.data.WorkflowStepType
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun AutomationScreen(
    scripts: List<RcScript>,
    onAddScript: (name: String, body: String) -> Unit,
    onUpdateScript: (id: String, name: String, body: String) -> Unit,
    onDeleteScript: (id: String) -> Unit,
    onRunInConsole: suspend (body: String) -> String,
    workflows: List<Workflow>,
    onSaveWorkflow: (Workflow) -> Unit,
    onDeleteWorkflow: (id: String) -> Unit,
    workflowRun: WorkflowRunState?,
    onRunWorkflow: (Workflow) -> Unit,
    onClearRun: () -> Unit,
    onImport: suspend (kind: ArtifactKind, relativePath: String, content: String) -> String
) {
    var subTab by remember { mutableStateOf(0) }
    val tabs = listOf("Scripts", "Workflows", "Import")

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0F111A)).padding(16.dp)
    ) {
        Text("AUTOMATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text("Resource scripts, workflows & custom artifacts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Spacer(Modifier.height(12.dp))

        TabRow(selectedTabIndex = subTab, containerColor = Color(0xFF161A2A), contentColor = MaterialTheme.colorScheme.primary) {
            tabs.forEachIndexed { i, t ->
                Tab(selected = subTab == i, onClick = { subTab = i }, text = { Text(t, fontSize = 12.sp, fontWeight = FontWeight.Bold) })
            }
        }
        Spacer(Modifier.height(12.dp))

        when (subTab) {
            0 -> ScriptsTab(scripts, onAddScript, onUpdateScript, onDeleteScript, onRunInConsole)
            1 -> WorkflowsTab(workflows, scripts, onSaveWorkflow, onDeleteWorkflow, workflowRun, onRunWorkflow, onClearRun)
            else -> ImportTab(onImport)
        }
    }
}

/* ----------------------------- Scripts ----------------------------- */

@Composable
private fun ScriptsTab(
    scripts: List<RcScript>,
    onAddScript: (String, String) -> Unit,
    onUpdateScript: (String, String, String) -> Unit,
    onDeleteScript: (String) -> Unit,
    onRunInConsole: suspend (String) -> String
) {
    val coroutineScope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<RcScript?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var runOutput by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        Button(onClick = { creatingNew = true }, shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp)); Text("New Script", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        if (scripts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No saved resource scripts yet. Tap New Script.", color = Color.Gray, fontSize = 13.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(scripts) { s ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131623)),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2B314E), RoundedCornerShape(12.dp))) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.name, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(s.body.lines().firstOrNull().orEmpty().ifBlank { "(empty)" },
                                        color = Color.Gray, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                                }
                                IconButton(onClick = { editing = s }) { Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF82B1FF)) }
                                IconButton(onClick = { onDeleteScript(s.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFE57373)) }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = {
                                running = true; runOutput = null
                                coroutineScope.launch { val r = onRunInConsole(s.body); running = false; runOutput = r }
                            }, enabled = !running, shape = RoundedCornerShape(8.dp)) {
                                if (running) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp)); Text("Run in console", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingNew) ScriptEditorDialog(null, { creatingNew = false }, { n, b -> onAddScript(n, b); creatingNew = false }, null)
    editing?.let { s ->
        ScriptEditorDialog(s, { editing = null }, { n, b -> onUpdateScript(s.id, n, b); editing = null }, { onDeleteScript(s.id); editing = null })
    }
    runOutput?.let { out -> OutputDialog("Script Output", out) { runOutput = null } }
}

@Composable
private fun ScriptEditorDialog(initial: RcScript?, onDismiss: () -> Unit, onSave: (String, String) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var body by remember { mutableStateOf(initial?.body ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Script" else "Edit Script") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Commands (one per line)") },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.fillMaxWidth().height(220.dp))
            }
        },
        confirmButton = { Button(onClick = { onSave(name.trim(), body) }, enabled = body.isNotBlank()) { Text("Save") } },
        dismissButton = {
            Row {
                if (onDelete != null) { TextButton(onClick = onDelete) { Text("Delete", color = Color(0xFFE57373)) }; Spacer(Modifier.width(8.dp)) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

/* ----------------------------- Workflows ----------------------------- */

@Composable
private fun WorkflowsTab(
    workflows: List<Workflow>,
    scripts: List<RcScript>,
    onSaveWorkflow: (Workflow) -> Unit,
    onDeleteWorkflow: (String) -> Unit,
    workflowRun: WorkflowRunState?,
    onRunWorkflow: (Workflow) -> Unit,
    onClearRun: () -> Unit
) {
    var editing by remember { mutableStateOf<Workflow?>(null) }

    Column(Modifier.fillMaxSize()) {
        Button(onClick = { editing = Workflow(UUID.randomUUID().toString(), "", emptyList()) }, shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp)); Text("New Workflow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))

        workflowRun?.let { run ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101A1C)),
                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF4DB6AC).copy(alpha = 0.5f), RoundedCornerShape(12.dp))) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (run.status == "RUNNING") { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF4DB6AC)); Spacer(Modifier.width(8.dp)) }
                        Text("${run.workflowName} â€” ${run.currentStep}/${run.total} (${run.status})",
                            color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        TextButton(onClick = onClearRun) { Text("Dismiss", fontSize = 11.sp) }
                    }
                    Box(Modifier.fillMaxWidth().heightIn(max = 160.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF0A0E0F)).verticalScroll(rememberScrollState()).padding(8.dp)) {
                        Text(run.log.joinToString("\n"), color = Color(0xFF9CCC65), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (workflows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No workflows yet. Tap New Workflow.", color = Color.Gray, fontSize = 13.sp) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(workflows) { w ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131623)),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2B314E), RoundedCornerShape(12.dp))) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(w.name.ifBlank { "(unnamed)" }, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("${w.steps.size} step(s)", color = Color.Gray, fontSize = 11.sp)
                                }
                                IconButton(onClick = { editing = w }) { Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF82B1FF)) }
                                IconButton(onClick = { onDeleteWorkflow(w.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFE57373)) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = { onRunWorkflow(w) }, enabled = w.steps.isNotEmpty() && workflowRun?.status != "RUNNING",
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)), shape = RoundedCornerShape(8.dp)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp)); Text("Run", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { wf ->
        WorkflowEditorDialog(wf, scripts, onDismiss = { editing = null }, onSave = { onSaveWorkflow(it); editing = null })
    }
}

@Composable
private fun WorkflowEditorDialog(initial: Workflow, scripts: List<RcScript>, onDismiss: () -> Unit, onSave: (Workflow) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    val steps = remember { mutableStateListOf<WorkflowStep>().apply { addAll(initial.steps) } }
    var addingStep by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Workflow") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Workflow name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Steps (run in order)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                steps.forEachIndexed { i, st ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A1F30)).padding(8.dp)) {
                        Text("${i + 1}. ${st.type} ${st.modulePath}${if (st.scriptId.isNotBlank()) "script" else ""}",
                            color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        IconButton(onClick = { steps.removeAt(i) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFFE57373), modifier = Modifier.size(16.dp))
                        }
                    }
                }
                OutlinedButton(onClick = { addingStep = true }, shape = RoundedCornerShape(8.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Add step", fontSize = 11.sp)
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(initial.copy(name = name.trim().ifBlank { "workflow" }, steps = steps.toList())) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (addingStep) {
        StepEditorDialog(scripts, onDismiss = { addingStep = false }, onAdd = { steps.add(it); addingStep = false })
    }
}

@Composable
private fun StepEditorDialog(scripts: List<RcScript>, onDismiss: () -> Unit, onAdd: (WorkflowStep) -> Unit) {
    var type by remember { mutableStateOf(WorkflowStepType.EXPLOIT) }
    var typeMenu by remember { mutableStateOf(false) }
    var modulePath by remember { mutableStateOf("") }
    var optionsText by remember { mutableStateOf("") }
    var targetIp by remember { mutableStateOf("") }
    var commandsText by remember { mutableStateOf("") }
    var scriptId by remember { mutableStateOf("") }
    var scriptMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add step") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Box {
                    OutlinedButton(onClick = { typeMenu = true }, shape = RoundedCornerShape(8.dp)) { Text("Type: $type", fontSize = 12.sp) }
                    DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        WorkflowStepType.values().forEach { t -> DropdownMenuItem(text = { Text(t.name) }, onClick = { type = t; typeMenu = false }) }
                    }
                }
                when (type) {
                    WorkflowStepType.EXPLOIT, WorkflowStepType.AUXILIARY, WorkflowStepType.POST -> {
                        OutlinedTextField(value = modulePath, onValueChange = { modulePath = it },
                            label = { Text("module path (e.g. exploit/...)") }, singleLine = true,
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.fillMaxWidth())
                        if (type == WorkflowStepType.EXPLOIT)
                            OutlinedTextField(value = targetIp, onValueChange = { targetIp = it }, label = { Text("Target (RHOSTS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = optionsText, onValueChange = { optionsText = it },
                            label = { Text("options KEY=VALUE (one per line)") },
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.fillMaxWidth().height(96.dp))
                    }
                    WorkflowStepType.COMMANDS -> {
                        OutlinedTextField(value = commandsText, onValueChange = { commandsText = it },
                            label = { Text("commands (one per line, on last session)") },
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.fillMaxWidth().height(120.dp))
                    }
                    WorkflowStepType.SCRIPT -> {
                        Box {
                            OutlinedButton(onClick = { scriptMenu = true }, shape = RoundedCornerShape(8.dp)) {
                                Text(scripts.find { it.id == scriptId }?.name ?: "Choose saved script", fontSize = 12.sp)
                            }
                            DropdownMenu(expanded = scriptMenu, onDismissRequest = { scriptMenu = false }) {
                                scripts.forEach { s -> DropdownMenuItem(text = { Text(s.name) }, onClick = { scriptId = s.id; scriptMenu = false }) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val opts = optionsText.split("\n").mapNotNull { line ->
                    val i = line.indexOf('='); if (i > 0) line.substring(0, i).trim() to line.substring(i + 1).trim() else null
                }.toMap()
                onAdd(WorkflowStep(
                    type = type,
                    modulePath = modulePath.trim(),
                    options = opts,
                    targetIp = targetIp.trim(),
                    commands = commandsText.split("\n").map { it.trim() }.filter { it.isNotEmpty() },
                    scriptId = scriptId
                ))
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/* ----------------------------- Import ----------------------------- */

@Composable
private fun ImportTab(onImport: suspend (ArtifactKind, String, String) -> String) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(ArtifactKind.AUX_MODULE) }
    var kindMenu by remember { mutableStateOf(false) }
    var path by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<String?>(null) }

    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.openInputStream(uri)?.use { content = it.readBytes().toString(Charsets.UTF_8) } } catch (_: Exception) {}
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Import a custom module / plugin / script / payload onto the MSF host (writes to ~/.msf4 via a <ruby> block, then reload).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { kindMenu = true }, shape = RoundedCornerShape(8.dp)) { Text("Kind: $kind", fontSize = 12.sp) }
            DropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                ArtifactKind.values().forEach { k -> DropdownMenuItem(text = { Text(k.name) }, onClick = { kind = k; kindMenu = false }) }
            }
        }
        OutlinedTextField(value = path, onValueChange = { path = it },
            label = { Text("name / relative path (no .rb), e.g. custom/my_scanner") }, singleLine = true,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { openDoc.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(8.dp)) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Load .rb file", fontSize = 11.sp)
            }
        }
        OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Ruby source") },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp), modifier = Modifier.fillMaxWidth().height(240.dp))
        Button(
            onClick = {
                busy = true; output = null
                val k = kind; val p = path; val c = content
                coroutineScope.launch { val r = onImport(k, p, c); busy = false; output = r }
            },
            enabled = !busy && path.isNotBlank() && content.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828), contentColor = Color.White),
            shape = RoundedCornerShape(8.dp)
        ) {
            if (busy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White); Spacer(Modifier.width(8.dp)) }
            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Import to MSF host")
        }
    }
    output?.let { out -> OutputDialog("Import Output", out) { output = null } }
}

/* ----------------------------- shared ----------------------------- */

@Composable
private fun OutputDialog(title: String, body: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Text(body, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}

