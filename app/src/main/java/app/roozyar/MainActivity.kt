
package app.roozyar

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToLong

private val Rose = Color(0xFFB85E8C)
private val DeepRose = Color(0xFF864365)
private val Plum = Color(0xFF493248)
private val Lilac = Color(0xFF8C7AB2)
private val Blush = Color(0xFFFFEAF2)
private val PaleLilac = Color(0xFFF0EAF8)
private val Cream = Color(0xFFFFF9FC)
private val SoftText = Color(0xFF8E7C89)
private val Green = Color(0xFF398B74)
private val PaleGreen = Color(0xFFE7F5EF)
private val Red = Color(0xFFC65362)
private val PaleRed = Color(0xFFFFEAED)
private val Line = Color(0xFFF0E2EA)

private val START_DATE = LocalDate.of(2026, 12, 5) // Saturday, 14 Azar 1405
private const val DEFAULT_START = "08:00"
private const val DEFAULT_END = "13:00"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(255, 249, 252)
        window.navigationBarColor = android.graphics.Color.rgb(255, 249, 252)
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContent {
            RoozYarTheme {
                CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides
                        androidx.compose.ui.unit.LayoutDirection.Rtl
                ) {
                    RoozYarApp(applicationContext)
                }
            }
        }
    }
}

private data class WorkRecord(
    val date: String,
    val status: DayStatus,
    val startTime: String = DEFAULT_START,
    val endTime: String = DEFAULT_END
) {
    val minutes: Int get() = shiftMinutes(startTime, endTime) ?: 0
}

private enum class DayStatus { PENDING, ATTENDED, REMOVED }
private enum class AppTab { HOME, HISTORY, PROFILE }

private class AttendanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("roozyar_private_data", Context.MODE_PRIVATE)

    fun setupDone(): Boolean = prefs.getBoolean("setup_done", false)
    fun wage(): Long = prefs.getLong("hourly_wage", 0L)

    fun saveSetup(wage: Long) {
        prefs.edit().putLong("hourly_wage", wage).putBoolean("setup_done", true).apply()
    }

    fun saveWage(wage: Long) {
        prefs.edit().putLong("hourly_wage", wage).apply()
    }

    fun records(): Map<String, WorkRecord> {
        val result = linkedMapOf<String, WorkRecord>()
        val raw = prefs.getString("work_records", "{}") ?: "{}"
        runCatching {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val item = root.optJSONObject(key) ?: continue
                val status = runCatching {
                    DayStatus.valueOf(item.optString("status", "PENDING"))
                }.getOrDefault(DayStatus.PENDING)
                result[key] = WorkRecord(
                    date = key,
                    status = status,
                    startTime = item.optString("start", DEFAULT_START),
                    endTime = item.optString("end", DEFAULT_END)
                )
            }
        }
        return result
    }

    fun saveRecords(records: Map<String, WorkRecord>) {
        val root = JSONObject()
        records.forEach { (key, record) ->
            root.put(
                key,
                JSONObject()
                    .put("status", record.status.name)
                    .put("start", record.startTime)
                    .put("end", record.endTime)
            )
        }
        prefs.edit().putString("work_records", root.toString()).apply()
    }
}

@Composable
private fun RoozYarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Rose,
            onPrimary = Color.White,
            secondary = Lilac,
            onSecondary = Color.White,
            background = Cream,
            onBackground = Plum,
            surface = Color.White,
            onSurface = Plum,
            error = Red
        ),
        content = content
    )
}

@Composable
private fun RoozYarApp(context: Context) {
    val store = remember { AttendanceStore(context) }
    var setupDone by remember { mutableStateOf(store.setupDone()) }
    var wage by remember { mutableLongStateOf(store.wage()) }
    var records by remember { mutableStateOf(store.records()) }
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    val today = LocalDate.now()
    val maxWeek = if (today.isBefore(START_DATE)) 0 else
        (ChronoUnit.DAYS.between(START_DATE, today) / 7L).toInt()
    val firstPending = findFirstPendingWeek(today, maxWeek, records)
    var selectedWeek by rememberSaveable { mutableIntStateOf(firstPending) }

    LaunchedEffect(records) {
        if (setupDone) store.saveRecords(records)
    }
    LaunchedEffect(wage) {
        if (setupDone) store.saveWage(wage)
    }
    LaunchedEffect(records, maxWeek) {
        val nextPendingWeek = findFirstPendingWeek(today, maxWeek, records)
        if (selectedWeek < nextPendingWeek) selectedWeek = nextPendingWeek
        if (selectedWeek > maxWeek) selectedWeek = maxWeek
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFFFFF7FA), Color(0xFFFDF7FC), Color(0xFFF8F4FC)))
        )
    ) {
        if (!setupDone) {
            SetupScreen { newWage ->
                wage = newWage
                store.saveSetup(newWage)
                setupDone = true
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = Color.White.copy(alpha = 0.97f), tonalElevation = 8.dp) {
                        NavigationBarItem(
                            selected = selectedTab == AppTab.HOME,
                            onClick = { selectedTab = AppTab.HOME },
                            icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                            label = { Text("حضور و غیاب") }
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.HISTORY,
                            onClick = { selectedTab = AppTab.HISTORY },
                            icon = { Icon(Icons.Rounded.AutoStories, contentDescription = null) },
                            label = { Text("تاریخچه") }
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.PROFILE,
                            onClick = { selectedTab = AppTab.PROFILE },
                            icon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            label = { Text("پروفایل") }
                        )
                    }
                }
            ) { inner ->
                when (selectedTab) {
                    AppTab.HOME -> HomeScreen(
                        modifier = Modifier.padding(inner),
                        today = today,
                        selectedWeek = selectedWeek,
                        maxWeek = maxWeek,
                        records = records,
                        wage = wage,
                        onWeekChange = { selectedWeek = it.coerceIn(0, maxWeek) },
                        onAttend = { date, start, end ->
                            records = records + (date.toString() to WorkRecord(
                                date.toString(), DayStatus.ATTENDED, start, end
                            ))
                        },
                        onRemove = { date, start, end ->
                            records = records + (date.toString() to WorkRecord(
                                date.toString(), DayStatus.REMOVED, start, end
                            ))
                        },
                        onEdit = { date, start, end ->
                            val old = records[date.toString()]
                            val status = old?.status ?: DayStatus.PENDING
                            records = records + (date.toString() to WorkRecord(date.toString(), status, start, end))
                        }
                    )
                    AppTab.HISTORY -> HistoryScreen(
                        modifier = Modifier.padding(inner), today = today, records = records, wage = wage
                    )
                    AppTab.PROFILE -> ProfileScreen(
                        modifier = Modifier.padding(inner), wage = wage, onSaveWage = { wage = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupScreen(onSave: (Long) -> Unit) {
    var wageText by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                Modifier.size(94.dp).clip(RoundedCornerShape(32.dp))
                    .background(Brush.linearGradient(listOf(Rose, Lilac))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.LocalFlorist, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
            }
            Text("به روزیار خوش آمدی 🌸", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Plum)
            Text(
                "برای محاسبه درآمد ماهانه، دستمزد هر ساعت کارت را وارد کن.",
                fontSize = 14.sp, color = SoftText, textAlign = TextAlign.Center, lineHeight = 24.sp
            )
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(3.dp)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("درآمد هر ساعت", color = Plum, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = wageText,
                        onValueChange = { wageText = it.onlyDigitsAndSeparators(); showError = false },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        suffix = { Text("تومان", color = SoftText) },
                        placeholder = { Text("مثلاً ۸۰۰۰۰") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp)
                    )
                    if (showError) Text("لطفاً مبلغی بیشتر از صفر وارد کن.", color = Red, fontSize = 12.sp)
                    Button(
                        onClick = {
                            val amount = parseMoney(wageText)
                            if (amount > 0L) onSave(amount) else showError = true
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Rose)
                    ) {
                        Text("شروع کنیم", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.ArrowBack, contentDescription = null)
                    }
                }
            }
            Text("شروع برنامه: شنبه ۱۴ آذر ۱۴۰۵", color = SoftText, fontSize = 12.sp)
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    today: LocalDate,
    selectedWeek: Int,
    maxWeek: Int,
    records: Map<String, WorkRecord>,
    wage: Long,
    onWeekChange: (Int) -> Unit,
    onAttend: (LocalDate, String, String) -> Unit,
    onRemove: (LocalDate, String, String) -> Unit,
    onEdit: (LocalDate, String, String) -> Unit
) {
    var editingDate by remember { mutableStateOf<LocalDate?>(null) }
    var deviceClock by remember { mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")).toPersianDigits()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            deviceClock = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")).toPersianDigits()
        }
    }
    val monthKey = jalaliMonthKey(today)
    val monthRecords = records.values.filter {
        val date = runCatching { LocalDate.parse(it.date) }.getOrNull()
        date != null && jalaliMonthKey(date) == monthKey && it.status == DayStatus.ATTENDED
    }
    val monthMinutes = monthRecords.sumOf { it.minutes }
    val monthIncome = (wage * monthMinutes.toDouble() / 60.0).roundToLong()
    val weekStart = START_DATE.plusDays(selectedWeek.toLong() * 7L)
    val weekDates = (0..5).map { weekStart.plusDays(it.toLong()) }
    val pastDays = weekDates.count { !it.isAfter(today) }
    val finishedDays = weekDates.count {
        !it.isAfter(today) && records[it.toString()]?.status in listOf(DayStatus.ATTENDED, DayStatus.REMOVED)
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("سلام، روزت قشنگ 🌷", color = Plum, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(formatFullDate(today) + "  •  ساعت " + deviceClock, color = SoftText, fontSize = 11.sp)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(Blush), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Rose, modifier = Modifier.size(24.dp))
            }
        }

        MonthlySummaryCard(jalaliMonthTitle(today), monthMinutes, monthIncome, wage)

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("برنامه حضور", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Plum)
                        Text(
                            if (selectedWeek < maxWeek) "روزهای کاری را به‌ترتیب ثبت کن" else "هفته جاری",
                            fontSize = 12.sp, color = SoftText
                        )
                    }
                    IconButton(
                        onClick = { onWeekChange((selectedWeek + 1).coerceAtMost(maxWeek)) },
                        enabled = selectedWeek < maxWeek
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "هفته بعد", tint = if (selectedWeek < maxWeek) Rose else Line)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("هفته", fontSize = 10.sp, color = SoftText)
                        Text((selectedWeek + 1).toString().toPersianDigits(), fontSize = 16.sp, color = Plum, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = { onWeekChange((selectedWeek - 1).coerceAtLeast(0)) },
                        enabled = selectedWeek > 0
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "هفته قبل", tint = if (selectedWeek > 0) Rose else Line)
                    }
                }
                Text(
                    formatShortDate(weekStart) + "  تا  " + formatShortDate(weekStart.plusDays(5)),
                    color = DeepRose, fontWeight = FontWeight.Medium, fontSize = 12.sp
                )
                if (pastDays > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(
                            progress = { finishedDays.toFloat() / pastDays.toFloat() },
                            modifier = Modifier.weight(1f).height(7.dp).clip(CircleShape),
                            color = Green, trackColor = PaleGreen
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            finishedDays.toString().toPersianDigits() + " از " + pastDays.toString().toPersianDigits() + " روز",
                            color = SoftText, fontSize = 11.sp
                        )
                    }
                }
                weekDates.forEach { date ->
                    val record = records[date.toString()]
                    DayCard(
                        date = date,
                        record = record,
                        isFuture = date.isAfter(today),
                        onEdit = { editingDate = date },
                        onAttend = {
                            onAttend(date, record?.startTime ?: DEFAULT_START, record?.endTime ?: DEFAULT_END)
                        },
                        onRemove = {
                            onRemove(date, record?.startTime ?: DEFAULT_START, record?.endTime ?: DEFAULT_END)
                        }
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = Lilac, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("جمعه‌ها در برنامه کاری نمایش داده نمی‌شوند.", fontSize = 11.sp, color = SoftText)
        }
    }

    editingDate?.let { date ->
        val existing = records[date.toString()]
        TimeEditDialog(
            date = date,
            startTime = existing?.startTime ?: DEFAULT_START,
            endTime = existing?.endTime ?: DEFAULT_END,
            onDismiss = { editingDate = null },
            onSave = { start, end ->
                onEdit(date, start, end)
                editingDate = null
            }
        )
    }
}

@Composable
private fun MonthlySummaryCard(title: String, minutes: Int, income: Long, wage: Long) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Box(
            Modifier.background(Brush.linearGradient(listOf(Color(0xFFB85E8C), Color(0xFF8A6FA8), Color(0xFF75669D))))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("گزارش این ماه", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(25.dp))
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("ساعت کاری ثبت‌شده", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        Text(formatHours(minutes), color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("درآمد تخمینی", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        Text(formatMoney(income), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("تومان", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp)
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.22f))
                Text("نرخ هر ساعت: " + formatMoney(wage) + " تومان", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DayCard(
    date: LocalDate,
    record: WorkRecord?,
    isFuture: Boolean,
    onEdit: () -> Unit,
    onAttend: () -> Unit,
    onRemove: () -> Unit
) {
    val removed = record?.status == DayStatus.REMOVED
    val attended = record?.status == DayStatus.ATTENDED
    val foreground = when {
        removed -> Red
        isFuture -> SoftText
        attended -> Green
        else -> Plum
    }
    val background = when {
        removed -> PaleRed
        isFuture -> Color(0xFFFAF8FB)
        attended -> PaleGreen
        else -> Color(0xFFFFF9FC)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(background)
            .border(1.dp, if (removed) Color(0xFFF7D1D8) else Line.copy(alpha = 0.7f), RoundedCornerShape(19.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                formatFullDate(date), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = foreground,
                textDecoration = if (removed) TextDecoration.LineThrough else TextDecoration.None
            )
            when {
                isFuture -> Text("هنوز نرسیده", fontSize = 11.sp, color = SoftText)
                removed -> Text("این روز حذف شده است", fontSize = 11.sp, color = Red, textDecoration = TextDecoration.LineThrough)
                else -> {
                    val start = record?.startTime ?: DEFAULT_START
                    val end = record?.endTime ?: DEFAULT_END
                    val mins = shiftMinutes(start, end) ?: 0
                    Text(
                        start.toPersianDigits() + "  تا  " + end.toPersianDigits() + "   •   " + formatDuration(mins),
                        fontSize = 11.sp, color = if (attended) Green else SoftText
                    )
                }
            }
        }
        if (isFuture) {
            Text("برنامه‌ریزی‌شده", fontSize = 10.sp, color = SoftText)
        } else if (attended) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "ثبت شده", tint = Green, modifier = Modifier.size(23.dp))
                Text("ثبت شد", color = Green, fontSize = 9.sp)
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(37.dp)) {
                Icon(Icons.Rounded.Schedule, contentDescription = "ویرایش ساعت", tint = Lilac, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "حذف روز ثبت‌شده", tint = Red, modifier = Modifier.size(19.dp))
            }
        } else if (removed) {
            Icon(Icons.Rounded.Cancel, contentDescription = "حذف شده", tint = Red, modifier = Modifier.size(23.dp))
        } else {
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Schedule, contentDescription = "تغییر ساعت", tint = Lilac, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "حذف روز", tint = Red, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onAttend, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "ثبت حضور", tint = Green, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun TimeEditDialog(
    date: LocalDate,
    startTime: String,
    endTime: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var start by remember(date, startTime) { mutableStateOf(startTime) }
    var end by remember(date, endTime) { mutableStateOf(endTime) }
    val valid = shiftMinutes(start, end) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(25.dp),
        containerColor = Color.White,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("تنظیم ساعت کاری", color = Plum, fontWeight = FontWeight.Bold)
                Text(formatFullDate(date), fontSize = 12.sp, color = SoftText)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("فقط ساعت شروع و پایان را تغییر بده.", color = SoftText, fontSize = 12.sp)
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it.persianToEnglishDigits().filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                    label = { Text("ساعت شروع") },
                    placeholder = { Text("08:00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it.persianToEnglishDigits().filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                    label = { Text("ساعت پایان") },
                    placeholder = { Text("13:00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                if (!valid) {
                    Text("زمان را به شکل ساعت:دقیقه وارد کن؛ مدت شیفت باید بیشتر از صفر و حداکثر ۱۸ ساعت باشد.", color = Red, fontSize = 11.sp)
                } else {
                    Text("مدت شیفت: " + formatDuration(shiftMinutes(start, end) ?: 0), color = Green, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (valid) onSave(start, end) }, enabled = valid) {
                Text("ذخیره", color = Rose, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف", color = SoftText) } }
    )
}

@Composable
private fun HistoryScreen(
    modifier: Modifier,
    today: LocalDate,
    records: Map<String, WorkRecord>,
    wage: Long
) {
    val months = remember(today) { buildHistoryMonths(today) }
    var expandedMonth by remember { mutableStateOf(months.lastOrNull()?.key) }
    val expandedWeeks = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("تاریخچه کاری", color = Plum, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("گزارش ماه‌ها، هفته‌ها و روزهای ثبت‌شده", color = SoftText, fontSize = 12.sp)
        if (months.isEmpty()) EmptyState("هنوز روز کاری‌ای در بازه شروع ثبت نشده است.")
        months.asReversed().forEach { month ->
            val totalMinutes = month.days.mapNotNull { records[it.toString()] }
                .filter { it.status == DayStatus.ATTENDED }.sumOf { it.minutes }
            val income = (wage * totalMinutes.toDouble() / 60.0).roundToLong()
            val isExpanded = expandedMonth == month.key
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(1.dp)
            ) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { expandedMonth = if (isExpanded) null else month.key },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Blush), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = Rose)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(month.title, color = Plum, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(formatHours(totalMinutes) + " ساعت  •  " + formatMoney(income) + " تومان", color = SoftText, fontSize = 11.sp)
                        }
                        Icon(if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = Lilac)
                    }
                    if (isExpanded) {
                        HorizontalDivider(color = Line)
                        month.weeks.forEach { week ->
                            val weekKey = month.key + "_" + week.start.toString()
                            val expanded = expandedWeeks[weekKey] ?: false
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                                    .background(PaleLilac.copy(alpha = 0.55f))
                                    .clickable { expandedWeeks[weekKey] = !expanded }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.DateRange, contentDescription = null, tint = Lilac, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "هفته شروع " + formatShortDate(week.start),
                                    Modifier.weight(1f), color = Plum, fontSize = 12.sp, fontWeight = FontWeight.Medium
                                )
                                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = Lilac, modifier = Modifier.size(19.dp))
                            }
                            if (expanded) week.days.forEach { date ->
                                HistoryDayLine(date, records[date.toString()])
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun HistoryDayLine(date: LocalDate, record: WorkRecord?) {
    val status = record?.status
    val color = when (status) {
        DayStatus.ATTENDED -> Green
        DayStatus.REMOVED -> Red
        else -> SoftText
    }
    val detail = when (status) {
        DayStatus.ATTENDED -> (record?.startTime ?: DEFAULT_START).toPersianDigits() + " تا " +
            (record?.endTime ?: DEFAULT_END).toPersianDigits() + " • " + formatDuration(record?.minutes ?: 0)
        DayStatus.REMOVED -> "حذف‌شده"
        else -> "ثبت نشده"
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 9.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                formatFullDate(date), color = if (status == DayStatus.REMOVED) Red else Plum,
                fontSize = 11.sp,
                textDecoration = if (status == DayStatus.REMOVED) TextDecoration.LineThrough else TextDecoration.None
            )
            Text(
                detail, color = color, fontSize = 10.sp,
                textDecoration = if (status == DayStatus.REMOVED) TextDecoration.LineThrough else TextDecoration.None
            )
        }
        when (status) {
            DayStatus.ATTENDED -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Green, modifier = Modifier.size(17.dp))
            DayStatus.REMOVED -> Icon(Icons.Rounded.Cancel, contentDescription = null, tint = Red, modifier = Modifier.size(17.dp))
            else -> Icon(Icons.Rounded.Schedule, contentDescription = null, tint = SoftText, modifier = Modifier.size(17.dp))
        }
    }
}

private fun findFirstPendingWeek(
    today: LocalDate,
    maxWeek: Int,
    records: Map<String, WorkRecord>
): Int {
    for (week in 0..maxWeek) {
        val start = START_DATE.plusDays(week.toLong() * 7L)
        for (dayIndex in 0..5) {
            val date = start.plusDays(dayIndex.toLong())
            if (!date.isAfter(today)) {
                val status = records[date.toString()]?.status
                if (status == null || status == DayStatus.PENDING) return week
            }
        }
    }
    return maxWeek
}

private data class HistoryWeek(val start: LocalDate, val days: List<LocalDate>)
private data class HistoryMonth(val key: String, val title: String, val days: List<LocalDate>, val weeks: List<HistoryWeek>)

private fun buildHistoryMonths(today: LocalDate): List<HistoryMonth> {
    if (today.isBefore(START_DATE)) return emptyList()
    val monthDays = linkedMapOf<String, MutableList<LocalDate>>()
    var date = START_DATE
    while (!date.isAfter(today)) {
        if (date.dayOfWeek != DayOfWeek.FRIDAY) {
            monthDays.getOrPut(jalaliMonthKey(date)) { mutableListOf() }.add(date)
        }
        date = date.plusDays(1)
    }
    return monthDays.map { (key, days) ->
        val weekGroups = days.groupBy { day ->
            val offset = ChronoUnit.DAYS.between(START_DATE, day) / 7L
            START_DATE.plusDays(offset * 7L)
        }
        val weeks = weekGroups.map { (start, weekDays) -> HistoryWeek(start, weekDays) }.sortedBy { it.start }
        HistoryMonth(key, jalaliMonthTitle(days.first()), days, weeks)
    }
}

@Composable
private fun ProfileScreen(modifier: Modifier, wage: Long, onSaveWage: (Long) -> Unit) {
    var showWageDialog by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("پروفایل من", color = Plum, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("تنظیمات شخصی و دستمزد", color = SoftText, fontSize = 12.sp)
        Card(
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(PaleLilac), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = Lilac, modifier = Modifier.size(29.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("حساب کاری من", color = Plum, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("اطلاعات فقط روی همین گوشی ذخیره می‌شود", color = SoftText, fontSize = 10.sp)
                    }
                }
                HorizontalDivider(color = Line)
                Text("درآمد هر ساعت", color = SoftText, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(formatMoney(wage) + " تومان", color = Plum, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                        Text("مبنای محاسبه درآمد روزانه و ماهانه", color = SoftText, fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { showWageDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("تغییر")
                    }
                }
            }
        }
        Card(
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("برنامه کاری پیش‌فرض", color = Plum, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                ProfileInfoRow(Icons.Rounded.Event, "شروع ثبت", "شنبه ۱۴ آذر ۱۴۰۵")
                ProfileInfoRow(Icons.Rounded.AccessTime, "ساعت کاری", "۰۸:۰۰ تا ۱۳:۰۰ (۵ ساعت)")
                ProfileInfoRow(Icons.Rounded.CalendarViewWeek, "روزهای کاری", "شنبه تا پنجشنبه")
                ProfileInfoRow(Icons.Rounded.Block, "روز تعطیل", "جمعه")
            }
        }
        Card(
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Blush.copy(alpha = 0.72f))
        ) {
            Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Rose)
                Spacer(Modifier.width(9.dp))
                Text("روز‌یار؛ ثبت ساده‌تر، خیال آسوده‌تر.", color = DeepRose, fontSize = 12.sp)
            }
        }
    }

    if (showWageDialog) {
        WageEditDialog(wage, onDismiss = { showWageDialog = false }) {
            onSaveWage(it)
            showWageDialog = false
        }
    }
}

@Composable
private fun ProfileInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Lilac, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = SoftText, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = Plum, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun WageEditDialog(current: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color.White,
        title = { Text("تغییر دستمزد ساعتی", color = Plum, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.onlyDigitsAndSeparators(); error = false },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    suffix = { Text("تومان") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp)
                )
                if (error) Text("مبلغ معتبر وارد کن.", color = Red, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = parseMoney(text)
                if (amount > 0L) onSave(amount) else error = true
            }) { Text("ذخیره", color = Rose, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف", color = SoftText) } }
    )
}

@Composable
private fun EmptyState(message: String) {
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.EventAvailable, contentDescription = null, tint = Lilac, modifier = Modifier.size(32.dp))
            Text(message, color = SoftText, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

private fun shiftMinutes(start: String, end: String): Int? = runCatching {
    val first = LocalTime.parse(start)
    val last = LocalTime.parse(end)
    var minutes = Duration.between(first, last).toMinutes().toInt()
    if (minutes <= 0) minutes += 24 * 60
    if (minutes <= 0 || minutes > 18 * 60) null else minutes
}.getOrNull()

private fun parseMoney(value: String): Long =
    value.persianToEnglishDigits().filter { it.isDigit() }.toLongOrNull() ?: 0L

private fun String.onlyDigitsAndSeparators(): String =
    filter { it.isDigit() || it == ',' || it == '٬' || it == ' ' }

private fun String.persianToEnglishDigits(): String {
    val persian = "۰۱۲۳۴۵۶۷۸۹"
    val arabic = "٠١٢٣٤٥٦٧٨٩"
    return map { ch ->
        when {
            persian.indexOf(ch) >= 0 -> ('0'.code + persian.indexOf(ch)).toChar()
            arabic.indexOf(ch) >= 0 -> ('0'.code + arabic.indexOf(ch)).toChar()
            else -> ch
        }
    }.joinToString("")
}

private fun String.toPersianDigits(): String {
    val digits = "۰۱۲۳۴۵۶۷۸۹"
    return map { ch -> if (ch in '0'..'9') digits[ch - '0'] else ch }.joinToString("")
}

private fun formatMoney(value: Long): String =
    String.format(Locale.US, "%,d", value).toPersianDigits()

private fun formatHours(minutes: Int): String {
    val hours = minutes / 60
    val remaining = minutes % 60
    return if (remaining == 0) hours.toString().toPersianDigits()
    else String.format(Locale.US, "%.1f", minutes / 60.0).toPersianDigits()
}

private fun formatDuration(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> (rest.toString() + " دقیقه").toPersianDigits()
        rest == 0 -> (hours.toString() + " ساعت").toPersianDigits()
        else -> (hours.toString() + " ساعت و " + rest.toString() + " دقیقه").toPersianDigits()
    }
}

private fun jalaliMonthKey(date: LocalDate): String {
    val jalali = gregorianToJalali(date)
    return jalali.year.toString() + "-" + jalali.month.toString().padStart(2, '0')
}

private fun jalaliMonthTitle(date: LocalDate): String {
    val jalali = gregorianToJalali(date)
    return monthName(jalali.month) + " " + jalali.year.toString().toPersianDigits()
}

private fun formatFullDate(date: LocalDate): String {
    val jalali = gregorianToJalali(date)
    return weekdayName(date.dayOfWeek) + "، " +
        jalali.day.toString().toPersianDigits() + " " + monthName(jalali.month) + " " + jalali.year.toString().toPersianDigits()
}

private fun formatShortDate(date: LocalDate): String {
    val jalali = gregorianToJalali(date)
    return jalali.day.toString().toPersianDigits() + " " +
        monthName(jalali.month) + " " + jalali.year.toString().toPersianDigits()
}

private fun weekdayName(day: DayOfWeek): String = when (day) {
    DayOfWeek.SATURDAY -> "شنبه"
    DayOfWeek.SUNDAY -> "یکشنبه"
    DayOfWeek.MONDAY -> "دوشنبه"
    DayOfWeek.TUESDAY -> "سه‌شنبه"
    DayOfWeek.WEDNESDAY -> "چهارشنبه"
    DayOfWeek.THURSDAY -> "پنجشنبه"
    DayOfWeek.FRIDAY -> "جمعه"
}

private fun monthName(month: Int): String = when (month) {
    1 -> "فروردین"
    2 -> "اردیبهشت"
    3 -> "خرداد"
    4 -> "تیر"
    5 -> "مرداد"
    6 -> "شهریور"
    7 -> "مهر"
    8 -> "آبان"
    9 -> "آذر"
    10 -> "دی"
    11 -> "بهمن"
    else -> "اسفند"
}

private data class JalaliDate(val year: Int, val month: Int, val day: Int)

private fun gregorianToJalali(date: LocalDate): JalaliDate {
    val monthDays = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    val gy = date.year - 1600
    val gm = date.monthValue - 1
    val gd = date.dayOfMonth - 1
    var gDayNo = 365 * gy + (gy + 3) / 4 - (gy + 99) / 100 + (gy + 399) / 400
    for (i in 0 until gm) gDayNo += monthDays[i]
    if (gm > 1 && isGregorianLeap(date.year)) gDayNo++
    gDayNo += gd

    var jDayNo = gDayNo - 79
    val jNp = jDayNo / 12053
    jDayNo %= 12053
    var jy = 979 + 33 * jNp + 4 * (jDayNo / 1461)
    jDayNo %= 1461
    if (jDayNo >= 366) {
        jy += (jDayNo - 1) / 365
        jDayNo = (jDayNo - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (jDayNo < 186) {
        jm = 1 + jDayNo / 31
        jd = 1 + jDayNo % 31
    } else {
        jm = 7 + (jDayNo - 186) / 30
        jd = 1 + (jDayNo - 186) % 30
    }
    return JalaliDate(jy, jm, jd)
}

private fun isGregorianLeap(year: Int): Boolean =
    year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
