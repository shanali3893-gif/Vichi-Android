package com.vichi.assistant.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vichi.assistant.MainActivity
import com.vichi.assistant.VichiGovernor
import com.vichi.assistant.ui.theme.*
import org.json.JSONObject

@Composable
fun CommandTab(vm: VichiHubViewModel) {
    val ctx = LocalContext.current
    val govStr by vm.govJson.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val stepTxt by vm.stepText.collectAsStateWithLifecycle()
    val runOn by vm.runActive.collectAsStateWithLifecycle()
    var cmd by rememberSaveable { mutableStateOf("") }
    val gObj = remember(govStr) { try { JSONObject(govStr) } catch (_: Exception) { JSONObject() } }

    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ObsCard(border = VichiCyan.copy(alpha = 0.4f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("V.I.C.H.I v8.0", style = MaterialTheme.typography.titleLarge, color = VichiCyan, fontWeight = FontWeight.Bold)
                        Text("Room vichi_v8.db · 96 Exact Roles · Live OS Control", style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
                    }
                    BadgePill(gObj.optString("state", "IDLE"), VichiEmerald)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBox("ROLES", "96", VichiCyan, Modifier.weight(1f))
                    MetricBox("DEDUPED", "${gObj.optInt("deduped_count", 0)}", VichiAmber, Modifier.weight(1f))
                    MetricBox("SHIELDED", "${gObj.optInt("cascade_blocked", 0)}", VichiCrimson, Modifier.weight(1f))
                }
            }
        }
        item {
            ObsCard {
                Text("Dispatch Command to Live HUD", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = cmd, onValueChange = { cmd = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("WhatsApp, Simosa, Gallery, PDF...") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (cmd.isNotBlank()) {
                            vm.logCmd(cmd, "compose_hub", "SENT_TO_HUD")
                            ctx.startActivity(Intent(ctx, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra("wake_triggered", true); putExtra("wake_cmd", cmd)
                            }); cmd = ""
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = VichiCyan)) { Text("Run on HUD") }
                    OutlinedButton(onClick = { vm.testSteps() }) { Text("Steps") }
                    if (!runOn) Button(onClick = { vm.startRun() }, colors = ButtonDefaults.buttonColors(containerColor = VichiEmerald)) { Text("Start") } else Button(onClick = { vm.stopRun() }, colors = ButtonDefaults.buttonColors(containerColor = VichiCrimson)) { Text("Stop") }
                }
                Text(stepTxt, style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
            }
        }
        item { Text("Recent Hub Dispatches", style = MaterialTheme.typography.titleSmall) }
        items(logs.take(6), key = { it.id }) { lg ->
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(lg.commandText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    BadgePill(lg.outcome, VichiCyan)
                }
            }
        }
    }
}

@Composable
fun GovernTab(vm: VichiHubViewModel) {
    val govStr by vm.govJson.collectAsStateWithLifecycle()
    val evList by vm.evidence.collectAsStateWithLifecycle()
    val swLog by vm.switchLog.collectAsStateWithLifecycle()
    val gObj = remember(govStr) { try { JSONObject(govStr) } catch (_: Exception) { JSONObject() } }
    var pkg by rememberSaveable { mutableStateOf("com.jazz.jazzworld") }
    var node by rememberSaveable { mutableStateOf("Claim it Now!") }

    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ObsCard(border = VichiCyan.copy(alpha = 0.4f)) {
                Text("Governance Core (Prompt 5 Shield)", style = MaterialTheme.typography.titleMedium, color = VichiCyan)
                Text("Owner: ${gObj.optString("owner", "none")} | Interactive: ${gObj.optString("rpm_interactive", "0/24")} | Helper: ${gObj.optString("rpm_helper", "0/10")} | Gallery: ${gObj.optString("rpm_gallery", "0/10")} | BG: ${gObj.optString("rpm_background", "0/4")}", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { VichiGovernor.forceReleaseAll(); vm.refreshGov() }) { Text("Release Locks") }
                    OutlinedButton(onClick = { vm.runPrune() }) { Text("Prune") }
                    OutlinedButton(onClick = { vm.testMutexDemo() }) { Text("Test Mutex") }
                    OutlinedButton(onClick = { vm.refreshGov() }) { Text("Refresh") }
                }
            }
        }
        item {
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Live [MODEL_SWITCH] Log", style = MaterialTheme.typography.titleSmall, color = VichiAmber)
                    TextButton(onClick = { vm.clearSwitches() }) { Text("Clear") }
                }
                Text(swLog.ifBlank { "No model switches yet" }, style = MaterialTheme.typography.labelSmall)
            }
        }
        item {
            ObsCard {
                Text("Evidence-Only Board (Blocks Cascade Opinions)", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("Package") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = node, onValueChange = { node = it }, label = { Text("Exact Screen Node Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.addEvidence(pkg, node, "OK") }, colors = ButtonDefaults.buttonColors(containerColor = VichiEmerald)) { Text("Verify & Log") }
                    OutlinedButton(onClick = { vm.addEvidence(pkg, "Probably worked maybe", "OK") }) { Text("Test Block") }
                }
            }
        }
        items(evList.take(10), key = { it.id }) { ev ->
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ev.sourcePkg, style = MaterialTheme.typography.labelMedium, color = VichiCyan)
                    BadgePill(ev.clickOutcome, VichiEmerald)
                }
                Text(ev.screenNodeText, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun BrainTab() {
    var q by rememberSaveable { mutableStateOf("") }
    var modeTag by rememberSaveable { mutableStateOf("/beast") }
    val osPlan = remember(modeTag, q) { com.vichi.assistant.VichiMasterOs.detectModes("$modeTag $q") }
    val (routed, saved) = remember(q) { SpecialistRegistry96.route(q) }
    val filtered = remember(q) {
        val fl = q.trim().lowercase()
        SpecialistRegistry96.all.filter { fl.isBlank() || it.name.lowercase().contains(fl) || it.dept.lowercase().contains(fl) || it.keywords.contains(fl) }
    }
    var detail by remember { mutableStateOf<SpecCard?>(null) }

    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ObsCard(border = VichiAmber.copy(alpha = 0.35f)) {
                Text("Master OS Modes (12 Slash Engines)", style = MaterialTheme.typography.titleSmall, color = VichiAmber)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.vichi.assistant.VichiMasterOs.OsMode.entries.forEach { m ->
                        FilterChip(selected = modeTag == m.tag, onClick = { modeTag = m.tag }, label = { Text(m.tag, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Pool (${osPlan.taskType}): ${com.vichi.assistant.VichiMasterOs.modelPoolFor(osPlan.taskType).take(3).joinToString(" -> ")}", style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
            }
        }
        item {
            ObsCard(border = VichiCyan.copy(alpha = 0.4f)) {
                Text("Master Brain v2 — 96 Exact PDF Roles", style = MaterialTheme.typography.titleMedium, color = VichiCyan)
                OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("Search or test lazy router...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (routed.isNotEmpty()) {
                    Text("Lazy Match (-$saved% tokens): ${routed.joinToString(" | ") { it.compact() }}", style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
                }
            }
        }
        items(filtered, key = { it.id }) { sc ->
            ObsCard(modifier = Modifier.clickable { detail = sc }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("#${sc.id} ${sc.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    BadgePill(sc.dept, VichiAmber)
                }
            }
        }
    }
    detail?.let { sc ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text("#${sc.id} ${sc.name}") },
            text = { Text("Dept: ${sc.dept}\nKeywords: ${sc.keywords}\nCard: ${sc.compact()}") },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } }
        )
    }
}
