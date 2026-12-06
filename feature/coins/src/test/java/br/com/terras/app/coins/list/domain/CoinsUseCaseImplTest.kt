package br.com.terras.app.coins.list.domain

import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.coins.list.data.CoinsRepository
import br.com.terras.app.coins.list.data.model.RwaDetailResponse
import br.com.terras.app.coins.list.data.model.RwaMarketResponse
import br.com.terras.app.coins.list.data.model.TrendingCoinItem
import br.com.terras.app.coins.list.data.model.TrendingCoinWrapper
import br.com.terras.app.coins.list.data.model.TrendingCoinsResponse
import br.com.terras.app.coins.list.domain.model.CoinVO
import br.com.terras.app.coins.list.domain.model.RwaDetailVO
import br.com.terras.app.coins.list.domain.model.RwaVO
import br.com.terras.app.coins.mockCoinsListResponseStub
import br.com.terras.app.coins.mockCoinsVOListStub
import br.com.terras.app.coins.mockGlobalMarketResponseStub
import br.com.terras.app.coins.mockGlobalMarketVOStub
import br.com.terras.app.coins.mockTrendingCoinsResponseStub
import br.com.terras.app.dsm.ui.component.TrendColor
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoinsUseCaseImplTest {
    private val repository: CoinsRepository = mockk(relaxed = true)
    private val mapper: CoinsMapper = mockk(relaxed = true)

    private lateinit var useCase: CoinsUseCase

    @get:Rule
    val mainRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @Before
    fun setup() {
        useCase = CoinsUseCaseImpl(repository, mapper)
    }

    @Test
    fun `WHEN getCoins is called THEN it should return a list of coins`() = runTest {
        coEvery {
            repository.getCoins()
        } returns Result.success(mockCoinsListResponseStub)

        every {
            mapper.toCoins(mockCoinsListResponseStub)
        } returns mockCoinsVOListStub

        val result = useCase.getCoins()

        Assert.assertEquals(result, Result.success(mockCoinsVOListStub))
    }

    @Test
    fun `WHEN getTrendingCoins is called THEN maps trending response directly without extra API calls`() = runTest {
        coEvery {
            repository.getTrendingCoins()
        } returns Result.success(mockTrendingCoinsResponseStub)

        every {
            mapper.toTrendingCoins(mockTrendingCoinsResponseStub)
        } returns mockCoinsVOListStub

        val result = useCase.getTrendingCoins()

        coVerify(exactly = 1) { repository.getTrendingCoins() }
        Assert.assertEquals(Result.success(mockCoinsVOListStub), result)
    }

    @Test
    fun `WHEN getCoins is called with page 2 THEN requests page 2 from repository`() = runTest {
        coEvery { repository.getCoins(page = 2) } returns Result.success(mockCoinsListResponseStub)
        every { mapper.toCoins(mockCoinsListResponseStub) } returns mockCoinsVOListStub

        val result = useCase.getCoins(page = 2)

        coVerify(exactly = 1) { repository.getCoins(page = 2) }
        Assert.assertEquals(Result.success(mockCoinsVOListStub), result)
    }

    @Test
    fun `WHEN getTrendingCoins is called for page 2 THEN returns empty list without calling repository`() = runTest {
        val page2Result = useCase.getTrendingCoins(page = 2)

        coVerify(exactly = 0) { repository.getTrendingCoins() }
        coVerify(exactly = 0) { repository.getTrendingCoins(any()) }
        Assert.assertEquals(Result.success(emptyList<CoinVO>()), page2Result)
    }

    @Test
    fun `WHEN getGlobalMarketData is called THEN maps repository response to GlobalMarketVO`() = runTest {
        coEvery { repository.getGlobalMarketData(forceRefresh = false) } returns Result.success(mockGlobalMarketResponseStub)
        every { mapper.toGlobalMarket(mockGlobalMarketResponseStub) } returns mockGlobalMarketVOStub

        val result = useCase.getGlobalMarketData()

        Assert.assertEquals(Result.success(mockGlobalMarketVOStub), result)
    }

    @Test
    fun `WHEN getTrendingCoins runs in pt-BR with FX rate THEN converts via CurrencyDisplayConfig`() = runTest {
        val originalLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("pt", "BR"))
            val fxService: UsdFxRateService = mockk()
            val realMapper = CoinsMapperImpl()
            val fxUseCase = CoinsUseCaseImpl(repository, realMapper, fxService)
            coEvery { repository.getTrendingCoins() } returns Result.success(mockTrendingCoinsResponseStub)
            coEvery { fxService.resolveUsdToQuoteRate("brl") } returns 5.5

            val result = fxUseCase.getTrendingCoins(page = 1)

            val item = result.getOrThrow().single()
            Assert.assertEquals("BRL", item.quoteCurrencyCode)
            Assert.assertEquals(550.0, item.rawPrice, 0.001)
            Assert.assertTrue(item.price.contains("R$"))
        } finally {
            java.util.Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `WHEN getRwaMarkets runs in pt-BR and FX rate is unavailable THEN falls back safely to USD`() = runTest {
        val originalLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("pt", "BR"))
            val fxService: UsdFxRateService = mockk()
            val realMapper = CoinsMapperImpl()
            val fxUseCase = CoinsUseCaseImpl(repository, realMapper, fxService)
            val rwas = listOf(RwaMarketResponse(id = "gold", symbol = "xau", name = "Gold", flatCurrentPrice = 2000.0))
            coEvery { repository.getRwaMarkets(page = 1, assetType = null, forceRefresh = false) } returns Result.success(rwas)
            coEvery { fxService.resolveUsdToQuoteRate("brl") } returns null

            val result = fxUseCase.getRwaMarkets(page = 1)

            val item = result.getOrThrow().single()
            Assert.assertEquals("USD", item.quoteCurrencyCode)
            Assert.assertEquals(2000.0, item.rawPrice, 0.001)
            Assert.assertTrue(item.price.contains("$"))
        } finally {
            java.util.Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `WHEN getCachedRwaMarkets runs in pt-BR with cached FX rate THEN converts cached snapshot without network`() = runTest {
        val originalLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("pt", "BR"))
            val fxService: UsdFxRateService = mockk()
            val realMapper = CoinsMapperImpl()
            val fxUseCase = CoinsUseCaseImpl(repository, realMapper, fxService)
            val rwas = listOf(RwaMarketResponse(id = "gold", symbol = "xau", name = "Gold", flatCurrentPrice = 2000.0))
            coEvery { repository.getCachedRwaMarkets(page = 1, assetType = null) } returns rwas
            coEvery { fxService.getCachedUsdToQuoteRate("brl") } returns 5.2

            val result = fxUseCase.getCachedRwaMarkets(page = 1)!!

            val item = result.single()
            Assert.assertEquals("BRL", item.quoteCurrencyCode)
            Assert.assertEquals(10_400.0, item.rawPrice, 0.001)
            coVerify(exactly = 0) { fxService.resolveUsdToQuoteRate(any()) }
        } finally {
            java.util.Locale.setDefault(originalLocale)
        }
    }
}