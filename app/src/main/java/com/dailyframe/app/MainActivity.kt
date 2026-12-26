package com.dailyframe.app

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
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

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AppPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = AppPrefs(this)

        // Apply system bar insets + extra top breathing room so top buttons sit comfortably
        // below the status bar and never accidentally drag down the notification shade.
        val extraTopPx = (14 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(insets.left, insets.top + extraTopPx, insets.right, insets.bottom)
            windowInsets
        }

        // Apply crisp vertical breathing room (7dp) between each bottom nav icon and its label
        binding.bottomNavigation.post {
            val gapPx = (7 * resources.displayMetrics.density).toInt()
            val menuView = binding.bottomNavigation.getChildAt(0) as? android.view.ViewGroup
            if (menuView != null) {
                for (i in 0 until menuView.childCount) {
                    val itemView = menuView.getChildAt(i)
                    val labelsGroup = itemView.findViewById<android.view.View>(
                        com.google.android.material.R.id.navigation_bar_item_labels_group
                    )
                    if (labelsGroup != null) {
                        val lp = labelsGroup.layoutParams as? android.view.ViewGroup.MarginLayoutParams
                        if (lp != null) {
                            lp.topMargin = gapPx
                            labelsGroup.layoutParams = lp
                        }
                        labelsGroup.translationY = (2 * resources.displayMetrics.density)
                    }
                }
            }
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            supportFragmentManager.popBackStack()
            binding.navDockCard.isVisible = true
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_timeline -> TimelineFragment()
                R.id.nav_camera -> CameraFragment()
                R.id.nav_compare -> CompareFragment()
                else -> CameraFragment()
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit()
            true
        }

        supportFragmentManager.addOnBackStackChangedListener {
            val showingSettings = supportFragmentManager.backStackEntryCount > 0
            binding.navDockCard.isVisible = !showingSettings
        }

        if (savedInstanceState == null) {
            binding.bottomNavigation.selectedItemId = R.id.nav_camera
            if (!prefs.onboardingShown) {
                binding.root.post {
                    if (!isFinishing && !isDestroyed) {
                        OnboardingDialog.show(this) {
                            prefs.onboardingShown = true
                        }
                    }
                }
            }
        }
    }

    fun switchToTab(menuItemId: Int) {
        supportFragmentManager.popBackStack()
        binding.navDockCard.isVisible = true
        binding.bottomNavigation.selectedItemId = menuItemId
    }

    fun openSettings() {
        binding.navDockCard.isVisible = false
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, SettingsFragment())
            .addToBackStack("settings")
            .commit()
    }
}
