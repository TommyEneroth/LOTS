package com.cellomusic.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.cellomusic.app.databinding.ActivityMainBinding
import com.google.android.material.navigation.NavigationBarView

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var appBarConfiguration: AppBarConfiguration
    /**
     * Common abstract type for both [com.google.android.material.bottomnavigation.BottomNavigationView]
     * (phone layout) and [com.google.android.material.navigationrail.NavigationRailView]
     * (sw600dp+ layout).  We look it up by id rather than via view
     * binding because the two variants declare different concrete types
     * under the same @+id/nav_bar — binding would degrade to `View`.
     */
    private lateinit var navBar: NavigationBarView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        // Shared top app bar.  Top-level destinations get no Up arrow; every
        // other destination (ScaleTrainer, Plan Runner, Score Viewer, …)
        // auto-shows ← and the NavController handles it as popBackStack.
        setSupportActionBar(binding.toolbar)
        appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.hubFragment,
                R.id.libraryFragment,
                R.id.tunerFragment,
                R.id.metronomeFragment,
                R.id.droneFragment
            )
        )
        setupActionBarWithNavController(navController, appBarConfiguration)

        // Phone layout: BottomNavigationView.  sw600dp+ layout:
        // NavigationRailView.  Both share the @+id/nav_bar id and the
        // NavigationBarView abstract type, so wiring is identical.
        navBar = findViewById(R.id.nav_bar)
        navBar.setupWithNavController(navController)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_NOTIFICATION_PERMISSION
                )
            }
        }

        // Chrome visibility per destination.  Applies to whichever
        // navBar variant is in use (BottomNavigationView on phones,
        // NavigationRailView on sw600dp+).
        //  · Splash  — no toolbar, no nav bar (full-bleed intro).
        //  · ScoreViewer — keep the nav bar so the practice toolbelt
        //    (Tuner/Metro/Drone/Library) stays one tap away while reading
        //    a score.  No nav-menu item matches so no tab is highlighted,
        //    which is fine — the toolbar's ← arrow makes it obvious this
        //    is a secondary screen.
        //  · Everything else that IS a nav-bar destination shows both.
        //  · Any other destination (ScaleTrainer, PlanList, PlanRunner,
        //    BowCoach, dB Meter, Settings, Import, Journal) shows only the
        //    toolbar and relies on the Up arrow to go back.
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val isSplash = destination.id == R.id.splashFragment
            binding.appBar.visibility =
                if (isSplash) android.view.View.GONE else android.view.View.VISIBLE

            val showNavBar = when (destination.id) {
                R.id.hubFragment,
                R.id.libraryFragment,
                R.id.tunerFragment,
                R.id.metronomeFragment,
                R.id.droneFragment,
                R.id.scoreViewerFragment -> true
                else -> false
            }
            navBar.visibility =
                if (showNavBar) android.view.View.VISIBLE else android.view.View.GONE

            // Force portrait on splash, allow all orientations elsewhere.
            requestedOrientation =
                if (isSplash) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        // Route the toolbar's ← arrow through the same back dispatcher as
        // hardware back so fragments that installed an
        // OnBackPressedCallback (PlanRunner's mid-plan confirm dialog,
        // Journal's ViewPager tab-back) intercept both paths consistently.
        // Top-level destinations don't render an Up arrow (AppBarConfig),
        // so this code path only runs on secondary screens where popping
        // is the right default.
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    companion object {
        private const val REQ_NOTIFICATION_PERMISSION = 1001
    }
}
