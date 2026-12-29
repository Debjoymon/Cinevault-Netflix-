package com.cinevault.tv.model

import androidx.compose.runtime.Immutable
import java.util.Locale

const val MIN_TOPIC_TITLE_COUNT = 10

@Immutable
data class BrowseTopicDefinition(
    val id: String,
    val label: String,
    val keywordGroups: List<List<String>>,
    val movieGenreIds: String? = null,
    val tvGenreIds: String? = null
)

@Immutable
data class BrowseTopicGroup(
    val id: String,
    val heading: String,
    val topics: List<BrowseTopicDefinition>
)

@Immutable
data class ResolvedBrowseTopic(
    val topicId: String,
    val withKeywords: String?,
    val totalCount: Int,
    val isEligible: Boolean
)

/**
 * Single editable source of truth for Categories "Topic" filters.
 *
 * - Each inner list represents OR synonym terms for one keyword slot (`|`).
 * - Multiple inner lists represent AND combined slots (`,`), e.g. Small Town + Serial Killer.
 * - Optional `movieGenreIds` / `tvGenreIds` tighten broad keyword searches separately per TMDB endpoint.
 * - Never put hardcoded TMDB keyword IDs here: TMDBService resolves & verifies them via /search/keyword.
 */
val BROWSE_TOPIC_CATALOG: List<BrowseTopicGroup> = listOf(
    BrowseTopicGroup(
        id = "places_life",
        heading = "Places & Life",
        topics = listOf(
            BrowseTopicDefinition("small_town", "Small Town", listOf(listOf("small town"))),
            BrowseTopicDefinition("village_life", "Village Life", listOf(listOf("village", "rural life"))),
            BrowseTopicDefinition("high_school", "High School", listOf(listOf("high school"))),
            BrowseTopicDefinition("wedding", "Wedding", listOf(listOf("wedding", "marriage"))),
            BrowseTopicDefinition("train_journey", "Train Journey", listOf(listOf("train", "railway"))),
            BrowseTopicDefinition("snowbound", "Snowbound", listOf(listOf("snow", "blizzard", "snowstorm", "winter"))),
            BrowseTopicDefinition("one_location", "One Location", listOf(listOf("single location", "one room", "trapped", "claustrophobia"))),
            BrowseTopicDefinition("mythology", "Mythology", listOf(listOf("mythology", "greek mythology", "norse mythology", "folklore"))),
            BrowseTopicDefinition("island", "Island", listOf(listOf("island", "remote island"))),
            BrowseTopicDefinition("forest", "Forest", listOf(listOf("forest", "woods", "wilderness"))),
            BrowseTopicDefinition("boarding_school", "Boarding School", listOf(listOf("boarding school"))),
            BrowseTopicDefinition("hotel", "Hotel", listOf(listOf("hotel", "motel")))
        )
    ),
    BrowseTopicGroup(
        id = "mystery",
        heading = "Mystery",
        topics = listOf(
            BrowseTopicDefinition(
                id = "small_town_serial_killer",
                label = "Small Town Serial Killer",
                keywordGroups = listOf(listOf("small town"), listOf("serial killer")),
                movieGenreIds = "53",
                tvGenreIds = "9648|80"
            ),
            BrowseTopicDefinition("missing_person", "Missing Person", listOf(listOf("missing person", "disappearance"))),
            BrowseTopicDefinition("whodunit", "Whodunit", listOf(listOf("whodunit", "murder mystery", "amateur detective"))),
            BrowseTopicDefinition("conspiracy", "Conspiracy", listOf(listOf("conspiracy", "government conspiracy"))),
            BrowseTopicDefinition("kidnapping", "Kidnapping", listOf(listOf("kidnapping", "abduction", "ransom"))),
            BrowseTopicDefinition("twist_ending", "Twist Ending", listOf(listOf("plot twist", "twist ending", "surprise ending"))),
            BrowseTopicDefinition("psychological_thriller", "Psychological Thriller", listOf(listOf("psychological thriller", "paranoia")), movieGenreIds = "53", tvGenreIds = "9648|18"),
            BrowseTopicDefinition("cold_case", "Cold Case", listOf(listOf("cold case", "unsolved murder"))),
            BrowseTopicDefinition("undercover", "Undercover", listOf(listOf("undercover", "undercover cop", "mole"))),
            BrowseTopicDefinition("hacker", "Hacker", listOf(listOf("hacker", "hacking", "cybercrime"))),
            BrowseTopicDefinition("spy", "Spy", listOf(listOf("spy", "espionage", "secret agent"))),
            BrowseTopicDefinition("con_artist", "Con Artist", listOf(listOf("con artist", "con man", "scam", "fraud"))),
            BrowseTopicDefinition("private_detective", "Private Detective", listOf(listOf("private detective", "private investigator", "detective"))),
            BrowseTopicDefinition("amnesia", "Amnesia", listOf(listOf("amnesia", "memory loss")))
        )
    ),
    BrowseTopicGroup(
        id = "crime",
        heading = "Crime",
        topics = listOf(
            BrowseTopicDefinition("heist", "Heist", listOf(listOf("heist", "robbery", "caper"))),
            BrowseTopicDefinition("bank_robbery", "Bank Robbery", listOf(listOf("bank robbery", "bank heist"))),
            BrowseTopicDefinition("revenge", "Revenge", listOf(listOf("revenge", "vengeance"))),
            BrowseTopicDefinition("courtroom", "Courtroom", listOf(listOf("courtroom", "trial", "lawyer", "legal drama"))),
            BrowseTopicDefinition("gangster", "Gangster", listOf(listOf("gangster", "mafia", "organized crime", "mob"))),
            BrowseTopicDefinition("drug_cartel", "Drug Cartel", listOf(listOf("drug cartel", "cartel", "drug trafficking", "narcotics"))),
            BrowseTopicDefinition("prison_break", "Prison Break", listOf(listOf("prison break", "prison escape", "jailbreak"))),
            BrowseTopicDefinition("police_corruption", "Police Corruption", listOf(listOf("police corruption", "corrupt cop", "dirty cop"))),
            BrowseTopicDefinition("vigilante", "Vigilante", listOf(listOf("vigilante", "vigilante justice"))),
            BrowseTopicDefinition("assassin", "Assassin", listOf(listOf("assassin", "hitman", "contract killer"))),
            BrowseTopicDefinition("true_crime", "True Crime", listOf(listOf("true crime")))
        )
    ),
    BrowseTopicGroup(
        id = "horror",
        heading = "Horror",
        topics = listOf(
            BrowseTopicDefinition("haunted_house", "Haunted House", listOf(listOf("haunted house", "ghost", "haunting"))),
            BrowseTopicDefinition("supernatural", "Supernatural", listOf(listOf("supernatural", "paranormal"))),
            BrowseTopicDefinition("found_footage", "Found Footage", listOf(listOf("found footage"))),
            BrowseTopicDefinition("zombie", "Zombie", listOf(listOf("zombie", "undead"))),
            BrowseTopicDefinition("vampire", "Vampire", listOf(listOf("vampire"))),
            BrowseTopicDefinition("witch", "Witch", listOf(listOf("witch", "witchcraft", "coven"))),
            BrowseTopicDefinition("cursed_object", "Cursed Object", listOf(listOf("curse", "cursed object", "possessed doll"))),
            BrowseTopicDefinition("cult", "Cult", listOf(listOf("cult", "doomsday cult", "religious cult"))),
            BrowseTopicDefinition("exorcism", "Exorcism", listOf(listOf("exorcism", "demonic possession", "possession"))),
            BrowseTopicDefinition("slasher", "Slasher", listOf(listOf("slasher", "masked killer")), movieGenreIds = "27", tvGenreIds = "9648|10765"),
            BrowseTopicDefinition("monster", "Monster", listOf(listOf("monster", "creature"))),
            BrowseTopicDefinition("folk_horror", "Folk Horror", listOf(listOf("folk horror", "pagan")))
        )
    ),
    BrowseTopicGroup(
        id = "adventure",
        heading = "Adventure",
        topics = listOf(
            BrowseTopicDefinition("teen_adventure", "Teen Adventure", listOf(listOf("teenager", "teen", "coming of age")), movieGenreIds = "12", tvGenreIds = "10759"),
            BrowseTopicDefinition("treasure_hunt", "Treasure Hunt", listOf(listOf("treasure hunt", "treasure", "lost treasure"))),
            BrowseTopicDefinition("survival", "Survival", listOf(listOf("survival", "wilderness survival"))),
            BrowseTopicDefinition("road_trip", "Road Trip", listOf(listOf("road trip", "road movie"))),
            BrowseTopicDefinition(
                id = "lost_island",
                label = "Lost Island",
                keywordGroups = listOf(listOf("island"), listOf("survival", "stranded", "shipwreck")),
                movieGenreIds = "12",
                tvGenreIds = "10759"
            ),
            BrowseTopicDefinition("jungle", "Jungle", listOf(listOf("jungle", "rainforest", "amazon"))),
            BrowseTopicDefinition("mountain_climbing", "Mountain Climbing", listOf(listOf("mountain climbing", "mountaineering", "climbing"))),
            BrowseTopicDefinition("ocean", "Ocean", listOf(listOf("ocean", "sea", "deep sea", "shipwreck"))),
            BrowseTopicDefinition("space_exploration", "Space Exploration", listOf(listOf("space exploration", "space travel", "outer space", "astronaut"))),
            BrowseTopicDefinition("archaeology", "Archaeology", listOf(listOf("archaeology", "archaeologist", "ancient ruins"))),
            BrowseTopicDefinition("desert", "Desert", listOf(listOf("desert", "sahara"))),
            BrowseTopicDefinition("pirates", "Pirates", listOf(listOf("pirate", "pirates"))),
            BrowseTopicDefinition("dinosaurs", "Dinosaurs", listOf(listOf("dinosaur", "dinosaurs")))
        )
    ),
    BrowseTopicGroup(
        id = "sci_fi",
        heading = "Sci-Fi",
        topics = listOf(
            BrowseTopicDefinition("time_travel", "Time Travel", listOf(listOf("time travel"))),
            BrowseTopicDefinition("time_loop", "Time Loop", listOf(listOf("time loop"))),
            BrowseTopicDefinition("parallel_world", "Parallel World", listOf(listOf("parallel world", "parallel universe", "multiverse", "alternate reality"))),
            BrowseTopicDefinition("artificial_intelligence", "Artificial Intelligence", listOf(listOf("artificial intelligence", "ai"))),
            BrowseTopicDefinition("robot", "Robot", listOf(listOf("robot", "android", "cyborg"))),
            BrowseTopicDefinition("virtual_reality", "Virtual Reality", listOf(listOf("virtual reality", "simulation", "simulated reality"))),
            BrowseTopicDefinition("alien_invasion", "Alien Invasion", listOf(listOf("alien invasion", "extraterrestrial", "alien"))),
            BrowseTopicDefinition("dystopia", "Dystopia", listOf(listOf("dystopia", "dystopian future", "totalitarian"))),
            BrowseTopicDefinition("post_apocalyptic", "Post-Apocalyptic", listOf(listOf("post-apocalyptic", "post apocalyptic", "apocalypse"))),
            BrowseTopicDefinition("cyberpunk", "Cyberpunk", listOf(listOf("cyberpunk"))),
            BrowseTopicDefinition("superhero", "Superhero", listOf(listOf("superhero")))
        )
    ),
    BrowseTopicGroup(
        id = "emotional",
        heading = "Emotional",
        topics = listOf(
            BrowseTopicDefinition("coming_of_age", "Coming of Age", listOf(listOf("coming of age"))),
            BrowseTopicDefinition("friendship", "Friendship", listOf(listOf("friendship", "best friend"))),
            BrowseTopicDefinition("family", "Family", listOf(listOf("family", "family drama", "family relationships"))),
            BrowseTopicDefinition("first_love", "First Love", listOf(listOf("first love", "young love", "teen romance"))),
            BrowseTopicDefinition("father_and_son", "Father and Son", listOf(listOf("father son relationship", "father and son"))),
            BrowseTopicDefinition("second_chance", "Second Chance", listOf(listOf("second chance", "redemption"))),
            BrowseTopicDefinition("christmas", "Christmas", listOf(listOf("christmas"))),
            BrowseTopicDefinition("dog", "Dog", listOf(listOf("dog", "loyal dog"))),
            BrowseTopicDefinition("mother_and_daughter", "Mother and Daughter", listOf(listOf("mother daughter relationship", "mother and daughter"))),
            BrowseTopicDefinition("grief_healing", "Grief & Healing", listOf(listOf("grief", "loss", "mourning", "healing")))
        )
    ),
    BrowseTopicGroup(
        id = "inspiring",
        heading = "Inspiring",
        topics = listOf(
            BrowseTopicDefinition("based_on_true_story", "Based on a True Story", listOf(listOf("based on true story", "based on a true story", "true story"))),
            BrowseTopicDefinition("biography", "Biography", listOf(listOf("biography", "biopic"))),
            BrowseTopicDefinition("sports_underdog", "Sports Underdog", listOf(listOf("underdog", "sports", "athlete")), movieGenreIds = "18", tvGenreIds = "18"),
            BrowseTopicDefinition("music", "Music", listOf(listOf("music", "musician", "band", "singer"))),
            BrowseTopicDefinition("teacher_and_student", "Teacher and Student", listOf(listOf("teacher", "mentor", "student"))),
            BrowseTopicDefinition("rags_to_riches", "Rags to Riches", listOf(listOf("rags to riches", "self-made", "poverty to wealth"))),
            BrowseTopicDefinition("war_hero", "War Hero", listOf(listOf("war hero", "soldier", "heroism")), movieGenreIds = "10752", tvGenreIds = "10768"),
            BrowseTopicDefinition("cooking_chefs", "Cooking & Chefs", listOf(listOf("cooking", "chef", "restaurant", "culinary"))),
            BrowseTopicDefinition("science_genius", "Science & Genius", listOf(listOf("scientist", "genius", "mathematics", "invention")))
        )
    )
)

val ALL_BROWSE_TOPICS: List<BrowseTopicDefinition> = BROWSE_TOPIC_CATALOG.flatMap { it.topics }

private val TOPICS_BY_ID: Map<String, BrowseTopicDefinition> =
    ALL_BROWSE_TOPICS.associateBy { it.id }

fun findBrowseTopicById(id: String?): BrowseTopicDefinition? =
    id?.let { TOPICS_BY_ID[it] }

private val KEYWORD_PUNCT_REGEX = Regex("[-_/'.,;:!?()\\[\\]]+")
private val MULTI_SPACE_REGEX = Regex("\\s+")
private val KEYWORD_STOP_WORDS = setOf("a", "an", "the", "of", "and", "in", "on", "to", "for", "with")

fun normalizeKeywordText(raw: String): String = raw
    .lowercase(Locale.US)
    .replace(KEYWORD_PUNCT_REGEX, " ")
    .replace(MULTI_SPACE_REGEX, " ")
    .trim()

private fun singularizeWord(word: String): String = when {
    word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
    word.length > 4 && word.endsWith("es") -> word.dropLast(2)
    word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
    else -> word
}

private fun singularizePhrase(normalized: String): String =
    normalized.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { singularizeWord(it) }

private fun stripStopWords(normalized: String): String =
    normalized.split(' ').filter { it.isNotEmpty() && it !in KEYWORD_STOP_WORDS }.joinToString(" ")

/**
 * Verifies a TMDB /search/keyword result against the requested query term.
 * Rejects unrelated partial matches so topics stay accurate.
 */
fun selectVerifiedKeywordId(query: String, candidates: List<Pair<Int, String>>): Int? {
    val normQuery = normalizeKeywordText(query)
    if (normQuery.isEmpty() || candidates.isEmpty()) return null

    // 1. Exact normalized match
    candidates.firstOrNull { (id, name) -> id > 0 && normalizeKeywordText(name) == normQuery }
        ?.let { return it.first }

    // 2. Singular/plural normalized match
    val singQuery = singularizePhrase(normQuery)
    candidates.firstOrNull { (id, name) -> id > 0 && singularizePhrase(normalizeKeywordText(name)) == singQuery }
        ?.let { return it.first }

    // 3. Stop-word-stripped exact match (e.g. "based on a true story" <-> "based on true story")
    val strippedQuery = stripStopWords(normQuery)
    if (strippedQuery.isNotEmpty()) {
        candidates.firstOrNull { (id, name) ->
            id > 0 && stripStopWords(normalizeKeywordText(name)) == strippedQuery
        }?.let { return it.first }
    }

    return null
}

/**
 * Builds the TMDB `with_keywords` query string:
 * - Single group: OR (`|`) across all distinct resolved synonym IDs.
 * - Multiple groups: AND (`,`) requiring one resolved ID from every group (returns null if any group misses).
 */
fun buildTmdbKeywordsParam(
    keywordGroups: List<List<String>>,
    resolvedIdsByTerm: Map<String, Int?>
): String? {
    if (keywordGroups.isEmpty()) return null
    if (keywordGroups.size == 1) {
        val ids = LinkedHashSet<Int>()
        for (term in keywordGroups[0]) {
            val id = resolvedIdsByTerm[normalizeKeywordText(term)] ?: continue
            if (id > 0) ids.add(id)
        }
        return if (ids.isEmpty()) null else ids.joinToString("|")
    }
    val chosen = LinkedHashSet<Int>()
    for (group in keywordGroups) {
        var groupId: Int? = null
        for (term in group) {
            val id = resolvedIdsByTerm[normalizeKeywordText(term)]
            if (id != null && id > 0) {
                groupId = id
                break
            }
        }
        if (groupId == null) return null
        chosen.add(groupId)
    }
    return if (chosen.isEmpty()) null else chosen.joinToString(",")
}

fun mergeDiscoverGenres(userGenres: String?, topicGenres: String?): String? =
    userGenres?.takeIf { it.isNotBlank() } ?: topicGenres?.takeIf { it.isNotBlank() }

fun filterEligibleTopicGroups(
    groups: List<BrowseTopicGroup>,
    resolvedMap: Map<String, ResolvedBrowseTopic>,
    selectedTopicId: String?
): List<BrowseTopicGroup> {
    return groups.mapNotNull { group ->
        val filtered = group.topics.filter { topic ->
            val resolved = resolvedMap[topic.id]
            resolved == null || resolved.isEligible || topic.id == selectedTopicId
        }
        if (filtered.isEmpty()) null else group.copy(topics = filtered)
    }
}
