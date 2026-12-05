package br.com.terras.app.rssfeeds

import org.junit.Assert
import org.junit.Test

class CryptoRssFeedsServiceTest {

    @Test
    fun `parseFeedXml extracts RSS 2_0 fields strips HTML cleans CDATA and normalizes RFC-1123 dates`() {
        val rssXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <title>Cointelegraph Brasil</title>
                <item>
                  <title><![CDATA[Bitcoin supera marca histórica &amp; bate recorde]]></title>
                  <link>http://cointelegraph.com.br/news/bitcoin-recorde</link>
                  <dc:creator><![CDATA[Redação Cripto]]></dc:creator>
                  <pubDate>Thu, 26 Nov 2026 14:30:00 +0000</pubDate>
                  <media:content url="https://images.cointelegraph.com/btc.jpg" medium="image" />
                  <description><![CDATA[<p>O <b>Bitcoin</b> atingiu nova máxima no mercado global.</p>]]></description>
                </item>
                <item>
                  <title>Unsafe Link Article</title>
                  <link>javascript:alert(1)</link>
                  <description>Should be dropped</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val articles = CryptoRssFeedsServiceImpl.parseFeedXml(rssXml, "Cointelegraph Brasil")

        Assert.assertEquals(1, articles.size)
        val first = articles.first()
        Assert.assertEquals("Redação Cripto", first.author)
        Assert.assertEquals("Bitcoin supera marca histórica & bate recorde", first.title)
        Assert.assertEquals("https://cointelegraph.com.br/news/bitcoin-recorde", first.url)
        Assert.assertEquals("https://images.cointelegraph.com/btc.jpg", first.imageUrl)
        Assert.assertEquals("O Bitcoin atingiu nova máxima no mercado global.", first.description)
        Assert.assertEquals("2026-11-26T14:30:00Z", first.publishedAtIso)
        Assert.assertTrue(first.publishedAtEpochMillis > 0L)
    }

    @Test
    fun `parseFeedXml extracts Atom entries and fallback img src from HTML description`() {
        val atomXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Solana ecosystem surges</title>
                <link rel="alternate" href="https://decrypt.co/solana-surges" />
                <author><name>Decrypt Staff</name></author>
                <published>2026-11-27T09:15:00Z</published>
                <summary type="html">&lt;img src="https://cdn.decrypt.co/sol.png" /&gt; Solana TVL climbs sharply.</summary>
              </entry>
            </feed>
        """.trimIndent()

        val articles = CryptoRssFeedsServiceImpl.parseFeedXml(atomXml, "Decrypt")

        Assert.assertEquals(1, articles.size)
        val entry = articles.first()
        Assert.assertEquals("Decrypt Staff", entry.author)
        Assert.assertEquals("Solana ecosystem surges", entry.title)
        Assert.assertEquals("https://decrypt.co/solana-surges", entry.url)
        Assert.assertEquals("https://cdn.decrypt.co/sol.png", entry.imageUrl)
        Assert.assertEquals("Solana TVL climbs sharply.", entry.description)
        Assert.assertEquals("2026-11-27T09:15:00Z", entry.publishedAtIso)
    }

    @Test
    fun `isPortugueseLanguage distinguishes pt and pt-BR from en locales`() {
        Assert.assertTrue(CryptoRssFeedsServiceImpl.isPortugueseLanguage("pt"))
        Assert.assertTrue(CryptoRssFeedsServiceImpl.isPortugueseLanguage("pt-BR"))
        Assert.assertTrue(CryptoRssFeedsServiceImpl.isPortugueseLanguage("pt_BR"))
        Assert.assertFalse(CryptoRssFeedsServiceImpl.isPortugueseLanguage("en"))
        Assert.assertFalse(CryptoRssFeedsServiceImpl.isPortugueseLanguage("en-US"))
    }

    @Test
    fun `sanitizeHttpsUrl upgrades http rejects dangerous schemes and preserves valid https`() {
        Assert.assertEquals(
            "https://example.com/news?a=1&b=2",
            CryptoRssFeedsServiceImpl.sanitizeHttpsUrl("http://example.com/news?a=1&amp;b=2")
        )
        Assert.assertNull(CryptoRssFeedsServiceImpl.sanitizeHttpsUrl("javascript:alert(1)"))
        Assert.assertNull(CryptoRssFeedsServiceImpl.sanitizeHttpsUrl("file:///etc/passwd"))
        Assert.assertNull(CryptoRssFeedsServiceImpl.sanitizeHttpsUrl(""))
    }
}
