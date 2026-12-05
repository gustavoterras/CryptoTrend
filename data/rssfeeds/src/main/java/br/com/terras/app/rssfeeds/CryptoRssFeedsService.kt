package br.com.terras.app.rssfeeds

import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import br.com.terras.app.rssfeeds.di.RssFeedsClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class RssFeedSource(
    val name: String,
    val url: String
)

data class RssFeedArticle(
    val author: String,
    val title: String,
    val description: String,
    val url: String,
    val imageUrl: String,
    val publishedAtIso: String,
    val content: String,
    internal val publishedAtEpochMillis: Long = 0L
)

interface CryptoRssFeedsService {
    suspend fun fetchFeeds(
        query: String,
        fromDate: String,
        language: String
    ): List<RssFeedArticle>
}

@Singleton
class CryptoRssFeedsServiceImpl @Inject constructor(
    @RssFeedsClient private val client: HttpClient,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker,
    private val ptSources: List<RssFeedSource> = DEFAULT_PT_SOURCES,
    private val enSources: List<RssFeedSource> = DEFAULT_EN_SOURCES,
    private val googleNewsBaseUrl: String = GOOGLE_NEWS_RSS_SEARCH_URL
) : CryptoRssFeedsService {

    override suspend fun fetchFeeds(
        query: String,
        fromDate: String,
        language: String
    ): List<RssFeedArticle> = circuitBreaker.execute(ProviderId.RSS_FEEDS) {
        val isPortuguese = isPortugueseLanguage(language)
        val editorialSources = if (isPortuguese) ptSources else enSources
        val cleanQuery = query.trim()
        val isSpecificQuery = cleanQuery.isNotEmpty() &&
            cleanQuery.lowercase(Locale.US) !in GENERIC_QUERIES

        val fetchErrors = mutableListOf<Throwable>()

        val editorialArticles = fetchSourcesInParallel(editorialSources, fetchErrors)
        val filteredEditorial = if (isSpecificQuery) {
            filterByQuery(editorialArticles, cleanQuery)
        } else {
            editorialArticles
        }

        val supplementedArticles = if (isSpecificQuery && filteredEditorial.size < MIN_QUERY_MATCHES) {
            val googleSource = buildGoogleNewsSource(cleanQuery, isPortuguese)
            val googleArticles = fetchSourcesInParallel(listOf(googleSource), fetchErrors)
            filteredEditorial + googleArticles
        } else {
            filteredEditorial
        }

        if (supplementedArticles.isEmpty() && fetchErrors.isNotEmpty() && editorialArticles.isEmpty()) {
            throw fetchErrors.first()
        }

        val minEpochMillis = parseFromDateEpochMillis(fromDate)
        val deduplicated = deduplicateAndSort(supplementedArticles)
        val dateFiltered = if (minEpochMillis != null) {
            deduplicated.filter { it.publishedAtEpochMillis == 0L || it.publishedAtEpochMillis >= minEpochMillis }
                .ifEmpty { deduplicated }
        } else {
            deduplicated
        }

        dateFiltered.take(MAX_ARTICLES)
    }

    private suspend fun fetchSourcesInParallel(
        sources: List<RssFeedSource>,
        errorsOut: MutableList<Throwable>
    ): List<RssFeedArticle> = coroutineScope {
        val results = sources.map { source ->
            async {
                try {
                    val xml = client.get(source.url).bodyAsText()
                    Result.success(parseFeedXml(xml = xml, defaultSourceName = source.name))
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Result.failure<List<RssFeedArticle>>(t)
                }
            }
        }.awaitAll()

        val collected = mutableListOf<RssFeedArticle>()
        results.forEach { result ->
            result.onSuccess { collected.addAll(it) }
                .onFailure { errorsOut.add(it) }
        }
        collected
    }

    private fun buildGoogleNewsSource(query: String, isPortuguese: Boolean): RssFeedSource {
        val topicSuffix = if (isPortuguese) "criptomoeda" else "crypto"
        val encodedQuery = URLEncoder.encode("$query $topicSuffix", StandardCharsets.UTF_8.name())
        val localeParams = if (isPortuguese) {
            "hl=pt-BR&gl=BR&ceid=BR:pt-419"
        } else {
            "hl=en-US&gl=US&ceid=US:en"
        }
        return RssFeedSource(
            name = "Google News",
            url = "$googleNewsBaseUrl?q=$encodedQuery&$localeParams"
        )
    }

    private fun filterByQuery(
        articles: List<RssFeedArticle>,
        query: String
    ): List<RssFeedArticle> {
        val tokens = query.lowercase(Locale.US)
            .split(Regex("""[\s,;/+-]+"""))
            .map { it.trim() }
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return articles

        return articles.filter { article ->
            val haystack = "${article.title} ${article.description} ${article.content}".lowercase(Locale.US)
            tokens.any { token -> haystack.contains(token) }
        }
    }

    private fun deduplicateAndSort(articles: List<RssFeedArticle>): List<RssFeedArticle> {
        val seenUrls = HashSet<String>()
        val seenTitles = HashSet<String>()
        val unique = mutableListOf<RssFeedArticle>()

        for (article in articles.sortedByDescending { it.publishedAtEpochMillis }) {
            val normalizedUrl = article.url.trim().lowercase(Locale.US)
            val normalizedTitle = article.title.trim().lowercase(Locale.US)
            if (normalizedTitle.isEmpty() || normalizedUrl.isEmpty()) continue
            if (seenUrls.add(normalizedUrl) && seenTitles.add(normalizedTitle)) {
                unique.add(article)
            }
        }
        return unique
    }

    internal companion object {
        private const val MAX_ARTICLES = 40
        private const val MIN_QUERY_MATCHES = 5
        private const val GOOGLE_NEWS_RSS_SEARCH_URL = "https://news.google.com/rss/search"

        private val GENERIC_QUERIES = setOf("bitcoin", "crypto", "cripto", "cryptocurrency", "criptomoedas", "all")

        val DEFAULT_PT_SOURCES = listOf(
            RssFeedSource("Cointelegraph Brasil", "https://cointelegraph.com.br/rss"),
            RssFeedSource("Livecoins", "https://livecoins.com.br/feed/"),
            RssFeedSource("Portal do Bitcoin", "https://portaldobitcoin.uol.com.br/feed/")
        )

        val DEFAULT_EN_SOURCES = listOf(
            RssFeedSource("CoinDesk", "https://www.coindesk.com/arc/outboundfeeds/rss/"),
            RssFeedSource("Cointelegraph", "https://cointelegraph.com/rss"),
            RssFeedSource("Decrypt", "https://decrypt.co/feed")
        )

        private val ITEM_REGEX = Regex("""<item\b[^>]*>(.*?)</item>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val ENTRY_REGEX = Regex("""<entry\b[^>]*>(.*?)</entry>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val CDATA_REGEX = Regex("""<!\[CDATA\[(.*?)]]>""", RegexOption.DOT_MATCHES_ALL)
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val MEDIA_URL_REGEX = Regex(
            """<(?:media:content|media:thumbnail|enclosure)\b[^>]*\burl\s*=\s*["']([^"']+)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        private val IMG_SRC_REGEX = Regex(
            """<img\b[^>]*\bsrc\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val ATOM_LINK_HREF_REGEX = Regex(
            """<link\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")

        internal fun isPortugueseLanguage(language: String): Boolean {
            val normalized = language.trim().lowercase(Locale.US)
            return normalized == "pt" || normalized.startsWith("pt-") || normalized.startsWith("pt_")
        }

        internal fun parseFeedXml(
            xml: String,
            defaultSourceName: String
        ): List<RssFeedArticle> {
            if (xml.isBlank()) return emptyList()
            val rssItems = ITEM_REGEX.findAll(xml).map { it.groupValues[1] }.toList()
            val blocks = if (rssItems.isNotEmpty()) {
                rssItems
            } else {
                ENTRY_REGEX.findAll(xml).map { it.groupValues[1] }.toList()
            }

            return blocks.mapNotNull { block ->
                val rawTitle = extractTagText(block, "title")
                val title = cleanPlainText(rawTitle)
                if (title.isBlank()) return@mapNotNull null

                val rawLink = extractTagText(block, "link")
                    ?.takeIf { it.isNotBlank() }
                    ?: ATOM_LINK_HREF_REGEX.find(block)?.groupValues?.getOrNull(1)
                    ?: extractTagText(block, "guid")?.takeIf { it.startsWith("http", ignoreCase = true) }
                val safeUrl = sanitizeHttpsUrl(rawLink) ?: return@mapNotNull null

                val rawDescription = extractTagText(block, "description")
                    ?: extractTagText(block, "summary")
                    ?: ""
                val rawContent = extractTagText(block, "content:encoded")
                    ?: extractTagText(block, "content")
                    ?: rawDescription

                val description = cleanPlainText(rawDescription).ifBlank {
                    cleanPlainText(rawContent).take(260)
                }
                val content = cleanPlainText(rawContent).ifBlank { description }

                val rawImage = extractImageUrl(block, rawDescription, rawContent)
                val safeImage = sanitizeHttpsUrl(rawImage).orEmpty()

                val rawAuthor = extractTagText(block, "dc:creator")
                    ?: extractTagText(block, "source")
                    ?: extractTagText(block, "author")?.let { authorBlock ->
                        extractTagText(authorBlock, "name") ?: authorBlock
                    }
                val author = cleanPlainText(rawAuthor).ifBlank { defaultSourceName }

                val rawDate = extractTagText(block, "pubDate")
                    ?: extractTagText(block, "published")
                    ?: extractTagText(block, "updated")
                    ?: extractTagText(block, "dc:date")
                val (isoDate, epochMillis) = normalizeDate(rawDate)

                RssFeedArticle(
                    author = author,
                    title = title,
                    description = description,
                    url = safeUrl,
                    imageUrl = safeImage,
                    publishedAtIso = isoDate,
                    content = content,
                    publishedAtEpochMillis = epochMillis
                )
            }
        }

        private fun extractTagText(block: String, tagName: String): String? {
            val escaped = Regex.escape(tagName)
            val pattern = Regex(
                """<$escaped(?:\s[^>]*)?>(.*?)</$escaped>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            val raw = pattern.find(block)?.groupValues?.getOrNull(1)?.trim() ?: return null
            val unwrapped = CDATA_REGEX.replace(raw) { it.groupValues[1] }
            return unwrapped.trim()
        }

        private fun extractImageUrl(block: String, rawDescription: String, rawContent: String): String? {
            val mediaMatch = MEDIA_URL_REGEX.find(block)?.groupValues?.getOrNull(1)
            if (!mediaMatch.isNullOrBlank()) return mediaMatch

            val descDecoded = decodeHtmlEntities(rawDescription)
            val descImg = IMG_SRC_REGEX.find(descDecoded)?.groupValues?.getOrNull(1)
            if (!descImg.isNullOrBlank()) return descImg

            val contentDecoded = decodeHtmlEntities(rawContent)
            return IMG_SRC_REGEX.find(contentDecoded)?.groupValues?.getOrNull(1)
        }

        internal fun cleanPlainText(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val unwrapped = CDATA_REGEX.replace(raw) { it.groupValues[1] }
            val decodedOnce = decodeHtmlEntities(unwrapped)
            val noTags = HTML_TAG_REGEX.replace(decodedOnce, " ")
            val decodedTwice = decodeHtmlEntities(noTags)
            return WHITESPACE_REGEX.replace(decodedTwice, " ").trim()
        }

        internal fun decodeHtmlEntities(input: String): String {
            if (!input.contains('&')) return input
            var result = input
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&nbsp;", " ")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace("&rsquo;", "'")
                .replace("&lsquo;", "'")
                .replace("&rdquo;", "\"")
                .replace("&ldquo;", "\"")
                .replace("&hellip;", "...")

            result = NUMERIC_ENTITY_REGEX.replace(result) { match ->
                val codeStr = match.groupValues[1]
                val codePoint = if (codeStr.startsWith("x", ignoreCase = true)) {
                    codeStr.substring(1).toIntOrNull(16)
                } else {
                    codeStr.toIntOrNull(10)
                }
                if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            }
            return result
        }

        internal fun sanitizeHttpsUrl(rawUrl: String?): String? {
            val candidate = decodeHtmlEntities(rawUrl?.trim().orEmpty())
            if (candidate.isBlank()) return null
            val upgraded = if (candidate.startsWith("http://", ignoreCase = true)) {
                "https://" + candidate.substring("http://".length)
            } else {
                candidate
            }
            return try {
                val uri = URI(upgraded)
                val scheme = uri.scheme?.lowercase(Locale.US)
                val host = uri.host
                if (scheme == "https" && !host.isNullOrBlank()) {
                    uri.toASCIIString()
                } else {
                    null
                }
            } catch (_: Throwable) {
                null
            }
        }

        internal fun normalizeDate(rawDate: String?): Pair<String, Long> {
            val trimmed = rawDate?.trim().orEmpty()
            if (trimmed.isEmpty()) return "" to 0L

            val instant: Instant? = runCatching {
                ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            }.getOrNull()
                ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
                ?: runCatching { Instant.parse(trimmed) }.getOrNull()
                ?: runCatching {
                    DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
                        .parse(trimmed, ZonedDateTime::from)
                        .toInstant()
                }.getOrNull()
                ?: runCatching {
                    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
                        .parse(trimmed, OffsetDateTime::from)
                        .toInstant()
                }.getOrNull()

            return if (instant != null) {
                DateTimeFormatter.ISO_INSTANT.format(instant) to instant.toEpochMilli()
            } else {
                trimmed to 0L
            }
        }

        private fun parseFromDateEpochMillis(fromDate: String): Long? {
            val trimmed = fromDate.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull()
        }
    }
}
