package com.mottube.watch

import com.metrolist.shared.settings.Settings
import com.mottube.watch.playback.WatchRelatedQueue
import com.mottube.watch.source.InnerTubeWatchSource
import com.mottube.watch.source.WatchSource
import com.mottube.watch.store.SqliteWatchStore
import com.mottube.watch.store.WatchFollowing
import com.mottube.watch.store.WatchHome
import com.mottube.watch.store.WatchStore
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val watchModule =
    module {
        single<WatchSource> { InnerTubeWatchSource(get(), accountAllowed = { Settings.shared.watchUsesAccount }) }
        single { SqliteWatchStore(androidContext()) }
        single<WatchStore> { get<SqliteWatchStore>() }
        single { WatchFollowing(get(), get()) }
        single { WatchHome(get(), get()) }
        single {
            val source = get<WatchSource>()
            WatchRelatedQueue(details = source::details, moreRelated = source::moreRelated)
        }

        viewModel { WatchHomeViewModel(get(), get()) }
        viewModel { WatchSearchViewModel(get()) }
        viewModel { params -> WatchChannelViewModel(params.get(), get(), get()) }
        viewModel { params -> WatchPlaylistViewModel(params.get(), get()) }
        viewModel { params -> WatchDetailsViewModel(params.get(), get(), get()) }
    }
