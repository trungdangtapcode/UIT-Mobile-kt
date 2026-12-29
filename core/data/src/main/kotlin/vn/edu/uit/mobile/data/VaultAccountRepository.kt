package vn.edu.uit.mobile.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.edu.uit.mobile.common.SessionExpiredException
import vn.edu.uit.mobile.common.SessionStore
import vn.edu.uit.mobile.domain.AccountRepository
import vn.edu.uit.mobile.domain.SnapshotStore
import vn.edu.uit.mobile.model.Account
import vn.edu.uit.mobile.model.PortalSession
import vn.edu.uit.mobile.model.PortalSnapshot

class VaultAccountRepository(
    private val vault: SessionStore,
    private val store: SnapshotStore,
    private val materials: File? = null,
    private val onRemove: (String) -> Unit = {}
) : AccountRepository {
    private val updates = Mutex()
    override val accounts: Flow<List<Account>> = vault.sessions.map { sessions -> sessions.map { it.account } }
    override suspend fun saveSessions(sessions: List<PortalSession>) = updates.withLock {
        vault.save(sessions)
    }
    override suspend fun remove(accountId: String) = updates.withLock {
        vault.remove(accountId)
        // Once the session is removed, cancellation must not skip its local-data cleanup.
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                onRemove(accountId)
            } finally {
                try {
                    store.delete(accountId)
                } finally {
                    materials?.let { root -> check(File(root, accountFolder(accountId)).deleteRecursively()) }
                }
            }
        }
    }
}

/** Removal waits for an in-progress write. A writer queued behind deletion must recheck the account. */
internal class AccountSnapshotStore(private val vault: SessionStore, private val delegate: SnapshotStore) : SnapshotStore by delegate {
    private val writes = Mutex()
    override suspend fun write(accountId: String, snapshot: PortalSnapshot) = writes.withLock {
        if (vault.sessions.first().none { it.account.id == accountId }) throw SessionExpiredException()
        delegate.write(accountId, snapshot)
    }
    override suspend fun delete(accountId: String) = writes.withLock { delegate.delete(accountId) }
}

/** Try all account-scoped stores even if one failed. Preserve the first error for the caller. */
internal fun clearAccountData(accountId: String, stores: List<StudyStorage>) {
    var failure: Exception? = null
    for (store in stores) {
        try {
            store.removeAccount(accountId)
        } catch (error: Exception) {
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
    }
    failure?.let { throw it }
}
