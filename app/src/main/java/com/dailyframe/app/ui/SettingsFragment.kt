package com.dailyframe.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.databinding.FragmentSettingsBinding
import com.dailyframe.app.reminders.ReminderScheduler
import java.util.Locale

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private var suppressLanguageListener = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            prefs.reminderEnabled = true
            ReminderScheduler.scheduleDailyReminder(
                requireContext(),
                prefs.reminderHour,
                prefs.reminderMinute
            )
        } else {
            prefs.reminderEnabled = false
            binding.switchReminder.isChecked = false
            Toast.makeText(
                requireContext(),
                R.string.notification_permission_needed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = AppPrefs(requireContext())
        repository = PhotoRepository(requireContext())

        setupReminderSection()
        setupLanguageSection()
        setupCameraDefaultsSection()
        updateStorageSummary()
    }

    private fun setupReminderSection() {
        binding.btnTestNotification.attachSpringPress(scaleDown = 0.95f)
        binding.switchReminder.isChecked = prefs.reminderEnabled
        updateTimeLabel()

        binding.switchReminder.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@setOnCheckedChangeListener
                }
                prefs.reminderEnabled = true
                ReminderScheduler.scheduleDailyReminder(
                    requireContext(),
                    prefs.reminderHour,
                    prefs.reminderMinute
                )
            } else {
                prefs.reminderEnabled = false
                ReminderScheduler.cancelDailyReminder(requireContext())
            }
        }

        binding.rowReminderTime.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, minute ->
                    prefs.reminderHour = hourOfDay
                    prefs.reminderMinute = minute
                    updateTimeLabel()
                    if (prefs.reminderEnabled) {
                        ReminderScheduler.scheduleDailyReminder(
                            requireContext(),
                            hourOfDay,
                            minute
                        )
                    }
                },
                prefs.reminderHour,
                prefs.reminderMinute,
                true
            ).show()
        }

        binding.btnTestNotification.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return@setOnClickListener
            }
            ReminderScheduler.showNotification(requireContext())
            Toast.makeText(requireContext(), R.string.reminder_test_sent, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateTimeLabel() {
        binding.tvReminderTime.text = String.format(
            Locale.US,
            "%02d:%02d",
            prefs.reminderHour,
            prefs.reminderMinute
        )
    }

    private fun setupLanguageSection() {
        val currentLocales = AppCompatDelegate.getApplicationLocales()
        val langTag = if (!currentLocales.isEmpty) {
            currentLocales[0]?.language ?: Locale.getDefault().language
        } else {
            Locale.getDefault().language
        }

        suppressLanguageListener = true
        binding.toggleLanguage.check(
            if (langTag.startsWith("ar")) R.id.btnLangAr else R.id.btnLangEn
        )
        suppressLanguageListener = false

        binding.toggleLanguage.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || suppressLanguageListener) return@addOnButtonCheckedListener
            val targetTag = if (checkedId == R.id.btnLangAr) "ar" else "en"
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(targetTag))
        }
    }

    private fun setupCameraDefaultsSection() {
        binding.switchFaceGuide.isChecked = prefs.faceGuideEnabled
        binding.switchFaceGuide.setOnCheckedChangeListener { _, isChecked ->
            prefs.faceGuideEnabled = isChecked
        }

        binding.seekDefaultOpacity.value = prefs.ghostOpacity.toFloat().coerceIn(5f, 85f)
        binding.tvDefaultOpacityValue.text = "${prefs.ghostOpacity}%"

        binding.seekDefaultOpacity.addOnChangeListener { _, value, fromUser ->
            val opacity = value.toInt().coerceIn(5, 85)
            if (fromUser) prefs.ghostOpacity = opacity
            binding.tvDefaultOpacityValue.text = "$opacity%"
        }
    }

    private fun updateStorageSummary() {
        val count = repository.getPhotosChronological().size
        val sizeStr = repository.formatStorageSize(repository.getStorageBytes())
        binding.tvStorageSummary.text = getString(R.string.storage_summary, count, sizeStr)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
