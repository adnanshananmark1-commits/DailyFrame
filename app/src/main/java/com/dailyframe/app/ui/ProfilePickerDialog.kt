package com.dailyframe.app.ui

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.dailyframe.app.R
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.Profile
import com.dailyframe.app.data.ProfileRepository
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object ProfilePickerDialog {

    fun showSwitchDialog(context: Context, onChanged: (Profile) -> Unit) {
        val profileRepo = ProfileRepository(context)
        val photoRepo = PhotoRepository(context)
        val profiles = profileRepo.getProfiles()
        val activeId = profileRepo.getActiveProfile().id

        val labels = profiles.map { p ->
            val count = photoRepo.getPhotosChronological(p.id).size
            val marker = if (p.id == activeId) "✓ " else ""
            "$marker${p.name} ($count)"
        }.toTypedArray()

        MaterialAlertDialogBuilder(context, R.style.ThemeOverlay_DailyFrame_Dialog)
            .setTitle(R.string.profile_switch_title)
            .setItems(labels) { _, which ->
                val selected = profiles[which]
                profileRepo.setActiveProfile(selected.id)
                onChanged(selected)
            }
            .setPositiveButton(R.string.profile_create_btn) { _, _ ->
                showCreateDialog(context, onChanged)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun showCreateDialog(context: Context, onCreated: (Profile) -> Unit) {
        val profileRepo = ProfileRepository(context)
        val density = context.resources.displayMetrics.density
        val pad = (18 * density).toInt()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }

        val input = EditText(context).apply {
            hint = context.getString(R.string.profile_name_hint)
            setSingleLine(true)
        }
        container.addView(input)

        val templatesTitle = TextView(context).apply {
            text = context.getString(R.string.profile_templates_label)
            textSize = 12f
            setPadding(0, (14 * density).toInt(), 0, (6 * density).toInt())
        }
        container.addView(templatesTitle)

        val chipGroup = ChipGroup(context).apply {
            chipSpacingHorizontal = (6 * density).toInt()
        }
        val templates = listOf(
            R.string.profile_template_personal,
            R.string.profile_template_baby,
            R.string.profile_template_skin,
            R.string.profile_template_fitness,
            R.string.profile_template_beard
        )
        templates.forEach { strRes ->
            val label = context.getString(strRes)
            val chip = Chip(context).apply {
                text = label
                isClickable = true
                setOnClickListener { input.setText(label) }
            }
            chipGroup.addView(chip)
        }
        container.addView(chipGroup)

        MaterialAlertDialogBuilder(context, R.style.ThemeOverlay_DailyFrame_Dialog)
            .setTitle(R.string.profile_create_title)
            .setView(container)
            .setPositiveButton(R.string.create) { _, _ ->
                val name = input.text.toString().trim()
                val created = profileRepo.createProfile(name)
                profileRepo.setActiveProfile(created.id)
                Toast.makeText(context, R.string.profile_created, Toast.LENGTH_SHORT).show()
                onCreated(created)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
