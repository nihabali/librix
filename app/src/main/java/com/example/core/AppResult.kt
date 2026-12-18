package com.example.core

sealed class AppResult<out T> {
  data object Loading : AppResult<Nothing>()
  data class Success<T>(val data: T) : AppResult<T>()
  data class Error(
    val message: String,
    val throwable: Throwable? = null,
    val isRetryable: Boolean = true
  ) : AppResult<Nothing>()
}
