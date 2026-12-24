package com.oratakashi.wwm.guard.text

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.Change
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import java.util.Date

/** The same words in the notification, on the home screen and in the details. */
object IncidentText {
    fun title(context: Context, notice: Notice): String = context.getString(
        when (notice) {
            Notice.Reinstalled, Notice.ReinstalledOpenGame -> R.string.incident_reinstalled_title
            Notice.CloseGame -> R.string.incident_close_title
            Notice.RestartGame -> R.string.incident_restart_title
            Notice.NoMatch -> R.string.incident_no_match_title
            Notice.Failed -> R.string.incident_failed_title
            Notice.Paused -> R.string.incident_paused_title
        },
    )

    fun body(context: Context, report: ReportedIncident): String {
        val i = report.incident
        val what = context.getString(R.string.incident_what, files(context, i.files.keys), time(context, i.at))
        val rest = when (report.notice) {
            Notice.Reinstalled -> context.getString(R.string.incident_reinstalled_text)
            Notice.ReinstalledOpenGame -> context.getString(R.string.incident_open_text)
            Notice.CloseGame -> context.getString(R.string.incident_close_text)
            Notice.RestartGame -> context.getString(R.string.incident_restart_text)
            Notice.NoMatch -> context.getString(R.string.incident_no_match_text)
            Notice.Failed -> context.getString(
                R.string.incident_failed_text,
                i.files.values.first { it.change == Change.Failed }.detail,
            )
            Notice.Paused -> context.getString(R.string.incident_paused_text)
        }
        return "$what $rest"
    }

    /** What the file is for; its real name if we do not know it. */
    fun file(context: Context, name: String): String = when (name) {
        "translate_words_map_en" -> context.getString(R.string.file_main)
        "translate_words_map_en_diff" -> context.getString(R.string.file_update)
        else -> name
    }

    private fun files(context: Context, names: Collection<String>): String {
        val labels = names.sorted().mapIndexed { i, name ->
            val label = file(context, name)
            // Our own words, in the middle of a sentence.
            if (i > 0 && label != name) label.replaceFirstChar(Char::lowercase) else label
        }
        return if (labels.size == 2) context.getString(R.string.two_items, labels[0], labels[1]) else labels.joinToString()
    }

    /** The time, with the date unless it is today. */
    fun time(context: Context, seconds: Long): String =
        if (DateUtils.isToday(seconds * 1000)) clock(context, seconds) else "${day(context, seconds)} ${clock(context, seconds)}"

    fun day(context: Context, seconds: Long): String = DateFormat.getMediumDateFormat(context).format(Date(seconds * 1000))

    fun clock(context: Context, seconds: Long): String = DateFormat.getTimeFormat(context).format(Date(seconds * 1000))
}
