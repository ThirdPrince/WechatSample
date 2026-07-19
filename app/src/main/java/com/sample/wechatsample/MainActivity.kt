package com.sample.wechatsample

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sample.wechatsample.ui.theme.WechatSampleTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val coroutineViewModel: MomentViewModelCoroutine by viewModels()
    private val legacyViewModel: MomentViewModelLegacy by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WechatSampleTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MomentScreen(
                        modifier = Modifier.padding(innerPadding),
                        coroutineViewModel = coroutineViewModel,
                        legacyViewModel = legacyViewModel
                    )
                }
            }
        }
    }
}

@Composable
fun MomentScreen(
    modifier: Modifier = Modifier,
    coroutineViewModel: MomentViewModelCoroutine,
    legacyViewModel: MomentViewModelLegacy
) {
    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    
    // 监听两个 ViewModel 的状态
    val coroutineState by coroutineViewModel.uiState.collectAsState()
    val legacyState by legacyViewModel.uiState.collectAsState()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(9)
    ) { uris ->
        selectedImageUris = uris
    }

    // 决定当前显示哪种状态
    // 如果协程正在运行或刚刚成功，显示它；否则显示 Legacy
    val activeState = when {
        coroutineState.isLoading || coroutineState.isSuccess -> coroutineState
        legacyState.isLoading || legacyState.isSuccess -> legacyState
        else -> PostState()
    }

    // 成功后延迟重置状态
    LaunchedEffect(coroutineState.isSuccess) {
        if (coroutineState.isSuccess) {
            delay(2000)
            coroutineViewModel.resetState()
        }
    }
    LaunchedEffect(legacyState.isSuccess) {
        if (legacyState.isSuccess) {
            delay(2000)
            legacyViewModel.resetState()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "发布朋友圈",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(vertical = 16.dp)
            )

            Button(
                onClick = {
                    launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !activeState.isLoading && !activeState.isSuccess
            ) {
                Text("选择图片 (${selectedImageUris.size}/9)")
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 图片预览网格
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(4.dp)
            ) {
                items(selectedImageUris) { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(4.dp)
                            .aspectRatio(1f),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            // 底部操作栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    enabled = selectedImageUris.isNotEmpty() && !activeState.isLoading && !activeState.isSuccess,
                    onClick = {
                        coroutineViewModel.postMoment(selectedImageUris)
                    }
                ) {
                    Text("协程并发")
                }

                Button(
                    enabled = selectedImageUris.isNotEmpty() && !activeState.isLoading && !activeState.isSuccess,
                    onClick = {
                        legacyViewModel.postMoment(selectedImageUris)
                    }
                ) {
                    Text("线程池并发")
                }
            }
        }

        // 全屏遮罩（加载中或成功）
        AnimatedVisibility(
            visible = activeState.isLoading || activeState.isSuccess,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.width(280.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (activeState.isSuccess) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(72.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                progress = { activeState.progress },
                                modifier = Modifier.size(64.dp),
                                strokeWidth = 6.dp,
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Text(
                            text = activeState.message,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        
                        if (!activeState.isSuccess) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${(activeState.progress * 100).toInt()}%",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}
