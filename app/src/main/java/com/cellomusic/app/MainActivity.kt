package com.cellomusic.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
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

        // Home-screen shortcuts (xml/shortcuts.xml) launch us with a
        // "shortcut_target" extra.  Route it now — on cold start this
        // immediately replaces splashFragment with the requested tool.
        handleShortcutIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // App was already running when the user tapped a shortcut.  Keep
        // setIntent() so any config change re-reads the latest intent,
        // but clear the target extra inside the handler so rotation
        // doesn't re-navigate.
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    /**
     * If [intent] carries a `shortcut_target` extra (from
     * [xml/shortcuts.xml][R.xml.shortcuts]), reset the nav back stack
     * with Hub as the root and then jump to the requested screen.  Net
     * effect for the user: tapping a launcher shortcut lands them on
     * the tool, and back-press drops them on the Hub — identical to
     * tapping the tile from the menu.
     *
     * One-shot: the extra is consumed so configuration changes
     * (rotation, theme switch) don't re-navigate.
     */
    private fun handleShortcutIntent(intent: Intent?) {
        val target = intent?.getStringExtra(EXTRA_SHORTCUT_TARGET) ?: return
        intent.removeExtra(EXTRA_SHORTCUT_TARGET)

        // Clear the nav back stack so Hub is the only entry beneath the
        // destination we're about to open.  popUpTo the graph root +
        // inclusive is the canonical "reset" recipe for Navigation.
        val clearToHub = navOptions {
            popUpTo(R.id.nav_graph) { inclusive = true }
            launchSingleTop = true
        }
        navController.navigate(R.id.hubFragment, null, clearToHub)

        when (target) {
            SHORTCUT_WARMUP -> {
                // PresetPlans.QUICK_WARMUP.id — the 5-min preset that
                // ships with the app.  Going through plan runner directly
                // skips the plan-list picker, which is the whole point.
                val args = Bundle().apply { putString("planId", "preset_warmup_5") }
                navController.navigate(R.id.practicePlanRunnerFragment, args)
            }
            SHORTCUT_METRONOME -> navController.navigate(R.id.action_hub_to_metronome)
            SHORTCUT_JOURNAL   -> navController.navigate(R.id.action_hub_to_journal)
            // Unknown target: just leave the user on Hub rather than crashing.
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

        // Keys for the launcher-shortcut contract.  Must match the
        // <extra> values in res/xml/shortcuts.xml.
        private const val EXTRA_SHORTCUT_TARGET = "shortcut_target"
        private const val SHORTCUT_WARMUP    = "warmup"
        private const val SHORTCUT_METRONOME = "metronome"
        private const val SHORTCUT_JOURNAL   = "journal"
    }
}
