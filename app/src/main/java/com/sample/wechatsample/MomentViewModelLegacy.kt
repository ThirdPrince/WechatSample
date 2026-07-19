package com.sample.wechatsample

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class MomentViewModelLegacy(application: Application) : AndroidViewModel(application) {

    private val TAG = "MomentLegacy"
    private val repository = MomentRepository(application)
    private val executor = Executors.newFixedThreadPool(4)

    private val _uiState = MutableStateFlow(PostState())
    val uiState = _uiState.asStateFlow()

    fun resetState() {
        _uiState.value = PostState()
    }

    fun postMoment(imageUris: List<Uri>) {
        if (imageUris.isEmpty()) return
        
        _uiState.value = PostState(isLoading = true, message = "开始处理 (线程池)...", progress = 0f)
        
        val compressedData = mutableListOf<ByteArray>()
        val compressCount = AtomicInteger(0)
        val total = imageUris.size
        
        // 1. 并发压缩 (0.0 -> 0.4)
        imageUris.forEach { uri ->
            executor.execute {
                val data = repository.compressImageSync(uri)
                if (data != null) {
                    synchronized(compressedData) { compressedData.add(data) }
                }

                val current = compressCount.incrementAndGet()
                _uiState.update { it.copy(
                    message = "压缩中 ($current/$total)",
                    progress = (current.toFloat() / total) * 0.4f
                ) }

                if (current == total) {
                    if (compressedData.isNotEmpty()) {
                        onCompressionFinished(compressedData)
                    } else {
                        _uiState.value = PostState(message = "图片压缩全部失败")
                    }
                }
            }
        }
    }

    private fun onCompressionFinished(compressedData: List<ByteArray>) {
        val uploadUrls = mutableListOf<String>()
        val uploadCount = AtomicInteger(0)
        val total = compressedData.size
        
        // 2. 并发上传 (0.4 -> 0.8)
        compressedData.forEach { data ->
            executor.execute {
                val url = repository.uploadImageSync(data)
                if (url != null) {
                    synchronized(uploadUrls) { uploadUrls.add(url) }
                }
                
                val current = uploadCount.incrementAndGet()
                _uiState.update { it.copy(
                    message = "上传中 ($current/$total)",
                    progress = 0.4f + (current.toFloat() / total) * 0.4f
                ) }

                if (current == total) {
                    onUploadFinished(uploadUrls)
                }
            }
        }
    }

    private fun onUploadFinished(urls: List<String>) {
        // 3. 最终发布 (0.8 -> 1.0)
        executor.execute {
            _uiState.update { it.copy(message = "正在发布...", progress = 0.9f) }
            val success = repository.finalizePostSync(urls)
            if (success) {
                _uiState.value = PostState(
                    isLoading = false,
                    isSuccess = true,
                    message = "发布成功！",
                    progress = 1.0f
                )
            } else {
                _uiState.value = PostState(message = "发布失败")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdown()
    }
}
