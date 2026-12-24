package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AnimeAv1HttpClient
import com.example.data.local.KoriDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.player.ServerPrewarmEngine
import com.example.data.player.VideoPreloadManager
import com.example.data.repository.AnimeRepository
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.ui.screens.search.SearchViewModel
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchFilterBehaviorTest {

    private lateinit var context: Context
    private lateinit var db: KoriDatabase
    private lateinit var viewModel: SearchViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KoriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)
        val engine = ServerPrewarmEngine(remote, db.koriDao())
        val preloadManager = VideoPreloadManager(context, http)
        val prefs = UserPreferencesRepository(context)
        val repo = AnimeRepository(context, http, remote, db.koriDao(), prefs, engine, preloadManager)
        viewModel = SearchViewModel(repo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `typing in search bar auto-collapses filter panel and preserves manual reopen`() {
        assertTrue(viewModel.uiState.value.isFiltersExpanded)

        // First typed character collapses the catalog filter panel immediately
        viewModel.updateQuery("f")
        assertFalse(viewModel.uiState.value.isFiltersExpanded)

        // User can manually reopen the filter panel even while query has text
        viewModel.toggleFiltersExpanded()
        assertTrue(viewModel.uiState.value.isFiltersExpanded)

        // Continuing to type collapses it again
        viewModel.updateQuery("fr")
        assertFalse(viewModel.uiState.value.isFiltersExpanded)

        // Clearing query does not abruptly pop open the filter panel
        viewModel.updateQuery("")
        assertFalse(viewModel.uiState.value.isFiltersExpanded)
    }
}
