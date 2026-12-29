package vn.edu.uit.mobile.authui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import vn.edu.uit.mobile.designsystem.BaseMviViewModel
import vn.edu.uit.mobile.domain.AccountRepository
import vn.edu.uit.mobile.domain.PortalRepository
import vn.edu.uit.mobile.model.Account
import vn.edu.uit.mobile.model.PortalSession

data class AccountsState(val accounts: List<Account> = emptyList())

sealed interface AccountsIntent {
    data class Remove(val id: String) : AccountsIntent
    data class Save(val sessions: List<PortalSession>, val requestNotifications: Boolean) : AccountsIntent
}

enum class AccountEffect { REQUEST_NOTIFICATIONS, LOAD_FAILED, SAVE_FAILED, REMOVE_FAILED, REFRESH_FAILED }

class AccountsViewModel(
    private val accounts: AccountRepository,
    private val portal: PortalRepository
) : BaseMviViewModel<AccountsState, AccountsIntent, AccountEffect>(AccountsState()) {
    private var startupPending = true

    init {
        viewModelScope.launch {
            accounts.accounts
                .catch { effects.send(AccountEffect.LOAD_FAILED) }
                .collect { linked ->
                    state.value = AccountsState(linked)
                    // The first emission restores a session. Later saves refresh explicitly,
                    // even when a renewed cookie leaves the list of accounts unchanged.
                    if (startupPending && linked.isNotEmpty()) launch { refresh() }
                    startupPending = false
                }
        }
    }

    override fun onIntent(intent: AccountsIntent) {
        viewModelScope.launch {
            when (intent) {
                is AccountsIntent.Remove -> attempt(AccountEffect.REMOVE_FAILED) { accounts.remove(intent.id) }
                is AccountsIntent.Save -> {
                    startupPending = false
                    val saved = attempt(AccountEffect.SAVE_FAILED) { accounts.saveSessions(intent.sessions) }
                    if (!saved) return@launch
                    if (intent.requestNotifications) effects.send(AccountEffect.REQUEST_NOTIFICATIONS)
                    refresh()
                }
            }
        }
    }

    private suspend fun refresh() {
        // Per-service failures are already visible through PortalRepository.syncState.
        attempt(AccountEffect.REFRESH_FAILED) { portal.refresh() }
    }

    private suspend fun attempt(failure: AccountEffect, operation: suspend () -> Unit): Boolean = try {
        operation()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        effects.send(failure)
        false
    }
}
