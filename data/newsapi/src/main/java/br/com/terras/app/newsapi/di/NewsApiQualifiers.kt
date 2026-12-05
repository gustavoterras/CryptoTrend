package br.com.terras.app.newsapi.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class NewsApiClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class NewsApiBaseUrl
