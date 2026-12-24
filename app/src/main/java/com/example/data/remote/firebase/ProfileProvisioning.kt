package com.example.data.remote.firebase

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException

enum class ProfileProvisionStage {
    PRIVATE_PROFILE,
    PUBLIC_PROFILE,
    USERNAME_RESERVATION,
}

enum class ProfileProvisionAction {
    COMPLETE,
    CREATE_PRIVATE_PROFILE,
    CREATE_PUBLIC_PROFILE,
    REPAIR_USERNAME,
    STOP_USERNAME_CONFLICT,
}

data class ProfileProvisionSnapshot(
    val privateProfileExists: Boolean,
    val publicProfileExists: Boolean,
    val username: String,
    val usernameOwnerUid: String?,
)

object ProfileProvisionPlanResolver {
    fun plan(uid: String, snapshot: ProfileProvisionSnapshot): List<ProfileProvisionAction> {
        val actions = mutableListOf<ProfileProvisionAction>()

        if (!snapshot.privateProfileExists) {
            actions += ProfileProvisionAction.CREATE_PRIVATE_PROFILE
        }
        if (!snapshot.publicProfileExists) {
            actions += ProfileProvisionAction.CREATE_PUBLIC_PROFILE
        } else if (snapshot.usernameOwnerUid != null && snapshot.usernameOwnerUid != uid) {
            actions += ProfileProvisionAction.STOP_USERNAME_CONFLICT
        } else if (snapshot.username.isBlank()) {
            actions += ProfileProvisionAction.REPAIR_USERNAME
        } else {
            actions += ProfileProvisionAction.COMPLETE
        }

        return actions
    }
}

object ProfileProvisionLogger {
    private const val TAG = "ProfileProvision"
    private val recoverableFirestoreCodes = setOf(
        "UNAVAILABLE",
        "DEADLINE_EXCEEDED",
        "ABORTED",
        "RESOURCE_EXHAUSTED",
        "CANCELLED",
    )

    fun isRecoverable(error: Throwable): Boolean {
        val code = (error as? FirebaseFirestoreException)?.code?.name
            ?: generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
                ?.code
                ?.name

        if (code != null) return code in recoverableFirestoreCodes

        return error is java.net.UnknownHostException ||
            error is java.net.SocketTimeoutException ||
            error is java.io.IOException
    }

    fun success(uid: String, stage: ProfileProvisionStage, operation: String, attempt: Int) {
        Log.i(
            TAG,
            "uid=$uid stage=${stage.name} operation=$operation attempt=$attempt result=success recoverable=true",
        )
    }

    fun failure(
        uid: String,
        stage: ProfileProvisionStage,
        operation: String,
        attempt: Int,
        error: Throwable,
    ) {
        val firestoreCode = (error as? FirebaseFirestoreException)?.code?.name
            ?: generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
                ?.code
                ?.name
        val message = error.localizedMessage
            ?.replace('\n', ' ')
            ?.take(160)
            .orEmpty()
        Log.e(
            TAG,
            "uid=$uid stage=${stage.name} operation=$operation attempt=$attempt " +
                "result=failure recoverable=${isRecoverable(error)} firestoreCode=${firestoreCode ?: "NONE"} " +
                "message=$message",
        )
    }
}
