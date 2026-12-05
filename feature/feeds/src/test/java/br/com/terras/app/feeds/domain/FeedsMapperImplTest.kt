package br.com.terras.app.feeds.domain

import br.com.terras.app.feeds.mockArticleVOStub
import br.com.terras.app.feeds.mockFeedsResponseStub
import org.junit.Assert
import org.junit.Before
import org.junit.Test

class FeedsMapperImplTest {

    private lateinit var feedsMapper: FeedsMapper

    @Before
    fun setup() {
        feedsMapper = FeedsMapperImpl()
    }

    @Test
    fun `WHEN toFeeds is called THEN feeds are mapped correctly`() {
        val result = feedsMapper.toFeeds(mockFeedsResponseStub.articles)

        result.first().run {
            Assert.assertEquals(author, mockArticleVOStub.author)
            Assert.assertEquals(title, mockArticleVOStub.title)
            Assert.assertEquals(description, mockArticleVOStub.description)
            Assert.assertEquals(url, mockArticleVOStub.url)
            Assert.assertEquals(urlToImage, mockArticleVOStub.urlToImage)
            Assert.assertEquals(publishedAt, mockArticleVOStub.publishedAt)
            Assert.assertEquals(content, mockArticleVOStub.content)
        }
    }

    @Test
    fun `WHEN article has unsafe URL scheme THEN mapper strips url and urlToImage`() {
        val malicious = br.com.terras.app.feeds.data.model.Article(
            author = "author",
            title = "title",
            description = "desc",
            url = "javascript:alert(1)",
            urlToImage = "file:///data/data/br.com.terras.app.cryptotrend/shared_prefs/prefs.xml",
            publishedAt = "2026-12-04",
            content = "body"
        )

        val mapped = feedsMapper.toFeeds(listOf(malicious)).single()
        Assert.assertEquals("", mapped.url)
        Assert.assertEquals("", mapped.urlToImage)
    }
}