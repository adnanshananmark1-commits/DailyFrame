package com.dailyframe.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.dailyframe.app.databinding.ActivityMainBinding
import com.dailyframe.app.ui.CameraFragment
import com.dailyframe.app.ui.CompareFragment
import com.dailyframe.app.ui.SettingsFragment
import com.dailyframe.app.ui.TimelapseFragment
import com.dailyframe.app.ui.TimelineFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_timeline -> TimelineFragment()
                R.id.nav_timelapse -> TimelapseFragment()
                R.id.nav_camera -> CameraFragment()
                R.id.nav_compare -> CompareFragment()
                R.id.nav_settings -> SettingsFragment()
                else -> CameraFragment()
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit()
            true
        }

        if (savedInstanceState == null) {
            binding.bottomNavigation.selectedItemId = R.id.nav_camera
        }
    }

    fun switchToTab(menuItemId: Int) {
        binding.bottomNavigation.selectedItemId = menuItemId
    }
}
