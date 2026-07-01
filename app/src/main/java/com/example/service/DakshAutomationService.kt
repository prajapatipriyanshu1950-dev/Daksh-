package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import com.example.R
import com.example.MainActivity
import com.example.ui.screens.VoiceOverlayActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.UUID

sealed class AutomationTask {
    data class YouTubeSearchAndPlay(val query: String) : AutomationTask()
    data class WhatsAppSendMessage(val contact: String, val message: String) : AutomationTask()
    data class GlobalMediaAction(val action: String) : AutomationTask()
}

class DakshAutomationService : AccessibilityService() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var windowManager: WindowManager? = null
    private var floatingBubbleView: View? = null
    private var isBubbleShowing = false

    companion object {
        var sharedInstance: DakshAutomationService? = null
        val taskQueue = MutableSharedFlow<AutomationTask>(extraBufferCapacity = 64)
        var currentForegroundApp: String = "Unknown"
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        sharedInstance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        
        Toast.makeText(this, "Daksh Automation Activated! Hinglish Commands ready.", Toast.LENGTH_LONG).show()
        
        // Start listening to automation tasks
        serviceScope.launch {
            taskQueue.collect { task ->
                executeTask(task)
            }
        }

        // Show overlay if permission granted
        showFloatingBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != "android" && pkg != "com.android.systemui") {
                currentForegroundApp = pkg
            }
        }
    }

    override fun onInterrupt() {
        // Handle interruption
    }

    override fun onDestroy() {
        removeFloatingBubble()
        sharedInstance = null
        serviceScope.cancel()
        super.onDestroy()
    }

    // --- Media Controls ---
    fun performMediaAction(action: String) {
        val mediaAction = when (action.lowercase()) {
            "pause" -> "pause"
            "play" -> "play"
            "skip", "next" -> "next"
            "back", "previous" -> "previous"
            "forward", "fast forward" -> "forward"
            "rewind" -> "rewind"
            else -> action
        }
        serviceScope.launch {
            taskQueue.emit(AutomationTask.GlobalMediaAction(mediaAction))
        }
    }

    // --- Overlay Button (Floating Window) ---
    fun showFloatingBubble() {
        if (floatingBubbleView != null || !Settings.canDrawOverlays(this)) return

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 500
        }

        val inflater = getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        // Create custom view programmatically to avoid complex R.layout XML dependencies if missing, or use standard layout
        val rootLayout = FrameLayout(this)
        val imageView = ImageView(this).apply {
            setImageResource(R.drawable.ic_daksh_logo) // Custom gorgeous brand icon
            layoutParams = FrameLayout.LayoutParams(130, 130)
            elevation = 16f
            setBackgroundResource(android.R.drawable.editbox_dropdown_light_frame) // Nice background bubble border
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        rootLayout.addView(imageView)
        floatingBubbleView = rootLayout

        // Setup touch & drag behavior
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        imageView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager?.updateViewLayout(rootLayout, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val diffX = Math.abs(event.rawX - initialTouchX)
                    val diffY = Math.abs(event.rawY - initialTouchY)
                    if (diffX < 10 && diffY < 10) {
                        // Click event! Trigger Speech to Text Voice Overlay screen
                        launchVoiceOverlay()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(rootLayout, params)
            isBubbleShowing = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeFloatingBubble() {
        floatingBubbleView?.let {
            try {
                windowManager?.removeView(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            floatingBubbleView = null
            isBubbleShowing = false
        }
    }

    private fun launchVoiceOverlay() {
        val intent = Intent(this, VoiceOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    // --- Task Execution State Machine ---
    private suspend fun executeTask(task: AutomationTask) {
        when (task) {
            is AutomationTask.YouTubeSearchAndPlay -> {
                runYouTubeAutomation(task.query)
            }
            is AutomationTask.WhatsAppSendMessage -> {
                runWhatsAppAutomation(task.contact, task.message)
            }
            is AutomationTask.GlobalMediaAction -> {
                runMediaAction(task.action)
            }
        }
    }

    private fun runMediaAction(action: String) {
        val mHelper = MediaControlHelper(this)
        when (action.lowercase()) {
            "play", "pause" -> mHelper.sendMediaButtonEvent(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "next", "skip" -> mHelper.sendMediaButtonEvent(android.view.KeyEvent.KEYCODE_MEDIA_NEXT)
            "previous", "back" -> mHelper.sendMediaButtonEvent(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "forward" -> mHelper.sendMediaButtonEvent(android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            "rewind" -> mHelper.sendMediaButtonEvent(android.view.KeyEvent.KEYCODE_MEDIA_REWIND)
        }
    }

    private suspend fun runYouTubeAutomation(query: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(applicationContext, "Opening YouTube: Searching '$query'", Toast.LENGTH_SHORT).show()
            
            // 1. Launch YouTube app
            val intent = packageManager.getLaunchIntentForPackage("com.google.android.youtube")
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } else {
                Toast.makeText(applicationContext, "YouTube app not found!", Toast.LENGTH_SHORT).show()
                return@withContext
            }

            // 2. Wait for YouTube to load
            delay(2500)

            // 3. Find search icon and click
            var searchClicked = false
            val root = rootInActiveWindow ?: return@withContext
            
            // Let's recursively search for Search element by text, description or ID
            val searchNodes = findNodesByCriteria(root) { node ->
                node.contentDescription?.toString()?.contains("Search", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("search_button", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("menu_item_single_video_search_button", ignoreCase = true) == true
            }

            if (searchNodes.isNotEmpty()) {
                clickNode(searchNodes.first())
                searchClicked = true
            } else {
                // Try searching globally by content description keyword
                val backupNodes = findNodesByCriteria(root) { node ->
                    node.className?.toString()?.contains("ImageView", ignoreCase = true) == true &&
                    node.isClickable
                }
                if (backupNodes.isNotEmpty()) {
                    // Click the last clickable imageview usually is search or menu
                    clickNode(backupNodes.last())
                    searchClicked = true
                }
            }

            if (!searchClicked) {
                // Try simulating screen click around the top right as a fallback
                simulateTap(850f, 100f)
            }

            delay(1500)

            // 4. Enter query in EditText search bar
            val currentRoot = rootInActiveWindow ?: return@withContext
            val editTexts = findNodesByCriteria(currentRoot) { node ->
                node.className?.toString()?.contains("EditText", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("search_edit_text", ignoreCase = true) == true
            }

            if (editTexts.isNotEmpty()) {
                val editText = editTexts.first()
                setTextIntoNode(editText, query)
                delay(800)
                // Simulate pressing Search action
                editText.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                // Go/Enter action can be simulated by key events or tapping the first autocomplete suggestion
                delay(1000)
            } else {
                // If we couldn't find the edittext directly, we copy-paste it
                setClipboardText(query)
                simulateTap(400f, 100f) // Tap center-left top for input focus
                delay(500)
                // Try pasting
                val focusedNode = currentRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                focusedNode?.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }

            // Click search suggestion or keyboard action
            delay(1000)
            // Tap search execution button on keyboard or autocomplete recommendation
            // Let's do a tap on the first search suggestion (usually located at Y: 220)
            simulateTap(300f, 220f)

            delay(2000)

            // 5. Click the first video
            val searchResultRoot = rootInActiveWindow ?: return@withContext
            val videoItems = findNodesByCriteria(searchResultRoot) { node ->
                node.className?.toString()?.contains("ViewGroup", ignoreCase = true) == true ||
                node.className?.toString()?.contains("FrameLayout", ignoreCase = true) == true &&
                node.isClickable
            }

            if (videoItems.isNotEmpty()) {
                // Skip the top bar elements, target middle screen
                var clickedVideo = false
                for (item in videoItems) {
                    val rect = android.graphics.Rect()
                    item.getBoundsInScreen(rect)
                    if (rect.top > 300 && rect.bottom < 1500 && rect.width() > 400) {
                        clickNode(item)
                        clickedVideo = true
                        break
                    }
                }
                if (!clickedVideo) {
                    simulateTap(500f, 500f) // Fallback tap on center of screen
                }
            } else {
                simulateTap(500f, 500f) // Fallback tap on center of screen
            }

            Toast.makeText(applicationContext, "Playing video...", Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun runWhatsAppAutomation(contact: String, message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(applicationContext, "Opening WhatsApp: Contacting '$contact'", Toast.LENGTH_SHORT).show()

            // 1. Launch WhatsApp app
            val intent = packageManager.getLaunchIntentForPackage("com.whatsapp")
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } else {
                Toast.makeText(applicationContext, "WhatsApp app not found!", Toast.LENGTH_SHORT).show()
                return@withContext
            }

            delay(2500)

            // 2. Click Search button
            val root = rootInActiveWindow ?: return@withContext
            var searchClicked = false

            val searchNodes = findNodesByCriteria(root) { node ->
                node.contentDescription?.toString()?.contains("Search", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("menuitem_search", ignoreCase = true) == true
            }

            if (searchNodes.isNotEmpty()) {
                clickNode(searchNodes.first())
                searchClicked = true
            }

            if (!searchClicked) {
                simulateTap(850f, 100f) // Tap top right
            }

            delay(1200)

            // 3. Type contact name
            val searchInputRoot = rootInActiveWindow ?: return@withContext
            val editTexts = findNodesByCriteria(searchInputRoot) { node ->
                node.className?.toString()?.contains("EditText", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("search_src_text", ignoreCase = true) == true
            }

            if (editTexts.isNotEmpty()) {
                setTextIntoNode(editTexts.first(), contact)
            } else {
                setClipboardText(contact)
                simulateTap(400f, 100f) // Tap search input box
                delay(500)
                val focusedNode = searchInputRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                focusedNode?.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }

            delay(2000)

            // 4. Click the contact list item
            val listRoot = rootInActiveWindow ?: return@withContext
            val contactItems = findNodesByCriteria(listRoot) { node ->
                node.text?.toString()?.contains(contact, ignoreCase = true) == true ||
                node.contentDescription?.toString()?.contains(contact, ignoreCase = true) == true
            }

            if (contactItems.isNotEmpty()) {
                // Click the actual clickable parent of the text node if text node itself isn't clickable
                var clicked = false
                var tempNode: AccessibilityNodeInfo? = contactItems.first()
                while (tempNode != null) {
                    if (tempNode.isClickable) {
                        clickNode(tempNode)
                        clicked = true
                        break
                    }
                    tempNode = tempNode.parent
                }
                if (!clicked) {
                    clickNode(contactItems.first())
                }
            } else {
                // Simulate tap on first contact row (usually below the search bar)
                simulateTap(300f, 300f)
            }

            delay(1500)

            // 5. Enter message into the message box
            val chatRoot = rootInActiveWindow ?: return@withContext
            val messageInputs = findNodesByCriteria(chatRoot) { node ->
                node.className?.toString()?.contains("EditText", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("entry", ignoreCase = true) == true
            }

            var textInputNode: AccessibilityNodeInfo? = null
            if (messageInputs.isNotEmpty()) {
                textInputNode = messageInputs.first()
                setTextIntoNode(textInputNode, message)
            } else {
                setClipboardText(message)
                simulateTap(400f, 1400f) // Tap input row area at bottom
                delay(500)
                val focusedNode = chatRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                focusedNode?.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }

            delay(1000)

            // 6. Click send button
            val sendRoot = rootInActiveWindow ?: return@withContext
            val sendButtons = findNodesByCriteria(sendRoot) { node ->
                node.contentDescription?.toString()?.contains("Send", ignoreCase = true) == true ||
                node.viewIdResourceName?.contains("send", ignoreCase = true) == true
            }

            if (sendButtons.isNotEmpty()) {
                clickNode(sendButtons.first())
            } else {
                // WhatsApp send button is usually at the bottom-right corner when typing
                simulateTap(950f, 1400f)
            }

            Toast.makeText(applicationContext, "Message automatic send complete!", Toast.LENGTH_SHORT).show()
        }
    }

    // --- Core Node Traversal Utilities ---
    private fun findNodesByCriteria(
        root: AccessibilityNodeInfo,
        criteria: (AccessibilityNodeInfo) -> Boolean
    ): List<AccessibilityNodeInfo> {
        val results = mutableListOf<AccessibilityNodeInfo>()
        traverseNodes(root, results, criteria)
        return results
    }

    private fun traverseNodes(
        node: AccessibilityNodeInfo?,
        results: MutableList<AccessibilityNodeInfo>,
        criteria: (AccessibilityNodeInfo) -> Boolean
    ) {
        if (node == null) return
        if (criteria(node)) {
            results.add(node)
        }
        for (i in 0 until node.childCount) {
            traverseNodes(node.getChild(i), results, criteria)
        }
    }

    private fun clickNode(node: AccessibilityNodeInfo) {
        if (node.isClickable) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } else {
            node.parent?.let { clickNode(it) }
        }
    }

    private fun setTextIntoNode(node: AccessibilityNodeInfo, text: String) {
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    private fun setClipboardText(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("automation_text", text)
        clipboard.setPrimaryClip(clip)
    }

    // --- Gesture Simulation (Taps) ---
    private fun simulateTap(x: Float, y: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val path = Path().apply {
                moveTo(x, y)
            }
            val gestureBuilder = GestureDescription.Builder()
            val strokeDescription = GestureDescription.StrokeDescription(path, 0, 50)
            gestureBuilder.addStroke(strokeDescription)
            dispatchGesture(gestureBuilder.build(), null, null)
        }
    }
}
