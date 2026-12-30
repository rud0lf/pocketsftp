package com.rud0lf.pocketsftp.data

import android.content.Context
import com.rud0lf.pocketsftp.core.api.CredentialStore
import com.rud0lf.pocketsftp.core.api.ProfileRepository
import com.rud0lf.pocketsftp.core.api.ServerIdentityStore
import com.rud0lf.pocketsftp.core.api.TransferStore

/**
 * Exposes :data repositories behind :core:api interfaces so Room types stay strictly inside :data.
 */
class PocketDataGraph(context: Context) {
    private val database: PocketDatabase = PocketDatabase.create(context)
    private val cipher: ByteCipher = KeystoreByteCipher()
    val credentialStore: CredentialStore = RoomCredentialStore(database.secrets(), cipher)
    val identityStore: ServerIdentityStore = RoomServerIdentityStore(database.identities())
    val profileRepository: ProfileRepository = RoomProfileRepository(
        profileDao = database.profiles(),
        credentialStore = credentialStore,
        identityStore = identityStore,
    )
    val transferStore: TransferStore = RoomTransferStore(database.transfers())
}
