package com.hrvballoon

import android.app.Activity
import android.os.Handler
import com.hrvballoon.ui.SettingsWidgets

/** The Guide: what the README explains, in plain words, one folded card per topic. [onUpdates] opens the releases page. */
class GuideDialog(private val activity: Activity, private val main: Handler, private val version: String, private val onUpdates: () -> Unit) {
    fun show() {
        val ui = SettingsWidgets(activity, main)
        val topics = TOPICS.map { (title, text) -> ui.topic(activity.getString(title), activity.getText(text)) }
        val about = ui.card(ui.setting(activity.getString(R.string.guide_version, version), activity.getString(R.string.guide_version_note),
            ui.small(activity.getString(R.string.open)).apply {
                contentDescription = activity.getString(R.string.a11y_updates, version)
                setOnClickListener { onUpdates() }
            }))
        ui.fullScreen(activity, activity.getString(R.string.guide_title), topics + about).show()
    }

    internal companion object {
        val TOPICS = listOf(
            R.string.guide_gentle_title to R.string.guide_gentle,
            R.string.guide_session_title to R.string.guide_session,
            R.string.guide_limits_title to R.string.limits_info,
            R.string.guide_resonance_title to R.string.guide_resonance,
            R.string.help_title to R.string.help_text,
            R.string.guide_evidence_title to R.string.guide_evidence,
            R.string.guide_measure_title to R.string.guide_measure,
            R.string.guide_pressure_title to R.string.guide_pressure,
            R.string.guide_data_title to R.string.guide_data,
            R.string.guide_medical_title to R.string.guide_medical,
            R.string.guide_sources_title to R.string.guide_sources,
        )
    }
}
