package com.dailyframe.app

import android.os.Bundle
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.databinding.ActivityMainBinding
import com.dailyframe.app.ui.CameraFragment
import com.dailyframe.app.ui.CompareFragment
import com.dailyframe.app.ui.OnboardingDialog
import com.dailyframe.app.ui.SettingsFragment
import com.dailyframe.app.ui.TimelineFragment
import com.dailyframe.app.ui.attachSpringPress

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AppPrefs
    private var selectedTabId: Int = R.id.nav_camera

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = AppPrefs(this)

        // Apply system bar insets + extra top breathing room so top buttons never
        // accidentally pull down the Android notification shade.
        val extraTopPx = (14 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(insets.left, insets.top + extraTopPx, insets.right, insets.bottom)
            windowInsets
        }

        binding.tabTimeline.attachSpringPress(scaleDown = 0.92f)
        binding.tabCamera.attachSpringPress(scaleDown = 0.92f)
        binding.tabCompare.attachSpringPress(scaleDown = 0.92f)

        binding.tabTimeline.setOnClickListener { switchToTab(R.id.nav_timeline) }
        binding.tabCamera.setOnClickListener { switchToTab(R.id.nav_camera) }
        binding.tabCompare.setOnClickListener { switchToTab(R.id.nav_compare) }

        supportFragmentManager.addOnBackStackChangedListener {
            val showingSettings = supportFragmentManager.backStackEntryCount > 0
            binding.navDockCard.isVisible = !showingSettings
        }

        if (savedInstanceState == null) {
            switchToTab(R.id.nav_camera, animate = false)
            if (!prefs.onboardingShown) {
                binding.root.post {
                    if (!isFinishing && !isDestroyed) {
                        OnboardingDialog.show(this) {
                            prefs.onboardingShown = true
                        }
                    }
                }
            }
        } else {
            selectedTabId = savedInstanceState.getInt(KEY_SELECTED_TAB, R.id.nav_camera)
            updateDockVisuals(selectedTabId, animate = false)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_TAB, selectedTabId)
    }

    fun switchToTab(menuItemId: Int, animate: Boolean = true) {
        selectedTabId = menuItemId
        supportFragmentManager.popBackStack()
        binding.navDockCard.isVisible = true
        updateDockVisuals(menuItemId, animate)

        val fragment: Fragment = when (menuItemId) {
            R.id.nav_timeline -> TimelineFragment()
            R.id.nav_camera -> CameraFragment()
            R.id.nav_compare -> CompareFragment()
            else -> CameraFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun updateDockVisuals(activeId: Int, animate: Boolean) {
        val activeIconColor = ContextCompat.getColor(this, R.color.on_primary_container)
        val inactiveIconColor = ContextCompat.getColor(this, R.color.text_secondary)

        fun applyTab(bg: View, icon: android.widget.ImageView, isActive: Boolean) {
            if (isActive) {
                bg.visibility = View.VISIBLE
                icon.setColorFilter(activeIconColor)
                if (animate) {
                    bg.scaleX = 0.72f
                    bg.scaleY = 0.72f
                    bg.alpha = 0.4f
                    bg.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(220)
                        .setInterpolator(OvershootInterpolator(1.6f))
                        .start()
                } else {
                    bg.scaleX = 1f
                    bg.scaleY = 1f
                    bg.alpha = 1f
                }
            } else {
                bg.animate().cancel()
                bg.visibility = View.INVISIBLE
                icon.setColorFilter(inactiveIconColor)
            }
        }

        applyTab(binding.bgTabTimeline, binding.icTabTimeline, activeId == R.id.nav_timeline)
        applyTab(binding.bgTabCamera, binding.icTabCamera, activeId == R.id.nav_camera)
        applyTab(binding.bgTabCompare, binding.icTabCompare, activeId == R.id.nav_compare)
    }

    fun openSettings() {
        binding.navDockCard.isVisible = false
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, SettingsFragment())
            .addToBackStack("settings")
            .commit()
    }

    fun openAchievements() {
        binding.navDockCard.isVisible = false
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, com.dailyframe.app.ui.AchievementsFragment())
            .addToBackStack("achievements")
            .commit()
    }

    fun openReflections() {
        binding.navDockCard.isVisible = false
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, com.dailyframe.app.ui.ReflectionsFragment())
            .addToBackStack("reflections")
            .commit()
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            val current = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
            if (current is CameraFragment && current.isVisible && (event?.repeatCount ?: 0) == 0) {
                current.triggerShutterFromVolumeKey()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        private const val KEY_SELECTED_TAB = "selected_tab"
    }
}
