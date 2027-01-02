package com.vichi.assistant.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vichi.assistant.ui.theme.*
import org.json.JSONObject
import java.util.Locale

private fun safeGo(ctx: Context, i: Intent, fallback: String? = null, fallbackUrl: String? = null) {
    try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: Exception) {
        if (fallback != null) try { ctx.startActivity(Intent(fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        else if (fallbackUrl != null) try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsTab(vm: VichiHubViewModel) {
    val ctx = LocalContext.current
    val pdfBmp by vm.pdfBmp.collectAsStateWithLifecycle()
    val pdfSum by vm.pdfSummary.collectAsStateWithLifecycle()
    val pdfBusy by vm.pdfBusy.collectAsStateWithLifecycle()
    val pdfUri by vm.pdfUri.collectAsStateWithLifecycle()
    val pdfName by vm.pdfName.collectAsStateWithLifecycle()
    val pdfPage by vm.pdfPage.collectAsStateWithLifecycle()
    val pdfTotal by vm.pdfTotal.collectAsStateWithLifecycle()
    val stepTxt by vm.stepText.collectAsStateWithLifecycle()
    val runOn by vm.runActive.collectAsStateWithLifecycle()
    val proList by vm.proactive.collectAsStateWithLifecycle()
    val catList by vm.catalog.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) { try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}; vm.openPdf(u, 0) }
    }
    var evT by rememberSaveable { mutableStateOf("") }
    var evH by rememberSaveable { mutableStateOf("09") }
    var catT by rememberSaveable { mutableStateOf("") }
    var catU by rememberSaveable { mutableStateOf("") }
    var mMed by rememberSaveable { mutableStateOf("IMAGE") }
    var mIdea by rememberSaveable { mutableStateOf("") }
    var kitName by rememberSaveable { mutableStateOf("") }
    val mediaOut by vm.mediaOut.collectAsStateWithLifecycle()
    val kitsTxt by vm.kitsText.collectAsStateWithLifecycle()

    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ObsCard(border = VichiCyan.copy(alpha = 0.4f)) {
                Text("Offline PDF Reader (Zero-Perm SAF)", style = MaterialTheme.typography.titleMedium, color = VichiCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { picker.launch(arrayOf("application/pdf")) }, colors = ButtonDefaults.buttonColors(containerColor = VichiCyan)) { Text("Open PDF") }
                    if (pdfUri != null && pdfPage > 0) OutlinedButton(onClick = { pdfUri?.let { vm.openPdf(it, pdfPage - 1) } }) { Text("Prev") }
                    if (pdfUri != null && pdfPage + 1 < pdfTotal) OutlinedButton(onClick = { pdfUri?.let { vm.openPdf(it, pdfPage + 1) } }) { Text("Next") }
                    if (pdfBmp != null) OutlinedButton(onClick = { vm.summarizePdf() }, enabled = !pdfBusy) { Text(if (pdfBusy) "..." else "AI Summary") }
                }
                if (pdfSum.isNotBlank()) Text(pdfSum, style = MaterialTheme.typography.bodySmall, color = VichiCyan)
                if (pdfName.isNotBlank()) Text("$pdfName (${pdfPage + 1}/$pdfTotal)", style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
                pdfBmp?.let { Image(bitmap = it.asImageBitmap(), contentDescription = "PDF page", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) }
            }
        }
        item {
            ObsCard {
                Text("Offline Step & Running Tracker", style = MaterialTheme.typography.titleSmall)
                Text(stepTxt, style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { vm.testSteps() }) { Text("Check Today") }
                    if (!runOn) Button(onClick = { vm.startRun() }, colors = ButtonDefaults.buttonColors(containerColor = VichiEmerald)) { Text("Start Walk/Run") } else Button(onClick = { vm.stopRun() }, colors = ButtonDefaults.buttonColors(containerColor = VichiCrimson)) { Text("Stop & Save KM") }
                }
            }
        }
        item {
            ObsCard(border = VichiAmber.copy(alpha = 0.4f)) {
                Text("Media Studio + 12-Item QA + Kit Vault", style = MaterialTheme.typography.titleSmall, color = VichiAmber)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("IMAGE", "VIDEO", "AUDIO", "VOICE", "EDIT").forEach { m ->
                        FilterChip(selected = mMed == m, onClick = { mMed = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(mIdea, { mIdea = it }, label = { Text("Idea or prompt to validate") }, modifier = Modifier.fillMaxWidth(), maxLines = 2)
                OutlinedTextField(kitName, { kitName = it }, label = { Text("Consistency Kit name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { vm.buildMedia(mMed, mIdea, kitName) }, colors = ButtonDefaults.buttonColors(containerColor = VichiCyan)) { Text("3 Variants") }
                    OutlinedButton(onClick = { vm.checkMedia(mMed, mIdea) }) { Text("QA 12") }
                    OutlinedButton(onClick = { vm.saveKit(kitName.ifBlank { "hero" }, mIdea) }) { Text("Save Kit") }
                    OutlinedButton(onClick = { vm.refreshKits() }) { Text("Kits") }
                }
                if (mediaOut.isNotBlank()) Text(mediaOut, style = MaterialTheme.typography.labelSmall, color = VichiCyan)
                if (kitsTxt != "No saved kits") Text(kitsTxt, style = MaterialTheme.typography.labelSmall, color = VichiEmerald)
            }
        }
        item {
            ObsCard {
                Text("Quick System Intents", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { safeGo(ctx, ctx.packageManager.getLaunchIntentForPackage("com.google.android.gm") ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/"))) }) { Text("Gmail") }
                    OutlinedButton(onClick = { safeGo(ctx, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Settings.ACTION_SETTINGS) }) { Text("Dev Options") }
                    OutlinedButton(onClick = { safeGo(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), Settings.ACTION_SETTINGS) }) { Text("Battery") }
                    OutlinedButton(onClick = { safeGo(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=park")).setPackage("com.google.android.apps.maps"), fallbackUrl = "https://maps.google.com/") }) { Text("Maps") }
                }
            }
        }
        item {
            ObsCard {
                Text("Proactive Queue (Room vichi_v8.db)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(evT, { evT = it }, label = { Text("Task / Birthday") }, singleLine = true, modifier = Modifier.weight(1.6f))
                    OutlinedTextField(evH, { evH = it.filter(Char::isDigit).take(2) }, label = { Text("Hr") }, singleLine = true, modifier = Modifier.weight(0.6f))
                }
                Button(onClick = { vm.addProactive(evT, evH.toIntOrNull() ?: 9, 0); evT = "" }) { Text("Queue Event") }
            }
        }
        items(proList, key = { "pe_${it.id}" }) { ev ->
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${ev.title} (${String.format(Locale.US, "%02d:%02d", ev.triggerHour, ev.triggerMinute)})", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    BadgePill(ev.status, VichiCyan)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { safeGo(ctx, Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, ev.triggerHour).putExtra(AlarmClock.EXTRA_MINUTES, ev.triggerMinute).putExtra(AlarmClock.EXTRA_MESSAGE, ev.title)) }) { Text("Alarm") }
                    OutlinedButton(onClick = { safeGo(ctx, Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, ev.title)) }) { Text("Calendar") }
                    if (ev.eventType == "SIMOSA_ROUTINE") OutlinedButton(onClick = { val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, ev.triggerHour); set(java.util.Calendar.MINUTE, ev.triggerMinute); set(java.util.Calendar.SECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1) }; com.vichi.assistant.ReminderEngine(ctx).scheduleReminder("daily_simosa", ev.title, ev.detail, cal.timeInMillis, "DAILY_SIMOSA") }) { Text("Auto") }
                    TextButton(onClick = { vm.delProactive(ev.id) }) { Text("Del", color = VichiCrimson) }
                }
            }
        }
        item {
            ObsCard {
                Text("Drive / Manga / Web Catalog", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(catT, { catT = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(catU, { catU = it }, label = { Text("URL or path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.addCatalog(catT, catU); catT = ""; catU = "" }) { Text("Save Item") }
            }
        }
        items(catList, key = { "cat_${it.id}" }) { c ->
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.bodyMedium)
                        Text(c.urlOrPath, style = MaterialTheme.typography.labelSmall, color = VichiCyan)
                    }
                    Row {
                        TextButton(onClick = { if (c.urlOrPath.startsWith("http")) safeGo(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(c.urlOrPath))) }) { Text("Open") }
                        TextButton(onClick = { vm.delCatalog(c.id) }) { Text("X", color = VichiCrimson) }
                    }
                }
            }
        }
    }
}

@Composable
fun EvolveTab(vm: VichiHubViewModel) {
    val ctx = LocalContext.current
    val evoList by vm.evolution.collectAsStateWithLifecycle()
    val rulesList by vm.rules.collectAsStateWithLifecycle()
    val evalStr by vm.evalJson.collectAsStateWithLifecycle()
    val critOut by vm.criticOut.collectAsStateWithLifecycle()
    var critIn by rememberSaveable { mutableStateOf("") }
    val evalObj = remember(evalStr) { try { JSONObject(evalStr) } catch (_: Exception) { JSONObject() } }
    val evalArr = evalObj.optJSONArray("results")

    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ObsCard(border = VichiCyan.copy(alpha = 0.4f)) {
                Text("Trajectory Eval Harness", style = MaterialTheme.typography.titleMedium, color = VichiCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.runEvals() }, colors = ButtonDefaults.buttonColors(containerColor = VichiCyan)) { Text("Run 5 Evals") }
                    OutlinedButton(onClick = {
                        vm.exportEvoJson { json ->
                            Handler(Looper.getMainLooper()).post {
                                safeGo(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_SUBJECT, "evolution_queue.json").putExtra(Intent.EXTRA_TEXT, json), "Export Evolution Queue"))
                            }
                        }
                    }) { Text("Export JSON") }
                }
                if (evalArr != null) {
                    Text("Score: ${evalObj.optInt("passed", 0)}/${evalObj.optInt("total", 0)}", style = MaterialTheme.typography.labelMedium, color = VichiEmerald)
                    for (i in 0 until evalArr.length()) {
                        val o = evalArr.optJSONObject(i) ?: continue
                        val ok = o.optBoolean("passed", false)
                        Text("${if (ok) "PASS" else "FAIL"} · ${o.optString("name")} — ${o.optString("detail")}", style = MaterialTheme.typography.labelSmall, color = if (ok) VichiEmerald else VichiCrimson)
                    }
                }
            }
        }
        item {
            ObsCard {
                Text("6D Critic (>=8/10) & /handoff Export", style = MaterialTheme.typography.titleSmall, color = VichiCyan)
                OutlinedTextField(critIn, { critIn = it }, label = { Text("Spec, prompt, or handoff goal") }, modifier = Modifier.fillMaxWidth(), maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.runCritic6D(critIn, "CODE") }) { Text("Critic 6D") }
                    Button(onClick = {
                        val h = com.vichi.assistant.VichiMasterOs.buildHandoff(critIn)
                        Handler(Looper.getMainLooper()).post {
                            safeGo(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "VICHI Handoff").putExtra(Intent.EXTRA_TEXT, h), "Share /handoff"))
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = VichiEmerald)) { Text("/handoff") }
                }
                if (critOut.isNotBlank()) Text(critOut, style = MaterialTheme.typography.labelSmall, color = VichiAmber)
            }
        }
        item { Text("Evolution Queue", style = MaterialTheme.typography.titleSmall) }
        items(evoList, key = { "ev_${it.id}" }) { itm ->
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${itm.priority} · ${itm.title}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    BadgePill(itm.status, if (itm.status == "APPROVED") VichiEmerald else VichiAmber)
                }
                Text(itm.reason, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.setEvoStatus(itm, "APPROVED") }) { Text("Approve") }
                    OutlinedButton(onClick = { vm.setEvoStatus(itm, "DISMISSED") }) { Text("Dismiss") }
                }
            }
        }
        item { Text("Reflexion Rules & Skills", style = MaterialTheme.typography.titleSmall) }
        items(rulesList, key = { "rl_${it.id}" }) { rl ->
            ObsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${rl.kind} · ${rl.title}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    BadgePill(rl.status, if (rl.status == "ACTIVE") VichiEmerald else VichiCrimson)
                }
                Text("${rl.actionSummary}\nconf=${String.format(Locale.US, "%.0f%%", rl.confidence * 100)} · ok=${rl.verifyCount} · fail=${rl.failCount}", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.bumpRule(rl, true) }) { Text("Verify +1") }
                    OutlinedButton(onClick = { vm.bumpRule(rl, false) }) { Text("Fail / Demote") }
                }
            }
        }
    }
}
