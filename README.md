# WechatSample - 朋友圈图片并发处理方案对比

本项目模拟了微信朋友圈发布流程：**选择多张图片（最多9张） -> 并发压缩 -> 并发上传 -> 最终提交**。
项目分别展示了 **Kotlin 协程** 和 **传统线程池 (ExecutorService)** 两种异步编程范式的实现，并对比了它们在逻辑拆分、并发控制及状态管理上的差异。

## 🚀 核心方案对比

| 特性 | 协程版本 (Coroutine) | 非协程版本 (Legacy/ExecutorService) |
| :--- | :--- | :--- |
| **编程模型** | **顺序编程**：异步代码看起来像同步代码一样直观，易于维护。 | **回调编程**：逻辑分散在多个回调或阶段函数中，容易陷入“回调地狱”。 |
| **并发调度** | 使用 `async` + `awaitAll` 实现结构化并发。 | 使用 `ExecutorService` 线程池 + 手动任务同步。 |
| **任务同步** | 协程作用域自动等待所有子任务完成，无需手动计数。 | 使用 `AtomicInteger` 手动计数 + 标志位判断任务结束。 |
| **线程安全** | 挂起函数能自动处理上下文切换，无需手动加锁。 | 汇总结果时必须使用 `synchronized` 锁确保集合线程安全。 |
| **错误处理** | 标准 `try-catch` 捕获，支持异常向上冒泡。 | 必须在每个任务内部处理异常，手动传递失败状态。 |

## 📉 简易流程流向图

### 1. 协程版本 (Modern Coroutines)
**特点：线性流向，结构化并发。**
逻辑像“串行”一样写，但通过 `async` 实现真正的并发执行。

```text
[UI 线程] postMoment(uris)
   │
   ├─> launch (开启协程)
   │     │
   │     ├─> compressImages (并发压缩) ──────┐
   │     │    ├─ async (图片1) -> 挂起等待     │
   │     │    ├─ async (图片2) -> 挂起等待     ├─> Dispatchers.Default (并发计算)
   │     │    └─ awaitAll() <─── 全部完成汇总 ──┘
   │     │
   │     ├─> uploadImages (并发上传) ───────┐
   │     │    ├─ async (图片1) -> 挂起等待     │
   │     │    ├─ async (图片2) -> 挂起等待     ├─> Dispatchers.IO (并发网络)
   │     │    └─ awaitAll() <─── 全部完成汇总 ──┘
   │     │
   │     └─> finalizePost (最终发布) ───────> Dispatchers.IO (单次提交)
   │
[UI 线程] 更新发布成功状态 (StateFlow 自动切回)
```

### 2. 传统版本 (Legacy Thread Pool)
**特点：离散流向，状态驱动（计数器）。**
通过“阶段回调”和“手动检查计数”来连接各个阶段，逻辑是破碎的。

```text
[UI 线程] postMoment(uris)
   │
   ├─> Executor.execute (分发 9 个压缩任务)
   │     │
   │     ├─ [线程 A] 压缩图片1 -> synchronized { 存入 List } -> count++ -> count==9? (No)
   │     ├─ [线程 B] 压缩图片2 -> synchronized { 存入 List } -> count++ -> count==9? (No)
   │     └─ [线程 N] 压缩图片9 -> synchronized { 存入 List } -> count++ -> count==9? (Yes! 触发)
   │                                                                      │
   │     ┌────────────────────────────────── onCompressionFinished() <────┘
   │     │
   │     ├─> Executor.execute (分发 N 个上传任务)
   │     │    ├─ [线程 X] 上传图片1 -> synchronized { 存入 URL } -> count++ -> count==all? (No)
   │     │    └─ [线程 Z] 上传图片N -> synchronized { 存入 URL } -> count++ -> count==all? (Yes! 触发)
   │     │                                                                      │
   │     └─> ┌────────────────────────────── onUploadFinished() <───────────────┘
   │         │
   │         └─> Executor.execute { repository.finalizePostSync() }
   │
[UI 线程] 更新成功 UI 状态
```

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
                // 必须手动加锁确保汇总集合的线程安全
                synchronized(compressedList) { compressedList.add(data) }
            }
            // 手动判断任务是否全部完成
            if (count.incrementAndGet() == imageUris.size) {
                onCompressionFinished(compressedList)
            }
        }
    }
}
```

## 📝 总结
- **推荐使用协程**：它消除了复杂的状态同步和回调逻辑，通过 `suspend` 机制让异步代码变得像同步代码一样简单，且具备**结构化并发**的安全性。
- **并发性能**：协程能更精细地控制线程调度（`Default` 用于计算，`IO` 用于网络），资源开销远低于传统线程。
- **底层原理**：非协程版本有助于理解并发编程的核心：**锁 (synchronized)、原子操作 (Atomic)、任务分发与状态汇总**。
