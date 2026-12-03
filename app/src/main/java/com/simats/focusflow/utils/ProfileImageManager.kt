package com.simats.focusflow.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.simats.focusflow.data.api.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ProfileImageManager {

    private const val AVATAR_FILE_PREFIX = "user_avatar_"
    private const val AVATAR_FILE_EXTENSION = ".jpg"
    private const val AVATAR_URL_EXTENSION = ".url"

    fun normalizeAvatarUrl(avatarSource: String): String {
        val trimmed = avatarSource.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) {
            return trimmed
        }
        val afterScheme = trimmed.substringAfter("://")
        val hostPort = afterScheme.substringBefore("/")
        val host = hostPort.substringBefore(":").lowercase()
        val isLocalHost = host == "10.0.2.2" ||
            host == "127.0.0.1" ||
            host == "localhost" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            host.startsWith("172.")
        return if (isLocalHost) trimmed else "https://$afterScheme"
    }

    fun getAvatarFile(context: Context, userId: Int): File {
        return File(context.filesDir, "${AVATAR_FILE_PREFIX}${userId}${AVATAR_FILE_EXTENSION}")
    }

    private fun getAvatarUrlFile(context: Context, userId: Int): File {
        return File(context.filesDir, "${AVATAR_FILE_PREFIX}${userId}${AVATAR_URL_EXTENSION}")
    }

    fun isValidImageBytes(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            options.outWidth > 0 && options.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    fun isValidImageFile(file: File): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
            options.outWidth > 0 && options.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    fun recordCachedAvatarUrl(context: Context, userId: Int, remoteUrl: String) {
        try {
            val normalized = normalizeAvatarUrl(remoteUrl)
            if (normalized.startsWith("http://") || normalized.startsWith("https://")) {
                getAvatarUrlFile(context, userId).writeText(normalized)
            }
        } catch (_: Exception) {
        }
    }

    fun isAvatarCachedForUrl(context: Context, userId: Int, remoteUrl: String): Boolean {
        if (remoteUrl.isBlank()) return false
        val localFile = getAvatarFile(context, userId)
        if (!isValidImageFile(localFile)) return false
        val urlFile = getAvatarUrlFile(context, userId)
        if (!urlFile.exists()) return false
        val cachedUrl = try { urlFile.readText().trim() } catch (_: Exception) { "" }
        return cachedUrl == normalizeAvatarUrl(remoteUrl)
    }

    fun getAvatarPathIfExists(context: Context, userId: Int): String? {
        val file = getAvatarFile(context, userId)
        return if (isValidImageFile(file)) file.absolutePath else null
    }

    fun clearLocalAvatar(context: Context, userId: Int) {
        try {
            val file = getAvatarFile(context, userId)
            if (file.exists()) file.delete()
            val urlFile = getAvatarUrlFile(context, userId)
            if (urlFile.exists()) urlFile.delete()
        } catch (_: Exception) {
        }
    }

    

    suspend fun saveAvatarToInternalStorage(
        context: Context,
        uri: Uri,
        userId: Int
    ): String? = withContext(Dispatchers.IO) {
        return@withContext try {
            val targetFile = getAvatarFile(context, userId)

            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                val buffer = inputStream.readBytes()
                BitmapFactory.decodeByteArray(buffer, 0, buffer.size, options)

                var inSampleSize = 1
                val maxDim = 1200
                if (options.outHeight > maxDim || options.outWidth > maxDim) {
                    val halfHeight = options.outHeight / 2
                    val halfWidth = options.outWidth / 2
                    while ((halfHeight / inSampleSize) >= maxDim && (halfWidth / inSampleSize) >= maxDim) {
                        inSampleSize *= 2
                    }
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    this.inSampleSize = inSampleSize
                }

                val bitmap = BitmapFactory.decodeByteArray(buffer, 0, buffer.size, decodeOptions)
                if (bitmap != null) {
                    FileOutputStream(targetFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        out.flush()
                    }
                    try { getAvatarUrlFile(context, userId).delete() } catch (_: Exception) {}
                    targetFile.absolutePath
                } else {
                    targetFile.outputStream().use { out ->
                        out.write(buffer)
                        out.flush()
                    }
                    try { getAvatarUrlFile(context, userId).delete() } catch (_: Exception) {}
                    targetFile.absolutePath
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    

    suspend fun saveBytesToInternalStorage(
        context: Context,
        bytes: ByteArray,
        userId: Int
    ): String? = withContext(Dispatchers.IO) {
        return@withContext try {
            if (!isValidImageBytes(bytes)) return@withContext null
            val targetFile = getAvatarFile(context, userId)
            targetFile.outputStream().use { out ->
                out.write(bytes)
                out.flush()
            }
            targetFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    

    suspend fun getBase64FromInternalAvatar(
        context: Context,
        userId: Int
    ): String? = withContext(Dispatchers.IO) {
        return@withContext try {
            val file = getAvatarFile(context, userId)
            if (!file.exists() || file.length() == 0L) return@withContext null

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, options)

            var inSampleSize = 1
            val maxDim = 600
            if (options.outHeight > maxDim || options.outWidth > maxDim) {
                val halfHeight = options.outHeight / 2
                val halfWidth = options.outWidth / 2
                while ((halfHeight / inSampleSize) >= maxDim && (halfWidth / inSampleSize) >= maxDim) {
                    inSampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return@withContext null

            val outputStream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream)
            val byteArray = outputStream.toByteArray()
            val base64String = Base64.encodeToString(byteArray, Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64String"
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    

    suspend fun cacheRemoteAvatarToInternalStorage(
        context: Context,
        avatarSource: String,
        userId: Int
    ): String? = withContext(Dispatchers.IO) {
        if (avatarSource.isBlank() || avatarSource.startsWith("avatar:")) return@withContext null

        val normalizedSource = normalizeAvatarUrl(avatarSource)

        return@withContext try {
            if (normalizedSource.startsWith("data:image")) {
                val base64Data = normalizedSource.substringAfter("base64,")
                val decodedBytes = Base64.decode(base64Data, Base64.DEFAULT)
                saveBytesToInternalStorage(context, decodedBytes, userId)
            } else if (normalizedSource.startsWith("http://") || normalizedSource.startsWith("https://")) {
                if (isAvatarCachedForUrl(context, userId, normalizedSource)) {
                    return@withContext getAvatarFile(context, userId).absolutePath
                }
                val request = Request.Builder()
                    .url(normalizedSource)
                    .get()
                    .build()
                RetrofitClient.okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes()
                        if (bytes != null && isValidImageBytes(bytes)) {
                            val saved = saveBytesToInternalStorage(context, bytes, userId)
                            if (saved != null) {
                                recordCachedAvatarUrl(context, userId, normalizedSource)
                            }
                            saved
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                }
            } else if (normalizedSource.startsWith("/") && isValidImageFile(File(normalizedSource))) {
                normalizedSource
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun isImageAvatar(avatarStr: String?): Boolean {
        if (avatarStr.isNullOrBlank()) return false
        val trimmed = avatarStr.trim()
        if (trimmed.startsWith("avatar:")) return false

        return trimmed.startsWith("/") ||
                trimmed.startsWith("file:") ||
                trimmed.startsWith("content:") ||
                trimmed.startsWith("http:") ||
                trimmed.startsWith("https:") ||
                trimmed.startsWith("data:image") ||
                File(trimmed).exists()
    }

    fun resolveImageModel(context: Context, avatarStr: String?, userId: Int = 1): Any? {
        if (avatarStr.isNullOrBlank()) {
            val localFile = getAvatarFile(context, userId)
            return if (isValidImageFile(localFile)) localFile else null
        }

        val trimmed = avatarStr.trim()
        if (trimmed.startsWith("avatar:")) return null

        if (trimmed.startsWith("/")) {
            val file = File(trimmed)
            return if (isValidImageFile(file)) file else {
                val fallbackFile = getAvatarFile(context, userId)
                if (isValidImageFile(fallbackFile)) fallbackFile else null
            }
        }

        if (trimmed.startsWith("file://")) {
            val path = trimmed.removePrefix("file://")
            val file = File(path)
            return if (isValidImageFile(file)) file else {
                val fallbackFile = getAvatarFile(context, userId)
                if (isValidImageFile(fallbackFile)) fallbackFile else null
            }
        }

        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            val normalized = normalizeAvatarUrl(trimmed)
            if (isAvatarCachedForUrl(context, userId, normalized)) {
                return getAvatarFile(context, userId)
            }
            return normalized
        }

        return trimmed
    }
}

