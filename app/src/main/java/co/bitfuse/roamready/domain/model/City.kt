package co.bitfuse.roamready.domain.model

data class City(
    val id: String,
    val name: String,
    val country: String,
    val description: String,
    val imageUrl: String,
    val travelTips: List<String>,
    val lastUpdated: Long,
    val cacheStatus: CacheStatus,
    /** 7B: the city's clock ("Europe/Lisbon"): trip days are counted in it. */
    val timeZone: String = "UTC",
)
