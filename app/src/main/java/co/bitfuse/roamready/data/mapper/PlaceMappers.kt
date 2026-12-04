package co.bitfuse.roamready.data.mapper

import co.bitfuse.roamready.core.database.entity.ItineraryStopEntity
import co.bitfuse.roamready.core.database.entity.PlaceEntity
import co.bitfuse.roamready.core.database.entity.SavedPlaceEntity
import co.bitfuse.roamready.core.network.dto.PlaceDto
import co.bitfuse.roamready.domain.model.ItineraryPlace
import co.bitfuse.roamready.domain.model.Place
import co.bitfuse.roamready.domain.model.PlaceCategory

/** A place from a pack (7A); cachedAt = when it was installed. */
fun PlaceDto.toEntity(cachedAt: Long): PlaceEntity = PlaceEntity(
    id = id,
    cityId = cityId,
    name = name,
    description = description,
    category = category,
    imageUrl = imageUrl,
    rating = rating,
    lastUpdated = cachedAt,
    latitude = latitude,
    longitude = longitude,
    attribution = attribution,
)

fun PlaceEntity.toDomain(isSaved: Boolean): Place = Place(
    id = id,
    cityId = cityId,
    name = name,
    description = description,
    category = category.toPlaceCategory(),
    imageUrl = imageUrl,
    rating = rating,
    isSaved = isSaved,
)

fun PlaceEntity.toSavedEntity(savedAt: Long): SavedPlaceEntity = SavedPlaceEntity(
    placeId = id,
    cityId = cityId,
    name = name,
    description = description,
    category = category,
    imageUrl = imageUrl,
    rating = rating,
    savedAt = savedAt,
    latitude = latitude,
    longitude = longitude,
)

fun SavedPlaceEntity.toDomain(): Place = Place(
    id = placeId,
    cityId = cityId,
    name = name,
    description = description,
    category = category.toPlaceCategory(),
    imageUrl = imageUrl,
    rating = rating,
    isSaved = true,
)

/** A new stop for [savedPlace] (7A): its own id and sort key, a snapshot of the place. */
fun SavedPlaceEntity.toStopEntity(
    stopId: String,
    itineraryId: String,
    sortKey: String,
    addedAt: Long,
): ItineraryStopEntity = ItineraryStopEntity(
    id = stopId,
    itineraryId = itineraryId,
    placeId = placeId,
    cityId = cityId,
    name = name,
    description = description,
    category = category,
    imageUrl = imageUrl,
    rating = rating,
    latitude = latitude,
    longitude = longitude,
    sortKey = sortKey,
    isVisited = false,
    visitedAt = null,
    addedAt = addedAt,
)

fun ItineraryStopEntity.toDomain(): ItineraryPlace = ItineraryPlace(
    stopId = id,
    place = Place(
        id = placeId,
        cityId = cityId,
        name = name,
        description = description,
        category = category.toPlaceCategory(),
        imageUrl = imageUrl,
        rating = rating,
        isSaved = true,
    ),
    sortKey = sortKey,
    isVisited = isVisited,
    dayIndex = dayIndex,
    note = note,
    latitude = latitude,
    longitude = longitude,
)

private fun String.toPlaceCategory(): PlaceCategory =
    runCatching { PlaceCategory.valueOf(uppercase()) }.getOrDefault(PlaceCategory.CULTURE)
