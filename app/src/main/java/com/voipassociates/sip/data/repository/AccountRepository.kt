package com.voipassociates.sip.data.repository

import com.voipassociates.sip.data.db.AccountDao
import com.voipassociates.sip.data.model.AccountEntity
import com.voipassociates.sip.data.model.SipAccount
import com.voipassociates.sip.data.prefs.SecurePrefs
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val dao: AccountDao,
    private val securePrefs: SecurePrefs
) {
    val allAccounts: Flow<List<AccountEntity>> = dao.getAll()

    suspend fun count(): Int = dao.count()

    suspend fun getById(id: Long): AccountEntity? = dao.getById(id)

    suspend fun loadPassword(id: Long): String? = securePrefs.loadPassword(id)

    suspend fun getDefault(): AccountEntity? = dao.getDefault()

    suspend fun getEnabledAccounts(): List<SipAccount> =
        dao.getAllEnabled().mapNotNull { entity ->
            val pwd = securePrefs.loadPassword(entity.id) ?: return@mapNotNull null
            entity.toSipAccount(pwd)
        }

    suspend fun save(entity: AccountEntity, password: String): Long {
        val id = dao.insert(entity)
        securePrefs.savePassword(id, password)
        if (entity.isDefault || dao.count() == 1) {
            dao.clearDefault()
            dao.setDefault(id)
        }
        return id
    }

    suspend fun update(entity: AccountEntity, password: String?) {
        if (entity.isDefault) dao.clearDefault()
        dao.update(entity)
        if (password != null) securePrefs.savePassword(entity.id, password)
    }

    suspend fun delete(entity: AccountEntity) {
        dao.delete(entity)
        securePrefs.deletePassword(entity.id)
    }

    suspend fun setDefault(id: Long) {
        dao.clearDefault()
        dao.setDefault(id)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)
}
