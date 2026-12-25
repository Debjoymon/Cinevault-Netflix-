package com.cinevault.tv.model

import androidx.compose.runtime.Immutable

/**
 * Curated streaming platform catalogue backed by TMDB Watch Provider IDs.
 * Multi-ID pipe syntax (e.g. "9|119") lets TMDB match regional provider variants seamlessly.
 */
@Immutable
data class StreamingPlatform(
    val id: String,
    val name: String,
    val shortBadge: String,
    val providerIds: String,
    val primaryProviderId: Int,
    val tagline: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val darkSurfaceHex: Long
)

@Immutable
data class PlatformGenreOption(
    val id: String,
    val label: String,
    val movieGenreId: String,
    val tvGenreId: String
)

object StreamingPlatformCatalog {
    val platforms: List<StreamingPlatform> = listOf(
        StreamingPlatform(
            id = "netflix",
            name = "Netflix",
            shortBadge = "N",
            providerIds = "8",
            primaryProviderId = 8,
            tagline = "Global originals, binge-worthy series & top films",
            accentHex = 0xFFE50914,
            secondaryHex = 0xFF8C060D,
            darkSurfaceHex = 0xFF21090B
        ),
        StreamingPlatform(
            id = "prime_video",
            name = "Prime Video",
            shortBadge = "prime",
            providerIds = "9|119",
            primaryProviderId = 9,
            tagline = "Amazon Originals, blockbusters & acclaimed dramas",
            accentHex = 0xFF00A8E1,
            secondaryHex = 0xFF005B82,
            darkSurfaceHex = 0xFF081A24
        ),
        StreamingPlatform(
            id = "disney_plus",
            name = "Disney+",
            shortBadge = "D+",
            providerIds = "337|122|2336",
            primaryProviderId = 337,
            tagline = "Disney, Pixar, Marvel, Star Wars & National Geographic",
            accentHex = 0xFF1D6CE0,
            secondaryHex = 0xFF0A2E73,
            darkSurfaceHex = 0xFF09142B
        ),
        StreamingPlatform(
            id = "apple_tv",
            name = "Apple TV+",
            shortBadge = "tv+",
            providerIds = "350",
            primaryProviderId = 350,
            tagline = "Award-winning originals, prestige sci-fi & cinema",
            accentHex = 0xFFE5E7EB,
            secondaryHex = 0xFF6B7280,
            darkSurfaceHex = 0xFF18191C
        ),
        StreamingPlatform(
            id = "max",
            name = "Max",
            shortBadge = "MAX",
            providerIds = "1899|384",
            primaryProviderId = 1899,
            tagline = "HBO prestige series, Warner Bros. films & DC worlds",
            accentHex = 0xFF3B82F6,
            secondaryHex = 0xFF1E3A8A,
            darkSurfaceHex = 0xFF0B132B
        ),
        StreamingPlatform(
            id = "hulu",
            name = "Hulu",
            shortBadge = "hulu",
            providerIds = "15",
            primaryProviderId = 15,
            tagline = "FX originals, next-day TV hits & standout indies",
            accentHex = 0xFF1CE783,
            secondaryHex = 0xFF0B6E3E,
            darkSurfaceHex = 0xFF081F15
        ),
        StreamingPlatform(
            id = "paramount_plus",
            name = "Paramount+",
            shortBadge = "P+",
            providerIds = "531|1853",
            primaryProviderId = 531,
            tagline = "Paramount Pictures, Showtime, Star Trek & CBS hits",
            accentHex = 0xFF2563EB,
            secondaryHex = 0xFF1D4ED8,
            darkSurfaceHex = 0xFF0A1429
        ),
        StreamingPlatform(
            id = "crunchyroll",
            name = "Crunchyroll",
            shortBadge = "CR",
            providerIds = "283",
            primaryProviderId = 283,
            tagline = "Simulcast anime, iconic shonen & animated films",
            accentHex = 0xFFF47521,
            secondaryHex = 0xFF9A3412,
            darkSurfaceHex = 0xFF241308
        ),
        StreamingPlatform(
            id = "peacock",
            name = "Peacock",
            shortBadge = "PCK",
            providerIds = "386|387",
            primaryProviderId = 386,
            tagline = "Universal Pictures, NBC comedies & original thrillers",
            accentHex = 0xFFF59E0B,
            secondaryHex = 0xFF92400E,
            darkSurfaceHex = 0xFF211808
        ),
        StreamingPlatform(
            id = "mubi",
            name = "MUBI",
            shortBadge = "MUBI",
            providerIds = "11",
            primaryProviderId = 11,
            tagline = "Curated world cinema, auteurs & festival winners",
            accentHex = 0xFF818CF8,
            secondaryHex = 0xFF3730A3,
            darkSurfaceHex = 0xFF121129
        )
    )

    val genres: List<PlatformGenreOption> = listOf(
        PlatformGenreOption("action", "Action", "28", "10759"),
        PlatformGenreOption("drama", "Drama", "18", "18"),
        PlatformGenreOption("comedy", "Comedy", "35", "35"),
        PlatformGenreOption("scifi", "Sci-Fi & Fantasy", "878|14", "10765"),
        PlatformGenreOption("crime", "Crime", "80", "80"),
        PlatformGenreOption("thriller", "Thriller & Mystery", "53|9648", "9648"),
        PlatformGenreOption("horror", "Horror", "27", "9648|10765"),
        PlatformGenreOption("animation", "Animation", "16", "16"),
        PlatformGenreOption("romance", "Romance", "10749", "10749"),
        PlatformGenreOption("documentary", "Documentary", "99", "99"),
        PlatformGenreOption("family", "Family", "10751", "10751")
    )

    fun byId(id: String): StreamingPlatform? = platforms.firstOrNull { it.id == id }
}
