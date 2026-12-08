package com.example.english12quiz.utils

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.example.english12quiz.data.repository.ProfileRepository

object ProfileImageManager {

    private val auth = FirebaseAuth.getInstance ()
    private val storage = FirebaseStorage.getInstance ()
    private val repository = ProfileRepository ()

    fun uploadProfileImage (
        imageUri: Uri,
        onSuccess: (String) -> Unit,
        onError: (Exception) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError (Exception ("User is not logged in"))
            return
        }

        val imageRef = storage.reference
            .child ("profile_images/$uid/profile.jpg")

        imageRef.putFile (imageUri)
            .continueWithTask { task ->
                if (!task.isSuccessful) {
                    throw task.exception
                        ?: Exception ("Image upload failed")
                }

                imageRef.downloadUrl
            }
            .addOnSuccessListener { downloadUri ->
                val url = downloadUri.toString ()

                repository.updatePhotoUrl (
                    photoUrl = url,
                    onSuccess = { onSuccess (url) },
                    onError = onError
                )
            }
            .addOnFailureListener (onError)
    }

    fun deleteProfileImage (
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError (Exception ("User is not logged in"))
            return
        }

        storage.reference
            .child ("profile_images/$uid/profile.jpg")
            .delete ()
            .addOnSuccessListener {
                repository.updatePhotoUrl (
                    photoUrl = "",
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
            .addOnFailureListener (onError)
    }
}