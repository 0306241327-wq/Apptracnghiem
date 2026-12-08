package com.example.english12quiz.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class ProfileRepository {

    private val auth = FirebaseAuth.getInstance ()
    private val db = FirebaseFirestore.getInstance ()

    private fun userDocument () =
        auth.currentUser?.uid?.let { db.collection ("users").document (it) }

    fun getProfile (
        onSuccess: (Map<String, Any>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        val document = userDocument ()

        if (document == null) {
            onError (Exception ("User is not logged in"))
            return
        }

        document.get ()
            .addOnSuccessListener { snapshot ->
                onSuccess (snapshot.data ?: emptyMap ())
            }
            .addOnFailureListener (onError)
    }

    fun updateProfile (
        data: Map <String, Any>,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val document = userDocument ()

        if (document == null) {
            onError(Exception ("User is not logged in"))
            return
        }

        document.set (data, SetOptions.merge ())
            .addOnSuccessListener { onSuccess () }
            .addOnFailureListener (onError)
    }

    fun updateName (
        name: String,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        updateProfile (
            mapOf ("displayName" to name),
            onSuccess,
            onError
        )
    }

    fun updatePhotoUrl (
        photoUrl: String,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        updateProfile (
            mapOf ("photoUrl" to photoUrl),
            onSuccess,
            onError
        )
    }

    fun deleteProfile (
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val document = userDocument ()

        if (document == null) {
            onError (Exception ("User is not logged in"))
            return
        }

        document.delete ()
            .addOnSuccessListener { onSuccess () }
            .addOnFailureListener (onError)
    }
}