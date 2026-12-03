package com.yugentech.quill.user.repository

import com.yugentech.quill.database.model.UserData
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    companion object {
        const val LOCAL_USER_ID = "local_user"
    }

    suspend fun getOrCreateLocalUser(): UserData
    suspend fun getLocalUserId(): String
    suspend fun getUser(userId: String): UserData?
    fun getUserFlow(userId: String): Flow<UserData?>
    fun getLocalUserFlow(): Flow<UserData?>
    suspend fun upsertUser(userData: UserData)
}