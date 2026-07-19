# WechatSample - 朋友圈图片并发处理方案对比

本项目模拟了微信朋友圈发布流程：**选择多张图片（最多9张） -> 并发压缩 -> 并发上传 -> 最终提交**。
项目分别展示了 **Kotlin 协程** 和 **传统线程池 (ExecutorService)** 两种异步编程范式的实现，并对比了它们在逻辑拆分、并发控制及状态管理上的差异。

## 🚀 核心方案对比

| 特性 | 协程版本 (Coroutine) | 非协程版本 (Legacy/ExecutorService) |
| :--- | :--- | :--- |
| **编程模型** | **顺序编程**：异步代码看起来像同步代码一样直观，易于维护。 | **回调编程**：逻辑分散在多个回调或阶段函数中，容易陷入“回调地狱”。 |
| **并发调度** | 使用 `async` + `awaitAll` 实现结构化并发。 | 使用 `ExecutorService` 线程池 + 手动任务同步。 |
| **任务同步** | 协程作用域自动等待所有子任务完成，无需手动计数。 | 使用 `AtomicInteger` 手动计数 + 标志位判断任务结束。 |
| **线程安全** | 挂起函数能自动处理上下文切换，`StateFlow.update` 原子更新。 | 汇总结果时必须使用 `synchronized` 锁确保集合线程安全。 |
| **错误处理** | 标准 `try-catch` 捕获，支持异常向上冒泡。 | 必须在每个任务内部处理异常，手动传递失败状态。 |

## 🏗️ 关键源码对比

### 1. 协程版：结构化并发设计 (`MomentViewModelCoroutine.kt`)
利用协程的“挂起”特性，将并发逻辑封装在独立的 `suspend` 函数中，主流程保持线性的逻辑。

```kotlin
/**
 * 协程主逻辑：清晰的线性流程
 */
fun postMoment(imageUris: List<Uri>) {
    viewModelScope.launch {
        // 1. 并发压缩阶段 (0.0 -> 0.4)
        val successBytes = compressImagesConcurrently(imageUris)
        
        // 2. 并发上传阶段 (0.4 -> 0.8)
        val finalUrls = uploadImagesConcurrently(successBytes)
        
        // 3. 最终发布 (0.8 -> 1.0)
        repository.finalizePost(finalUrls)
    }
}

/**
 * 内部并发实现：利用 async + awaitAll
 */
private suspend fun compressImagesConcurrently(uris: List<Uri>) = coroutineScope {
    uris.map { uri ->
        async(Dispatchers.Default) {
            repository.compressImage(uri).getOrNull()
        }
    }.awaitAll().filterNotNull()
}
```

### 2. 非协程版：线程池 + 原子计数器 (`MomentViewModelLegacy.kt`)
传统的异步模型，需要手动维护任务进度和汇总结果。

```kotlin
/**
 * 传统主逻辑：依赖状态计数驱动
 */
fun postMoment(imageUris: List<Uri>) {
    val compressedList = mutableListOf<ByteArray>()
    val count = AtomicInteger(0)
    
    imageUris.forEach { uri ->
        executor.execute {
            val data = repository.compressImageSync(uri)
            if (data != null) {
                // 必须手动加锁确保汇总安全
                synchronized(compressedList) { compressedList.add(data) }
            }
            // 手动判断任务是否全部完成
            if (count.incrementAndGet() == imageUris.size) {
                onCompressionFinished(compressedList)
            }
        }
    }
}

private fun onCompressionFinished(data: List<ByteArray>) {
    // 进入下一个阶段... (上传逻辑与此类似)
}
```

## 🛠️ 项目技术栈
- **UI 框架**: Jetpack Compose (Material 3)
- **并发机制**: Kotlin Coroutines / Java ExecutorService
- **状态管理**: StateFlow (驱动 UI 实时进度条)
- **架构**: MVVM + Repository 模式

## 📝 总结
- **推荐使用协程**：它消除了复杂的状态同步和回调逻辑，通过 `suspend` 机制让异步代码变得像同步代码一样简单。
- **并发性能**：协程版本能更精细地控制线程调度（`Default` 用于计算，`IO` 用于网络），且资源消耗更低。
- **底层原理**：非协程版本有助于理解并发编程的核心：**锁、原子操作、任务分发与同步**。
