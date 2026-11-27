package com.example.data.device

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import com.example.domain.model.ApprovalActionType
import com.example.domain.model.ApprovalRequest
import java.io.ByteArrayOutputStream

data class LoadedMedia(
    val isVideo: Boolean,
    val mimeType: String,
    val bitmap: Bitmap? = null,
    val bytes: ByteArray? = null,
    val sizeBytes: Long = 0L
)

class AndroidDeviceController(private val context: Context) {

    fun executeApprovedAction(request: ApprovalRequest): Result<String> {
        return try {
            val type = enumValues<ApprovalActionType>()
                .firstOrNull { it.name == request.actionType }
                ?: ApprovalActionType.SEND_MESSAGE

            when (type) {
                ApprovalActionType.SEND_MESSAGE -> {
                    val isWhatsApp = request.recipient.contains("whatsapp", ignoreCase = true)
                    val intent = if (isWhatsApp) {
                        Intent(Intent.ACTION_SEND).apply {
                            this.type = "text/plain"
                            setPackage("com.whatsapp")
                            putExtra(Intent.EXTRA_TEXT, request.payloadText)
                        }
                    } else {
                        Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("smsto:${Uri.encode(request.recipient)}")
                            putExtra("sms_body", request.payloadText)
                        }
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    Result.success("Opened messaging app for ${request.recipient} with Boss approval.")
                }

                ApprovalActionType.CREATE_CALENDAR -> {
                    val intent = Intent(Intent.ACTION_INSERT).apply {
                        data = CalendarContract.Events.CONTENT_URI
                        putExtra(CalendarContract.Events.TITLE, request.recipient.ifBlank { "JARVIS Reminder" })
                        putExtra(CalendarContract.Events.DESCRIPTION, request.payloadText)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    Result.success("Opened Calendar event editor for Boss.")
                }

                ApprovalActionType.SET_ALARM -> {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_MESSAGE, request.payloadText)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    Result.success("Opened Clock/Alarm setup for Boss.")
                }

                ApprovalActionType.OPEN_APP -> {
                    val target = request.recipient.lowercase()
                    val intent = when {
                        target.contains("whatsapp") -> context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                        target.contains("setting") -> Intent(Settings.ACTION_SETTINGS)
                        target.contains("calendar") -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
                        else -> context.packageManager.getLaunchIntentForPackage(request.recipient)
                    } ?: return Result.failure(IllegalStateException("App '${request.recipient}' is not installed on this device."))

                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    Result.success("Launched ${request.recipient}.")
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openExternalUrl(url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadMediaFromUri(uri: Uri): Result<LoadedMedia> {
        return try {
            val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
            val isVideo = mimeType.startsWith("video/")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val rawBytes = input.readBytes()
                val maxBytes = 19L * 1024L * 1024L
                if (rawBytes.size > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException("Media exceeds 19MB inline limit (${rawBytes.size / (1024 * 1024)}MB). Please select a shorter/smaller clip.")
                    )
                }
                if (isVideo) {
                    Result.success(
                        LoadedMedia(
                            isVideo = true,
                            mimeType = mimeType,
                            bytes = rawBytes,
                            sizeBytes = rawBytes.size.toLong()
                        )
                    )
                } else {
                    val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                        ?: return Result.failure(IllegalArgumentException("Unable to decode selected image."))
                    val scaled = scaleDownBitmap(decoded, maxDimension = 1440)
                    val outStream = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, outStream)
                    Result.success(
                        LoadedMedia(
                            isVideo = false,
                            mimeType = "image/jpeg",
                            bitmap = scaled,
                            bytes = outStream.toByteArray(),
                            sizeBytes = outStream.size().toLong()
                        )
                    )
                }
            } ?: Result.failure(IllegalStateException("Unable to open selected media URI."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun scaleDownBitmap(source: Bitmap, maxDimension: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDimension && height <= maxDimension) return source
        val ratio = width.toFloat() / height.toFloat()
        val targetW: Int
        val targetH: Int
        if (ratio > 1f) {
            targetW = maxDimension
            targetH = (maxDimension / ratio).toInt().coerceAtLeast(1)
        } else {
            targetH = maxDimension
            targetW = (maxDimension * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}
