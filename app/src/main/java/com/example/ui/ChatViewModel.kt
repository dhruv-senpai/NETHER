package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val database = AppDatabase.getDatabase(context)
    private val repository = ChatRepository(context, database.chatDao())

    // --- Active Session & UI State ---
    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _isSpeechToTextActive = MutableStateFlow(false)
    val isSpeechToTextActive: StateFlow<Boolean> = _isSpeechToTextActive.asStateFlow()

    private val _showPremiumUpsell = MutableStateFlow(false)
    val showPremiumUpsell: StateFlow<Boolean> = _showPremiumUpsell.asStateFlow()

    private val _showStoreOverlay = MutableStateFlow(false)
    val showStoreOverlay: StateFlow<Boolean> = _showStoreOverlay.asStateFlow()

    private val _isPremium = MutableStateFlow(repository.isPremiumUser())
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _isImageGenMode = MutableStateFlow(false) // Toggle between standard Chat vs Image Gen
    val isImageGenMode: StateFlow<Boolean> = _isImageGenMode.asStateFlow()

    // --- Image Attachment State (Multimodal input) ---
    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    private val _attachedImageBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedImageBitmap: StateFlow<Bitmap?> = _attachedImageBitmap.asStateFlow()

    // --- Info toasts or messages ---
    private val _uiNotification = MutableStateFlow<String?>(null)
    val uiNotification: StateFlow<String?> = _uiNotification.asStateFlow()

    // Reactive lists
    val sessions: StateFlow<List<ChatSessionEntity>> = repository.allSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId != null) {
                repository.getMessagesForSession(sessionId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Automatically load or create a default session on startup
        viewModelScope.launch {
            repository.allSessions.collect { list ->
                if (list.isEmpty() && _activeSessionId.value == null) {
                    val newId = repository.createNewSession("New Nether Chat")
                    _activeSessionId.value = newId
                } else if (_activeSessionId.value == null && list.isNotEmpty()) {
                    _activeSessionId.value = list.first().id
                }
            }
        }
    }

    // --- Actions ---
    fun selectSession(sessionId: String) {
        _activeSessionId.value = sessionId
    }

    fun createNewSession() {
        viewModelScope.launch {
            val newId = repository.createNewSession("Nether Chat #${sessions.value.size + 1}")
            _activeSessionId.value = newId
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_activeSessionId.value == sessionId) {
                val list = sessions.value.filter { it.id != sessionId }
                if (list.isNotEmpty()) {
                    _activeSessionId.value = list.first().id
                } else {
                    _activeSessionId.value = null
                    createNewSession()
                }
            }
        }
    }

    fun setInputText(text: String) {
        _inputText.value = text
    }

    fun setSpeechToTextActive(active: Boolean) {
        _isSpeechToTextActive.value = active
    }

    fun setImageGenMode(enabled: Boolean) {
        _isImageGenMode.value = enabled
    }

    fun clearNotification() {
        _uiNotification.value = null
    }

    fun dismissUpsell() {
        _showPremiumUpsell.value = false
    }

    fun showPremiumStore() {
        _showStoreOverlay.value = true
        _showPremiumUpsell.value = false
    }

    fun hidePremiumStore() {
        _showStoreOverlay.value = false
    }

    fun purchaseSubscription(months: Int) {
        // Validate subscription purchase (Placeholder logic)
        repository.setPremiumUser(true)
        _isPremium.value = true
        _showStoreOverlay.value = false
        _uiNotification.value = "Access Granted. NETHER Unlimited Unlocked!"
    }

    fun toggleSubscription() {
        // Toggle premium status for quick testing in UI
        val current = _isPremium.value
        repository.setPremiumUser(!current)
        _isPremium.value = !current
        _uiNotification.value = if (!current) "Developer Premium Mode Enabled!" else "Premium Disabled."
    }

    // --- Image Attachment Handler (Multimodal) ---
    fun attachImage(uri: Uri?, bitmap: Bitmap?) {
        _attachedImageUri.value = uri
        _attachedImageBitmap.value = bitmap
    }

    fun removeAttachedImage() {
        _attachedImageUri.value = null
        _attachedImageBitmap.value = null
    }

    // --- Message Processing & Gemini Triggering ---
    fun handleSend() {
        val prompt = _inputText.value.trim()
        if (prompt.isEmpty() && _attachedImageBitmap.value == null) return

        val sessionId = _activeSessionId.value ?: return
        val currentImageUri = _attachedImageUri.value?.toString()
        val currentImageBitmap = _attachedImageBitmap.value

        // Check if the prompt explicitly triggers image generation or if ImageGenMode is active
        val isImgGen = _isImageGenMode.value || prompt.startsWith("/image ") || prompt.startsWith("/generate ")
        val imageGenPrompt = if (prompt.startsWith("/image ")) {
            prompt.removePrefix("/image ").trim()
        } else if (prompt.startsWith("/generate ")) {
            prompt.removePrefix("/generate ").trim()
        } else {
            prompt
        }

        // Reset inputs immediately for responsive UI feedback
        _inputText.value = ""
        removeAttachedImage()

        viewModelScope.launch {
            if (isImgGen) {
                // Image Generation request
                // Insert User message describing requested image
                repository.insertMessage(
                    ChatMessageEntity(
                        sessionId = sessionId,
                        sender = "user",
                        text = "Generate: $imageGenPrompt"
                    )
                )

                _isGenerating.value = true
                val result = repository.generateImageWithGemini(imageGenPrompt)
                _isGenerating.value = false

                if (result.first) {
                    // Success! Display generated image card
                    repository.insertMessage(
                        ChatMessageEntity(
                            sessionId = sessionId,
                            sender = "ai",
                            text = "Generated cybernetic artifact based on prompt: \"$imageGenPrompt\"",
                            isGenerated = true,
                            generatedImagePath = result.second
                        )
                    )
                } else {
                    if (result.second == "LIMIT_REACHED") {
                        // Trigger Premium upsell dialog
                        _showPremiumUpsell.value = true
                    } else {
                        // Error
                        repository.insertMessage(
                            ChatMessageEntity(
                                sessionId = sessionId,
                                sender = "ai",
                                text = "SYSTEM DECRYPTION FAULT: ${result.second}"
                            )
                        )
                    }
                }
            } else {
                // Regular text or multimodal chat message
                val attachedBase64 = currentImageBitmap?.let { bitmapToBase64(it) }
                repository.insertMessage(
                    ChatMessageEntity(
                        sessionId = sessionId,
                        sender = "user",
                        text = prompt,
                        imageUri = currentImageUri
                    )
                )

                _isGenerating.value = true
                val responseText = repository.sendMessageToGemini(
                    sessionId = sessionId,
                    prompt = prompt,
                    attachedImageBase64 = attachedBase64,
                    attachedImageMime = "image/jpeg",
                    history = messages.value
                )
                _isGenerating.value = false

                repository.insertMessage(
                    ChatMessageEntity(
                        sessionId = sessionId,
                        sender = "ai",
                        text = responseText
                    )
                )
            }
        }
    }

    // --- Save/Download Image ---
    fun downloadImage(filePath: String) {
        viewModelScope.launch {
            val resultPath = repository.saveImageToGallery(filePath)
            if (resultPath != null) {
                _uiNotification.value = "Image stored successfully: $resultPath"
            } else {
                _uiNotification.value = "Storage access failure. Could not export image."
            }
        }
    }

    // --- Helper to convert Bitmap to Base64 ---
    private fun bitmapToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        val byteArray = outputStream.toByteArray()
        return Base64.encodeToString(byteArray, Base64.NO_WRAP)
    }

    fun getRemainingImagesCount(): Int {
        if (isPremium.value) return 999999
        return (4 - repository.getImageGenerationCount()).coerceAtLeast(0)
    }
}
