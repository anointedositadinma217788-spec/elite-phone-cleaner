package com.elite.cleaner

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("elite", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Elite() }
    }
    private fun open(intent: Intent): Boolean = runCatching { startActivity(intent); true }.getOrDefault(false)
    private fun record(s: String) { prefs.edit().putString("history", ("${Instant.now()} — $s\n" + prefs.getString("history", "")).take(12000)).apply() }
    @Composable private fun Elite() {
        val scope = rememberCoroutineScope()
        var theme by remember { mutableStateOf(prefs.getString("theme","System") ?: "System") }
        val dark = theme == "Dark" || (theme == "System" && isSystemInDarkTheme())
        val orange = Color(0xFFFF7900)
        var page by remember { mutableStateOf("Home") }
        var d by remember { mutableStateOf(Device.snapshot(this)) }
        var cache by remember { mutableStateOf<CacheScan?>(null) }
        var junk by remember { mutableStateOf<JunkScan?>(null) }
        var selected by remember { mutableStateOf(setOf<Uri>()) }
        var status by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var remind by remember { mutableStateOf(prefs.getBoolean("reminders",false)) }
        var confirm by remember { mutableStateOf(false) }
        var before by remember { mutableStateOf<CacheScan?>(null) }
        fun refresh() {
            if(busy) return
            busy = true
            scope.launch { try { d = Device.snapshot(this@MainActivity); cache = withContext(Dispatchers.IO) { Device.scanCache(this@MainActivity) }; status = if(cache == null) "Enable usage access for per-app cache readings." else "Cache scan complete." } catch(e: Exception) { status = "Scan unavailable: " + e.javaClass.simpleName } finally { busy = false } }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> status = if(granted) "Notifications enabled." else "Notification permission denied; alerts cannot appear." }
        val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
        val clear = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            busy = true
            scope.launch {
                try {
                    val after = withContext(Dispatchers.IO) { Device.scanCache(this@MainActivity) }
                    val b = before
                    val comparable = b != null && after != null && b.failures == 0 && after.failures == 0 && b.apps.map { it.pkg }.toSet() == after.apps.map { it.pkg }.toSet()
                    val delta = if(comparable) CleanPolicy.cacheReduction(b?.total,after?.total) else null
                    status = if(result.resultCode == Activity.RESULT_OK) "Android reported cache clearing complete." + (delta?.let { " Measured cache decrease: " + Device.size(this@MainActivity,it) + "." } ?: " Recovered size not verified.") else "Cache clearing not confirmed by Android."
                    if(result.resultCode == Activity.RESULT_OK) record(status)
                    cache = after; d = Device.snapshot(this@MainActivity)
                } catch(e: Exception) { status = "Could not verify cache change." } finally { before = null; busy = false }
            }
        }
        val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if(uri != null) { busy = true; selected = emptySet(); junk = null; scope.launch { try { junk = withContext(Dispatchers.IO) { Junk.scan(this@MainActivity,uri) }; status = "Review every candidate before deletion." } catch(e: Exception) { status = "Folder scan failed." } finally { busy = false } } }
        }
        fun launchSettings(i: Intent) { try { settings.launch(i) } catch(e: Exception) { status = "This settings screen is unavailable on your device." } }
        fun clearCaches() {
            if(!Environment.isExternalStorageManager()) { launchSettings(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:$packageName"))); status = "Grant all-files access for Android's system cache-clearing action, then tap again."; return }
            busy = true
            scope.launch {
                try { before = withContext(Dispatchers.IO) { Device.scanCache(this@MainActivity) }; clear.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }
                catch(e: Exception) { status = "System bulk cache clearing unavailable; use per-app settings instead."; before = null }
                finally { busy = false }
            }
        }
        LaunchedEffect(Unit) { refresh() }
        MaterialTheme(colorScheme = if(dark) darkColorScheme(primary=orange,onPrimary=Color.Black,background=Color(0xFF141414),surface=Color(0xFF202020)) else lightColorScheme(primary=Color(0xFFB94B00),onPrimary=Color.White,background=Color(0xFFFFFBF7),surface=Color.White)) {
            Scaffold(topBar = { Column(Modifier.fillMaxWidth().padding(16.dp)) { Text("ELITE CLEANER",style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary); Text("Clean smarter. Run better.") } }, bottomBar = { NavigationBar { listOf("Home","Cache","Junk","Settings").forEach { p -> NavigationBarItem(selected=page==p,onClick={page=p;status=""},icon={Text(when(p){"Home"->"⌂";"Cache"->"▤";"Junk"->"◇";else->"⚙"})},label={Text(p)}) } } }) { pad ->
                LazyColumn(Modifier.padding(pad).fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if(busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if(status.isNotBlank()) item { Text(status,color=MaterialTheme.colorScheme.primary) }
                    when(page) {
                        "Home" -> {
                            item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { val used = (d.total-d.free).coerceAtLeast(0); Text("Device storage",style=MaterialTheme.typography.titleLarge); Text((if(d.total>0) used*100/d.total else 0).toString()+"% used",style=MaterialTheme.typography.displayMedium); LinearProgressIndicator(progress={if(d.total>0) (used.toDouble()/d.total).toFloat().coerceIn(0f,1f) else 0f},modifier=Modifier.fillMaxWidth()); Text(Device.size(this@MainActivity,d.free)+" free of "+Device.size(this@MainActivity,d.total)+" (data volume)"); Button(onClick={page="Cache";refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Smart optimize · review cache")} } } }
                            item { Metric("Battery",d.battery?.let { "$it%" } ?: "Unavailable",if(d.saver) "Battery saver on" else "Battery saver off") { launchSettings(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) } }
                            item { Metric("Thermal status",Device.thermalName(d.thermal),"Battery temperature: "+(d.batteryTemp?.let { "$it °C" } ?: "Unavailable")+". Not CPU temperature. For heat, stop demanding apps and let device cool.") { launchSettings(Intent(Settings.ACTION_SETTINGS)) } }
                            item { Metric("Memory",Device.size(this@MainActivity,d.ramFree)+" available", "Total RAM: "+Device.size(this@MainActivity,d.ramTotal)+". Android manages RAM automatically.") {} }
                            item { OutlinedButton(onClick={refresh()},enabled=!busy){Text("Refresh readings")} }
                        }
                        "Cache" -> {
                            item { Text("App cache",style=MaterialTheme.typography.headlineSmall); Text("Cache only — not app data. Cleared cache may be downloaded again. Android asks for confirmation.") }
                            item { Text(cache?.let { "Measured cache: "+Device.size(this@MainActivity,it.total)+" · "+it.apps.size+" apps · "+it.failures+" unavailable" } ?: "Cache size not yet available") }
                            item { if(cache==null) OutlinedButton(onClick={launchSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))},enabled=!busy){Text("Enable usage access")}; Button(onClick={clearCaches()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Clear all app caches (Android)")}; OutlinedButton(onClick={refresh()},enabled=!busy){Text("Scan again")} }
                            items(cache?.apps?.filter{it.bytes>0} ?: emptyList(),key={it.pkg}) { row -> Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text(row.label,style=MaterialTheme.typography.titleMedium);Text(Device.size(this@MainActivity,row.bytes));OutlinedButton(onClick={launchSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+row.pkg)))}){Text("Open app settings · clear cache")}}} }
                        }
                        "Junk" -> {
                            item { Text("Junk review",style=MaterialTheme.typography.headlineSmall);Text("Choose a folder. Temporary-looking files are suggestions only, never automatically deleted. Review the file name and size.");Button(onClick={folder.launch(null)},enabled=!busy){Text("Choose folder to scan")} }
                            item { junk?.let { Text(it.items.size.toString()+" candidates" + if(it.truncated) " · scan limit reached" else ""); Text("Selected: "+Device.size(this@MainActivity,it.items.filter{f->f.uri in selected}.sumOf{f->f.bytes})); Button(onClick={confirm=true},enabled=selected.isNotEmpty()&&!busy){Text("Delete selected files")} } }
                            items(junk?.items ?: emptyList(),key={it.uri.toString()}) { f -> Row { Checkbox(checked=f.uri in selected,onCheckedChange={checked->selected=if(checked)selected+f.uri else selected-f.uri},enabled=!busy);Column(Modifier.padding(8.dp)){Text(f.name);Text(Device.size(this@MainActivity,f.bytes))} } }
                        }
                        else -> {
                            item { Text("Appearance",style=MaterialTheme.typography.titleLarge); Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("System","Dark","Light").forEach{t->FilterChip(selected=theme==t,onClick={theme=t;prefs.edit().putString("theme",t).apply()},label={Text(t)})}} }
                            item { Row(horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){Column(Modifier.weight(1f)){Text("Maintenance reminders");Text("Periodic checks, not continuous monitoring.")};Switch(checked=remind,onCheckedChange={enabled->remind=enabled;prefs.edit().putBoolean("reminders",enabled).apply();Monitor.schedule(this@MainActivity,enabled);if(enabled&&Build.VERSION.SDK_INT>=33)permission.launch(Manifest.permission.POST_NOTIFICATIONS)})} }
                            item { Text("Cleaning history",style=MaterialTheme.typography.titleLarge);Text(prefs.getString("history","").orEmpty().ifBlank{"No recorded cleaning yet."}) }
                            item { Text("v0.1.0 · Offline · No ads · No trackers") }
                        }
                    }
                }
            }
            if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Delete selected files?")},text={Text("This permanently deletes "+selected.size+" selected files. Confirm only if you do not need them.")},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}},confirmButton={TextButton(onClick={confirm=false;busy=true;val targets=junk?.items.orEmpty().filter{it.uri in selected};scope.launch { try { val removed=withContext(Dispatchers.IO){targets.filter{Junk.remove(this@MainActivity,it)}}; val ids=removed.map{it.uri}.toSet();junk=junk?.let{it.copy(items=it.items.filterNot{f->f.uri in ids})};selected=emptySet();status="Deleted "+removed.size+" of "+targets.size+" files; listed sizes total "+Device.size(this@MainActivity,removed.sumOf{it.bytes})+".";record(status);d=Device.snapshot(this@MainActivity)} catch(e: Exception) { status="Deletion interrupted; rescan folder to verify." } finally{busy=false} } }){Text("Delete")} })
        }
    }
    @Composable private fun Metric(title:String,value:String,detail:String,action:()->Unit){Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Text(title,style=MaterialTheme.typography.titleMedium);Text(value,style=MaterialTheme.typography.headlineSmall);Text(detail);if(title!="Memory")TextButton(onClick=action){Text("Open settings")}}}}
}
