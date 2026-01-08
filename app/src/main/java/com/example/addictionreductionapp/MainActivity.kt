package com.example.addictionreductionapp

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import java.util.*
import java.util.concurrent.TimeUnit

// --- Data Models ---
data class AppTarget(
    val name: String, 
    val packageName: String, 
    val isSelected: Boolean = false,
    val limitMinutes: Int = 60,
    val isLocked: Boolean = false
)
data class RealTimeUsage(val name: String, val packageName: String, val timeSpentMillis: Long, val limitMinutes: Int)
data class DailyUsage(val dayLabel: String, val totalMillis: Long)

// --- Storage Helper ---
object MockData {
    val apps = mutableStateListOf(
        AppTarget("Instagram", "com.instagram.android"),
        AppTarget("TikTok", "com.zhiliaoapp.musically"),
        AppTarget("YouTube", "com.google.android.youtube"),
        AppTarget("Twitter", "com.twitter.android"),
        AppTarget("Netflix", "com.netflix.mediaclient")
    )
    var streakCount = mutableStateOf(5)

    fun saveToPrefs(context: Context) {
        val prefs = context.getSharedPreferences("smart_focus_prefs", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        apps.forEach { app ->
            editor.putBoolean("${app.packageName}_selected", app.isSelected)
            editor.putInt("${app.packageName}_limit", app.limitMinutes)
            editor.putBoolean("${app.packageName}_locked", app.isLocked)
        }
        editor.apply()
    }

    fun loadFromPrefs(context: Context) {
        val prefs = context.getSharedPreferences("smart_focus_prefs", Context.MODE_PRIVATE)
        for (i in apps.indices) {
            val app = apps[i]
            val isSelected = prefs.getBoolean("${app.packageName}_selected", false)
            val limit = prefs.getInt("${app.packageName}_limit", 60)
            val isLocked = prefs.getBoolean("${app.packageName}_locked", false)
            apps[i] = app.copy(isSelected = isSelected, limitMinutes = limit, isLocked = isLocked)
        }
    }

    fun lockSelectedApps(context: Context) {
        for (i in apps.indices) {
            if (apps[i].isSelected) {
                apps[i] = apps[i].copy(isLocked = true)
            }
        }
        saveToPrefs(context)
    }
}

class MainActivity : ComponentActivity() {
    private var isBlockTriggered = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MockData.loadFromPrefs(this)
        isBlockTriggered.value = intent?.getBooleanExtra("show_block_screen", false) ?: false
        
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF00BFA5),
                    surface = Color(0xFF000000),
                    onSurface = Color.White,
                    secondary = Color(0xFF1B262F),
                    background = Color(0xFF000000)
                )
            ) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AppNavigationWrapper(isBlockTriggered.value) { isBlockTriggered.value = false }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("show_block_screen", false)) {
            isBlockTriggered.value = true
        }
    }
}

@Composable
fun AppNavigationWrapper(startWithBlock: Boolean, onBlockShown: () -> Unit) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(startWithBlock) {
        if (startWithBlock) {
            navController.navigate("block") {
                popUpTo(navController.graph.startDestinationId)
            }
            onBlockShown()
        }
    }

    Scaffold(
        bottomBar = {
            if (currentRoute != "welcome" && currentRoute != "block" && currentRoute != "select_apps") {
                BottomNavigationBar(navController)
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            AppNavigationHost(navController)
        }
    }
}

@Composable
fun BottomNavigationBar(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val items = listOf(
        Triple("Home", "dashboard", Icons.Default.GridView),
        Triple("Stats", "analytics", Icons.Default.BarChart),
        Triple("Coach", "coach", Icons.Default.Psychology),
        Triple("Settings", "settings", Icons.Default.Settings)
    )

    NavigationBar(
        containerColor = Color(0xFF0F171E),
        tonalElevation = 8.dp
    ) {
        items.forEach { (label, route, icon) ->
            val isSelected = currentRoute == route
            NavigationBarItem(
                selected = isSelected,
                onClick = {
                    if (currentRoute != route) {
                        navController.navigate(route) {
                            popUpTo(navController.graph.startDestinationId)
                            launchSingleTop = true
                        }
                    }
                },
                icon = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isSelected) {
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .background(Color(0xFF00BFA5).copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, contentDescription = null, tint = Color(0xFF00BFA5))
                            }
                        } else {
                            Icon(icon, contentDescription = null, tint = Color.Gray)
                        }
                        Text(label, fontSize = 10.sp, color = if (isSelected) Color(0xFF00BFA5) else Color.Gray)
                    }
                },
                label = null,
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
fun AppNavigationHost(navController: NavHostController) {
    NavHost(navController = navController, startDestination = "dashboard") {
        composable("welcome") { WelcomeScreen { navController.navigate("select_apps") } }
        composable("select_apps") { AppSelectionScreen { navController.navigate("dashboard") } }
        composable("dashboard") { DashboardScreen() }
        composable("analytics") { AnalyticsScreen() }
        composable("settings") { SettingsScreen(navController) }
        composable("coach") { PlaceholderScreen("Focus Coach") }
        composable("block") { BlockScreenMock { navController.popBackStack() } }
    }
}

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var totalUsedMillis by remember { mutableStateOf(0L) }
    var appsBlockedToday by remember { mutableIntStateOf(0) }
    val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    LaunchedEffect(Unit) {
        while (true) {
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val stats = usageStatsManager.queryAndAggregateUsageStats(calendar.timeInMillis, System.currentTimeMillis())
            
            var total = 0L
            var blockedCount = 0
            MockData.apps.forEach { app ->
                val time = stats[app.packageName]?.totalTimeInForeground ?: 0L
                if (app.isSelected) {
                    total += time
                    if (time >= app.limitMinutes * 60 * 1000L) {
                        blockedCount++
                    }
                }
            }
            totalUsedMillis = total
            appsBlockedToday = blockedCount
            delay(5000)
        }
    }

    val totalUsedMins = TimeUnit.MILLISECONDS.toMinutes(totalUsedMillis)
    val selectedApps = MockData.apps.filter { it.isSelected }
    val totalLimitMins = selectedApps.sumOf { it.limitMinutes }.toLong().coerceAtLeast(1L)
    val remainingMins = (totalLimitMins - totalUsedMins).coerceAtLeast(0L)
    val usageProgress = (totalUsedMins.toFloat() / totalLimitMins.toFloat()).coerceIn(0f, 1f)
    
    val focusScore = if (selectedApps.isNotEmpty()) {
        ((1f - usageProgress) * 100).toInt().coerceIn(0, 100)
    } else {
        100
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(20.dp)
            .verticalScroll(scrollState)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Welcome back,", color = Color.Gray, fontSize = 16.sp)
                Text("Alex", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
            Surface(color = Color(0xFF1B262F), shape = RoundedCornerShape(24.dp)) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.FlashOn, 
                        contentDescription = null, 
                        tint = Color(0xFF00BFA5), 
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "FOCUS SCORE", 
                            color = Color.Gray, 
                            fontSize = 9.sp, 
                            fontWeight = FontWeight.Bold, 
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "$focusScore%", 
                            color = Color.White, 
                            fontSize = 16.sp, 
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(40.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressRing(progress = 1f - usageProgress, remainingTime = "${remainingMins / 60}h ${remainingMins % 60}m")
        }

        Spacer(Modifier.height(40.dp))

        Button(
            onClick = { /* Start Focus */ },
            modifier = Modifier.fillMaxWidth().height(60.dp).border(1.dp, Brush.linearGradient(listOf(Color(0xFF00BFA5), Color(0xFF9C27B0))), RoundedCornerShape(12.dp)),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F171E)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PlayCircleFilled, contentDescription = null, tint = Color(0xFF00BFA5), modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text("Start Deep Focus", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(24.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Modifier.weight(1f), Icons.Default.Block, appsBlockedToday.toString(), "Apps Blocked Today", if(appsBlockedToday > 0) "+$appsBlockedToday" else "0", Color(0xFF00BFA5))
            StatCard(Modifier.weight(1f), Icons.Default.HourglassEmpty, "${totalUsedMins}m", "Total Usage Today", if(totalUsedMins > 0) "+${totalUsedMins}m" else "0m", Color(0xFF9C27B0))
        }

        Spacer(Modifier.height(24.dp))

        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0F171E)), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFF1B262F), shape = CircleShape, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Color(0xFF00BFA5), modifier = Modifier.padding(8.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Daily Insight", color = Color.White, fontWeight = FontWeight.Bold)
                    if (selectedApps.isEmpty()) {
                        Text("No apps selected for tracking. Go to Settings to manage limits.", color = Color.Gray, fontSize = 12.sp)
                    } else {
                        Text("You've used ${totalUsedMins}m of your ${totalLimitMins}m limit today.", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CircularProgressRing(progress: Float, remainingTime: String) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(240.dp)) {
        Canvas(modifier = Modifier.size(220.dp)) {
            drawArc(color = Color.DarkGray.copy(alpha = 0.3f), startAngle = 0f, sweepAngle = 360f, useCenter = false, style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round))
            drawArc(brush = Brush.sweepGradient(listOf(Color(0xFF00BFA5), Color(0xFF9C27B0), Color(0xFF00BFA5))), startAngle = -90f, sweepAngle = progress * 360f, useCenter = false, style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(color = Color(0xFF00BFA5).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                Text("REMAINING", color = Color(0xFF00BFA5), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
            val parts = remainingTime.split(" ")
            Row(verticalAlignment = Alignment.Bottom) {
                Text(parts[0].dropLast(1), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                Text("h", color = Color.Gray, fontSize = 24.sp, modifier = Modifier.padding(bottom = 12.dp))
                Spacer(Modifier.width(8.dp))
                Text(parts[1].dropLast(1), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                Text("m", color = Color.Gray, fontSize = 24.sp, modifier = Modifier.padding(bottom = 12.dp))
            }
            Surface(color = Color.Transparent, shape = CircleShape, border = BorderStroke(1.dp, Color(0xFF00BFA5).copy(alpha = 0.5f))) {
                Text("On Track", color = Color(0xFF00BFA5), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
fun StatCard(modifier: Modifier, icon: ImageVector, value: String, label: String, trend: String, trendColor: Color) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF0F171E)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Surface(color = Color(0xFF1B262F), shape = CircleShape, modifier = Modifier.size(36.dp)) { Icon(icon, contentDescription = null, tint = trendColor, modifier = Modifier.padding(8.dp)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.TrendingUp, contentDescription = null, tint = trendColor, modifier = Modifier.size(12.dp))
                    Text(trend, color = trendColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(value, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
fun AnalyticsScreen() {
    val context = LocalContext.current
    var selectedPeriod by remember { mutableIntStateOf(0) }
    var usageList by remember { mutableStateOf(listOf<RealTimeUsage>()) }
    var dailyHistory by remember { mutableStateOf(listOf<DailyUsage>()) }
    val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    LaunchedEffect(selectedPeriod) {
        while (true) {
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            
            val now = System.currentTimeMillis()
            val startTime = when (selectedPeriod) {
                1 -> { calendar.add(Calendar.DAY_OF_YEAR, -6); calendar.timeInMillis }
                2 -> { calendar.add(Calendar.MONTH, -1); calendar.timeInMillis }
                else -> calendar.timeInMillis
            }

            val stats = usageStatsManager.queryAndAggregateUsageStats(startTime, now)
            usageList = MockData.apps.map { app ->
                RealTimeUsage(app.name, app.packageName, stats[app.packageName]?.totalTimeInForeground ?: 0L, app.limitMinutes)
            }

            if (selectedPeriod > 0) {
                val dailyStats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, now)
                dailyHistory = dailyStats.groupBy { 
                    val cal = Calendar.getInstance().apply { timeInMillis = it.firstTimeStamp }
                    cal.get(Calendar.DAY_OF_YEAR)
                }.map { (dayOfYear, statsInDay) ->
                    val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_YEAR, dayOfYear) }
                    val dayLabel = when(cal.get(Calendar.DAY_OF_WEEK)) {
                        Calendar.MONDAY -> "M"; Calendar.TUESDAY -> "T"; Calendar.WEDNESDAY -> "W"
                        Calendar.THURSDAY -> "T"; Calendar.FRIDAY -> "F"; Calendar.SATURDAY -> "S"
                        else -> "S"
                    }
                    DailyUsage(dayLabel, statsInDay.sumOf { it.totalTimeInForeground })
                }
            } else {
                dailyHistory = listOf()
            }
            delay(5000)
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
        Text("Analytics", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        
        TabRow(selectedTabIndex = selectedPeriod, containerColor = Color.Transparent, contentColor = Color(0xFF00BFA5), divider = {}) {
            listOf("Today", "Weekly", "Monthly").forEachIndexed { index, title ->
                Tab(selected = selectedPeriod == index, onClick = { selectedPeriod = index }) {
                    Text(title, modifier = Modifier.padding(16.dp), color = if (selectedPeriod == index) Color(0xFF00BFA5) else Color.Gray)
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        if (selectedPeriod > 0 && dailyHistory.isNotEmpty()) {
            UsageBarChart(dailyHistory)
            Spacer(Modifier.height(24.dp))
        }

        Text(
            text = if (selectedPeriod == 0) "Usage Today" else "App Breakdown",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.weight(1f)) {
            items(usageList) { appUsage ->
                UsageItem(appUsage)
            }
        }
    }
}

@Composable
fun UsageBarChart(data: List<DailyUsage>) {
    val maxUsage = data.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L
    Card(modifier = Modifier.fillMaxWidth().height(200.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0F171E)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                data.forEach { day ->
                    val barHeightFactor = day.totalMillis.toFloat() / maxUsage.toFloat()
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.width(12.dp).fillMaxHeight(barHeightFactor.coerceAtLeast(0.05f)).background(Brush.verticalGradient(listOf(Color(0xFF00BFA5), Color(0xFF9C27B0))), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                        Spacer(Modifier.height(8.dp))
                        Text(day.dayLabel, color = Color.Gray, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun UsageItem(usage: RealTimeUsage) {
    val minsSpent = TimeUnit.MILLISECONDS.toMinutes(usage.timeSpentMillis)
    val progress = (minsSpent.toFloat() / usage.limitMinutes).coerceIn(0f, 1f)
    val percentage = (progress * 100).toInt()

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F171E)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(usage.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("$percentage%", color = Color(0xFF00BFA5), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Text("${minsSpent}m / ${usage.limitMinutes}m", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(vertical = 4.dp))
            Spacer(Modifier.height(8.dp))
            Box(contentAlignment = Alignment.CenterEnd) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = Color(0xFF00BFA5),
                    trackColor = Color.DarkGray.copy(alpha = 0.5f),
                    strokeCap = StrokeCap.Round
                )
                Box(modifier = Modifier.size(4.dp).background(Color(0xFF00BFA5), CircleShape))
            }
        }
    }
}

@Composable
fun SettingsScreen(navController: NavHostController) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Color.Black).padding(24.dp)) {
        Text("Settings", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(32.dp))
        Text("Management", color = Color.Gray, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { navController.navigate("select_apps") }, modifier = Modifier.fillMaxWidth().height(56.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F171E)), shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF00BFA5))
                Spacer(Modifier.width(16.dp))
                Text("Manage App Limits", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
            }
        }
        Spacer(Modifier.height(32.dp))
        Text("Permissions", color = Color.Gray, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { 
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            context.startActivity(intent)
        }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = RoundedCornerShape(12.dp)) { Text("Accessibility Service", color = Color.White) }
        
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Usage Access", color = Color.White) }
    }
}

@Composable
fun AppSelectionScreen(onNext: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Color.Black).padding(20.dp)) {
        Text("App Blocking", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Select apps to restrict and set their daily limits.", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(bottom = 24.dp))
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(MockData.apps) { index, app ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0F171E)), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = app.isSelected, onCheckedChange = { MockData.apps[index] = app.copy(isSelected = it); MockData.saveToPrefs(context) }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF00BFA5)))
                            Text(app.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        if (app.isSelected) {
                            Spacer(Modifier.height(8.dp))
                            Text("Limit: ${app.limitMinutes}m", color = Color(0xFF00BFA5), fontSize = 14.sp)
                            Slider(value = app.limitMinutes.toFloat(), onValueChange = { MockData.apps[index] = app.copy(limitMinutes = it.toInt()); MockData.saveToPrefs(context) }, valueRange = 1f..120f, colors = SliderDefaults.colors(thumbColor = Color(0xFF00BFA5), activeTrackColor = Color(0xFF00BFA5)))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp)) { Text("Save & Close", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun WelcomeScreen(onNext: () -> Unit) {
    val context = LocalContext.current
    var showPermissionPopup by remember { mutableStateOf(false) }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    LaunchedEffect(Unit) {
        if (!hasUsageStatsPermission()) {
            showPermissionPopup = true
        }
    }

    if (showPermissionPopup) {
        AlertDialog(
            onDismissRequest = { showPermissionPopup = false },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.size(64.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Black, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Allow MindfulMobile to have control?", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text("Control is required to track your app usage and block addictive apps when limits are reached.", color = Color.LightGray, fontSize = 14.sp)
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("View and control screen", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("It can read content on the screen and display content over other apps.", color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("View and perform actions", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("It can track your interactions with apps and perform actions on your behalf.", color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Divider(color = Color.DarkGray)
                    TextButton(onClick = {
                        showPermissionPopup = false
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Allow", color = Color(0xFF00BFA5), fontSize = 18.sp)
                    }
                    Divider(color = Color.DarkGray)
                    TextButton(onClick = { showPermissionPopup = false }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Deny", color = Color.Red, fontSize = 18.sp)
                    }
                    Divider(color = Color.DarkGray)
                    TextButton(onClick = { 
                        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}"))
                        context.startActivity(intent)
                    }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Uninstall", color = Color.Gray, fontSize = 18.sp)
                    }
                }
            },
            containerColor = Color(0xFF1B262F),
            shape = RoundedCornerShape(28.dp)
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF00BFA5), modifier = Modifier.size(100.dp))
            Text("Smart Focus", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onNext, shape = RoundedCornerShape(12.dp)) { Text("Get Started", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun BlockScreenMock(onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Warning, tint = Color.Red, modifier = Modifier.size(100.dp), contentDescription = null)
            Text("Limit Reached", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onExit) { Text("Return Home") }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) { Text(title, color = Color.White, fontSize = 24.sp) }
}
