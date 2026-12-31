package com.example.simplemusicplayer

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import com.example.simplemusicplayer.databinding.ActivityMainBinding
import com.example.simplemusicplayer.ui.BaseActivity
import com.example.simplemusicplayer.ui.OnlineFragment
import com.example.simplemusicplayer.ui.PlaylistsFragment
import com.example.simplemusicplayer.ui.SongsFragment
import com.example.simplemusicplayer.ui.padForSystemBars
import com.google.android.material.navigationrail.NavigationRailView
import kotlinx.coroutines.launch

class MainActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // The bottom navigation bar pads itself; the rail used in landscape leaves it to us.
        binding.root.padForSystemBars(bottom = binding.bottomNav is NavigationRailView)
        binding.miniPlayer.bind(this)
        binding.bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        if (savedInstanceState == null) showTab(R.id.nav_songs)
    }

    override fun onStart() {
        super.onStart()
        // Picks up songs added or deleted while the app was in the background.
        lifecycleScope.launch { app.library.refresh() }
    }

    /** Hides tabs instead of replacing them, so each keeps its search and scroll position. */
    private fun showTab(itemId: Int) {
        val tag = itemId.toTag()
        val fragments = supportFragmentManager
        if (fragments.isStateSaved) return
        fragments.commit {
            setReorderingAllowed(true)
            fragments.fragments.filter { it.tag != tag }.forEach { hide(it) }
            val existing = fragments.findFragmentByTag(tag)
            if (existing != null) show(existing) else add(R.id.content, newTab(itemId), tag)
        }
    }

    // Resource ids can change between app versions, so tags use fixed names.
    private fun Int.toTag() = when (this) {
        R.id.nav_playlists -> "playlists"
        R.id.nav_online -> "online"
        else -> "songs"
    }

    private fun newTab(itemId: Int): Fragment = when (itemId) {
        R.id.nav_playlists -> PlaylistsFragment()
        R.id.nav_online -> OnlineFragment()
        else -> SongsFragment()
    }
}
