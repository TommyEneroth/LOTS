package com.cellomusic.app.ui.journal

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.cellomusic.app.R
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import androidx.viewpager2.widget.ViewPager2

/**
 * Top-level fragment for the Journal destination.
 * Contains a TabLayout + ViewPager2 with three sub-tabs:
 * Session, Goals, Stats.
 *
 * Back handling: pressing back on Goals/Stats returns to Session rather
 * than popping the whole Journal off the nav stack.  From Session, back
 * falls through to the nav controller (back to Hub).
 */
class JournalHostFragment : Fragment() {

    private lateinit var viewPager: ViewPager2

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_journal_host, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val tabLayout = view.findViewById<TabLayout>(R.id.tab_layout)
        viewPager = view.findViewById(R.id.view_pager)

        viewPager.adapter = JournalPagerAdapter(this)

        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> "Session"
                1 -> "Goals"
                2 -> "Stats"
                else -> ""
            }
        }.attach()

        // Back-press: if we're on Goals/Stats, step left through the pager
        // instead of popping the whole Journal.  Most users reading Stats
        // expect back to return them to their session log, not Hub.
        val backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (viewPager.currentItem > 0) {
                    viewPager.currentItem = viewPager.currentItem - 1
                } else {
                    // On Session tab — let the system back handle it by
                    // temporarily disabling this callback and re-invoking.
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
    }

    private class JournalPagerAdapter(fragment: Fragment) : FragmentStateAdapter(fragment) {
        override fun getItemCount() = 3
        override fun createFragment(position: Int): Fragment = when (position) {
            0 -> PracticeJournalFragment()
            1 -> GoalsFragment()
            2 -> StatsFragment()
            else -> throw IndexOutOfBoundsException()
        }
    }
}
