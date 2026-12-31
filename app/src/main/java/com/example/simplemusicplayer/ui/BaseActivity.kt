package com.example.simplemusicplayer.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.simplemusicplayer.app
import kotlinx.coroutines.launch

/** Keeps the player connected while the screen is visible and reports playback problems. */
abstract class BaseActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                app.player.errors.collect {
                    Toast.makeText(this@BaseActivity, it, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.player.acquire()
    }

    override fun onStop() {
        app.player.release()
        super.onStop()
    }
}
