package com.example.service

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

class MediaControlHelper(private val context: Context) {

    fun sendMediaButtonEvent(keyCode: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        
        // Simulating standard KeyEvent ACTION_DOWN and ACTION_UP
        val eventDown = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
        val eventUp = KeyEvent(KeyEvent.ACTION_UP, keyCode)
        
        audioManager.dispatchMediaKeyEvent(eventDown)
        audioManager.dispatchMediaKeyEvent(eventUp)
    }
}
