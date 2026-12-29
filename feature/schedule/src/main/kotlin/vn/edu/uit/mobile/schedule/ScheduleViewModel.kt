package vn.edu.uit.mobile.schedule

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.datetime.*
import vn.edu.uit.mobile.common.today
import vn.edu.uit.mobile.designsystem.BaseMviViewModel
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*

@Immutable
data class ScheduleState(
    val snapshot: PortalSnapshot = PortalSnapshot(),
    val anchor: LocalDate = today(),
    val monthly: Boolean = false,
    val focusRequest: Int = 0,
    val calendarExportBusy: Boolean = false,
    val calendarExportMessage: CalendarExportMessage? = null,
    val calendarSession: Long = 0
)

enum class CalendarExportMessage(val error: Boolean = false) { SAVED, CANCELED, REVIEW(true), SAVE_FAILED(true), NO_PICKER(true), NO_CALENDAR(true), SHARE_FAILED(true), SHARE_OPENED }
sealed interface ScheduleIntent {
    data class Move(val amount: Int) : ScheduleIntent
    data object Toggle : ScheduleIntent
    data class Semester(val date: LocalDate) : ScheduleIntent
    data class Date(val date: LocalDate) : ScheduleIntent
    data class FocusDate(val date: LocalDate) : ScheduleIntent
}

class ScheduleViewModel(
    private val repository: PortalRepository,
    accounts: AccountRepository,
    freeTimeStorage: FreeTimeBlockStorage? = null
) : BaseMviViewModel<ScheduleState, ScheduleIntent, Unit>(ScheduleState()) {
    val freeTimePlanner = FreeTimePlanner(viewModelScope, freeTimeStorage)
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
