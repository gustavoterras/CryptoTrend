package br.com.terras.app.coinbase.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CoinbaseWsUrl

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CoinbaseProductsUrl
