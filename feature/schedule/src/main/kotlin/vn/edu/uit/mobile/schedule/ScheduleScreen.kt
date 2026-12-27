package vn.edu.uit.mobile.schedule

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.datetime.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.schedule.R
import vn.edu.uit.mobile.model.*

@Immutable data class ScheduleState(val snapshot: PortalSnapshot = PortalSnapshot(), val anchor: LocalDate = today(), val monthly: Boolean = false, val focusRequest: Int = 0, val calendarExportBusy: Boolean = false, val calendarExportMessage: CalendarExportMessage? = null, val calendarSession: Long = 0)
enum class CalendarExportMessage(val error: Boolean = false) { SAVED, CANCELED, REVIEW(true), SAVE_FAILED(true), NO_PICKER(true), NO_CALENDAR(true), SHARE_FAILED(true), SHARE_OPENED }
sealed interface ScheduleIntent {
    data class Move(val amount: Int) : ScheduleIntent
    data object Toggle : ScheduleIntent
    data class Semester(val date: LocalDate) : ScheduleIntent
    data class Date(val date: LocalDate) : ScheduleIntent
    data class FocusDate(val date: LocalDate) : ScheduleIntent
}
class ScheduleViewModel(private val repository: PortalRepository, accounts: AccountRepository, freeTimeStorage: FreeTimeBlockStorage? = null) : BaseMviViewModel<ScheduleState, ScheduleIntent, Unit>(ScheduleState()) {
    val freeTimePlanner = FreeTimePlanner(freeTimeStorage)
    init {
        viewModelScope.launch {
            repository.snapshot.collect {
                state.value = state.value.copy(snapshot = it)
            }
        }
        viewModelScope.launch {
            var previous: Set<String>? = null
            accounts.accounts.collect { values ->
                val ids = values.map { it.id }.toSet()
                freeTimePlanner.onAccounts(ids)
                if (previous != null && previous != ids) {
                    pendingCalendarExport = null
                    state.value = state.value.copy(calendarSession = state.value.calendarSession + 1, calendarExportBusy = false, calendarExportMessage = CalendarExportMessage.REVIEW)
                }
                previous = ids
            }
        }
    }
    private var pendingCalendarExport: Pair<Long, CalendarExportPlan>? = null
    fun retryCalendar(months: List<CalendarMonthSync>) {
        viewModelScope.launch {
            months.filter { it.failed }.distinctBy { it.year to it.month }.forEach { repository.calendar(it.year, it.month) }
        }
    }
    private fun validateCalendar(plan: CalendarExportPlan, session: Long = state.value.calendarSession) {
        check(session == state.value.calendarSession)
        check(plan.entries.isNotEmpty())
        check(plan.entries == CalendarFileExport().plan(state.value.snapshot, plan.options).entries)
    }
    fun prepareCalendarExport(plan: CalendarExportPlan, expectedSession: Long = state.value.calendarSession): String? {
        if (state.value.calendarExportBusy) return null
        return try {
            validateCalendar(plan, expectedSession)
            pendingCalendarExport = state.value.calendarSession to plan
            state.value = state.value.copy(calendarExportBusy = true, calendarExportMessage = null)
            plan.fileName
        } catch (e: Exception) {
            state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.REVIEW)
            null
        }
    }
    fun calendarPickerUnavailable() {
        pendingCalendarExport = null
        state.value = state.value.copy(calendarExportBusy = false, calendarExportMessage = CalendarExportMessage.NO_PICKER)
    }
    fun calendarAppUnavailable() {
        state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.NO_CALENDAR)
    }
    fun completeCalendarExport(context: Context, uri: Uri?) = viewModelScope.launch {
        val pending = pendingCalendarExport
        val session = state.value.calendarSession
        pendingCalendarExport = null
        if (uri == null) {
            state.value = state.value.copy(calendarExportBusy = false, calendarExportMessage = CalendarExportMessage.CANCELED)
            return@launch
        }
        try {
            check(pending != null)
            val plan = pending.second
            validateCalendar(plan, pending.first)
            val bytes = withContext(Dispatchers.Default) { CalendarFileExport().render(plan, Clock.System.now().epochSeconds).toByteArray(Charsets.UTF_8) }
            validateCalendar(plan, pending.first)
            withContext(Dispatchers.IO) {
                val stream = context.applicationContext.contentResolver.openOutputStream(uri, "wt") ?: error("No output stream")
                stream.use { it.write(bytes) }
            }
            if (session == state.value.calendarSession) state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.SAVED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (session == state.value.calendarSession) state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.SAVE_FAILED)
        } finally {
            if (session == state.value.calendarSession) state.value = state.value.copy(calendarExportBusy = false)
        }
    }
    suspend fun shareCalendar(context: Context, plan: CalendarExportPlan, expectedSession: Long = state.value.calendarSession, launch: (android.content.Intent) -> Unit) {
        if (state.value.calendarExportBusy) return
        val session = expectedSession
        if (session != state.value.calendarSession) {
            state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.REVIEW)
            return
        }
        var file: java.io.File? = null
        var launched = false
        state.value = state.value.copy(calendarExportBusy = true, calendarExportMessage = null)
        try {
            validateCalendar(plan, session)
            withContext(Dispatchers.IO) { file = CalendarFileShares.write(context.applicationContext, plan) }
            currentCoroutineContext().ensureActive()
            validateCalendar(plan, session)
            launch(CalendarFileShares.intent(context, requireNotNull(file)))
            launched = true
            state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.SHARE_OPENED)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (session == state.value.calendarSession) state.value = state.value.copy(calendarExportMessage = CalendarExportMessage.SHARE_FAILED)
        } finally {
            if (!launched) withContext(NonCancellable + Dispatchers.IO) { file?.delete() }
            if (session == state.value.calendarSession) state.value = state.value.copy(calendarExportBusy = false)
        }
    }
    override fun onIntent(intent: ScheduleIntent) {
        state.value = when (intent) {
            is ScheduleIntent.Move -> state.value.copy(anchor = state.value.anchor.plus(intent.amount, if (state.value.monthly) DateTimeUnit.MONTH else DateTimeUnit.WEEK))
            ScheduleIntent.Toggle -> state.value.copy(monthly = !state.value.monthly)
            is ScheduleIntent.Date -> state.value.copy(anchor = intent.date)
            is ScheduleIntent.Semester -> state.value.copy(anchor = intent.date)
            is ScheduleIntent.FocusDate -> state.value.copy(anchor = intent.date, monthly = false, focusRequest = state.value.focusRequest + 1)
        }
        if (state.value.monthly) viewModelScope.launch { repository.calendar(state.value.anchor.year, state.value.anchor.monthNumber) }
    }
}

@Composable fun ScheduleScreen(viewModel: ScheduleViewModel, workload: WorkloadViewModel? = null, revision: RevisionViewModel? = null, onCourse: (Course) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var exporting by rememberSaveable { mutableStateOf(false) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var sharingImage by rememberSaveable { mutableStateOf(false) }
    var showingWorkload by rememberSaveable { mutableStateOf(false) }
    var showingRevision by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showingRevision, revision) { if (showingRevision) revision?.open() }
    DisposableEffect(revision) { onDispose { revision?.close() } }
    LaunchedEffect(showingWorkload, workload) { if (showingWorkload) workload?.open() }
    DisposableEffect(workload) { onDispose { workload?.close() } }
    LaunchedEffect(state.focusRequest) {
        if (state.focusRequest > 0) {
            sharingImage = false
            showingWorkload = false
            showingRevision = false
            revision?.close()
            workload?.close()
        }
    }
    val freeTime by viewModel.freeTimePlanner.uiState.collectAsStateWithLifecycle()
    val activityContext = LocalContext.current
    val context = activityContext.applicationContext
    val exportScope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri -> viewModel.completeCalendarExport(context, uri) }
    if (showingRevision && revision != null) {
        RevisionScreen(revision) {
            revision.close()
            showingRevision = false
        }
    } else if (showingWorkload && workload != null) {
        WorkloadScreen(workload, {
            workload.close()
            showingWorkload = false
        }, {
            workload.close()
            showingWorkload = false
            viewModel.freeTimePlanner.open(state.anchor)
            finding = true
        })
    } else if (sharingImage) {
        val session = freeTime.session
        key(session) {
            TimetableImageScreen(state.snapshot, state.anchor, { sharingImage = false }) { plan ->
                session == viewModel.freeTimePlanner.uiState.value.session && runCatching { TimetableImageExport().plan(viewModel.uiState.value.snapshot, plan.options) == plan }.getOrDefault(false)
            }
        }
    } else if (exporting) {
        key(state.calendarSession) {
            CalendarExportContent(state.snapshot, state.anchor, state.calendarExportBusy, state.calendarExportMessage, { exporting = false }, { entry ->
                try {
                    activityContext.startActivity(calendarInsertIntent(entry, state.snapshot.updatedAt))
                } catch (_: android.content.ActivityNotFoundException) {
                    viewModel.calendarAppUnavailable()
                }
            }, onShare = { plan ->
                exportScope.launch { viewModel.shareCalendar(context, plan, state.calendarSession) { send -> activityContext.startActivity(android.content.Intent.createChooser(send, context.getString(R.string.exp_share))) } }
            }) { plan ->
                viewModel.prepareCalendarExport(plan, state.calendarSession)?.let { fileName ->
                    try {
                        picker.launch(fileName)
                    } catch (_: android.content.ActivityNotFoundException) {
                        viewModel.calendarPickerUnavailable()
                    }
                }
            }
        }
    } else if (finding) {
        val planner = viewModel.freeTimePlanner
        val planningSession = freeTime.session
        FreeTimeContent(state.snapshot, freeTime, {
            planner.close()
            finding = false
        }, planner::date, planner::start, planner::end, planner::minimum, planner::buffer, { title, start, end -> planner.addForSession(planningSession, title, start, end) }, planner::remove, planner::saveOnDevice)
    } else {
        ScheduleContent(
            state,
            viewModel::onIntent,
            onCourse,
            { exporting = true },
            {
                viewModel.freeTimePlanner.open(state.anchor)
                finding = true
            },
            { sharingImage = true },
            workload?.let {
                {
                    showingWorkload = true
                }
            },
            revision?.let { { showingRevision = true } },
            onRetryCalendar = viewModel::retryCalendar
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleContent(state: ScheduleState, onIntent: (ScheduleIntent) -> Unit = {}, onCourse: (Course) -> Unit = {}, onExport: (() -> Unit)? = null, onFreeTime: (() -> Unit)? = null, onShareImage: (() -> Unit)? = null, onWorkload: (() -> Unit)? = null, onRevision: (() -> Unit)? = null, onRetryCalendar: (List<CalendarMonthSync>) -> Unit = {}) {
    var selected by remember { mutableStateOf<ScheduleEntry?>(null) }
    var semesters by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("All events") }
    var mode by rememberSaveable { mutableStateOf("Day") }
    LaunchedEffect(state.focusRequest) {
        if (state.focusRequest > 0) {
            mode = "Day"
            filter = "All events"
            selected = null
        }
    }
    val week = state.anchor.minus(state.anchor.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    val month = LocalDate(state.anchor.year, state.anchor.monthNumber, 1)
    val first = when (mode) {
        "Month" -> month
        "Week" -> week
        else -> state.anchor
    }
    val last = when (mode) {
        "Month" -> month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        "Week" -> week.plus(6, DateTimeUnit.DAY)
        else -> first
    }
    // Returning to Today should preserve the chosen mode and filters while
    // ending an in-flight transition, even if today happens to be one day away.
    var jump by remember { mutableIntStateOf(0) }
    val agendaMotion = key(mode, state.focusRequest, jump) {
        rememberPaneMotion(first) { previous, selectedDate ->
            val days = previous.daysUntil(selectedDate)
            when {
                mode == "Day" && kotlin.math.abs(days) == 1 -> days
                mode == "Week" && kotlin.math.abs(days) == 7 -> days / 7
                else -> 0
            }
        }
    }
    val visibleMonths = state.snapshot.calendarMonths.filter {
        it.year == first.year && it.month == first.monthNumber || it.year == last.year && it.month == last.monthNumber
    }
    val all = remember(state.snapshot, first, last) { GetUnifiedScheduleUseCase()(state.snapshot, first, last) }
    val entries = all.filter {
        when (filter) {
            "Classes" -> it.kind in setOf(ScheduleKind.CLASS, ScheduleKind.CANCELED, ScheduleKind.MAKE_UP)
            "Exams" -> it.kind == ScheduleKind.EXAM
            "Deadlines" -> it.kind == ScheduleKind.DEADLINE
            else -> true
        }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("schedule-content"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { PageHeading(stringResource(R.string.sched_title), stringResource(R.string.sched_subtitle)) }
                if (onExport != null) IconButton(onExport) { Icon(Icons.Outlined.SaveAlt, stringResource(R.string.sched_export)) }
            }
            if (onFreeTime != null) AssistChip(onClick = onFreeTime, shape = TechnicalShapes.Control, label = { Text(stringResource(R.string.sched_free_time)) }, leadingIcon = { Icon(Icons.Outlined.EventAvailable, null, Modifier.size(18.dp)) })
            if (onShareImage != null) AssistChip(onClick = onShareImage, shape = TechnicalShapes.Control, label = { Text(stringResource(R.string.ti_entry)) }, leadingIcon = { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)) })
            if (onWorkload != null) AssistChip(onClick = onWorkload, shape = TechnicalShapes.Control, label = { Text(stringResource(R.string.wl_entry)) }, leadingIcon = { Icon(Icons.Outlined.Assessment, null, Modifier.size(18.dp)) })
            if (onRevision != null) AssistChip(onClick = onRevision, shape = TechnicalShapes.Control, label = { Text(stringResource(R.string.rp_entry)) }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.EventNote, null, Modifier.size(18.dp)) })
        }
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(monthYear(state.anchor), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.sched_events, entries.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { if (mode == "Day") onIntent(ScheduleIntent.Date(state.anchor.minus(1, DateTimeUnit.DAY))) else onIntent(ScheduleIntent.Move(-1)) }) { Icon(Icons.Outlined.ChevronLeft, stringResource(R.string.sched_previous)) }
                    IconButton(onClick = { if (mode == "Day") onIntent(ScheduleIntent.Date(state.anchor.plus(1, DateTimeUnit.DAY))) else onIntent(ScheduleIntent.Move(1)) }) { Icon(Icons.Outlined.ChevronRight, stringResource(R.string.sched_next)) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                        listOf("Day", "Week", "Month").forEach { label ->
                            SegmentedButton(selected = mode == label, onClick = {
                                mode = label
                                if ((label == "Month") != state.monthly) onIntent(ScheduleIntent.Toggle)
                            }, shape = TechnicalShapes.Control, label = { Text(modeLabel(label)) })
                        }
                    }
                    TextButton(shape = TechnicalShapes.Control, onClick = {
                        jump++
                        onIntent(ScheduleIntent.Date(today()))
                    }) { Text(stringResource(R.string.sched_today)) }
                }
                if (mode == "Day") {
                    val dateBar = key(week, state.focusRequest, jump) { Modifier.daySelection(state.anchor.dayOfWeek.isoDayNumber - 1) }
                    Row(Modifier.fillMaxWidth().then(dateBar), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(7) { offset ->
                            val date = week.plus(offset, DateTimeUnit.DAY)
                            val active = date == state.anchor
                            val dayDescription = stringResource(R.string.sched_show_day, date.toString())
                            Column(
                                Modifier.weight(1f).clip(TechnicalShapes.Control)
                                    .clickable { onIntent(ScheduleIntent.Date(date)) }.padding(vertical = 10.dp).semantics {
                                        this.selected = active
                                        contentDescription = dayDescription
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(shortWeekday(date.dayOfWeek), style = MaterialTheme.typography.labelSmall, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    AssistChip(shape = TechnicalShapes.Control, onClick = { semesters = true }, label = { Text(stringResource(R.string.sched_semester)) }, leadingIcon = { Icon(Icons.Outlined.Tune, stringResource(R.string.sched_select_semester), Modifier.size(16.dp)) })
                    DropdownMenu(semesters, { semesters = false }) {
                        state.snapshot.timetable.map { it.startDate }.distinct().sortedDescending().forEach { date ->
                            DropdownMenuItem(text = { Text(stringResource(R.string.sched_semester_from, date)) }, onClick = {
                                onIntent(ScheduleIntent.Semester(LocalDate.parse(date)))
                                semesters = false
                            })
                        }
                        if (state.snapshot.timetable.isEmpty()) DropdownMenuItem(text = { Text(stringResource(R.string.sched_sync_daa)) }, onClick = { semesters = false }, enabled = false)
                    }
                }
                listOf("All events", "Classes", "Exams", "Deadlines").forEach { label -> FilterChip(shape = TechnicalShapes.Control, selected = filter == label, onClick = { filter = label }, label = { Text(filterLabel(label)) }) }
            }
        }
        if (mode == "Month") {
            item {
                MonthCalendar(month, entries, state.anchor) { date ->
                    onIntent(ScheduleIntent.Date(date))
                    if (state.monthly) onIntent(ScheduleIntent.Toggle)
                    mode = "Day"
                }
            }
        }
        if (visibleMonths.any { it.failed }) {
            item { CalendarSyncNotice(visibleMonths) { onRetryCalendar(visibleMonths) } }
        } else if (entries.isEmpty()) {
            item { EmptyState(stringResource(R.string.sched_empty_title), stringResource(R.string.sched_empty_body, modeLabel(mode)), modifier = agendaMotion) }
        }
        entries.groupBy { dateText(it.start) }.forEach { (date, rows) ->
            item(key = "date:$date") {
                Box(agendaMotion) { SectionHeading(friendlyDate(LocalDate.parse(date)), if (mode == "Week") stringResource(R.string.sched_week_count, rows.size) else null) }
            }
            rows.forEach { entry -> item(key = entry.key) { ScheduleCard(entry, agendaMotion) { selected = entry } } }
        }
    }
    selected?.let { entry ->
        ModalBottomSheet(shape = TechnicalShapes.Dialog, onDismissRequest = { selected = null }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                StatusPill(scheduleLabel(entry.kind), scheduleColor(entry.kind), true)
                Text(entry.title, style = MaterialTheme.typography.headlineMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(Icons.Outlined.Schedule, scheduleColor(entry.kind))
                    Column {
                        Text(friendlyDate(Instant.fromEpochSeconds(entry.start).toLocalDateTime(UitTimeZone).date), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.sched_vietnam_time, "${clockText(entry.start)}${if (entry.end > entry.start) "–${clockText(entry.end)}" else ""}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (entry.classCode.isNotBlank()) DetailLine(Icons.Outlined.Class, stringResource(R.string.sched_class), entry.classCode)
                if (entry.room.isNotBlank()) {
                    val roomText = UitRoomDecoder.decode(entry.room)?.let {
                        stringResource(R.string.sched_room_decoded, entry.room, it.building, it.floor)
                    } ?: entry.room
                    DetailLine(Icons.Outlined.LocationOn, stringResource(R.string.sched_room), roomText)
                }
                state.snapshot.timetable.firstOrNull { it.classCode == entry.classCode }?.lecturerName?.takeIf(String::isNotBlank)?.let { DetailLine(Icons.Outlined.PersonOutline, stringResource(R.string.sched_lecturer), it) }
                val notices = state.snapshot.notices.filter { it.classCode == entry.classCode }
                if (notices.isNotEmpty()) {
                    SectionHeading(stringResource(R.string.sched_updates))
                    notices.forEach { InlineNotice("${it.title} · ${it.targetDate}", it.type == ScheduleChangeType.CANCELED) }
                }
                entry.course?.let { course ->
                    Button(onClick = {
                        selected = null
                        onCourse(course)
                    }, modifier = Modifier.fillMaxWidth(), shape = TechnicalShapes.Control) {
                        Text(stringResource(R.string.sched_open_course))
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable private fun modeLabel(key: String): String = stringResource(
    when (key) {
        "Week" -> R.string.sched_mode_week
        "Month" -> R.string.sched_mode_month
        else -> R.string.sched_mode_day
    }
)

@Composable private fun filterLabel(key: String): String = stringResource(
    when (key) {
        "Classes" -> R.string.sched_filter_classes
        "Exams" -> R.string.sched_filter_exams
        "Deadlines" -> R.string.sched_filter_deadlines
        else -> R.string.sched_filter_all
    }
)

@Composable private fun DetailLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable private fun MonthCalendar(month: LocalDate, entries: List<ScheduleEntry>, selected: LocalDate, onDate: (LocalDate) -> Unit) {
    val offset = month.dayOfWeek.isoDayNumber - 1
    val days = month.plus(1, DateTimeUnit.MONTH).toEpochDays() - month.toEpochDays()
    Panel {
        Row(Modifier.fillMaxWidth()) { stringArrayResource(R.array.month_weekdays).forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        repeat((offset + days + 6) / 7) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { column ->
                    val index = row * 7 + column - offset
                    if (index !in 0 until days) {
                        Spacer(Modifier.weight(1f).height(54.dp))
                    } else {
                        val date = month.plus(index, DateTimeUnit.DAY)
                        val events = entries.filter { dateText(it.start) == date.toString() }
                        val dayDescription = stringResource(R.string.sched_day_events, date.toString(), events.size)
                        Column(
                            Modifier.weight(1f).height(54.dp).clip(TechnicalShapes.Field).background(if (date == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { onDate(date) }.semantics { contentDescription = dayDescription },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = if (date == today()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            Row(Modifier.height(10.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) { events.take(3).forEach { Box(Modifier.size(4.dp).background(scheduleColor(it.kind), CircleShape)) } }
                        }
                    }
                }
            }
        }
    }
}
