package com.dailyframe.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.lifecycle.lifecycleScope
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.BackupManager
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.databinding.FragmentSettingsBinding
import com.dailyframe.app.reminders.ReminderScheduler
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository

    private var suppressLanguageListener = false
    private var suppressThemeListener = false
    private var suppressRatioListener = false
    private var suppressResListener = false
    private var suppressReminderListener = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val active = profileRepo.getActiveProfile()
        if (granted) {
            val updated = active.copy(reminderEnabled = true)
            profileRepo.updateProfile(updated)
            ReminderScheduler.scheduleForProfile(requireContext(), updated)
        } else {
            val updated = active.copy(reminderEnabled = false)
            profileRepo.updateProfile(updated)
            suppressReminderListener = true
            binding.switchReminder.isChecked = false
            suppressReminderListener = false
            Toast.makeText(
                requireContext(),
                R.string.notification_permission_needed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { BackupManager.exportBackup(requireContext(), uri) }
            }
            if (_binding == null) return@launch
            if (res.isSuccess) {
                Toast.makeText(requireContext(), R.string.backup_export_success, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), R.string.backup_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { BackupManager.importBackup(requireContext(), uri) }
            }
            if (_binding == null) return@launch
            if (res.isSuccess) {
                val count = res.getOrDefault(0)
                Toast.makeText(
                    requireContext(),
                    getString(R.string.backup_import_success, count),
                    Toast.LENGTH_LONG
                ).show()
                refreshProfileUi()
                updateStorageSummary()
            } else {
                Toast.makeText(requireContext(), R.string.backup_failed, Toast.LENGTH_SHORT).show()
            }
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
        profileRepo = ProfileRepository(requireContext())

        binding.btnSettingsBack.attachSpringPress(scaleDown = 0.90f)
        binding.btnSettingsBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnReplayTour.setOnClickListener {
            OnboardingDialog.show(requireContext()) {}
        }

        setupProfilesSection()
        setupCameraDefaultsSection()
        setupReminderSection()
        setupBackupSection()
        setupThemeSection()
        setupLanguageSection()
        setupDeveloperSection()
        updateStorageSummary()
    }

    private fun setupProfilesSection() {
        binding.btnSwitchProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnCreateProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnDeleteProfile.attachSpringPress(scaleDown = 0.90f)

        refreshProfileUi()

        binding.btnSwitchProfile.setOnClickListener {
            ProfilePickerDialog.showSwitchDialog(requireContext()) {
                refreshProfileUi()
            }
        }

        binding.btnCreateProfile.setOnClickListener {
            ProfilePickerDialog.showCreateDialog(requireContext()) {
                refreshProfileUi()
            }
        }

        binding.btnDeleteProfile.setOnClickListener {
            val profiles = profileRepo.getProfiles()
            if (profiles.size <= 1) {
                Toast.makeText(requireContext(), R.string.profile_cannot_delete_last, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val active = profileRepo.getActiveProfile()
            MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_DailyFrame_Dialog)
                .setTitle(R.string.delete)
                .setMessage(getString(R.string.profile_delete_confirm, active.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    ReminderScheduler.cancelForProfile(requireContext(), active.id)
                    if (profileRepo.deleteProfile(active.id)) {
                        Toast.makeText(requireContext(), R.string.profile_deleted, Toast.LENGTH_SHORT).show()
                        refreshProfileUi()
                        updateStorageSummary()
                    }
                }
                .show()
        }
    }

    private fun refreshProfileUi() {
        val active = profileRepo.getActiveProfile()
        binding.tvActiveProfileName.text = active.name

        suppressReminderListener = true
        binding.switchReminder.isChecked = active.reminderEnabled
        suppressReminderListener = false
        updateTimeLabel(active.reminderHour, active.reminderMinute)
    }

    private fun setupCameraDefaultsSection() {
        // Aspect Ratio (default 3:4)
        suppressRatioListener = true
        val ratioId = when (prefs.aspectRatio) {
            AppPrefs.RATIO_9_16 -> R.id.btnRatio916
            AppPrefs.RATIO_1_1 -> R.id.btnRatio11
            else -> R.id.btnRatio34
        }
        binding.toggleAspectRatio.check(ratioId)
        suppressRatioListener = false

        binding.toggleAspectRatio.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || suppressRatioListener) return@addOnButtonCheckedListener
            prefs.aspectRatio = when (checkedId) {
                R.id.btnRatio916 -> AppPrefs.RATIO_9_16
                R.id.btnRatio11 -> AppPrefs.RATIO_1_1
                else -> AppPrefs.RATIO_3_4
            }
        }

        // Photo Resolution
        suppressResListener = true
        val resId = when (prefs.photoMaxDimension) {
            AppPrefs.RES_COMPACT -> R.id.btnResCompact
            AppPrefs.RES_FHD -> R.id.btnResFhd
            else -> R.id.btnResHd
        }
        binding.toggleResolution.check(resId)
        suppressResListener = false

        binding.toggleResolution.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || suppressResListener) return@addOnButtonCheckedListener
            prefs.photoMaxDimension = when (checkedId) {
                R.id.btnResCompact -> AppPrefs.RES_COMPACT
                R.id.btnResFhd -> AppPrefs.RES_FHD
                else -> AppPrefs.RES_HD
            }
        }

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

    private fun setupReminderSection() {
        binding.btnTestNotification.attachSpringPress(scaleDown = 0.95f)

        binding.switchReminder.setOnCheckedChangeListener { _, isChecked ->
            if (suppressReminderListener) return@setOnCheckedChangeListener
            val active = profileRepo.getActiveProfile()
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
                val updated = active.copy(reminderEnabled = true)
                profileRepo.updateProfile(updated)
                ReminderScheduler.scheduleForProfile(requireContext(), updated)
            } else {
                val updated = active.copy(reminderEnabled = false)
                profileRepo.updateProfile(updated)
                ReminderScheduler.cancelForProfile(requireContext(), active.id)
            }
        }

        binding.rowReminderTime.setOnClickListener {
            val active = profileRepo.getActiveProfile()
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, minute ->
                    val updated = active.copy(reminderHour = hourOfDay, reminderMinute = minute)
                    profileRepo.updateProfile(updated)
                    updateTimeLabel(hourOfDay, minute)
                    if (updated.reminderEnabled) {
                        ReminderScheduler.scheduleForProfile(requireContext(), updated)
                    }
                },
                active.reminderHour,
                active.reminderMinute,
                true
            ).show()
        }

        // Notification personality tone
        val toneCheckedId = when (prefs.notificationTone) {
            "playful" -> R.id.btnTonePlayful
            "gentle" -> R.id.btnToneGentle
            "minimal" -> R.id.btnToneMinimal
            else -> R.id.btnToneFriendly
        }
        binding.toggleNotifTone.check(toneCheckedId)
        binding.toggleNotifTone.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.notificationTone = when (checkedId) {
                R.id.btnTonePlayful -> "playful"
                R.id.btnToneGentle -> "gentle"
                R.id.btnToneMinimal -> "minimal"
                else -> "friendly"
            }
        }

        // Second reminder
        fun updateSecondTimeUi() {
            val enabled = prefs.secondReminderEnabled
            binding.rowSecondReminderTime.alpha = if (enabled) 1f else 0.45f
            binding.tvSecondReminderTime.text = String.format(Locale.US, "%02d:00", prefs.secondReminderHour)
        }
        binding.switchSecondReminder.isChecked = prefs.secondReminderEnabled
        updateSecondTimeUi()
        binding.switchSecondReminder.setOnCheckedChangeListener { _, isChecked ->
            prefs.secondReminderEnabled = isChecked
            updateSecondTimeUi()
            val active = profileRepo.getActiveProfile()
            if (active.reminderEnabled) {
                ReminderScheduler.scheduleForProfile(requireContext(), active)
            }
        }
        binding.rowSecondReminderTime.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, _ ->
                    prefs.secondReminderHour = hourOfDay
                    updateSecondTimeUi()
                    val active = profileRepo.getActiveProfile()
                    if (active.reminderEnabled) {
                        ReminderScheduler.scheduleForProfile(requireContext(), active)
                    }
                },
                prefs.secondReminderHour,
                0,
                true
            ).show()
        }

        // Quiet hours
        fun updateQuietHoursUi() {
            val enabled = prefs.quietHoursEnabled
            binding.rowQuietHoursTimes.alpha = if (enabled) 1f else 0.45f
            binding.tvQuietStart.text = "${getString(R.string.notif_quiet_start_title)}: ${String.format(Locale.US, "%02d:00", prefs.quietStartHour)}"
            binding.tvQuietEnd.text = "${getString(R.string.notif_quiet_end_title)}: ${String.format(Locale.US, "%02d:00", prefs.quietEndHour)}"
        }
        binding.switchQuietHours.isChecked = prefs.quietHoursEnabled
        updateQuietHoursUi()
        binding.switchQuietHours.setOnCheckedChangeListener { _, isChecked ->
            prefs.quietHoursEnabled = isChecked
            updateQuietHoursUi()
        }
        binding.tvQuietStart.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, _ ->
                    prefs.quietStartHour = hourOfDay
                    updateQuietHoursUi()
                },
                prefs.quietStartHour,
                0,
                true
            ).show()
        }
        binding.tvQuietEnd.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, _ ->
                    prefs.quietEndHour = hourOfDay
                    updateQuietHoursUi()
                },
                prefs.quietEndHour,
                0,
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
            val active = profileRepo.getActiveProfile()
            ReminderScheduler.showNotification(requireContext(), active.id, isPreview = true)
            Toast.makeText(requireContext(), R.string.reminder_test_sent, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateTimeLabel(hour: Int, minute: Int) {
        binding.tvReminderTime.text = String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    private fun setupBackupSection() {
        binding.btnExportBackup.attachSpringPress(scaleDown = 0.94f)
        binding.btnImportBackup.attachSpringPress(scaleDown = 0.94f)

        binding.btnExportBackup.setOnClickListener {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            exportBackupLauncher.launch("DailyFrame_Backup_$stamp.zip")
        }

        binding.btnImportBackup.setOnClickListener {
            importBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
        }
    }

    private fun setupThemeSection() {
        suppressThemeListener = true
        val checkedId = when (prefs.themeMode) {
            AppPrefs.THEME_LIGHT -> R.id.btnThemeLight
            AppPrefs.THEME_DARK -> R.id.btnThemeDark
            else -> R.id.btnThemeSystem
        }
        binding.toggleThemeMode.check(checkedId)
        suppressThemeListener = false

        binding.toggleThemeMode.addOnButtonCheckedListener { _, id, isChecked ->
            if (!isChecked || suppressThemeListener) return@addOnButtonCheckedListener
            val mode = when (id) {
                R.id.btnThemeLight -> AppPrefs.THEME_LIGHT
                R.id.btnThemeDark -> AppPrefs.THEME_DARK
                else -> AppPrefs.THEME_SYSTEM
            }
            if (prefs.themeMode != mode) {
                prefs.themeMode = mode
                com.dailyframe.app.DailyFrameApp.applyThemeMode(mode)
            }
        }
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

    private fun setupDeveloperSection() {
        binding.btnInstagram.attachSpringPress(scaleDown = 0.94f)
        binding.btnInstagram.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(INSTAGRAM_URL))
            runCatching { startActivity(intent) }
        }
    }

    private fun updateStorageSummary() {
        val count = repository.getTotalPhotoCount()
        val sizeStr = repository.formatStorageSize(repository.getTotalStorageBytes())
        binding.tvStorageSummary.text = getString(R.string.storage_summary, count, sizeStr)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val INSTAGRAM_URL =
            "https://www.instagram.com/adnan_shanan.b?lqvp=Z294NDF3cm41NjFl"
    }
}
