package co.bitfuse.roamready.core.database

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import co.bitfuse.roamready.core.database.entity.CityEntity
import co.bitfuse.roamready.core.database.entity.ItineraryEntity
import co.bitfuse.roamready.core.database.entity.ItineraryStopEntity
import co.bitfuse.roamready.core.database.entity.PlaceEntity
import co.bitfuse.roamready.core.database.entity.SavedPlaceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoamReadyDatabaseTest {
    private lateinit var database: RoamReadyDatabase

    @Before
    fun createDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, RoamReadyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun cityDao_insertsAndObservesCities() = runTest {
        val city = city()
        database.cityDao().upsertCities(listOf(city))

        assertEquals(listOf(city), database.cityDao().observeCities().first())
        assertEquals(city, database.cityDao().observeCity(city.id).first())
    }

    @Test
    fun placeDao_insertsAndObservesPlacesByCity() = runTest {
        val place = place()
        database.placeDao().upsertPlaces(listOf(place))

        assertEquals(listOf(place), database.placeDao().observePlaces(place.cityId).first())
        assertEquals(place, database.placeDao().observePlace(place.id).first())
    }

    @Test
    fun savedPlaceDao_savesAndUnsavesSnapshot() = runTest {
        val saved = savedPlace()
        database.savedPlaceDao().upsert(saved)
        assertEquals(listOf(saved), database.savedPlaceDao().observeSavedPlaces().first())

        database.savedPlaceDao().delete(saved.placeId)
        assertTrue(database.savedPlaceDao().observeSavedPlaces().first().isEmpty())
    }

    @Test
    fun clearingCache_preservesSavedOfflineData() = runTest {
        database.cityDao().upsertCities(listOf(city()))
        database.placeDao().upsertPlaces(listOf(place()))
        database.savedPlaceDao().upsert(savedPlace())

        database.withTransaction {
            database.placeDao().deleteAll()
            database.cityDao().deleteAll()
        }

        assertTrue(database.cityDao().observeCities().first().isEmpty())
        assertTrue(database.placeDao().observeAllPlaces().first().isEmpty())
        assertEquals(1, database.savedPlaceDao().observeSavedPlaces().first().size)
    }

    @Test
    fun itineraryDao_supportsOfflineCrud() = runTest {
        val itinerary = ItineraryEntity("trip-1", "Kyoto weekend", "kyoto", 1_000L)
        val stop = stop()
        database.itineraryDao().upsertItinerary(itinerary)
        database.itineraryDao().upsertStop(stop)

        assertEquals(itinerary, database.itineraryDao().observeItinerary(itinerary.id).first())
        assertEquals(listOf(stop), database.itineraryDao().observeStops(itinerary.id).first())

        database.itineraryDao().setVisited(stop.id, true, 3_000L)
        val visited = database.itineraryDao().observeStops(itinerary.id).first().single()
        assertTrue(visited.isVisited)
        assertEquals(3_000L, visited.visitedAt)

        database.itineraryDao().deleteStop(stop.id)
        assertTrue(database.itineraryDao().observeStops(itinerary.id).first().isEmpty())
        database.itineraryDao().deleteItinerary(itinerary.id)
        assertNull(database.itineraryDao().observeItinerary(itinerary.id).first())
    }

    /** 7A: stops come back in sort-key BYTE order ("B" < "a"), the same order as the server. */
    @Test
    fun stopsAreOrderedBySortKeyInByteOrder() = runTest {
        database.itineraryDao().upsertItinerary(ItineraryEntity("trip-1", "Kyoto weekend", "kyoto", 1_000L))
        for ((id, key) in listOf("s-a" to "a", "s-B" to "B", "s-V" to "V", "s-VV" to "VV")) {
            database.itineraryDao().upsertStop(stop().copy(id = id, sortKey = key, placeId = id))
        }
        val keys = database.itineraryDao().getStops("trip-1").map { it.sortKey }
        assertEquals(listOf("B", "V", "VV", "a"), keys)
    }

    private fun city() = CityEntity(
        id = "kyoto",
        name = "Kyoto",
        country = "Japan",
        description = "Historic city",
        imageUrl = "image",
        travelTips = listOf("Start early", "Carry cash"),
        lastUpdated = 1_000L,
    )

    private fun place() = PlaceEntity(
        id = "fushimi-inari",
        cityId = "kyoto",
        name = "Fushimi Inari",
        description = "Shrine gates",
        category = "LANDMARK",
        imageUrl = "image",
        rating = 4.8,
        lastUpdated = 1_000L,
    )

    private fun savedPlace() = SavedPlaceEntity(
        placeId = "fushimi-inari",
        cityId = "kyoto",
        name = "Fushimi Inari",
        description = "Shrine gates",
        category = "LANDMARK",
        imageUrl = "image",
        rating = 4.8,
        savedAt = 2_000L,
    )

    private fun stop() = ItineraryStopEntity(
        id = "stop-1",
        itineraryId = "trip-1",
        placeId = "fushimi-inari",
        cityId = "kyoto",
        name = "Fushimi Inari",
        description = "Shrine gates",
        category = "LANDMARK",
        imageUrl = "image",
        rating = 4.8,
        latitude = 34.9671,
        longitude = 135.7727,
        sortKey = "V",
        isVisited = false,
        visitedAt = null,
        addedAt = 2_000L,
    )
}
