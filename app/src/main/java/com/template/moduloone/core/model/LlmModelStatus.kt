package com.template.moduloone.core.model

sealed interface LlmModelStatus {
    data object NotDownloaded : LlmModelStatus
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : LlmModelStatus
    data object Ready : LlmModelStatus
}
