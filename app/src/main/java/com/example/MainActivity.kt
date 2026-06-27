package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.local.ChatMessageEntity
import com.example.ui.ChatViewModel
import com.example.ui.components.MarkdownRenderer
import com.example.ui.components.PremiumUpsellDialog
import com.example.ui.components.SubscriptionStoreOverlay
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.DeepBlack
import com.example.ui.theme.DarkGray
import com.example.ui.theme.LightGray
import com.example.ui.theme.CardBorder
import com.example.ui.theme.LightSilver
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()
    private lateinit var speechRecognizer: SpeechRecognizer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Setup native Speech Recognizer
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {
                viewModel.setSpeechToTextActive(true)
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                viewModel.setSpeechToTextActive(false)
            }
            override fun onError(error: Int) {
                viewModel.setSpeechToTextActive(false)
                val errMsg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                    SpeechRecognizer.ERROR_CLIENT -> "Client connection failure"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissions required for transcription"
                    SpeechRecognizer.ERROR_NETWORK -> "Network failure"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No audible speech identified"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer is currently active"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Recording timeout"
                    else -> "Speech service error: $error"
                }
                Toast.makeText(this@MainActivity, errMsg, Toast.LENGTH_SHORT).show()
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val spokenText = matches[0]
                    viewModel.setInputText(spokenText)
                }
                viewModel.setSpeechToTextActive(false)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        setContent {
            MyApplicationTheme {
                val sessions by viewModel.sessions.collectAsState()
                val messages by viewModel.messages.collectAsState()
                val activeSessionId by viewModel.activeSessionId.collectAsState()
                val inputText by viewModel.inputText.collectAsState()
                val isGenerating by viewModel.isGenerating.collectAsState()
                val isSpeechActive by viewModel.isSpeechToTextActive.collectAsState()
                val showUpsell by viewModel.showPremiumUpsell.collectAsState()
                val showStore by viewModel.showStoreOverlay.collectAsState()
                val isPremium by viewModel.isPremium.collectAsState()
                val isImageMode by viewModel.isImageGenMode.collectAsState()
                val attachedUri by viewModel.attachedImageUri.collectAsState()
                val attachedBitmap by viewModel.attachedImageBitmap.collectAsState()
                val notification by viewModel.uiNotification.collectAsState()

                val context = LocalContext.current
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()

                // Trigger native Speech-to-text with system permissions check
                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (isGranted) {
                        startSpeechToText()
                    } else {
                        Toast.makeText(context, "Microphone permission is required for transcribing spoken prompts.", Toast.LENGTH_SHORT).show()
                    }
                }

                // Handle camera taking and photo picker
                val takePhotoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    if (bitmap != null) {
                        viewModel.attachImage(null, bitmap)
                    }
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (isGranted) {
                        takePhotoLauncher.launch(null)
                    } else {
                        Toast.makeText(context, "Camera permission is required to capture images.", Toast.LENGTH_SHORT).show()
                    }
                }

                val pickImageLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        val bitmap = loadUriAsBitmap(context, uri)
                        viewModel.attachImage(uri, bitmap)
                    }
                }

                // Gallery download permission launcher (for older APIs)
                val downloadPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (!isGranted) {
                        Toast.makeText(context, "External storage permission is required to download images on this version of Android.", Toast.LENGTH_SHORT).show()
                    }
                }

                // Notification Toast trigger
                LaunchedEffect(notification) {
                    notification?.let {
                        Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                        viewModel.clearNotification()
                    }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier
                                .width(300.dp)
                                .fillMaxHeight()
                                .testTag("history_drawer_sheet"),
                            drawerContainerColor = DeepBlack,
                            drawerContentColor = Color.White
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "TERMINALS & CHATS",
                                    color = NeonCrimson,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                                )

                                Divider(color = CardBorder, modifier = Modifier.padding(bottom = 16.dp))

                                // Create new chat button
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, NeonCrimson, CutCornerShape(8.dp))
                                        .clip(CutCornerShape(8.dp))
                                        .clickable {
                                            viewModel.createNewSession()
                                            scope.launch { drawerState.close() }
                                        }
                                        .padding(12.dp)
                                        .testTag("create_new_chat_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = NeonCrimson)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "INITIALIZE NEW NODE",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = NeonCrimson
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Sessions List
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(sessions) { session ->
                                        val isSelected = session.id == activeSessionId
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSelected) DarkGray else Color.Transparent)
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isSelected) NeonCrimson else Color.Transparent,
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    viewModel.selectSession(session.id)
                                                    scope.launch { drawerState.close() }
                                                }
                                                .padding(12.dp)
                                                .testTag("chat_history_item_${session.id}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Chat,
                                                contentDescription = null,
                                                tint = if (isSelected) NeonCrimson else Color.Gray,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = session.title,
                                                color = if (isSelected) Color.White else Color.Gray,
                                                fontSize = 14.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { viewModel.deleteSession(session.id) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete chat session",
                                                    tint = Color.DarkGray,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Divider(color = CardBorder, modifier = Modifier.padding(vertical = 16.dp))

                                // Developer / Premium state toggle at drawer bottom
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(LightGray)
                                        .clickable { viewModel.toggleSubscription() }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isPremium) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = NeonCrimson,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = if (isPremium) "NETHER PREMIUM" else "NETHER CORE (FREE)",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isPremium) "Unlimited transactions" else "4 img generations left today",
                                            color = Color.Gray,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DeepBlack),
                        topBar = {
                            Row(
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .background(DeepBlack)
                                    .drawBehind {
                                        val strokeWidth = 1.dp.toPx()
                                        val y = size.height - strokeWidth / 2
                                        drawLine(
                                            color = Color(0xFF161616),
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = strokeWidth
                                        )
                                    }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(DarkGray, RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { scope.launch { drawerState.open() } }
                                            .testTag("menu_drawer_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "Open Chat History Menu",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Text(
                                        text = "NETHER",
                                        color = NeonCrimson,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = (-1).sp,
                                        fontSize = 22.sp
                                    )
                                }

                                val limitText = if (isPremium) "OVERCLOCKED" else "LIMIT: ${viewModel.getRemainingImagesCount()}/4"
                                Box(
                                    modifier = Modifier
                                        .background(DarkGray, RoundedCornerShape(50))
                                        .border(1.dp, NeonCrimson.copy(alpha = 0.3f), RoundedCornerShape(50))
                                        .clickable { viewModel.showPremiumStore() }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("store_top_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = limitText,
                                        color = NeonCrimson,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }
                        },
                        containerColor = DeepBlack
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            // Main feed columns
                            Column(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                // Message list
                                val listState = rememberLazyListState()
                                LaunchedEffect(messages.size) {
                                    if (messages.isNotEmpty()) {
                                        listState.animateScrollToItem(messages.size - 1)
                                    }
                                }

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
                                ) {
                                    items(messages) { msg ->
                                        MessageBubbleItem(
                                            message = msg,
                                            onDownload = { path ->
                                                // Handle storage permission on older APIs before downloading
                                                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
                                                    val hasPerm = ContextCompat.checkSelfPermission(
                                                        context, Manifest.permission.WRITE_EXTERNAL_STORAGE
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (!hasPerm) {
                                                        downloadPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                                    } else {
                                                        viewModel.downloadImage(path)
                                                    }
                                                } else {
                                                    viewModel.downloadImage(path)
                                                }
                                            }
                                        )
                                    }

                                    if (isGenerating) {
                                        item {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .border(1.dp, NeonCrimson, RoundedCornerShape(8.dp))
                                                        .background(DarkGray)
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        color = NeonCrimson,
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(
                                                        text = "GENERATING RESPONSE...",
                                                        color = NeonCrimson,
                                                        fontSize = 11.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Mode selector pill
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DeepBlack)
                                        .drawBehind {
                                            val strokeWidth = 1.dp.toPx()
                                            drawLine(
                                                color = Color(0xFF161616),
                                                start = Offset(0f, 0f),
                                                end = Offset(size.width, 0f),
                                                strokeWidth = strokeWidth
                                            )
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(DarkGray, RoundedCornerShape(12.dp))
                                            .border(1.dp, Color(0xFF2C2C2C), RoundedCornerShape(12.dp))
                                            .padding(4.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            // Text Mode tab
                                            Box(
                                                modifier = Modifier
                                                    .background(
                                                        if (!isImageMode) NeonCrimson else Color.Transparent,
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { viewModel.setImageGenMode(false) }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "PROTOCOL TXT",
                                                    color = if (!isImageMode) Color.Black else Color.Gray,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            // Image Mode tab
                                            Box(
                                                modifier = Modifier
                                                    .background(
                                                        if (isImageMode) NeonCrimson else Color.Transparent,
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { viewModel.setImageGenMode(true) }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "SYNTHESIS IMG",
                                                    color = if (isImageMode) Color.Black else Color.Gray,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                // Attached Image Preview
                                if (attachedBitmap != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(LightGray)
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Image(
                                                bitmap = attachedBitmap!!.asImageBitmap(),
                                                contentDescription = "Attached image thumbnail",
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .border(1.dp, NeonCrimson, RoundedCornerShape(4.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = "MULTIMODAL PAYLOAD ATTACHED",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        IconButton(onClick = { viewModel.removeAttachedImage() }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove attached image",
                                                tint = Color.Gray
                                            )
                                        }
                                    }
                                }

                                // Input row
                                val keyboardController = LocalSoftwareKeyboardController.current
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DeepBlack)
                                        .drawBehind {
                                            val strokeWidth = 1.dp.toPx()
                                            drawLine(
                                                color = Color(0xFF161616),
                                                start = Offset(0f, 0f),
                                                end = Offset(size.width, 0f),
                                                strokeWidth = strokeWidth
                                            )
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .navigationBarsPadding()
                                        .imePadding(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Pill container: integrates Camera, Text input, and Microphone
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(56.dp)
                                            .background(DarkGray, RoundedCornerShape(16.dp))
                                            .border(1.dp, Color(0xFF2C2C2C), RoundedCornerShape(16.dp))
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Camera trigger button
                                        IconButton(
                                            onClick = {
                                                // Show simple dialog to select capture vs upload
                                                val options = arrayOf("Capture live camera", "Load from device gallery")
                                                android.app.AlertDialog.Builder(context)
                                                    .setTitle("UPLOAD INTERFACE")
                                                    .setItems(options) { _, which ->
                                                        if (which == 0) {
                                                            val hasCam = ContextCompat.checkSelfPermission(
                                                                context, Manifest.permission.CAMERA
                                                            ) == PackageManager.PERMISSION_GRANTED
                                                            if (!hasCam) {
                                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                            } else {
                                                                takePhotoLauncher.launch(null)
                                                            }
                                                        } else {
                                                            pickImageLauncher.launch("image/*")
                                                        }
                                                    }
                                                    .show()
                                            },
                                            modifier = Modifier.testTag("camera_input_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PhotoCamera,
                                                contentDescription = "Attach image payload from camera or gallery",
                                                tint = Color.Gray
                                            )
                                        }

                                        // TextField inside pill
                                        TextField(
                                            value = inputText,
                                            onValueChange = { viewModel.setInputText(it) },
                                            placeholder = {
                                                Text(
                                                    text = if (isImageMode) "Input image prompt..." else "Input system query...",
                                                    color = Color.Gray,
                                                    fontSize = 14.sp
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("chat_input_field"),
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = Color.Transparent,
                                                unfocusedContainerColor = Color.Transparent,
                                                disabledContainerColor = Color.Transparent,
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent,
                                                disabledIndicatorColor = Color.Transparent
                                            ),
                                            singleLine = true
                                        )

                                        // Microphone speech-to-text button
                                        IconButton(
                                            onClick = {
                                                if (isSpeechActive) {
                                                    stopSpeechToText()
                                                } else {
                                                    val hasMic = ContextCompat.checkSelfPermission(
                                                        context, Manifest.permission.RECORD_AUDIO
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (!hasMic) {
                                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    } else {
                                                        startSpeechToText()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("microphone_input_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isSpeechActive) Icons.Default.MicNone else Icons.Default.Mic,
                                                contentDescription = "Speech to text input translation",
                                                tint = if (isSpeechActive) NeonCrimson else Color.Gray,
                                                modifier = if (isSpeechActive) Modifier.padding(2.dp) else Modifier
                                            )
                                        }
                                    }

                                    // Solid crimson Send button
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .background(NeonCrimson, RoundedCornerShape(16.dp))
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                keyboardController?.hide()
                                                viewModel.handleSend()
                                            }
                                            .testTag("send_message_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Send,
                                            contentDescription = "Execute query",
                                            tint = Color.Black,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }

                            // Subscriptions Store Overlay Frame
                            AnimatedVisibility(
                                visible = showStore,
                                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                            ) {
                                SubscriptionStoreOverlay(
                                    onDismiss = { viewModel.hidePremiumStore() },
                                    onPurchase = { months, price ->
                                        viewModel.purchaseSubscription(months)
                                    }
                                )
                            }

                            // Premium Upsell Alert Dialog Frame
                            if (showUpsell) {
                                PremiumUpsellDialog(
                                    onDismiss = { viewModel.dismissUpsell() },
                                    onUnlock = { viewModel.showPremiumStore() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startSpeechToText() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            speechRecognizer.startListening(intent)
            Toast.makeText(this, "NETHER Core audio receiver active. Speak prompt...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to initialize Speech Recognition node: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopSpeechToText() {
        try {
            speechRecognizer.stopListening()
        } catch (e: Exception) {
            // silent ignore
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer.destroy()
    }
}

@Composable
fun MessageBubbleItem(
    message: ChatMessageEntity,
    onDownload: (String) -> Unit
) {
    val isUser = message.sender == "user"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("message_bubble_${message.id}"),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            // User message: sharp, asymmetrical dark gray bubble with right side neon-crimson border-r-2
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .wrapContentWidth(Alignment.End)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = DarkGray,
                                shape = RoundedCornerShape(24.dp, 24.dp, 0.dp, 24.dp) // Asymmetric shape
                            )
                            .drawBehind {
                                val strokeWidth = 2.dp.toPx()
                                drawLine(
                                    color = NeonCrimson,
                                    start = Offset(size.width - strokeWidth / 2, 0f),
                                    end = Offset(size.width - strokeWidth / 2, size.height),
                                    strokeWidth = strokeWidth
                                )
                            }
                            .padding(16.dp)
                    ) {
                        Column {
                            if (message.imageUri != null) {
                                AsyncImage(
                                    model = message.imageUri,
                                    contentDescription = "User attached payload",
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .maxHeightIn(max = 200.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Text(
                                text = message.text,
                                color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                    Text(
                        text = "USER // SECURE TERMINAL",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 4.dp, end = 8.dp)
                    )
                }
            }
        } else {
            // AI response: black container with a crisp neon red border, rounded corner shape, and optional aspect video generated image
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .wrapContentWidth(Alignment.Start)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Box(
                        modifier = Modifier
                            .background(color = Color.Black, shape = RoundedCornerShape(24.dp))
                            .border(1.dp, NeonCrimson, RoundedCornerShape(24.dp))
                            .padding(6.dp) // p-1.5 is 6.dp
                    ) {
                        Column {
                            // If this contains a generated image
                            if (message.isGenerated && message.generatedImagePath != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.77f) // aspect-video is 16:9
                                        .clip(RoundedCornerShape(16.dp)) // rounded-2xl
                                        .background(DarkGray)
                                ) {
                                    val imageFile = File(message.generatedImagePath)
                                    if (imageFile.exists()) {
                                        AsyncImage(
                                            model = imageFile,
                                            contentDescription = "Generated image artifact",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "DECRYPTING MATRIX ASSET...",
                                                color = NeonCrimson,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    // Gradient overlay from from-[#FF1E27]/20 to transparent
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(
                                                        NeonCrimson.copy(alpha = 0.2f),
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                    )

                                    // Visual overlay indicator
                                    Column(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ElectricBolt,
                                            contentDescription = null,
                                            tint = NeonCrimson,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "SYNTHESIS COMPLETE",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 2.sp
                                        )
                                    }

                                    // Floating save action button absolute bottom-3 right-3 w-10 h-10 bg-black/80 border border-[#FF1E27] rounded-full
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(12.dp)
                                            .size(40.dp)
                                            .background(Color.Black.copy(alpha = 0.8f), CircleShape)
                                            .border(1.dp, NeonCrimson, CircleShape)
                                            .clip(CircleShape)
                                            .clickable { onDownload(message.generatedImagePath) }
                                            .testTag("download_image_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = "Save image payload to user device gallery",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Text content block with clean padding
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                MarkdownRenderer(text = message.text)
                            }
                        }
                    }
                    Text(
                        text = "AI // SENTINEL",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 4.dp, start = 12.dp)
                    )
                }
            }
        }
    }
}

// Helper to constrain height cleanly in Compose layout
fun Modifier.maxHeightIn(max: androidx.compose.ui.unit.Dp) = this.then(
    Modifier.sizeIn(maxHeight = max)
)

// Helper to convert Local Uri to Bitmap to feed multimodal API
private fun loadUriAsBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 2 // Scale down to avoid OOM
        }
        BitmapFactory.decodeStream(inputStream, null, opts)
    } catch (e: Exception) {
        null
    }
}
