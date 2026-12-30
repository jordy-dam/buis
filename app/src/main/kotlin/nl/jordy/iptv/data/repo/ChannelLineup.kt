package nl.jordy.iptv.data.repo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.profile.ProfileRepository
import javax.inject.Inject
import javax.inject.Singleton

/** "Alle zenders": every channel of the profile's countries once. Empty when the profile picked no country. */
@Singleton
class ChannelLineup @Inject constructor(db: AppDatabase, profiles: ProfileRepository) {
    /** Shared, so the player gets the list Live TV already worked out instead of making a channel wait for it. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val channels: Flow<List<LineupChannel>> = profiles.prefs.map { it.preferredCountries to it.hideAdult }.distinctUntilChanged()
        .flatMapLatest { (countries, hideAdult) ->
            if (countries.isEmpty()) flowOf(emptyList())
            else db.catalog().lineupRows(countries.sorted(), hideAdult).distinctUntilChanged().conflate().map { ChannelMerge.lineup(it) }
        }.flowOn(Dispatchers.Default)
        .shareIn(CoroutineScope(SupervisorJob() + Dispatchers.Default), SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    companion object {
        /** The channels of one theme; "" is all of them. */
        fun List<LineupChannel>.of(theme: String) = if (theme.isEmpty()) this else filter { theme in it.themes }
    }
}
