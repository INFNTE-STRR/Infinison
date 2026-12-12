package com.tactical.dropzone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

// PUBG Tactical Color Palette
val TacticalObsidian = Color(0xFF0A0C0E)
val TacticalSurface = Color(0xFF13171C)
val PubgAmber = Color(0xFFF2A900)
val HudCyan = Color(0xFF38BDF8)
val HudTextPrimary = Color(0xFFF1F5F9)
val HudTextMuted = Color(0xFF64748B)
val HudBorder = Color(0xFF1E293B)

data class AppItem(
    val label: String,
    val packageName: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Prevent back button from exiting the launcher
            BackHandler(enabled = true) { }
            DropzoneLauncherScreen()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DropzoneLauncherScreen() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Load installed apps
    val allApps = remember { loadInstalledApps(context) }

    // Persistent pinned apps (Loadout) using SharedPreferences
    val prefs = remember { context.getSharedPreferences("dropzone_prefs", Context.MODE_PRIVATE) }
    var pinnedPackages by remember {
        mutableStateOf(
            prefs.getStringSet("pinned_apps", null)
                ?: allApps.take(5).map { it.packageName }.toSet()
        )
    }

    fun togglePin(pkg: String) {
        val updated = pinnedPackages.toMutableSet()
        if (updated.contains(pkg)) updated.remove(pkg) else updated.add(pkg)
        pinnedPackages = updated
        prefs.edit().putStringSet("pinned_apps", updated).apply()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // Live Clock & Date
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE // dd MMM", Locale.getDefault())
        while (true) {
            val now = Date()
            currentTime = timeFmt.format(now)
            currentDate = dateFmt.format(now).uppercase()
            delay(1000L)
        }
    }

    // Live Battery Level
    val batteryLevel by rememberBatteryLevel(context)

    // Search & Scrubber State
    var searchQuery by remember { mutableStateOf("") }
    var activeLetter by remember { mutableStateOf<Char?>(null) }

    val filteredApps = remember(searchQuery, allApps) {
        if (searchQuery.isBlank()) allApps
        else allApps.filter { it.label.contains(searchQuery, ignoreCase = true) }
    }

    val loadoutApps = remember(pinnedPackages, allApps) {
        allApps.filter { pinnedPackages.contains(it.packageName) }
    }

    val alphabet = remember(allApps) {
        allApps.mapNotNull { it.label.firstOrNull()?.uppercaseChar() }
            .distinct()
            .sorted()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E1217), TacticalObsidian, Color(0xFF06080A))
                )
            )
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp, end = 36.dp, top = 12.dp, bottom = 12.dp)
        ) {
            // 1. PUBG-STYLE TOP COMPASS & TELEMETRY BAR
            TacticalCompassHeader(
                time = currentTime,
                date = currentDate,
                battery = batteryLevel
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 2. MINIMALIST TACTICAL SEARCH BAR
            TacticalSearchBox(
                query = searchQuery,
                onQueryChange = { searchQuery = it }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 3. NIAGARA-STYLE SINGLE COLUMN LIST (LOADOUT + ALL APPS)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 48.dp)
            ) {
                // Show Pinned "Primary Loadout" when not searching
                if (searchQuery.isBlank() && loadoutApps.isNotEmpty()) {
                    item {
                        SectionTag(title = "PRIMARY LOADOUT // PINNED")
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    items(loadoutApps, key = { "pin_${it.packageName}" }) { app ->
                        TacticalAppRow(
                            app = app,
                            isPinned = true,
                            onLaunch = { launchApp(context, app.packageName) },
                            onLongPress = { togglePin(app.packageName) }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(20.dp))
                        SectionTag(title = "FULL INVENTORY // ${allApps.size} UNITS")
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                // Alphabetical App List
                items(filteredApps, key = { it.packageName }) { app ->
                    TacticalAppRow(
                        app = app,
                        isPinned = pinnedPackages.contains(app.packageName),
                        onLaunch = { launchApp(context, app.packageName) },
                        onLongPress = { togglePin(app.packageName) }
                    )
                }
            }
        }

        // 4. CENTER HUD LETTER CALLOUT WHEN SCRUBBING
        activeLetter?.let { letter ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(84.dp)
                    .background(TacticalSurface.copy(alpha = 0.92f), RoundedCornerShape(4.dp))
                    .border(1.5.dp, PubgAmber, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter.toString(),
                    color = PubgAmber,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // 5. NIAGARA-STYLE RIGHT EDGE TACTICAL SCRUBBER
        if (searchQuery.isBlank() && alphabet.isNotEmpty()) {
            AlphabetScrubber(
                letters = alphabet,
                activeLetter = activeLetter,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp),
                onLetterSelected = { letter ->
                    if (activeLetter != letter) {
                        activeLetter = letter
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val targetIndex = filteredApps.indexOfFirst {
                            it.label.startsWith(letter, ignoreCase = true)
                        }
                        if (targetIndex >= 0) {
                            val headerOffset = if (loadoutApps.isNotEmpty()) loadoutApps.size + 2 else 0
                            coroutineScope.launch {
                                listState.scrollToItem(targetIndex + headerOffset)
                            }
                        }
                    }
                },
                onScrubEnd = { activeLetter = null }
            )
        }
    }
}

@Composable
fun TacticalCompassHeader(time: String, date: String, battery: Int) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // PUBG Compass Tick Strip
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val width = size.width
            val center = width / 2f
            val step = width / 24f
            for (i in 0..24) {
                val x = i * step
                val isMajor = i % 4 == 0
                drawLine(
                    color = if (i == 12) PubgAmber else HudTextMuted.copy(alpha = 0.45f),
                    start = Offset(x, if (isMajor) 2f else 6f),
                    end = Offset(x, 14f),
                    strokeWidth = if (i == 12) 4f else 2f
                )
            }
            // Center Aiming Triangle Indicator
            drawCircle(color = PubgAmber, radius = 4f, center = Offset(center, 2f))
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = time,
                    color = HudTextPrimary,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = date,
                    color = PubgAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.5.sp
                )
            }

            // Battery / Health Bar Style Readout
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "PWR // $battery%",
                    color = if (battery <= 20) Color(0xFFEF4444) else HudTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(6.dp)
                        .background(HudBorder)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(battery.coerceIn(0, 100) / 100f)
                            .background(if (battery <= 20) Color(0xFFEF4444) else PubgAmber)
                    )
                }
            }
        }
    }
}

@Composable
fun TacticalSearchBox(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TacticalSurface, RoundedCornerShape(4.dp))
            .border(1.dp, if (query.isNotEmpty()) PubgAmber else HudBorder, RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = ">_",
            color = PubgAmber,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "SCAN INVENTORY...",
                    color = HudTextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = HudTextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                ),
                cursorBrush = SolidColor(PubgAmber),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Text(
                text = "[CLR]",
                color = PubgAmber,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier.clickable { onQueryChange("") }
            )
        }
    }
}

@Composable
fun SectionTag(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(PubgAmber)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = HudTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.4.sp
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TacticalAppRow(
    app: AppItem,
    isPinned: Boolean,
    onLaunch: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onLaunch,
                onLongClick = onLongPress
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Tactical Marker Bar
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .background(if (isPinned) PubgAmber else HudBorder)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = app.label,
            color = if (isPinned) HudTextPrimary else HudTextPrimary.copy(alpha = 0.85f),
            fontSize = if (isPinned) 19.sp else 17.sp,
            fontWeight = if (isPinned) FontWeight.SemiBold else FontWeight.Normal,
            letterSpacing = 0.4.sp,
            modifier = Modifier.weight(1f)
        )
        if (isPinned) {
            Text(
                text = "EQP",
                color = PubgAmber.copy(alpha = 0.75f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AlphabetScrubber(
    letters: List<Char>,
    activeLetter: Char?,
    modifier: Modifier = Modifier,
    onLetterSelected: (Char) -> Unit,
    onScrubEnd: () -> Unit
) {
    Column(
        modifier = modifier
            .width(24.dp)
            .pointerInput(letters) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        val idx = ((offset.y / size.height) * letters.size)
                            .toInt()
                            .coerceIn(0, letters.lastIndex)
                        onLetterSelected(letters[idx])
                    },
                    onVerticalDrag = { change, _ ->
                        val idx = ((change.position.y / size.height) * letters.size)
                            .toInt()
                            .coerceIn(0, letters.lastIndex)
                        onLetterSelected(letters[idx])
                    },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubEnd
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        letters.forEach { letter ->
            val isSelected = letter == activeLetter
            Text(
                text = letter.toString(),
                color = if (isSelected) PubgAmber else HudTextMuted,
                fontSize = if (isSelected) 13.sp else 10.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

fun loadInstalledApps(context: Context): List<AppItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val resolved: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
    return resolved
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            AppItem(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

fun launchApp(context: Context, packageName: String) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
    }
}

@Composable
fun rememberBatteryLevel(context: Context): State<Int> {
    val batteryState = remember { mutableIntStateOf(100) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) {
                    batteryState.intValue = (level * 100) / scale
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return batteryState
}
