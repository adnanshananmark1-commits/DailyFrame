package com.dailyframe.app.ui

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.databinding.FragmentCameraBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class CameraFragment : Fragment() {

    private var _binding: FragmentCameraBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository

    private var imageCapture: ImageCapture? = null
    private var lensFacing = CameraSelector.LENS_FACING_FRONT
    private var flashEnabled = false
    private var isCapturing = false

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            binding.permissionOverlay.isVisible = false
            startCamera()
        } else {
            binding.permissionOverlay.isVisible = true
        }
    }

    private val galleryPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            promptDateAndImport(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCameraBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = AppPrefs(requireContext())
        repository = PhotoRepository(requireContext())
        profileRepo = ProfileRepository(requireContext())

        setupControls()
        applyAspectRatioUi()
        updateBadgesAndGhost()
        ensureCameraPermission()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            applyAspectRatioUi()
            updateBadgesAndGhost()
        }
    }

    private fun setupControls() {
        binding.btnCapture.attachSpringPress(scaleDown = 0.88f)
        binding.btnFlipCamera.attachSpringPress(scaleDown = 0.90f)
        binding.btnImportGallery.attachSpringPress(scaleDown = 0.90f)
        binding.btnFlash.attachSpringPress(scaleDown = 0.90f)
        binding.btnFaceGuide.attachSpringPress(scaleDown = 0.90f)
        binding.btnGhostToggle.attachSpringPress(scaleDown = 0.90f)
        binding.btnProfilePill.attachSpringPress(scaleDown = 0.94f)
        binding.btnRatioPill.attachSpringPress(scaleDown = 0.94f)
        binding.btnCameraSettings.attachSpringPress(scaleDown = 0.90f)

        binding.btnCameraSettings.setOnClickListener {
            (activity as? com.dailyframe.app.MainActivity)?.openSettings()
        }

        binding.btnProfilePill.setOnClickListener {
            ProfilePickerDialog.showSwitchDialog(requireContext()) {
                updateBadgesAndGhost()
            }
        }

        // Cycle aspect ratio quickly: 3:4 (default) -> 9:16 -> 1:1 -> 3:4
        binding.btnRatioPill.setOnClickListener {
            prefs.aspectRatio = when (prefs.aspectRatio) {
                AppPrefs.RATIO_3_4 -> AppPrefs.RATIO_9_16
                AppPrefs.RATIO_9_16 -> AppPrefs.RATIO_1_1
                else -> AppPrefs.RATIO_3_4
            }
            applyAspectRatioUi()
        }

        binding.btnGrantCamera.setOnClickListener {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        binding.btnCapture.setOnClickListener {
            capturePhoto()
        }

        binding.btnFlipCamera.setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.LENS_FACING_BACK
            } else {
                CameraSelector.LENS_FACING_FRONT
            }
            if (hasCameraPermission()) {
                startCamera()
            }
        }

        binding.btnFlash.setOnClickListener {
            flashEnabled = !flashEnabled
            updateFlashUi()
        }
        updateFlashUi()

        binding.btnFaceGuide.setOnClickListener {
            prefs.faceGuideEnabled = !prefs.faceGuideEnabled
            updateFaceGuideUi()
        }
        updateFaceGuideUi()

        binding.btnGhostToggle.setOnClickListener {
            prefs.ghostEnabled = !prefs.ghostEnabled
            updateGhostUi()
        }

        binding.seekGhostOpacity.value = prefs.ghostOpacity.toFloat().coerceIn(5f, 85f)
        binding.tvGhostOpacityLabel.text = getString(R.string.ghost_opacity_format, prefs.ghostOpacity)
        binding.seekGhostOpacity.addOnChangeListener { _, value, fromUser ->
            val opacity = value.toInt().coerceIn(5, 85)
            if (fromUser) prefs.ghostOpacity = opacity
            binding.ghostOverlayImage.alpha = opacity / 100f
            binding.tvGhostOpacityLabel.text = getString(R.string.ghost_opacity_format, opacity)
        }

        binding.btnImportGallery.setOnClickListener {
            val activeId = profileRepo.getActiveProfile().id
            val latest = repository.getRealPhotosChronological(activeId).lastOrNull()
            if (latest != null) {
                showLatestPhotoPreviewDialog(latest, activeId)
            } else {
                galleryPickerLauncher.launch("image/*")
            }
        }
        binding.btnImportGallery.setOnLongClickListener {
            galleryPickerLauncher.launch("image/*")
            true
        }
    }

    private fun showLatestPhotoPreviewDialog(photo: com.dailyframe.app.data.DailyPhoto, profileId: String) {
        val ctx = context ?: return
        val dialog = android.app.Dialog(ctx)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val previewBinding = com.dailyframe.app.databinding.DialogPhotoPreviewBinding.inflate(layoutInflater)
        dialog.setContentView(previewBinding.root)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        previewBinding.tvPreviewDay.text = getString(R.string.day_badge_format, photo.dayNumber)
        previewBinding.tvPreviewDate.text = repository.formatDisplayDate(photo.dateKey)

        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                repository.decodeScaledBitmap(photo.path, 1080)
            }
            if (bitmap != null && dialog.isShowing) {
                previewBinding.ivPreviewPhoto.setImageBitmap(bitmap)
            }
        }

        previewBinding.btnSharePhoto.setOnClickListener {
            ShareHelper.showSharePhotoDialog(requireContext(), photo.file)
        }
        previewBinding.btnClosePreview.setOnClickListener { dialog.dismiss() }
        previewBinding.btnUseAsGhost.setOnClickListener {
            repository.setGhostReference(photo.path, profileId)
            prefs.ghostEnabled = true
            Toast.makeText(requireContext(), R.string.ghost_ref_updated, Toast.LENGTH_SHORT).show()
            updateBadgesAndGhost()
            dialog.dismiss()
        }
        previewBinding.btnDeletePhoto.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(
                requireContext(),
                R.style.ThemeOverlay_DailyFrame_Dialog
            )
                .setTitle(R.string.delete_confirm_title)
                .setMessage(R.string.delete_confirm_desc)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    if (repository.deletePhoto(photo, profileId)) {
                        Toast.makeText(requireContext(), R.string.photo_deleted, Toast.LENGTH_SHORT).show()
                        updateBadgesAndGhost()
                    }
                    dialog.dismiss()
                }
                .show()
        }

        dialog.show()
    }

    private fun applyAspectRatioUi() {
        val ratio = prefs.aspectRatio
        binding.btnRatioPill.text = ratio

        val lp = binding.viewfinderCard.layoutParams as? ConstraintLayout.LayoutParams ?: return
        val pillLp = binding.viewfinderControlsPill.layoutParams as? android.widget.FrameLayout.LayoutParams
        val density = resources.displayMetrics.density

        when (ratio) {
            AppPrefs.RATIO_9_16 -> {
                lp.dimensionRatio = null
                lp.bottomToTop = ConstraintLayout.LayoutParams.UNSET
                lp.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                lp.verticalBias = 0.5f
                binding.cameraBottomScrim.isVisible = true
                // Lift compact control pill above the overlaid shutterRow + utilityRow
                pillLp?.bottomMargin = (162 * density).toInt()
            }
            AppPrefs.RATIO_1_1 -> {
                lp.dimensionRatio = "H,1:1"
                lp.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
                lp.bottomToTop = R.id.shutterRow
                lp.verticalBias = 0.58f
                binding.cameraBottomScrim.isVisible = false
                pillLp?.bottomMargin = (12 * density).toInt()
            }
            else -> {
                lp.dimensionRatio = "H,3:4"
                lp.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
                lp.bottomToTop = R.id.shutterRow
                lp.verticalBias = 0.5f
                binding.cameraBottomScrim.isVisible = false
                pillLp?.bottomMargin = (12 * density).toInt()
            }
        }
        binding.viewfinderCard.layoutParams = lp
        if (pillLp != null) {
            binding.viewfinderControlsPill.layoutParams = pillLp
        }
    }

    private fun updateFlashUi() {
        val ctx = requireContext()
        binding.btnFlash.setIconResource(
            if (flashEnabled) R.drawable.ic_flash_on else R.drawable.ic_flash_off
        )
        val tint = if (flashEnabled) R.color.accent_cyan else R.color.overlay_text_primary
        val bg = if (flashEnabled) R.color.accent_cyan_dim else android.R.color.transparent
        binding.btnFlash.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, tint))
        binding.btnFlash.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
        imageCapture?.flashMode = if (flashEnabled) {
            ImageCapture.FLASH_MODE_ON
        } else {
            ImageCapture.FLASH_MODE_OFF
        }
    }

    private fun updateFaceGuideUi() {
        val ctx = requireContext()
        val enabled = prefs.faceGuideEnabled
        binding.faceGuideView.isVisible = enabled
        val tint = if (enabled) R.color.accent_cyan else R.color.overlay_text_secondary
        val bg = if (enabled) R.color.accent_cyan_dim else android.R.color.transparent
        binding.btnFaceGuide.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, tint))
        binding.btnFaceGuide.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
    }

    private fun updateBadgesAndGhost() {
        val activeProfile = profileRepo.getActiveProfile()
        binding.btnProfilePill.text = activeProfile.name

        val photos = repository.getRealPhotosChronological(activeProfile.id)
        val hasToday = repository.hasTodayPhoto(activeProfile.id)
        val dayNumber = if (hasToday) photos.size.coerceAtLeast(1) else photos.size + 1
        binding.tvDayBadge.text = getString(R.string.day_badge_format, dayNumber)
        binding.tvStreakBadge.isVisible = false

        binding.tvTodayStatus.isVisible = hasToday
        val latestReal = photos.lastOrNull()
        if (latestReal != null) {
            viewLifecycleOwner.lifecycleScope.launch {
                val thumb = withContext(Dispatchers.IO) {
                    repository.decodeScaledBitmap(latestReal.path, 160)
                }
                if (_binding == null) return@launch
                if (thumb != null) {
                    binding.ivGalleryThumb.setImageBitmap(thumb)
                    binding.ivGalleryThumb.isVisible = true
                    binding.btnImportGallery.alpha = 0f
                }
            }
        } else {
            binding.ivGalleryThumb.isVisible = false
            binding.btnImportGallery.alpha = 1f
        }
        loadGhostReference(activeProfile.id)
    }

    private fun loadGhostReference(profileId: String) {
        val refFile = repository.getGhostReferenceFile(profileId)
        if (refFile == null) {
            binding.ghostOverlayImage.setImageDrawable(null)
            binding.ghostOverlayImage.isVisible = false
            binding.ghostSliderContainer.isVisible = false
            val ctx = requireContext()
            binding.btnGhostToggle.iconTint =
                ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.overlay_text_secondary))
            binding.btnGhostToggle.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(ctx, android.R.color.transparent))
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                repository.decodeScaledBitmap(refFile.absolutePath, 1080)
            }
            if (_binding == null) return@launch
            if (bitmap != null) {
                binding.ghostOverlayImage.setImageBitmap(bitmap)
            }
            updateGhostUi()
        }
    }

    private fun updateGhostUi() {
        val ctx = requireContext()
        val hasRef = binding.ghostOverlayImage.drawable != null
        val enabled = prefs.ghostEnabled && hasRef
        binding.ghostOverlayImage.isVisible = enabled
        binding.ghostSliderContainer.isVisible = enabled
        binding.ghostOverlayImage.alpha = prefs.ghostOpacity / 100f
        binding.tvGhostOpacityLabel.text = getString(R.string.ghost_opacity_format, prefs.ghostOpacity)

        val tint = if (enabled) R.color.accent_violet_light else R.color.overlay_text_secondary
        val bg = if (enabled) R.color.accent_violet_dim else android.R.color.transparent
        binding.btnGhostToggle.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, tint))
        binding.btnGhostToggle.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureCameraPermission() {
        if (hasCameraPermission()) {
            binding.permissionOverlay.isVisible = false
            startCamera()
        } else {
            binding.permissionOverlay.isVisible = true
        }
    }

    private fun startCamera() {
        val context = context ?: return
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val b = _binding ?: return@addListener
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(b.previewView.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setFlashMode(
                    if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                )
                .build()

            val selector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    viewLifecycleOwner,
                    selector,
                    preview,
                    imageCapture
                )
            } catch (_: Exception) {
                Toast.makeText(context, R.string.photo_save_failed, Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun triggerShutterFromVolumeKey() {
        if (!isAdded || _binding == null || isCapturing || !hasCameraPermission()) return
        capturePhoto()
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: return
        if (isCapturing) return
        isCapturing = true

        val profileId = profileRepo.getActiveProfile().id
        val wasRetake = repository.hasTodayPhoto(profileId)
        val tempFile = File(requireContext().cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
        val isFront = lensFacing == CameraSelector.LENS_FACING_FRONT

        binding.shutterFlashView.alpha = 0.78f
        binding.shutterFlashView.animate().alpha(0f).setDuration(180).start()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(requireContext()),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    if (_binding == null) {
                        tempFile.delete()
                        return
                    }
                    showCaptureReviewDialog(tempFile, isFront, profileId, wasRetake)
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    tempFile.delete()
                    if (_binding == null) return
                    Toast.makeText(requireContext(), R.string.photo_save_failed, Toast.LENGTH_SHORT)
                        .show()
                }
            }
        )
    }

    private fun showCaptureReviewDialog(
        tempFile: File,
        isFront: Boolean,
        profileId: String,
        wasRetake: Boolean
    ) {
        val ctx = context ?: return
        val dialog = android.app.Dialog(ctx)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val previewBinding = com.dailyframe.app.databinding.DialogCapturePreviewBinding.inflate(layoutInflater)
        dialog.setContentView(previewBinding.root)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.setCancelable(false)

        previewBinding.tvCaptureDate.text = repository.formatDisplayDate(repository.todayKey())

        viewLifecycleOwner.lifecycleScope.launch {
            val previewBmp = withContext(Dispatchers.IO) {
                repository.decodeScaledBitmap(tempFile.absolutePath, 1080)?.let { raw ->
                    if (!isFront) raw else {
                        val m = android.graphics.Matrix().apply { postScale(-1f, 1f) }
                        val flipped = android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                        if (flipped != raw) raw.recycle()
                        flipped
                    }
                }
            }
            if (previewBmp != null && dialog.isShowing) {
                previewBinding.ivCapturePreview.setImageBitmap(previewBmp)
            }
        }

        fun commitSave() {
            viewLifecycleOwner.lifecycleScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        repository.saveCapturedPhoto(
                            tempFile = tempFile,
                            dateKey = repository.todayKey(),
                            mirrorHorizontally = isFront,
                            profileId = profileId
                        )
                    }
                }
                if (_binding == null) return@launch
                if (saved.isSuccess) {
                    val ctx = requireContext()
                    val msg = if (wasRetake) R.string.photo_retaken else R.string.photo_saved
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                    updateBadgesAndGhost()

                    // 1. Stop all remaining photo reminders for today immediately
                    com.dailyframe.app.reminders.ReminderScheduler.onTodayPhotoCaptured(ctx, profileId)

                    // 2. Check & celebrate any newly unlocked achievements, then show optional reflection
                    val newlyUnlocked = com.dailyframe.app.data.AchievementManager(ctx).checkAndUnlockNew(profileId)
                    val todayKey = repository.todayKey()
                    val needsReflection = com.dailyframe.app.data.ReflectionRepository(ctx)
                        .getByDate(profileId, todayKey) == null

                    fun maybePromptReflection() {
                        if (!isAdded || _binding == null || !needsReflection) return
                        ReflectionDialog.show(
                            context = ctx,
                            profileId = profileId,
                            dateKey = todayKey,
                            existing = null,
                            startInEditor = false
                        )
                    }

                    if (newlyUnlocked.isNotEmpty()) {
                        fun showNext(index: Int) {
                            if (!isAdded || _binding == null) return
                            if (index >= newlyUnlocked.size) {
                                maybePromptReflection()
                                return
                            }
                            AchievementUnlockDialog.show(ctx, newlyUnlocked[index]) {
                                showNext(index + 1)
                            }
                        }
                        showNext(0)
                    } else {
                        maybePromptReflection()
                    }
                } else {
                    Toast.makeText(requireContext(), R.string.photo_save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }

        previewBinding.btnCaptureCancel.setOnClickListener {
            tempFile.delete()
            dialog.dismiss()
        }
        previewBinding.btnCaptureRetake.setOnClickListener {
            tempFile.delete()
            dialog.dismiss()
            // Ready for immediate retake
        }
        previewBinding.btnCaptureSave.setOnClickListener {
            if (wasRetake) {
                com.google.android.material.dialog.MaterialAlertDialogBuilder(
                    requireContext(),
                    R.style.ThemeOverlay_DailyFrame_Dialog
                )
                    .setTitle(R.string.capture_preview_title)
                    .setMessage(R.string.capture_replace_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.capture_replace) { _, _ ->
                        dialog.dismiss()
                        commitSave()
                    }
                    .show()
            } else {
                dialog.dismiss()
                commitSave()
            }
        }

        dialog.show()
    }

    private fun promptDateAndImport(uri: Uri) {
        val profileId = profileRepo.getActiveProfile().id
        val cal = Calendar.getInstance()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dialog = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                cal.set(year, month, dayOfMonth)
                val dateKey = dateFormat.format(cal.time)
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { repository.importPhotoFromUri(uri, dateKey, profileId) }
                    }
                    if (_binding == null) return@launch
                    if (result.isSuccess) {
                        Toast.makeText(
                            requireContext(),
                            R.string.photo_imported,
                            Toast.LENGTH_SHORT
                        ).show()
                        updateBadgesAndGhost()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            R.string.photo_save_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        dialog.setTitle(R.string.import_date_picker_title)
        dialog.datePicker.maxDate = System.currentTimeMillis()
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
