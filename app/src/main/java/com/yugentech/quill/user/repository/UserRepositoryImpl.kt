package com.yugentech.quill.user.repository

import com.yugentech.quill.database.dao.UserDao
import com.yugentech.quill.database.entity.UserEntity
import com.yugentech.quill.database.model.UserData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import timber.log.Timber

class UserRepositoryImpl(
    private val userDao: UserDao
) : UserRepository {

    override suspend fun getOrCreateLocalUser(): UserData {
        userDao.getAnyUser()?.let { return it.toUserData() }
        val defaultUser = UserData(
            userId = UserRepository.LOCAL_USER_ID,
            name = null,
            email = null,
            avatarId = (1..27).random()
        )
        userDao.saveUser(UserEntity.fromUserData(defaultUser))
        return defaultUser
    }

    override suspend fun getLocalUserId(): String {
        return getOrCreateLocalUser().userId
    }

    override fun getUserFlow(userId: String): Flow<UserData?> {
        return userDao.getUserFlow(userId)
            .map { entity -> entity?.toUserData() }
    }

    override fun getLocalUserFlow(): Flow<UserData?> {
        return userDao.getAnyUserFlow()
            .map { entity -> entity?.toUserData() }
    }

    override suspend fun upsertUser(userData: UserData) {
        try {
            val entity = UserEntity.fromUserData(userData)
            userDao.saveUser(entity)
        } catch (e: Exception) {
            Timber.e(e, "Failed to upsert user locally")
            throw e
        }
    }

    override suspend fun getUser(userId: String): UserData? {
        return userDao.getUser(userId)?.toUserData()
    }
}