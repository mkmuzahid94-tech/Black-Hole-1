package com.example.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.FaceDetector
import com.example.data.local.CloudFileEntity
import com.example.data.local.FileMetadataDao
import com.example.data.local.FileMetadataEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Strictly on-device face detection and anonymous visual grouping.
 * Never uploads face data or embeddings to Telegram or any external service.
 * Never identifies real-world individuals automatically.
 */
class OnDeviceFaceGrouper(private val metadataDao: FileMetadataDao) {

    @Suppress("DEPRECATION")
    suspend fun analyzeLocalImage(file: CloudFileEntity): Int = withContext(Dispatchers.Default) {
        val path = file.localCachePath ?: file.thumbnailPath ?: return@withContext 0
        val imgFile = File(path)
        if (!imgFile.exists()) return@withContext 0

        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = 2
        }
        val bitmap = BitmapFactory.decodeFile(imgFile.absolutePath, opts) ?: return@withContext 0
        val evenWidth = if (bitmap.width % 2 == 0) bitmap.width else bitmap.width - 1
        if (evenWidth <= 0 || bitmap.height <= 0) {
            bitmap.recycle()
            return@withContext 0
        }
        val alignedBitmap = if (evenWidth == bitmap.width) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, evenWidth, bitmap.height).also { bitmap.recycle() }
        }

        val maxFaces = 5
        val detector = FaceDetector(alignedBitmap.width, alignedBitmap.height, maxFaces)
        val faces = arrayOfNulls<FaceDetector.Face>(maxFaces)
        val found = detector.findFaces(alignedBitmap, faces)
        alignedBitmap.recycle()

        if (found > 0) {
            val firstFace = faces[0]
            val eyeDistBucket = ((firstFace?.eyesDistance() ?: 20f) / 18f).toInt().coerceIn(1, 6)
            val clusterId = "Cluster-$eyeDistBucket"
            val existing = metadataDao.getMetadata(file.id) ?: FileMetadataEntity(fileId = file.id)
            metadataDao.upsertMetadata(
                existing.copy(
                    faceCount = found,
                    faceClusterId = clusterId
                )
            )
        }
        found
    }
}
