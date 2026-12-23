package app.ressoa.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Criar o banco carrega a biblioteca nativa do SQLite, então até o primeiro acesso acontece fora da thread principal. */
internal class Db(context: Context) {
    private val lazy = lazy {
        Room.databaseBuilder<RessoaDatabase>(context, RessoaDatabase.NAME)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }

    suspend fun <T> io(block: suspend RessoaDatabase.() -> T): T = withContext(Dispatchers.IO) { lazy.value.block() }

    fun <T> observe(block: RessoaDatabase.() -> Flow<T>): Flow<T> =
        flow { emitAll(lazy.value.block()) }.distinctUntilChanged().flowOn(Dispatchers.IO)

    fun close() {
        if (lazy.isInitialized()) lazy.value.close()
    }
}
