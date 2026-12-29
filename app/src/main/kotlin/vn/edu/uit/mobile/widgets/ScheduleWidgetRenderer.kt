package vn.edu.uit.mobile.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import java.time.format.DateTimeFormatter
import kotlinx.datetime.*
import vn.edu.uit.mobile.R
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.ScheduleWidgetState
import vn.edu.uit.mobile.model.*

enum class ScheduleWidgetKind { NEXT, TODAY }

/** Real launcher RemoteViews, also inflated by the screenshot tests. */
object ScheduleWidgetRenderer {
    fun render(context: Context, kind: ScheduleWidgetKind, state: ScheduleWidgetState, width: Int, height: Int, now: Long): RemoteViews {
        val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val language = LanguagePreference.read(context)
        val localized = context.withAppLanguage(language)
        val colors = uitColorScheme(context, preferences.getBoolean("dark", true), preferences.getBoolean("dynamic", true))
        val views = RemoteViews(context.packageName, if (kind == ScheduleWidgetKind.NEXT) R.layout.widget_next else R.layout.widget_today)
        val ink = colors.onSurface.toArgb()
        val muted = colors.onSurfaceVariant.toArgb()
        val accent = colors.primary.toArgb()
        views.setImageViewBitmap(android.R.id.background, frame(width, height, colors.surface.toArgb(), colors.outline.toArgb()))
        val heading = if (kind == ScheduleWidgetKind.NEXT) R.string.widget_next_heading else R.string.widget_today_heading
        views.setTextViewText(R.id.widget_heading, localized.getString(heading))
        val day = DateTimeFormatter.ofPattern("EEE d", language.locale).format(state.date.toJavaLocalDate())
        views.setTextViewText(R.id.widget_date, day)
        views.setTextColor(R.id.widget_date, muted)
        views.setTextColor(R.id.widget_heading, accent)
        views.setTextColor(R.id.widget_saved, muted)
        views.setTextViewText(R.id.widget_saved, if (state.updatedAt > 0) localized.getString(R.string.widget_saved_time, dateText(state.updatedAt).takeLast(5), clockText(state.updatedAt)) else localized.getString(R.string.widget_no_schedule))
        val root = WidgetRoute(if (state.connected) "schedule" else "profile", state.date.toString()).pendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_root, root)
        val scale = context.resources.configuration.fontScale
        val verticalPadding = if (height < 200 * scale) 8 else 12
        views.setViewPadding(R.id.widget_content, dp(context, 16), dp(context, verticalPadding), dp(context, 20), dp(context, verticalPadding))
        val entries = if (kind == ScheduleWidgetKind.NEXT) {
            listOfNotNull(state.next)
        } else {
            state.today.take(
                if (height >= 335 * scale) {
                    3
                } else if (height >= 220 * scale) {
                    2
                } else {
                    1
                }
            ).ifEmpty { listOfNotNull(state.next) }
        }
        val rowIds = listOf(
            intArrayOf(R.id.widget_row_0, R.id.widget_row_0_meta, R.id.widget_row_0_title, R.id.widget_row_0_room),
            intArrayOf(R.id.widget_row_1, R.id.widget_row_1_meta, R.id.widget_row_1_title, R.id.widget_row_1_room),
            intArrayOf(R.id.widget_row_2, R.id.widget_row_2_meta, R.id.widget_row_2_title, R.id.widget_row_2_room)
        )
        repeat(if (kind == ScheduleWidgetKind.NEXT) 1 else 3) { index ->
            val (row, meta, title, room) = rowIds[index]
            val entry = entries.getOrNull(index)
            views.setViewVisibility(row, if (index == 0 || entry != null) View.VISIBLE else View.GONE)
            views.setTextColor(meta, accent)
            views.setTextColor(title, ink)
            views.setTextColor(room, muted)
            val titleLines = if (index > 0 || kind == ScheduleWidgetKind.NEXT && height < 176 * scale || kind == ScheduleWidgetKind.TODAY && height < 245 * scale) 1 else 2
            views.setInt(title, "setMaxLines", titleLines)
            views.setViewPadding(row, 0, dp(context, 6), 0, dp(context, 2))
            if (entry != null) {
                val status = when {
                    entry.kind == ScheduleKind.EXAM -> localized.getString(R.string.widget_status_exam)
                    entry.start <= now && entry.end > now -> localized.getString(R.string.widget_status_progress)
                    entry.kind == ScheduleKind.MAKE_UP -> localized.getString(R.string.widget_status_makeup)
                    else -> localized.getString(R.string.widget_status_next)
                }
                views.setTextViewText(meta, "$status · ${time(entry, state.date)}")
                views.setTextViewText(title, entry.title)
                views.setTextViewText(room, listOf(entry.classCode, entry.room.ifBlank { localized.getString(R.string.widget_room_missing) }).filter(String::isNotBlank).joinToString(" · "))
                views.setOnClickPendingIntent(row, WidgetRoute("schedule", dateText(entry.start)).pendingIntent(context))
                views.setContentDescription(row, "$status, ${entry.title}, ${time(entry, state.date)}, ${entry.room.ifBlank { localized.getString(R.string.widget_room_missing_lower) }}")
            } else {
                views.setTextViewText(
                    meta,
                    when {
                        !state.connected -> localized.getString(R.string.widget_connect)
                        state.updatedAt == 0L -> localized.getString(R.string.widget_sync)
                        else -> localized.getString(R.string.widget_saved_schedule)
                    }
                )
                views.setTextViewText(
                    title,
                    when {
                        !state.connected -> localized.getString(R.string.widget_sign_in)
                        state.updatedAt == 0L -> localized.getString(R.string.widget_open_sync)
                        else -> localized.getString(R.string.widget_no_classes)
                    }
                )
                views.setTextViewText(room, if (!state.connected || state.updatedAt == 0L) localized.getString(R.string.widget_tap) else localized.getString(R.string.widget_no_meetings))
                views.setOnClickPendingIntent(row, root)
            }
        }
        val deadline = state.deadline
        val emptyDeadline = localized.getString(
            when {
                !state.connected -> R.string.widget_login_deadlines
                state.updatedAt == 0L -> R.string.widget_sync_deadlines
                else -> R.string.widget_no_deadlines
            }
        )
        val deadlineTime = deadline?.let {
            when {
                it.start < now -> localized.getString(R.string.widget_overdue)
                dateText(it.start) == state.date.toString() -> localized.getString(R.string.widget_due, clockText(it.start))
                else -> localized.getString(R.string.widget_due_dated, dateText(it.start).takeLast(5), clockText(it.start))
            }
        }
        val checkStatus = if (deadline?.needsAction == false) localized.getString(R.string.widget_check_status) else null
        val deadlineRoute = when {
            !state.connected -> WidgetRoute("profile")
            deadline?.key?.startsWith("assignment:") == true -> WidgetRoute("schedule", dateText(deadline.start))
            deadline != null && deadline.start < now -> WidgetRoute("overdue")
            else -> WidgetRoute("deadlines")
        }.pendingIntent(context)
        if (kind == ScheduleWidgetKind.NEXT) {
            views.setViewVisibility(R.id.widget_compact_deadline, if (height < 144 * scale) View.GONE else View.VISIBLE)
            views.setTextColor(R.id.widget_compact_deadline, muted)
            val label = if (deadline == null) emptyDeadline else listOfNotNull(checkStatus, deadlineTime, deadline.title).joinToString(" · ")
            views.setTextViewText(R.id.widget_compact_deadline, label)
            views.setOnClickPendingIntent(R.id.widget_compact_deadline, deadlineRoute)
        } else {
            views.setTextColor(R.id.widget_deadline_meta, accent)
            views.setTextColor(R.id.widget_deadline_title, ink)
            views.setInt(R.id.widget_deadline_title, "setMaxLines", if (height < 230) 1 else 2)
            val label = if (deadline == null) localized.getString(R.string.widget_deadline_heading) else listOfNotNull(deadlineTime, checkStatus).joinToString(" · ")
            views.setTextViewText(R.id.widget_deadline_meta, label)
            views.setTextViewText(R.id.widget_deadline_title, deadline?.title ?: emptyDeadline)
            views.setOnClickPendingIntent(R.id.widget_deadline, deadlineRoute)
        }
        return views
    }

    private fun time(entry: ScheduleEntry, today: LocalDate): String {
        val prefix = if (dateText(entry.start) == today.toString()) "" else "${dateText(entry.start).takeLast(5)} "
        return prefix + clockText(entry.start) + if (entry.kind == ScheduleKind.EXAM) "" else "–${clockText(entry.end)}"
    }
    private fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    internal fun frame(width: Int, height: Int, fill: Int, outline: Int): Bitmap {
        val w = width.coerceIn(120, 800).toFloat()
        val h = height.coerceIn(80, 800).toFloat()
        val bitmap = createBitmap(w.toInt(), h.toInt())
        val path = Path().apply {
            moveTo(8f, 0.5f)
            lineTo(w - 8, 0.5f)
            lineTo(w - 0.5f, 8f)
            lineTo(w - 0.5f, h - 28)
            lineTo(w - 28, h - 0.5f)
            lineTo(8f, h - 0.5f)
            lineTo(0.5f, h - 8)
            lineTo(0.5f, 8f)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill }
        Canvas(bitmap).apply {
            drawPath(path, paint)
            paint.color = outline
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            drawPath(path, paint)
        }
        return bitmap
    }
}
