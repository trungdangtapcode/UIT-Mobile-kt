package vn.edu.uit.mobile.schedule

import java.util.UUID
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import vn.edu.uit.mobile.common.dateAt
import vn.edu.uit.mobile.common.today
import vn.edu.uit.mobile.domain.FreeTimeOptions
import vn.edu.uit.mobile.domain.PersonalTimeBlock
import vn.edu.uit.mobile.feature.schedule.R

enum class PlannerMessage(val label: Int) {
    SAVED(R.string.ft_saved_blocks),
    ACCOUNTS_CHANGED(R.string.ft_accounts_changed),
    LOAD_FAILED(R.string.ft_load_failed),
    SAVE_FAILED(R.string.ft_save_failed),
    CLEAR_FAILED(R.string.ft_clear_failed),
    SESSION_CHANGED(R.string.ft_session_changed),
    LIMIT(R.string.ft_limit),
    TITLE(R.string.ft_invalid_title),
    DATE(R.string.ft_invalid_date),
    TIME(R.string.ft_invalid_time),
    WINDOW(R.string.ft_invalid_window),
    BLOCK_ORDER(R.string.ft_invalid_block_order),
    MINIMUM(R.string.ft_invalid_minimum),
    BUFFER(R.string.ft_invalid_buffer)
}

data class FreeTimeState(
    val date: String = today().toString(),
    val start: String = "08:00",
    val end: String = "18:00",
    val minimum: String = "60",
    val buffer: String = "15",
    val personal: List<PersonalTimeBlock> = emptyList(),
    val dirty: Boolean = false,
    val canSaveOnDevice: Boolean = false,
    val busy: Boolean = false,
    val message: PlannerMessage? = null,
    val session: Long = 0
) {
    fun options(): FreeTimeOptions {
        val day = parsePlannerDate(date)
        val from = parsePlannerTime(start)
        val through = parsePlannerTime(end)
        if (from >= through) throw PlannerInputError(PlannerMessage.WINDOW)
        val duration = minimum.toIntOrNull()?.takeIf { it in FreeTimeOptions.MINIMUM_RANGE }
            ?: throw PlannerInputError(PlannerMessage.MINIMUM)
        val travel = buffer.toIntOrNull()?.takeIf { it in FreeTimeOptions.BUFFER_RANGE }
            ?: throw PlannerInputError(PlannerMessage.BUFFER)
        return FreeTimeOptions(day, from, through, duration, travel)
    }
}

internal class PlannerInputError(val reason: PlannerMessage) : IllegalArgumentException(reason.name)

private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val timePattern = Regex("[0-9]{2}:[0-9]{2}")

private fun parsePlannerDate(value: String): LocalDate = value.takeIf(datePattern::matches)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    ?.takeIf { it.year in 1..9999 } ?: throw PlannerInputError(PlannerMessage.DATE)

fun parsePlannerTime(value: String): LocalTime = value.takeIf(timePattern::matches)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    ?: throw PlannerInputError(PlannerMessage.TIME)

data class PersonalBlockDraft(
    val date: String,
    val title: String = "",
    val start: String = "12:00",
    val end: String = "13:00",
    val id: String? = null
) {
    internal fun validated(): PersonalTimeBlock {
        val name = title.trim()
        if (name.length !in 1..PersonalTimeBlock.MAX_TITLE_LENGTH) throw PlannerInputError(PlannerMessage.TITLE)
        val day = parsePlannerDate(date)
        val from = parsePlannerTime(start)
        val through = parsePlannerTime(end)
        if (from >= through) throw PlannerInputError(PlannerMessage.BLOCK_ORDER)
        return PersonalTimeBlock(id ?: UUID.randomUUID().toString(), name, dateAt(day, from), dateAt(day, through))
    }
}
