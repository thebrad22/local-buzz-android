package com.localbuzz.app.data.datasource.explore

import com.localbuzz.app.core.search.ExploreSearchDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ExploreDataSourceModule {
    @Binds
    @Singleton
    abstract fun bindExploreSearchDataSource(impl: FirestoreExploreSearchDataSource): ExploreSearchDataSource

    @Binds
    @Singleton
    abstract fun bindRecentSearchesStore(impl: AndroidRecentSearchesStore): RecentSearchesStore

    @Binds
    @Singleton
    abstract fun bindExploreDestinationStore(impl: AndroidExploreDestinationStore): ExploreDestinationStore
}
