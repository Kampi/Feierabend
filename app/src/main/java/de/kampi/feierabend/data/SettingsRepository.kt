/*
 * Feierabend – Zeiterfassung & Gleitzeit
 * Copyright (C) 2026 Daniel Kampert
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of
 * the GNU General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version. See LICENSE for details.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package de.kampi.feierabend.data

import de.kampi.feierabend.domain.Employer
import androidx.annotation.StringRes
import de.kampi.feierabend.R
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import de.kampi.feierabend.domain.AutoBreakMode
import de.kampi.feierabend.domain.FederalState
import de.kampi.feierabend.domain.HolidayOptions
import de.kampi.feierabend.domain.Reminders
import de.kampi.feierabend.domain.WorkSettings
import java.time.DayOfWeek
import java.time.LocalDate

enum class AutoBackupInterval(@StringRes val label: Int, val days: Long) {
    OFF(R.string.backup_interval_off, 0), DAILY(R.string.backup_interval_daily, 1), WEEKLY(R.string.backup_interval_weekly, 7)
}

/**
 * WebDAV settings. [password] is only filled for internal use (backup/restore) via
 * [SettingsRepository.currentWebDav]; the UI flow [SettingsRepository.webDav] never
 * contains it and only exposes [hasPassword].
 */
data class WebDavConfig(
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val hasPassword: Boolean = false,
    val folder: String = "Feierabend",
    val interval: AutoBackupInterval = AutoBackupInterval.OFF,
    val keepCount: Int = 10,
) {
    val isConfigured: Boolean get() = url.isNotBlank()
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object K {
        fun target(d: DayOfWeek) = intPreferencesKey("target_${d.name}")
        val state = stringPreferencesKey("state")
        val halfXmas = booleanPreferencesKey("half_xmas")
        val halfNye = booleanPreferencesKey("half_nye")
        val assumptionBy = booleanPreferencesKey("assumption_by")
        val corpusRegional = booleanPreferencesKey("corpus_regional")
        val augsburg = booleanPreferencesKey("augsburg")
        val autoBreakMode = stringPreferencesKey("auto_break_mode")
        val autoBreakMinutes = intPreferencesKey("auto_break_minutes")
        val autoBreakThreshold = intPreferencesKey("auto_break_threshold")
        /** Comma-separated minutes, e.g. "15,30,45"; "" = no presets. */
        val breakPresets = stringPreferencesKey("break_presets")
        val tripCredit = booleanPreferencesKey("trip_credit")
        val vacationDays = doublePreferencesKey("vacation_days")
        val vacationCarry = doublePreferencesKey("vacation_carry")
        val vacationAutoCarry = booleanPreferencesKey("vacation_auto_carry")
        val trackingStart = longPreferencesKey("tracking_start")
        val initialBalance = intPreferencesKey("initial_balance")
        val flexUpper = intPreferencesKey("flex_upper_limit") // absent = no limit
        val flexLower = intPreferencesKey("flex_lower_limit")
        val flexCap = booleanPreferencesKey("flex_cap_at_limit")
        /** One employer per line: "yyyy-MM-dd|name". */
        val employers = stringPreferencesKey("employers")
        val remindBreak = booleanPreferencesKey("remind_break")
        val remindMaxHours = booleanPreferencesKey("remind_max_hours")
        val remindClockedIn = booleanPreferencesKey("remind_clocked_in")
        val davUrl = stringPreferencesKey("dav_url")
        val davUser = stringPreferencesKey("dav_user")
        /** Legacy plaintext key – only read once for migration, then removed. */
        val davPassLegacy = stringPreferencesKey("dav_pass")
        /** Password encrypted with [SecretCipher] (Android Keystore). */
        val davPassEnc = stringPreferencesKey("dav_pass_enc")
        val davFolder = stringPreferencesKey("dav_folder")
        val davInterval = stringPreferencesKey("dav_interval")
        val davKeep = intPreferencesKey("dav_keep")
    }

    private inline fun <reified E : Enum<E>> enumOr(value: String?, default: E): E =
        value?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

    val workSettings: Flow<WorkSettings> = context.dataStore.data.map { p ->
        val d = WorkSettings()
        WorkSettings(
            dailyTargetMinutes = DayOfWeek.entries.associateWith { p[K.target(it)] ?: d.dailyTargetMinutes.getValue(it) },
            holidayOptions = HolidayOptions(
                state = enumOr(p[K.state], FederalState.NW),
                halfDayChristmasEve = p[K.halfXmas] ?: true,
                halfDayNewYearsEve = p[K.halfNye] ?: true,
                assumptionBavaria = p[K.assumptionBy] ?: false,
                corpusChristiRegional = p[K.corpusRegional] ?: false,
                augsburgPeaceFestival = p[K.augsburg] ?: false,
            ),
            autoBreakMode = enumOr(p[K.autoBreakMode], d.autoBreakMode),
            autoBreakMinutes = p[K.autoBreakMinutes] ?: d.autoBreakMinutes,
            autoBreakThresholdMinutes = p[K.autoBreakThreshold] ?: d.autoBreakThresholdMinutes,
            breakPresets = p[K.breakPresets]
                ?.let { v -> WorkSettings.cleanBreakPresets(v.split(',').mapNotNull { it.trim().toIntOrNull() }) }
                ?: d.breakPresets,
            businessTripCreditsTarget = p[K.tripCredit] ?: d.businessTripCreditsTarget,
            vacationDaysPerYear = p[K.vacationDays] ?: d.vacationDaysPerYear,
            vacationCarryOverDays = p[K.vacationCarry] ?: d.vacationCarryOverDays,
            autoCarryOverVacation = p[K.vacationAutoCarry] ?: d.autoCarryOverVacation,
            trackingStart = p[K.trackingStart]?.let(LocalDate::ofEpochDay) ?: d.trackingStart,
            initialBalanceMinutes = p[K.initialBalance] ?: d.initialBalanceMinutes,
            flexUpperLimitMinutes = p[K.flexUpper],
            flexLowerLimitMinutes = p[K.flexLower],
            capAtUpperLimit = p[K.flexCap] ?: d.capAtUpperLimit,
            employers = p[K.employers].orEmpty().lines().mapNotNull { line ->
                val (date, name) = line.split('|', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                runCatching { Employer(name, LocalDate.parse(date)) }.getOrNull()
            },
            reminders = Reminders(
                breakDue = p[K.remindBreak] ?: d.reminders.breakDue,
                maxHours = p[K.remindMaxHours] ?: d.reminders.maxHours,
                stillClockedIn = p[K.remindClockedIn] ?: d.reminders.stillClockedIn,
            ),
        )
    }

    /** WebDAV settings for the UI – WITHOUT the password. */
    val webDav: Flow<WebDavConfig> = context.dataStore.data.map { p ->
        WebDavConfig(
            url = p[K.davUrl] ?: "",
            username = p[K.davUser] ?: "",
            hasPassword = p[K.davPassEnc] != null,
            folder = p[K.davFolder] ?: "Feierabend",
            interval = enumOr(p[K.davInterval], AutoBackupInterval.OFF),
            keepCount = p[K.davKeep] ?: 10,
        )
    }

    suspend fun current(): WorkSettings = workSettings.first()
    /** Full WebDAV settings including the decrypted password (for backup/restore only). */
    suspend fun currentWebDav(): WebDavConfig = webDav.first().copy(password = storedPassword())

    /** Decrypted WebDAV password, or "" if none is stored or it cannot be decrypted. */
    suspend fun storedPassword(): String =
        context.dataStore.data.first()[K.davPassEnc]?.let(SecretCipher::decrypt) ?: ""

    /**
     * Persists the tracking start on first launch: the install day, so a fresh install
     * does not start with a deficit for the days of the month before it.
     */
    suspend fun ensureInitialized() {
        context.dataStore.edit { p ->
            if (p[K.trackingStart] == null) p[K.trackingStart] = LocalDate.now().toEpochDay()
            // Migrate a plaintext password from older builds and delete it
            p[K.davPassLegacy]?.let { legacy ->
                if (legacy.isNotEmpty()) p[K.davPassEnc] = SecretCipher.encrypt(legacy)
                p.remove(K.davPassLegacy)
            }
        }
    }

    suspend fun saveWorkSettings(s: WorkSettings) {
        context.dataStore.edit { p ->
            s.dailyTargetMinutes.forEach { (day, min) -> p[K.target(day)] = min }
            p[K.state] = s.holidayOptions.state.name
            p[K.halfXmas] = s.holidayOptions.halfDayChristmasEve
            p[K.halfNye] = s.holidayOptions.halfDayNewYearsEve
            p[K.assumptionBy] = s.holidayOptions.assumptionBavaria
            p[K.corpusRegional] = s.holidayOptions.corpusChristiRegional
            p[K.augsburg] = s.holidayOptions.augsburgPeaceFestival
            p[K.autoBreakMode] = s.autoBreakMode.name
            p[K.autoBreakMinutes] = s.autoBreakMinutes
            p[K.autoBreakThreshold] = s.autoBreakThresholdMinutes
            p[K.breakPresets] = s.breakPresets.joinToString(",")
            p[K.tripCredit] = s.businessTripCreditsTarget
            p[K.vacationDays] = s.vacationDaysPerYear
            p[K.vacationCarry] = s.vacationCarryOverDays
            p[K.vacationAutoCarry] = s.autoCarryOverVacation
            p[K.trackingStart] = s.trackingStart.toEpochDay()
            p[K.initialBalance] = s.initialBalanceMinutes
            s.flexUpperLimitMinutes?.let { p[K.flexUpper] = it } ?: p.remove(K.flexUpper)
            s.flexLowerLimitMinutes?.let { p[K.flexLower] = it } ?: p.remove(K.flexLower)
            p[K.flexCap] = s.capAtUpperLimit
            p[K.employers] = s.employers.joinToString("\n") { "${it.start}|${it.name.replace('\n', ' ')}" }
            p[K.remindBreak] = s.reminders.breakDue
            p[K.remindMaxHours] = s.reminders.maxHours
            p[K.remindClockedIn] = s.reminders.stillClockedIn
        }
    }

    /**
     * Saves the WebDAV settings. [newPassword]: null keeps the stored password,
     * "" removes it, anything else replaces it (stored encrypted only).
     */
    suspend fun saveWebDav(c: WebDavConfig, newPassword: String? = null) {
        val encrypted = newPassword?.takeIf { it.isNotEmpty() }?.let(SecretCipher::encrypt)
        context.dataStore.edit { p ->
            p[K.davUrl] = c.url.trim()
            p[K.davUser] = c.username
            when {
                newPassword == null -> Unit
                encrypted == null -> p.remove(K.davPassEnc)
                else -> p[K.davPassEnc] = encrypted
            }
            p.remove(K.davPassLegacy)
            p[K.davFolder] = c.folder.trim().trim('/')
            p[K.davInterval] = c.interval.name
            p[K.davKeep] = c.keepCount
        }
    }
}
