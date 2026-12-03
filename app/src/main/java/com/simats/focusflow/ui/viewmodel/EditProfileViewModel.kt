package com.simats.focusflow.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simats.focusflow.data.repository.ProfileRepository
import com.simats.focusflow.data.session.SessionManager
import com.simats.focusflow.utils.ProfileImageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class EditProfileUiState(
    val userId: Int = 1,
    val name: String = "",
    val email: String = "",
    val bio: String = "",
    val avatar: String = "",
    val nameError: String? = null,
    val emailError: String? = null,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class EditProfileViewModel(
    private val repository: ProfileRepository = ProfileRepository(),
    private var sessionManager: SessionManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private var currentUserId: Int = 1

    fun initSessionManager(manager: SessionManager) {
        this.sessionManager = manager
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            sessionManager?.let { sm ->
                val session = sm.userSessionFlow.first()
                if (session.userId != null && session.userId > 0) {
                    currentUserId = session.userId
                }
            }

            val result = repository.getProfile(currentUserId)
            result.fold(
                onSuccess = { p ->
                    val session = sessionManager?.userSessionFlow?.first()
                    val sessionName = session?.userName
                    val sessionEmail = session?.userEmail
                    val sessionBio = session?.userBio
                    val sessionAvatar = ProfileImageManager.normalizeAvatarUrl(session?.userAvatar ?: "")
                    val remoteAvatar = ProfileImageManager.normalizeAvatarUrl(p.avatar)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            userId = currentUserId,
                            name = if (!sessionName.isNullOrBlank()) sessionName else p.name,
                            email = if (!sessionEmail.isNullOrBlank()) sessionEmail else p.email,
                            bio = if (!sessionBio.isNullOrBlank()) sessionBio else p.bio,
                            avatar = if (sessionAvatar.isNotBlank()) sessionAvatar else if (remoteAvatar.isNotBlank()) remoteAvatar else ""
                        )
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoading = false) }
                }
            )
        }
    }

    fun onNameChange(name: String) {
        _uiState.update {
            it.copy(
                name = name,
                nameError = if (name.trim().length < 2) "Name must be at least 2 characters" else null,
                errorMessage = null
            )
        }
    }

    fun onEmailChange(email: String) {
        val isValid = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
        _uiState.update {
            it.copy(
                email = email,
                emailError = if (!isValid) "Please enter a valid email address" else null,
                errorMessage = null
            )
        }
    }

    fun onBioChange(bio: String) {
        _uiState.update { it.copy(bio = bio) }
    }

    fun onAvatarChange(avatar: String) {
        _uiState.update { it.copy(avatar = avatar) }
        viewModelScope.launch(Dispatchers.IO) {
            sessionManager?.saveAvatarPath(avatar, currentUserId)
        }
    }

    

    fun onGalleryImagePicked(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true) }
            val savedPath = ProfileImageManager.saveAvatarToInternalStorage(context, uri, currentUserId)
            if (!savedPath.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(avatar = savedPath, isLoading = false) }
                }
                sessionManager?.saveAvatarPath(savedPath, currentUserId)
            } else {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Failed to process selected picture.")
                    }
                }
            }
        }
    }

    fun saveProfileWithSelectedImage(context: Context, selectedUri: Uri?, onSuccess: () -> Unit) {
        val name = _uiState.value.name.trim()
        val email = _uiState.value.email.trim()
        val bio = _uiState.value.bio.trim()

        if (name.length < 2) {
            _uiState.update { it.copy(nameError = "Name must be at least 2 characters") }
            return
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            _uiState.update { it.copy(emailError = "Please enter a valid email address") }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            var avatar = _uiState.value.avatar
            if (selectedUri != null) {
                val savedPath = ProfileImageManager.saveAvatarToInternalStorage(context, selectedUri, currentUserId)
                if (!savedPath.isNullOrBlank()) {
                    avatar = savedPath
                    sessionManager?.saveAvatarPath(savedPath, currentUserId)
                    withContext(Dispatchers.Main) {
                        _uiState.update { it.copy(avatar = savedPath) }
                    }
                }
            }

            val avatarPayload = if (avatar.startsWith("/") && File(avatar).exists()) {
                ProfileImageManager.getBase64FromInternalAvatar(context, currentUserId) ?: avatar
            } else {
                avatar
            }

            val result = repository.updateProfile(
                userId = currentUserId,
                name = name,
                email = email,
                bio = bio,
                avatar = avatarPayload,
                sessionManager = sessionManager
            )

            sessionManager?.saveAvatarPath(avatar, currentUserId)

            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = { updated ->
                        val remoteUrl = ProfileImageManager.normalizeAvatarUrl(updated.avatar)
                        if (remoteUrl.startsWith("http") && avatar.startsWith("/") && File(avatar).exists()) {
                            ProfileImageManager.recordCachedAvatarUrl(context, currentUserId, remoteUrl)
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                successMessage = "Profile updated successfully"
                            )
                        }
                        onSuccess()
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = error.message ?: "Failed to update profile. Saved locally."
                            )
                        }
                        onSuccess()
                    }
                )
            }
        }
    }

    fun saveProfile(context: Context? = null, onSuccess: () -> Unit) {
        val name = _uiState.value.name.trim()
        val email = _uiState.value.email.trim()
        val bio = _uiState.value.bio.trim()
        val avatar = _uiState.value.avatar

        if (name.length < 2) {
            _uiState.update { it.copy(nameError = "Name must be at least 2 characters") }
            return
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            _uiState.update { it.copy(emailError = "Please enter a valid email address") }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val avatarPayload = if (context != null && avatar.startsWith("/") && File(avatar).exists()) {
                ProfileImageManager.getBase64FromInternalAvatar(context, currentUserId) ?: avatar
            } else {
                avatar
            }

            val result = repository.updateProfile(
                userId = currentUserId,
                name = name,
                email = email,
                bio = bio,
                avatar = avatarPayload,
                sessionManager = sessionManager
            )

            sessionManager?.saveAvatarPath(avatar, currentUserId)

            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = { updated ->
                        val remoteUrl = ProfileImageManager.normalizeAvatarUrl(updated.avatar)
                        if (context != null && remoteUrl.startsWith("http") && avatar.startsWith("/") && File(avatar).exists()) {
                            ProfileImageManager.recordCachedAvatarUrl(context, currentUserId, remoteUrl)
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isSuccess = true,
                                successMessage = "Profile updated successfully."
                            )
                        }
                        onSuccess()
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = err.localizedMessage ?: "Failed to update profile."
                            )
                        }
                    }
                )
            }
        }
    }

    fun saveProfile(onSuccess: () -> Unit) {
        saveProfile(null, onSuccess)
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }
}

