package com.sample.wechatsample

data class PostState(
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val message: String = "",
    val progress: Float = 0f
)
