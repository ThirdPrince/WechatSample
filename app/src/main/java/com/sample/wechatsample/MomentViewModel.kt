package com.sample.wechatsample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class MomentViewModel : ViewModel() {

    private val TAG = "MomentViewModel"
    private val executor = Executors.newFixedThreadPool(4)

    // --- 协程版本 ---
    fun postMomentCoroutine(context: Context, imageUris: List<Uri>) {
        viewModelScope.launch {
            try {
                Log.d(TAG, "开始协程处理: ${imageUris.size} 张图片")
                
                // 1. 并发压缩
                val compressedImages = imageUris.map { uri ->
                    async(Dispatchers.Default) {
                        compressImage(context, uri)
                    }
                }.awaitAll()
                
                Log.d(TAG, "压缩完成，开始并发上传")

                // 2. 并发上传
                val uploadUrls = compressedImages.map { bytes ->
                    async(Dispatchers.IO) {
                        uploadImage(bytes)
                    }
                }.awaitAll()

                Log.d(TAG, "上传完成，最终提交朋友圈: $uploadUrls")
                finalizePost(uploadUrls)
                
            } catch (e: Exception) {
                Log.e(TAG, "协程流程失败", e)
            }
        }
    }

    private suspend fun compressImage(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        Log.d(TAG, "正在压缩: $uri")
        val inputStream = context.contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        val outputStream = ByteArrayOutputStream()
        // 模拟压缩过程
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
        delay(500) // 模拟耗时
        outputStream.toByteArray()
    }

    private suspend fun uploadImage(bytes: ByteArray): String = withContext(Dispatchers.IO) {
        Log.d(TAG, "正在上传图片, 大小: ${bytes.size}")
        delay(1000) // 模拟网络耗时
        "https://cdn.example.com/image_${System.currentTimeMillis()}_${bytes.hashCode()}.jpg"
    }

    private fun finalizePost(urls: List<String>) {
        Log.d(TAG, "朋友圈发布成功！内容图片: $urls")
    }

    // --- 非协程版本 (ExecutorService + Callback) ---
    fun postMomentLegacy(context: Context, imageUris: List<Uri>) {
        Log.d(TAG, "开始非协程处理: ${imageUris.size} 张图片")
        
        val compressedData = mutableListOf<ByteArray>()
        val uploadUrls = mutableListOf<String>()
        val compressCount = AtomicInteger(0)
        
        // 1. 并发压缩
        imageUris.forEach { uri ->
            executor.execute {
                val data = compressImageSync(context, uri)
                synchronized(compressedData) {
                    compressedData.add(data)
                }
                
                if (compressCount.incrementAndGet() == imageUris.size) {
                    // 压缩全部完成，开始上传
                    onCompressionFinished(compressedData)
                }
            }
        }
    }

    private fun onCompressionFinished(compressedData: List<ByteArray>) {
        Log.d(TAG, "非协程：压缩完成，开始并发上传")
        val uploadUrls = mutableListOf<String>()
        val uploadCount = AtomicInteger(0)
        
        compressedData.forEach { data ->
            executor.execute {
                val url = uploadImageSync(data)
                synchronized(uploadUrls) {
                    uploadUrls.add(url)
                }
                
                if (uploadCount.incrementAndGet() == compressedData.size) {
                    // 上传全部完成
                    finalizePost(uploadUrls)
                }
            }
        }
    }

    private fun compressImageSync(context: Context, uri: Uri): ByteArray {
        Log.d(TAG, "非协程正在压缩: $uri")
        val inputStream = context.contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
        Thread.sleep(500) // 模拟耗时
        return outputStream.toByteArray()
    }

    private fun uploadImageSync(bytes: ByteArray): String {
        Log.d(TAG, "非协程正在上传图片")
        Thread.sleep(1000) // 模拟耗时
        return "https://cdn.example.com/legacy_image_${System.currentTimeMillis()}.jpg"
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdown()
    }
}
