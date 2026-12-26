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
    val darkSurfaceHex: Long,
    val defaultRegion: String = "US",
    val monetizationTypes: String = "flatrate"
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
        ),
        StreamingPlatform(
            id = "jiohotstar",
            name = "JioHotstar",
            shortBadge = "JH",
            providerIds = "2336",
            primaryProviderId = 2336,
            tagline = "Hotstar Specials, JioCinema originals, Bollywood & global hits",
            accentHex = 0xFFEC4899,
            secondaryHex = 0xFF1D4ED8,
            darkSurfaceHex = 0xFF190C24,
            defaultRegion = "IN"
        ),
        StreamingPlatform(
            id = "sonyliv",
            name = "SonyLIV",
            shortBadge = "SLIV",
            providerIds = "237",
            primaryProviderId = 237,
            tagline = "Acclaimed Indian originals, thrillers & Sony Pictures library",
            accentHex = 0xFFF59E0B,
            secondaryHex = 0xFF78350F,
            darkSurfaceHex = 0xFF1C1408,
            defaultRegion = "IN"
        ),
        StreamingPlatform(
            id = "zee5",
            name = "ZEE5",
            shortBadge = "ZEE5",
            providerIds = "232",
            primaryProviderId = 232,
            tagline = "Hindi, Bengali & regional originals, dramas & blockbusters",
            accentHex = 0xFFA855F7,
            secondaryHex = 0xFF581C87,
            darkSurfaceHex = 0xFF160B24,
            defaultRegion = "IN"
        ),
        StreamingPlatform(
            id = "hoichoi",
            name = "Hoichoi",
            shortBadge = "HC",
            providerIds = "315",
            primaryProviderId = 315,
            tagline = "Bengali original series, classic cinema & new releases",
            accentHex = 0xFFEF4444,
            secondaryHex = 0xFF991B1B,
            darkSurfaceHex = 0xFF21090B,
            defaultRegion = "IN"
        ),
        StreamingPlatform(
            id = "viki",
            name = "Rakuten Viki",
            shortBadge = "VIKI",
            providerIds = "344",
            primaryProviderId = 344,
            tagline = "Top K-dramas, C-dramas, J-dramas & Asian cinema",
            accentHex = 0xFF06B6D4,
            secondaryHex = 0xFF0E7490,
            darkSurfaceHex = 0xFF081B22
        ),
        StreamingPlatform(
            id = "starz",
            name = "STARZ",
            shortBadge = "STZ",
            providerIds = "43",
            primaryProviderId = 43,
            tagline = "Bold original dramas, action hits & Hollywood blockbusters",
            accentHex = 0xFF22D3EE,
            secondaryHex = 0xFF0F766E,
            darkSurfaceHex = 0xFF081C1E
        ),
        StreamingPlatform(
            id = "amc_plus",
            name = "AMC+",
            shortBadge = "AMC+",
            providerIds = "526",
            primaryProviderId = 526,
            tagline = "AMC prestige series, IFC films & genre originals",
            accentHex = 0xFF38BDF8,
            secondaryHex = 0xFF075985,
            darkSurfaceHex = 0xFF081624
        ),
        StreamingPlatform(
            id = "mgm_plus",
            name = "MGM+",
            shortBadge = "MGM+",
            providerIds = "34",
            primaryProviderId = 34,
            tagline = "Classic MGM cinema, hit movies & gritty original series",
            accentHex = 0xFFEAB308,
            secondaryHex = 0xFF854D0E,
            darkSurfaceHex = 0xFF1E1707
        ),
        StreamingPlatform(
            id = "discovery_plus",
            name = "discovery+",
            shortBadge = "d+",
            providerIds = "524",
            primaryProviderId = 524,
            tagline = "Documentaries, nature, true crime & unscripted favorites",
            accentHex = 0xFF3B82F6,
            secondaryHex = 0xFF1E40AF,
            darkSurfaceHex = 0xFF0A142B
        ),
        StreamingPlatform(
            id = "shudder",
            name = "Shudder",
            shortBadge = "SHDR",
            providerIds = "99",
            primaryProviderId = 99,
            tagline = "Curated horror, supernatural thrillers & cult classics",
            accentHex = 0xFFDC2626,
            secondaryHex = 0xFF7F1D1D,
            darkSurfaceHex = 0xFF1F0808
        ),
        StreamingPlatform(
            id = "criterion",
            name = "Criterion Channel",
            shortBadge = "CC",
            providerIds = "258",
            primaryProviderId = 258,
            tagline = "Restored classics, world cinema & director spotlights",
            accentHex = 0xFFF3F4F6,
            secondaryHex = 0xFF4B5563,
            darkSurfaceHex = 0xFF161618
        ),
        StreamingPlatform(
            id = "britbox",
            name = "BritBox",
            shortBadge = "BB",
            providerIds = "380",
            primaryProviderId = 380,
            tagline = "British mysteries, BBC & ITV dramas & sharp comedies",
            accentHex = 0xFF2DD4BF,
            secondaryHex = 0xFF0F766E,
            darkSurfaceHex = 0xFF081F1D
        ),
        StreamingPlatform(
            id = "bbc_iplayer",
            name = "BBC iPlayer",
            shortBadge = "BBC",
            providerIds = "38",
            primaryProviderId = 38,
            tagline = "Acclaimed British series, documentaries & films",
            accentHex = 0xFFFF4D94,
            secondaryHex = 0xFF9D174D,
            darkSurfaceHex = 0xFF210914,
            defaultRegion = "GB",
            monetizationTypes = "free|ads|flatrate"
        ),
        StreamingPlatform(
            id = "tubi",
            name = "Tubi",
            shortBadge = "tubi",
            providerIds = "73",
            primaryProviderId = 73,
            tagline = "Free movies, cult favorites, anime & binge-worthy TV",
            accentHex = 0xFFA855F7,
            secondaryHex = 0xFF6B21A8,
            darkSurfaceHex = 0xFF190A28,
            monetizationTypes = "free|ads|flatrate"
        ),
        StreamingPlatform(
            id = "pluto_tv",
            name = "Pluto TV",
            shortBadge = "PTV",
            providerIds = "300",
            primaryProviderId = 300,
            tagline = "Free on-demand movies & popular TV series anytime",
            accentHex = 0xFFFACC15,
            secondaryHex = 0xFF854D0E,
            darkSurfaceHex = 0xFF1E1A07,
            monetizationTypes = "free|ads|flatrate"
        ),
        StreamingPlatform(
            id = "roku_channel",
            name = "The Roku Channel",
            shortBadge = "Roku",
            providerIds = "207",
            primaryProviderId = 207,
            tagline = "Free movies, Roku Originals & full-season TV hits",
            accentHex = 0xFF9333EA,
            secondaryHex = 0xFF581C87,
            darkSurfaceHex = 0xFF180A26,
            monetizationTypes = "free|ads|flatrate"
        ),
        StreamingPlatform(
            id = "plex",
            name = "Plex",
            shortBadge = "plex",
            providerIds = "538",
            primaryProviderId = 538,
            tagline = "Free streaming library spanning films, docs & indie TV",
            accentHex = 0xFFE5A00D,
            secondaryHex = 0xFF92400E,
            darkSurfaceHex = 0xFF1F1607,
            monetizationTypes = "free|ads|flatrate"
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
