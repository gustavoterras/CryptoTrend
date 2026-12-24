package br.com.terras.app.common.settings

import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.defaultMoneyLocale
import br.com.terras.app.common.resolveConvertedAmount
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class AppSettingsTest {

    private var previousCurrency: AppCurrency? = null
    private var previousLanguage: AppLanguage? = null

    @Before
    fun captureRuntime() {
        previousCurrency = AppSettingsRuntime.activeCurrency
        previousLanguage = AppSettingsRuntime.activeLanguage
    }

    @After
    fun restoreRuntime() {
        AppSettingsRuntime.activeCurrency = previousCurrency
        AppSettingsRuntime.activeLanguage = previousLanguage
    }

    @Test
    fun `theme mode fromStorage resolves valid keys and falls back to SYSTEM`() {
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage("system"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorage("LIGHT"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorage("Dark"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage(null))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage("unknown"))
    }

    @Test
    fun `language and currency fromStorage fall back cleanly to device locale when unset`() {
        val ptBr = Locale("pt", "BR")
        assertEquals(AppLanguage.PT, AppLanguage.fromStorage(null, ptBr))
        assertEquals(AppLanguage.EN, AppLanguage.fromStorage(null, Locale.US))
        assertEquals(AppLanguage.EN, AppLanguage.fromStorage("en", ptBr))
        assertEquals(AppLanguage.PT, AppLanguage.fromStorage("PT", Locale.US))

        assertEquals(AppCurrency.BRL, AppCurrency.fromStorage(null, ptBr))
        assertEquals(AppCurrency.USD, AppCurrency.fromStorage(null, Locale.US))
        assertEquals(AppCurrency.USD, AppCurrency.fromStorage("usd", ptBr))
        assertEquals(AppCurrency.BRL, AppCurrency.fromStorage("BRL", Locale.US))
    }

    @Test
    fun `language PT combined with currency USD keeps Portuguese content locale and US money formatting`() {
        AppSettingsRuntime.syncFromState(
            AppSettingsState(
                themeMode = AppThemeMode.DARK,
                language = AppLanguage.PT,
                currency = AppCurrency.USD
            )
        )

        assertEquals("pt", defaultContentLocale().language)
        assertEquals("usd", currentVsCurrency())
        assertEquals(Locale.US, defaultMoneyLocale())
    }

    @Test
    fun `language EN combined with currency BRL keeps English content locale and Brazilian Real money formatting`() {
        AppSettingsRuntime.syncFromState(
            AppSettingsState(
                themeMode = AppThemeMode.LIGHT,
                language = AppLanguage.EN,
                currency = AppCurrency.BRL
            )
        )

        assertEquals("en", defaultContentLocale().language)
        assertEquals("brl", currentVsCurrency())
        assertEquals(Locale("pt", "BR"), defaultMoneyLocale())
    }

    @Test
    fun `resolveConvertedAmount converts between usd and brl accurately when FX rate is valid`() {
        val (brlAmount, brlCurrency) = resolveConvertedAmount(
            amount = 1_000.0,
            storedVsCurrency = "usd",
            targetVsCurrency = "brl",
            usdToBrlRate = 5.5
        )
        assertEquals(5_500.0, brlAmount, 1e-6)
        assertEquals("brl", brlCurrency)

        val (usdAmount, usdCurrency) = resolveConvertedAmount(
            amount = 5_000.0,
            storedVsCurrency = "BRL",
            targetVsCurrency = "USD",
            usdToBrlRate = 5.0
        )
        assertEquals(1_000.0, usdAmount, 1e-6)
        assertEquals("usd", usdCurrency)

        val (sameAmount, sameCurrency) = resolveConvertedAmount(
            amount = 250.0,
            storedVsCurrency = "brl",
            targetVsCurrency = "brl",
            usdToBrlRate = 5.0
        )
        assertEquals(250.0, sameAmount, 1e-6)
        assertEquals("brl", sameCurrency)
    }

    @Test
    fun `resolveConvertedAmount falls back safely to stored currency when FX rate is missing or invalid`() {
        listOf(null, 0.0, -2.5, Double.NaN, Double.POSITIVE_INFINITY).forEach { badRate ->
            val (amount, currency) = resolveConvertedAmount(
                amount = 100.0,
                storedVsCurrency = "usd",
                targetVsCurrency = "brl",
                usdToBrlRate = badRate
            )
            assertEquals(100.0, amount, 1e-6)
            assertEquals("usd", currency)
        }
    }

    @Test
    fun `trading quote fromStorage resolves USDT and USDC and defaults to USDT`() {
        assertEquals(AppTradingQuote.USDT, AppTradingQuote.fromStorage("usdt"))
        assertEquals(AppTradingQuote.USDC, AppTradingQuote.fromStorage("USDC"))
        assertEquals(AppTradingQuote.USDC, AppTradingQuote.fromStorage(" usdc "))
        assertEquals(AppTradingQuote.USDT, AppTradingQuote.fromStorage(null))
        assertEquals(AppTradingQuote.USDT, AppTradingQuote.fromStorage("brl"))
    }
}
