package com.example.data.repository

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class AccountDeletionWorkflow(
    private val verifyIdentity: suspend (String) -> Unit,
    private val reauthenticate: suspend (String) -> Unit,
    private val markDeletionPending: suspend (String) -> Unit,
    private val deleteCloudData: suspend (String) -> Unit,
    private val wipeLocalData: suspend (String) -> Unit,
    private val clearCredentialState: suspend () -> Unit,
    private val deleteAuthAccount: suspend (String) -> Unit,
    private val clearDeletionPending: suspend (String) -> Unit,
) {
    suspend fun execute(uid: String) {
        require(uid.isNotBlank()) { "No se puede eliminar una cuenta sin un UID válido." }
        verifyIdentity(uid)
        reauthenticate(uid)
        verifyIdentity(uid)
        markDeletionPending(uid)
        deleteCloudData(uid)
        verifyIdentity(uid)
        wipeLocalData(uid)
        clearCredentialState()
        withContext(NonCancellable) {
            verifyIdentity(uid)
            deleteAuthAccount(uid)
            clearDeletionPending(uid)
        }
    }
}
