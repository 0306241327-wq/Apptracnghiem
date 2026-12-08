package com.example.english12quiz.data.repository

interface AuthRepository {
    fun login (email: String, password: String, callback: (Result<Unit>) -> Unit)
    fun register (fullName: String, email: String, password: String, callback: (Result<Unit>) -> Unit)
    fun currentDisplayName (): String?
    fun signOut ()
}
