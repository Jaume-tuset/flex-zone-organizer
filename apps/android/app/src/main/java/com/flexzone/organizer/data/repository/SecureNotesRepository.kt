package com.flexzone.organizer.data.repository

import com.flexzone.organizer.data.local.SecureNoteDao
import com.flexzone.organizer.data.local.SecureNoteEntity
import com.flexzone.organizer.data.security.SecretCipher
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Only titles are listed; a body is decrypted solely when the user taps "Mostrar". */
@Singleton
class SecureNotesRepository @Inject constructor(
    private val dao: SecureNoteDao,
    private val cipher: SecretCipher,
    private val clock: Clock,
) {
    fun observeTitles(): Flow<List<Pair<String, String>>> = dao.observeAll().map { l -> l.map { it.id to it.title } }

    suspend fun save(id: String?, title: String, body: String) =
        dao.upsert(SecureNoteEntity(id ?: UUID.randomUUID().toString(), title.trim(), cipher.encrypt(body), clock.millis()))

    suspend fun reveal(id: String): String? = dao.find(id)?.let { runCatching { cipher.decrypt(it.bodyEnc) }.getOrNull() }

    suspend fun delete(id: String) = dao.delete(id)
}
