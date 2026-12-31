package com.mika.gamespace.focus

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.profile.ProfileStateManager

/**
 * Silences unknown incoming cellular callers while gaming without EVER rejecting the call.
 * Requires RoleManager.ROLE_CALL_SCREENING. Uses optional READ_CONTACTS to spare saved contacts.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class MikaCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val defaultAllow = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSilenceCall(false)
            .build()

        // Only screen incoming calls
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondToCall(callDetails, defaultAllow)
            return
        }

        val repo = GameSpaceRepository.get(this)
        val prefs = repo.state.value
        val active = ProfileStateManager.isCallSilencerRuntimeActive(this) ||
            (repo.activeGamePackage.value != null && (prefs.callSilencerEnabled || prefs.championshipModeActive))

        val phoneNumber = callDetails.handle?.schemeSpecificPart
        val hasContacts = PermissionHelper.hasReadContacts(this)
        val contactName = if (!phoneNumber.isNullOrBlank() && hasContacts) {
            lookupContactName(this, phoneNumber)
        } else null

        if (prefs.callPromptEnabled) {
            val display = contactName?.takeIf { it.isNotBlank() } ?: phoneNumber ?: "Unknown caller"
            MikaCallPromptOverlay.incomingCallFlow.value = IncomingCallInfo(displayName = display, number = phoneNumber)
            com.mika.gamespace.ultron.MikaRuntime.getBrain(this).apex.onRinging(
                contactName?.takeIf { it.isNotBlank() },
                android.os.SystemClock.elapsedRealtime()
            )
            com.mika.gamespace.ultron.MikaRuntime.setCallRingingUi(true)
        }

        if (!active) {
            respondToCall(callDetails, defaultAllow)
            return
        }

        val shouldSilence = when {
            phoneNumber.isNullOrBlank() -> true // Hidden / private caller ID
            hasContacts -> contactName == null
            prefs.silenceAllIfNoContacts -> true
            else -> false // Safe fallback when READ_CONTACTS is denied
        }

        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .setSilenceCall(shouldSilence)
            .build()

        respondToCall(callDetails, response)
    }

    private fun lookupContactName(context: Context, number: String): String? {
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun isNumberInContacts(context: Context, number: String): Boolean {
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null,
                null,
                null
            )?.use { cursor -> cursor.moveToFirst() } ?: false
        }.getOrDefault(false)
    }
}
