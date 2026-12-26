package com.giuliano.treinotracker.mobile.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Banco em memória e dispatcher principal de teste. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
abstract class ViewModelTestBase {

    protected lateinit var database: TreinoDatabase
    protected lateinit var repository: WorkoutRepository
    protected var now = 1_000L

    private val store = ViewModelStore()
    private var viewModelCount = 0

    @Before
    fun setUpDatabase() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TreinoDatabase::class.java,
        ).build()
        repository = WorkoutRepository(database, clock = { now })
    }

    @After
    fun tearDownDatabase() {
        store.clear()
        database.close()
        Dispatchers.resetMain()
    }

    /** Registra o ViewModel para ser encerrado ao fim do teste. */
    protected inline fun <reified T : ViewModel> tracked(noinline create: () -> T): T =
        track(T::class.java, viewModelFactory { initializer { create() } })

    protected fun <T : ViewModel> track(type: Class<T>, factory: ViewModelProvider.Factory): T =
        ViewModelProvider(store, factory)["vm-${viewModelCount++}", type]
}
