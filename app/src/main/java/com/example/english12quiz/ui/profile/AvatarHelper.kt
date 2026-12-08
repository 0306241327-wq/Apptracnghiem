package com.example.english12quiz.ui.profile

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Base64
import android.widget.ImageView
import android.widget.TextView
import com.example.english12quiz.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.io.ByteArrayOutputStream

object AvatarHelper {

    private const val PREFS_NAME = "user_avatar_prefs"

    fun uriToBase64(context: Context, uri: Uri): String? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            var sampleSize = 1
            val maxDim = maxOf(boundsOptions.outWidth, boundsOptions.outHeight)
            while (maxDim / sampleSize > 400) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val size = minOf(rawBitmap.width, rawBitmap.height)
            val x = (rawBitmap.width - size) / 2
            val y = (rawBitmap.height - size) / 2
            val square = Bitmap.createBitmap(rawBitmap, x, y, size, size)
            val scaled = Bitmap.createScaledBitmap(square, 200, 200, true)

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun base64ToCircularDrawable(resources: Resources, base64: String): BitmapDrawable? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val size = minOf(bitmap.width, bitmap.height)
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, size, size)

            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(bitmap, rect, rect, paint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.parseColor("#DCE6FF")
                strokeWidth = 4f
            }
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 2f, borderPaint)

            BitmapDrawable(resources, output)
        } catch (_: Exception) {
            null
        }
    }

    fun saveAvatar(
        context: Context,
        uid: String,
        base64: String,
        onComplete: (Boolean) -> Unit
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("avatar_$uid", base64)
            .apply()

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .set(mapOf("avatarBase64" to base64), SetOptions.merge())
            .addOnSuccessListener { onComplete(true) }
            .addOnFailureListener { onComplete(true) }
    }

    fun clearAvatar(
        context: Context,
        uid: String,
        onComplete: () -> Unit
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("avatar_$uid")
            .apply()

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .set(mapOf("avatarBase64" to ""), SetOptions.merge())
            .addOnCompleteListener { onComplete() }
    }

    fun loadAvatar(
        context: Context,
        uid: String,
        onLoaded: (String?) -> Unit
    ) {
        val cached = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("avatar_$uid", null)
        if (!cached.isNullOrBlank()) {
            onLoaded(cached)
        }

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { doc ->
                val remote = doc.getString("avatarBase64").orEmpty()
                if (remote.isNotBlank()) {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString("avatar_$uid", remote)
                        .apply()
                    onLoaded(remote)
                } else if (cached.isNullOrBlank()) {
                    onLoaded(null)
                }
            }
    }

    fun applyToTextAvatar(avatarView: TextView, fallbackInitials: String, base64: String?) {
        val drawable = if (!base64.isNullOrBlank()) {
            base64ToCircularDrawable(avatarView.resources, base64)
        } else null

        if (drawable != null) {
            avatarView.background = drawable
            avatarView.text = ""
        } else {
            avatarView.setBackgroundResource(R.drawable.bg_avatar_circle)
            avatarView.text = fallbackInitials
        }
    }

    fun applyToImageAvatar(imageView: ImageView, fallbackResId: Int, base64: String?) {
        val drawable = if (!base64.isNullOrBlank()) {
            base64ToCircularDrawable(imageView.resources, base64)
        } else null

        if (drawable != null) {
            imageView.setImageDrawable(drawable)
        } else {
            imageView.setImageResource(fallbackResId)
        }
    }
}