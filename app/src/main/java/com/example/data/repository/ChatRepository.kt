package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.remote.Content
import com.example.data.remote.GenerateContentRequest
import com.example.data.remote.GenerationConfig
import com.example.data.remote.ImageConfig
import com.example.data.remote.InlineData
import com.example.data.remote.Part
import com.example.data.remote.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ChatRepository(
    private val context: Context,
    private val chatDao: ChatDao
) {
    private val sharedPrefs = context.getSharedPreferences("nether_prefs", Context.MODE_PRIVATE)

    // --- Subscription & Image Generation Limits ---
    fun isPremiumUser(): Boolean {
        return sharedPrefs.getBoolean("is_premium", false)
    }

    fun setPremiumUser(isPremium: Boolean) {
        sharedPrefs.edit().putBoolean("is_premium", isPremium).apply()
    }

    fun getImageGenerationCount(): Int {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val lastResetDate = sharedPrefs.getString("image_generation_date", "")
        if (lastResetDate != today) {
            sharedPrefs.edit()
                .putString("image_generation_date", today)
                .putInt("image_generation_count", 0)
                .apply()
            return 0
        }
        return sharedPrefs.getInt("image_generation_count", 0)
    }

    fun incrementImageGenerationCount() {
        val currentCount = getImageGenerationCount()
        sharedPrefs.edit().putInt("image_generation_count", currentCount + 1).apply()
    }

    // --- Local DB Operations ---
    val allSessions: Flow<List<ChatSessionEntity>> = chatDao.getAllSessions()

    fun getMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>> {
        return chatDao.getMessagesForSession(sessionId)
    }

    suspend fun createNewSession(title: String): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val session = ChatSessionEntity(id = id, title = title)
        chatDao.insertSession(session)
        id
    }

    suspend fun insertMessage(message: ChatMessageEntity) = withContext(Dispatchers.IO) {
        chatDao.insertMessage(message)
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        chatDao.deleteSession(sessionId)
        chatDao.deleteMessagesForSession(sessionId)
    }

    // --- Gemini Text Chat API ---
    suspend fun sendMessageToGemini(
        sessionId: String,
        prompt: String,
        attachedImageBase64: String? = null,
        attachedImageMime: String? = null,
        history: List<ChatMessageEntity> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext "Error: Gemini API Key is missing. Please configure it in your Secrets panel."
        }

        // Map local message history into Gemini Content format
        val chatContents = mutableListOf<Content>()
        
        // Add historical text turns (to preserve context window limits, take last 10 turns)
        val historyToUse = history.takeLast(10)
        for (msg in historyToUse) {
            val role = if (msg.sender == "user") "user" else "model"
            // Skip model response if it contains image generation messages
            if (msg.isGenerated) continue
            
            chatContents.add(
                Content(
                    role = role,
                    parts = listOf(Part(text = msg.text))
                )
            )
        }

        // Add the current user query as the final Content object
        val currentParts = mutableListOf<Part>()
        currentParts.add(Part(text = prompt))
        if (attachedImageBase64 != null && attachedImageMime != null) {
            currentParts.add(Part(inlineData = InlineData(mimeType = attachedImageMime, data = attachedImageBase64)))
        }
        chatContents.add(Content(role = "user", parts = currentParts))

        val request = GenerateContentRequest(
            contents = chatContents,
            generationConfig = GenerationConfig(temperature = 0.7f)
        )

        try {
            // gemini-3.5-flash is our default high quality fast model
            val response = RetrofitClient.service.generateContent(
                model = "gemini-3.5-flash",
                apiKey = apiKey,
                request = request
            )
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                ?: "No response payload received."
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error sending message to Gemini", e)
            "Error: ${e.localizedMessage ?: "Unknown connection error"}"
        }
    }

    // --- Gemini Image Generation API ---
    suspend fun generateImageWithGemini(
        prompt: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext Pair(false, "Error: Gemini API Key is missing. Please configure it in your Secrets panel.")
        }

        // Check limits
        if (!isPremiumUser() && getImageGenerationCount() >= 4) {
            return@withContext Pair(false, "LIMIT_REACHED")
        }

        // image-generation model: gemini-3.1-flash-image-preview
        val request = GenerateContentRequest(
            contents = listOf(
                Content(
                    parts = listOf(Part(text = "An futuristic, glowing crimson aesthetic styled image of: $prompt"))
                )
            ),
            generationConfig = GenerationConfig(
                imageConfig = ImageConfig(aspectRatio = "1:1", imageSize = "1K"),
                responseModalities = listOf("TEXT", "IMAGE")
            )
        )

        try {
            val response = RetrofitClient.service.generateContent(
                model = "gemini-3.1-flash-image-preview",
                apiKey = apiKey,
                request = request
            )

            // Look for inlineData part containing image
            val parts = response.candidates?.firstOrNull()?.content?.parts
            val imagePart = parts?.firstOrNull { it.inlineData != null }
            val textResponse = parts?.firstOrNull { it.text != null }?.text

            if (imagePart?.inlineData != null) {
                val base64Data = imagePart.inlineData.data
                val mimeType = imagePart.inlineData.mimeType
                
                // Decode base64 to File
                val localFilePath = saveBase64ToLocalFile(base64Data, mimeType)
                if (localFilePath != null) {
                    if (!isPremiumUser()) {
                        incrementImageGenerationCount()
                    }
                    Pair(true, localFilePath)
                } else {
                    Pair(false, "Error: Failed to process generated image content on device storage.")
                }
            } else {
                val errMsg = textResponse ?: "No image payload returned by the model. Check prompt structure."
                Pair(false, "Failed to generate image: $errMsg")
            }
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error generating image", e)
            Pair(false, "Error: ${e.localizedMessage ?: "Connection error during generation"}")
        }
    }

    // --- Save image file internally for local display ---
    private fun saveBase64ToLocalFile(base64String: String, mimeType: String): String? {
        return try {
            val decodedBytes = Base64.decode(base64String, Base64.DEFAULT)
            val extension = if (mimeType.contains("png")) "png" else "jpg"
            val fileName = "gen_img_${UUID.randomUUID()}.$extension"
            val file = File(context.filesDir, fileName)
            
            FileOutputStream(file).use { fos ->
                fos.write(decodedBytes)
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error saving base64 to file", e)
            null
        }
    }

    // --- Save/Download Image to Public Gallery ---
    suspend fun saveImageToGallery(filePath: String): String? = withContext(Dispatchers.IO) {
        try {
            val sourceFile = File(filePath)
            if (!sourceFile.exists()) return@withContext null

            // Read bitmap
            val bitmap = BitmapFactory.decodeFile(filePath) ?: return@withContext null

            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val filename = "NETHER_IMG_$timeStamp.jpg"

            // On modern Android (API 29+), use MediaStore. On older, write directly to Pictures/Nether.
            val resolver = context.contentResolver
            val imageCollection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val imageDetails = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NETHER")
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val imageUri = resolver.insert(imageCollection, imageDetails) ?: return@withContext null

            resolver.openOutputStream(imageUri).use { outStream ->
                if (outStream != null) {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outStream)
                }
            }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                imageDetails.clear()
                imageDetails.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(imageUri, imageDetails, null, null)
            }

            "Saved to Pictures/NETHER/$filename"
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error downloading image to gallery", e)
            null
        }
    }
}
