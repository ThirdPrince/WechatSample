package com.sample.wechatsample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Repository 层：负责具体的数据处理和异常捕获
 */
class MomentRepository(private val context: Context) {

    private val TAG = "MomentRepository"

    /**
     * 压缩图片：模拟真实阻塞
     */
    suspend fun compressImage(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "开始压缩图片: $uri")
            val inputStream = context.contentResolver.openInputStream(uri) 
                ?: throw IOException("无法打开输入流")
            
            val bitmap = BitmapFactory.decodeStream(inputStream)
            val outputStream = ByteArrayOutputStream()
            
            // 模拟真实阻塞
            Thread.sleep(800) 
            
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
            val result = outputStream.toByteArray()
            
            Log.d(TAG, "完成压缩: $uri")
            Result.success(result)
        } catch (e: Exception) {
            Log.e(TAG, "压缩失败: $uri", e)
            Result.failure(e)
        }
    }

    /**
     * 上传图片：模拟真实网络阻塞
     */
    suspend fun uploadImage(bytes: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "开始上传图片，长度: ${bytes.size}")
            
            // 模拟网络 I/O 阻塞
            Thread.sleep(1200) 

            val url = "https://cdn.example.com/moment_${System.currentTimeMillis()}.jpg"
            Log.d(TAG, "上传成功: $url")
            Result.success(url)
        } catch (e: Exception) {
            Log.e(TAG, "上传失败", e)
            Result.failure(e)
        }
    }

    /**
     * 最终发布：提交所有的图片 URL
     */
    suspend fun finalizePost(urls: List<String>): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "提交朋友圈数据: $urls")
            // 模拟最后一步的阻塞
            Thread.sleep(1000) 
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 同步压缩（供非协程版本使用）
     */
    fun compressImageSync(uri: Uri): ByteArray? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            val outputStream = ByteArrayOutputStream()
            Thread.sleep(800) // 模拟阻塞
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
            outputStream.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 同步上传（供非协程版本使用）
     */
    fun uploadImageSync(bytes: ByteArray): String? {
        return try {
            Thread.sleep(1200) // 模拟网络阻塞
            "https://cdn.example.com/legacy_${System.currentTimeMillis()}.jpg"
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 同步最终发布（供非协程版本使用）
     */
    fun finalizePostSync(urls: List<String>): Boolean {
        return try {
            Thread.sleep(1000)
            true
        } catch (e: Exception) {
            false
        }
    }
}
