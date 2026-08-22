package com.template.moduloone.core.data.repository

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.data.worker.LlmModelDownloadWorker
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.model.LlmModelStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class MediaPipeLlmRepositoryTest {

    @Test
    fun `lista vacia mapea a NotDownloaded`() {
        val result = emptyList<WorkInfo>().toLlmModelStatusResult()

        assertEquals(Result.Success(LlmModelStatus.NotDownloaded), result)
    }

    @Test
    fun `RUNNING con progreso mapea a Downloading`() {
        val progress = workDataOf(
            LlmModelDownloadWorker.KEY_BYTES_DOWNLOADED to 1000L,
            LlmModelDownloadWorker.KEY_TOTAL_BYTES to 5000L,
        )
        val workInfo = WorkInfo(UUID.randomUUID(), WorkInfo.State.RUNNING, emptySet(), Data.EMPTY, progress, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertEquals(Result.Success(LlmModelStatus.Downloading(1000L, 5000L)), result)
    }

    @Test
    fun `SUCCEEDED mapea a Ready`() {
        val workInfo =
            WorkInfo(UUID.randomUUID(), WorkInfo.State.SUCCEEDED, emptySet(), Data.EMPTY, Data.EMPTY, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertEquals(Result.Success(LlmModelStatus.Ready), result)
    }

    @Test
    fun `FAILED por espacio insuficiente mapea a InsufficientStorageException`() {
        val output = workDataOf(
            LlmModelDownloadWorker.KEY_ERROR_REASON to LlmModelDownloadWorker.ERROR_INSUFFICIENT_STORAGE,
        )
        val workInfo = WorkInfo(UUID.randomUUID(), WorkInfo.State.FAILED, emptySet(), output, Data.EMPTY, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).exception is InsufficientStorageException)
    }

    @Test
    fun `FAILED generico mapea a un error que no es de espacio`() {
        val workInfo =
            WorkInfo(UUID.randomUUID(), WorkInfo.State.FAILED, emptySet(), Data.EMPTY, Data.EMPTY, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).exception !is InsufficientStorageException)
    }
}
