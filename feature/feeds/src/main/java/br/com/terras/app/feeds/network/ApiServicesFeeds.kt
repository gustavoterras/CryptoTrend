package br.com.terras.app.feeds.network

import br.com.terras.app.feeds.data.model.Article
import br.com.terras.app.feeds.data.model.FeedsResponse
import br.com.terras.app.rssfeeds.CryptoRssFeedsService

class ApiServicesFeeds(
    private val rssFeedsService: CryptoRssFeedsService
) {

    suspend fun getFeeds(
        query: String,
        fromDate: String,
        language: String
    ): FeedsResponse {
        val articles = rssFeedsService.fetchFeeds(
            query = query,
            fromDate = fromDate,
            language = language
        ).map { item ->
            Article(
                author = item.author,
                title = item.title,
                description = item.description,
                url = item.url,
                urlToImage = item.imageUrl,
                publishedAt = item.publishedAtIso,
                content = item.content
            )
        }
        return FeedsResponse(articles = articles)
    }
}