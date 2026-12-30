package com.hrvballoon

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.os.Handler
import android.view.View
import com.hrvballoon.core.stepRateTenths
import com.hrvballoon.ui.SettingsWidgets
import java.util.Locale

/** The full-screen Settings: the everyday ones on cards, each with a line on what it does, the rest folded under Advanced. [actions] carries what reaches beyond the settings themselves. */
class SettingsDialog(private val activity: Activity, private val settings: Settings, private val main: Handler, private val actions: Actions) {
    interface Actions {
        fun forgetStrap()
        fun rescan()
        fun showGuide()
        /** Back and Done both close the screen, and each may have changed settings. */
        fun closed()
    }

    private fun str(id: Int) = activity.getString(id)

    fun show() {
        val ui = SettingsWidgets(activity, main)
        lateinit var dialog: Dialog
        val aboutLimits = {
            AlertDialog.Builder(activity).setTitle(R.string.guide_limits_title).setMessage(activity.getText(R.string.limits_info)).setPositiveButton(R.string.ok, null).show()
            Unit
        }

        // The level and its two limits share a card, first: a level sets both limits, and own limits deselect it.
        val balloon = ui.card(
            ui.setting(str(R.string.settings_difficulty), str(R.string.settings_difficulty_note), below = ui.choice(
                listOf(R.string.difficulty_easy, R.string.difficulty_medium, R.string.difficulty_hard).map(::str), { settings.difficulty?.ordinal ?: -1 }, wide = true) { settings.difficulty = Difficulty.entries[it] }, onInfo = aboutLimits),
            ui.setting(str(R.string.settings_lift), str(R.string.settings_lift_note), ui.stepper(str(R.string.settings_lift), { "${settings.floorBpm}" },
                { settings.stepFloor(-1) }, { settings.stepFloor(1) })),
            ui.setting(str(R.string.settings_ceiling), str(R.string.settings_ceiling_note), ui.stepper(str(R.string.settings_ceiling), { "${settings.ceilingBpm}" },
                { settings.stepCeiling(-1) }, { settings.stepCeiling(1) })),
        )
        val breathing = ui.card(
            ui.setting(str(R.string.settings_rate), str(R.string.settings_rate_note), ui.stepper(str(R.string.settings_rate), { String.format(Locale.ROOT, "%.1f", settings.rateBpm) },
                { settings.rateTenths = stepRateTenths(settings.rateTenths, -1) }, { settings.rateTenths = stepRateTenths(settings.rateTenths, 1) })),
            if (settings.lastRfTenths > 0) ui.setting(
                activity.fmt(if (settings.lastRfNoPeak) R.string.settings_no_peak else R.string.settings_resonance_found, settings.lastRfTenths / 10.0), str(R.string.settings_resonance_note),
                ui.small(str(R.string.use)).apply {
                    setOnClickListener { settings.rateTenths = settings.lastRfTenths; ui.refresh() }
                    ui.onRefresh { isEnabled = settings.rateTenths != settings.lastRfTenths; setText(if (isEnabled) R.string.use else R.string.in_use) }
                },
            ) else null,
            ui.setting(str(R.string.settings_inhale_exhale), str(R.string.settings_inhale_exhale_note), below = ui.choice(
                listOf(str(R.string.inhale_exhale_40_60), str(R.string.inhale_exhale_50_50)), { if (settings.inhale5050) 1 else 0 }, wide = true) { settings.inhale5050 = it == 1 }),
            ui.setting(str(R.string.settings_vibration), str(R.string.settings_vibration_note), ui.onOff(settings.vibrate) { settings.vibrate = it }),
        )
        val strap = ui.card(
            // The saved strap stays until another is picked; Cancel leaves the link as it was.
            ui.setting(str(R.string.settings_strap), settings.deviceName ?: str(R.string.no_strap),
                ui.small(str(if (settings.deviceAddress == null) R.string.find else R.string.change)).apply { setOnClickListener { dialog.dismiss(); actions.rescan() } }),
        )

        val more = listOfNotNull(
            ui.setting(str(R.string.settings_scene), str(R.string.settings_scene_note), ui.stepper(str(R.string.settings_scene), { "${settings.sceneSeed}" },
                { settings.stepScene(-1) }, { settings.stepScene(1) })),
            ui.setting(str(R.string.settings_save_csv), str(R.string.settings_save_csv_note), ui.onOff(settings.saveCsv) { settings.saveCsv = it }),
            if (settings.deviceAddress != null) ui.setting(str(R.string.settings_forget), str(R.string.settings_forget_note), ui.small(str(R.string.forget)).apply {
                setOnClickListener {
                    AlertDialog.Builder(activity).setMessage(activity.getString(R.string.forget_q, settings.deviceName ?: str(R.string.this_strap)))
                        .setPositiveButton(R.string.forget) { _, _ -> dialog.dismiss(); actions.forgetStrap() }
                        .setNegativeButton(R.string.cancel, null).show()
                }
            }) else null,
        ).onEach { it.visibility = View.GONE }
        val toggle = ui.small(str(R.string.show))
        toggle.setOnClickListener {
            val open = more.first().visibility == View.GONE
            for (row in more) row.visibility = if (open) View.VISIBLE else View.GONE
            toggle.setText(if (open) R.string.hide else R.string.show)
        }
        val advanced = ui.card(ui.setting(str(R.string.settings_advanced), str(R.string.settings_advanced_note), toggle), *more.toTypedArray())
        val guide = ui.card(ui.setting(str(R.string.guide_title), str(R.string.settings_guide_note), ui.small(str(R.string.open)).apply { setOnClickListener { actions.showGuide() } }))

        ui.refresh()
        dialog = ui.fullScreen(activity, str(R.string.settings), listOf(balloon, breathing, strap, advanced, guide))
        dialog.setOnDismissListener { actions.closed() }
        dialog.show()
    }
}
