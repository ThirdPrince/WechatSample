package com.sample.wechatsample

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

class MomentViewModelCoroutine(application: Application) : AndroidViewModel(application) {

    private val TAG = "MomentCoroutine"
    private val repository = MomentRepository(application)

    private val _uiState = MutableStateFlow(PostState())
    val uiState: StateFlow<PostState> = _uiState.asStateFlow()

    fun resetState() {
        _uiState.value = PostState()
    }

    fun postMoment(imageUris: List<Uri>) {
        if (imageUris.isEmpty()) return

        viewModelScope.launch {
            _uiState.value =
                PostState(isLoading = true, message = "开始处理 (协程)...", progress = 0f)


            // 1. 阶段一：并发压缩
            val successBytes = compressImagesConcurrently(imageUris)

            if (successBytes.isEmpty()) {
                _uiState.value =
                    PostState(isLoading = false, isSuccess = false, message = "所有图片压缩失败")
                return@launch
            }

            // 2. 阶段二：并发上传
            val finalUrls = uploadImagesConcurrently(successBytes)

            if (finalUrls.isEmpty()) {
                _uiState.value =
                    PostState(isLoading = false, isSuccess = false, message = "所有图片上传失败")
                return@launch
            }

            // 3. 最终提交 (进度: 0.8 -> 1.0)
            _uiState.update { it.copy(message = "正在发布...", progress = 0.9f) }
            val postResult = repository.finalizePost(finalUrls)

            if (postResult.isSuccess) {
                _uiState.value = PostState(
                    isLoading = false,
                    isSuccess = true,
                    message = "发布成功！共 ${finalUrls.size} 张",
                    progress = 1f
                )
            } else {
                _uiState.value =
                    PostState(isLoading = false, isSuccess = false, message = "发布失败")
            }

        }
    }

    /**
     * 并发压缩逻辑拆分
     */
    private suspend fun compressImagesConcurrently(imageUris: List<Uri>): List<ByteArray> =
        coroutineScope {
            val total = imageUris.size
            var count = 0

            imageUris.map { uri ->
                async {
                    val result = repository.compressImage(uri)
                    count++
                    _uiState.update {
                        it.copy(
                            message = "压缩中 ($count/$total)",
                            progress = (count.toFloat() / total) * 0.4f
                        )
                    }
                    result.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

    /**
     * 并发上传逻辑拆分
     */
    private suspend fun uploadImagesConcurrently(images: List<ByteArray>): List<String> =
        coroutineScope {
            val total = images.size
            val count = AtomicInteger(0)

            images.map { bytes ->
                async{
                    val result = repository.uploadImage(bytes)
                    val current = count.incrementAndGet()
                    _uiState.update {
                        it.copy(
                            message = "上传中 ($current/$total)",
                            progress = 0.4f + (current.toFloat() / total) * 0.4f
                        )
                    }
                    result.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }
}
