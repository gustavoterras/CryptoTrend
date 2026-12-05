package br.com.terras.app.coins.list.domain

import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.coins.list.data.CoinsRepository
import br.com.terras.app.coins.list.data.model.TrendingCoinItem
import br.com.terras.app.coins.list.data.model.TrendingCoinWrapper
import br.com.terras.app.coins.list.data.model.TrendingCoinsResponse
import br.com.terras.app.coins.list.domain.model.CoinVO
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
}