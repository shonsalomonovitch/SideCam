package com.tomicam.tv

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.tomicam.tv.camera.Quality
import com.tomicam.tv.core.FloatingSize
import com.tomicam.tv.core.ViewerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreferencesPersistenceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun optionsAndFavoriteSurviveReopeningTheStore() = runBlocking {
        val file = folder.root.resolve("viewer.preferences_pb")
        val firstJob = Job()
        val first = ViewerPreferences(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + firstJob)) { file })
        try {
            assertTrue(first.settings.first().listenOnAlert)
            first.change { it.copy(favorite = "camera-1", quality = Quality.HIGH, language = "he",
                rememberMute = true, lastMuted = false, overlaySeconds = 8,
                customFloating = false, floatingSize = FloatingSize.LARGE, listenOnAlert = false) }
        } finally {
            firstJob.cancelAndJoin()
        }

        val secondJob = Job()
        val second = ViewerPreferences(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + secondJob)) { file })
        try {
            val saved = second.settings.first()
            assertEquals("camera-1", saved.favorite)
            assertEquals(Quality.HIGH, saved.quality)
            assertEquals("he", saved.language)
            assertEquals(8, saved.overlaySeconds)
            assertFalse(saved.initialMute)
            assertFalse(saved.customFloating)
            assertEquals(FloatingSize.LARGE, saved.floatingSize)
            assertFalse(saved.listenOnAlert)
        } finally {
            secondJob.cancelAndJoin()
        }
    }
}
