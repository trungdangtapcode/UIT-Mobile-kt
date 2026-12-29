package vn.edu.uit.mobile.authui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import vn.edu.uit.mobile.common.AppResult
import vn.edu.uit.mobile.domain.AccountRepository
import vn.edu.uit.mobile.domain.FakePortalRepository
import vn.edu.uit.mobile.model.Account
import vn.edu.uit.mobile.model.PortalSession
import vn.edu.uit.mobile.model.PortalType

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val account = Account("owner", "https://courses.example.org", 1, "Test", PortalType.MOODLE)
    private val repository = object : AccountRepository {
        override val accounts = MutableStateFlow(emptyList<Account>())
        var fail = false
        override suspend fun saveSessions(sessions: List<PortalSession>) {
            check(!fail)
            accounts.value = sessions.map { it.account }
        }
        override suspend fun remove(accountId: String) {
            check(!fail)
            accounts.value = accounts.value.filterNot { it.id == accountId }
        }
    }
    private val portal = object : FakePortalRepository() {
        var refreshes = 0
        override suspend fun refresh(): AppResult.Success<Unit> {
            refreshes++
            return AppResult.Success(Unit)
        }
    }

    @Before fun setup() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun loginAndSameAccountRenewalEachRefreshOnlyOnce() = runTest(dispatcher) {
        val vm = AccountsViewModel(repository, portal)
        runCurrent()
        assertEquals(0, portal.refreshes)
        vm.onIntent(AccountsIntent.Save(listOf(PortalSession(account, "first")), true))
        runCurrent()
        assertEquals(AccountEffect.REQUEST_NOTIFICATIONS, vm.uiEffect.first())
        assertEquals(listOf(account), vm.uiState.value.accounts)
        assertEquals(1, portal.refreshes)
        vm.onIntent(AccountsIntent.Save(listOf(PortalSession(account, "renewed")), false))
        runCurrent()
        assertEquals(2, portal.refreshes)
        vm.onIntent(AccountsIntent.Remove(account.id))
        runCurrent()
        assertTrue(vm.uiState.value.accounts.isEmpty())
        assertEquals(2, portal.refreshes)
    }

    @Test fun anExistingSessionIsRefreshedOnceEvenIfTheDisplayNameChanges() = runTest(dispatcher) {
        repository.accounts.value = listOf(account)
        AccountsViewModel(repository, portal)
        runCurrent()
        repository.accounts.value = listOf(account.copy(displayName = "Updated"))
        runCurrent()
        assertEquals(1, portal.refreshes)
    }

    @Test fun failedSaveAndRemovalProduceDistinctEffectsWithoutRefreshing() = runTest(dispatcher) {
        repository.fail = true
        val vm = AccountsViewModel(repository, portal)
        vm.onIntent(AccountsIntent.Save(listOf(PortalSession(account, "not stored")), true))
        runCurrent()
        assertEquals(AccountEffect.SAVE_FAILED, vm.uiEffect.first())
        vm.onIntent(AccountsIntent.Remove(account.id))
        runCurrent()
        assertEquals(AccountEffect.REMOVE_FAILED, vm.uiEffect.first())
        assertEquals(0, portal.refreshes)
    }
}
