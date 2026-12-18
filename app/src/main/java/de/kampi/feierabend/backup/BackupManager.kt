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

package de.kampi.feierabend.backup

import de.kampi.feierabend.domain.Employer
import de.kampi.feierabend.Graph
import de.kampi.feierabend.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.DayPlace
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.SettingsRepository
import de.kampi.feierabend.data.TimeData
import de.kampi.feierabend.data.TimeRepository
import de.kampi.feierabend.data.WebDavConfig
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.domain.AutoBreakMode
import de.kampi.feierabend.domain.FederalState
import de.kampi.feierabend.domain.HolidayOptions
import de.kampi.feierabend.domain.Reminders
import de.kampi.feierabend.domain.WorkSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Settings in the backup – intentionally WITHOUT WebDAV credentials. */
@Serializable
data class BackupSettings(
    val dailyTargetMinutes: Map<String, Int>,
    val federalState: String,
    val halfDayChristmasEve: Boolean,
    val halfDayNewYearsEve: Boolean,
    val assumptionBavaria: Boolean,
    val corpusChristiRegional: Boolean,
    val augsburgPeaceFestival: Boolean = false,
    val autoBreakMode: String,
    val autoBreakMinutes: Int,
    val autoBreakThresholdMinutes: Int,
    /** Missing in older backups; their break-button fields are ignored on import. */
    val breakPresets: List<Int> = WorkSettings.DEFAULT_BREAK_PRESETS,
    val flexUpperLimitMinutes: Int? = null,
    val flexLowerLimitMinutes: Int? = null,
    val capAtUpperLimit: Boolean = false,
    val employers: List<BackupEmployer> = emptyList(),
    val remindBreak: Boolean = true,
    val remindMaxHours: Boolean = true,
    val remindClockedIn: Boolean = true,
    val remindTargetReached: Boolean = false,
    val remindUpperLimit: Boolean = false,
    val trackWorkPlace: Boolean = true,
    val homeOfficeDays: List<String> = emptyList(),
    val businessTripCreditsTarget: Boolean,
    val vacationDaysPerYear: Double,
    val vacationCarryOverDays: Double,
    val autoCarryOverVacation: Boolean,
    val trackingStart: String,
    val initialBalanceMinutes: Int,
) {
    fun toWorkSettings(): WorkSettings = WorkSettings(
        dailyTargetMinutes = DayOfWeek.entries.associateWith { dailyTargetMinutes[it.name] ?: 0 },
        holidayOptions = HolidayOptions(
            state = FederalState.valueOf(federalState),
            halfDayChristmasEve = halfDayChristmasEve,
            halfDayNewYearsEve = halfDayNewYearsEve,
            assumptionBavaria = assumptionBavaria,
            corpusChristiRegional = corpusChristiRegional,
            augsburgPeaceFestival = augsburgPeaceFestival,
        ),
        autoBreakMode = AutoBreakMode.valueOf(autoBreakMode),
        autoBreakMinutes = autoBreakMinutes,
        autoBreakThresholdMinutes = autoBreakThresholdMinutes,
        breakPresets = WorkSettings.cleanBreakPresets(breakPresets),
        flexUpperLimitMinutes = flexUpperLimitMinutes,
        flexLowerLimitMinutes = flexLowerLimitMinutes,
        capAtUpperLimit = capAtUpperLimit,
        employers = employers.map { Employer(it.name, LocalDate.parse(it.start)) },
        reminders = Reminders(remindBreak, remindMaxHours, remindClockedIn, remindTargetReached, remindUpperLimit),
        trackWorkPlace = trackWorkPlace,
        homeOfficeDays = homeOfficeDays.mapNotNull { n -> DayOfWeek.entries.firstOrNull { it.name == n } }.toSet(),
        businessTripCreditsTarget = businessTripCreditsTarget,
        vacationDaysPerYear = vacationDaysPerYear,
        vacationCarryOverDays = vacationCarryOverDays,
        autoCarryOverVacation = autoCarryOverVacation,
        trackingStart = LocalDate.parse(trackingStart),
        initialBalanceMinutes = initialBalanceMinutes,
    )

    companion object {
        fun from(s: WorkSettings) = BackupSettings(
            dailyTargetMinutes = s.dailyTargetMinutes.mapKeys { it.key.name },
            federalState = s.holidayOptions.state.name,
            halfDayChristmasEve = s.holidayOptions.halfDayChristmasEve,
            halfDayNewYearsEve = s.holidayOptions.halfDayNewYearsEve,
            assumptionBavaria = s.holidayOptions.assumptionBavaria,
            corpusChristiRegional = s.holidayOptions.corpusChristiRegional,
            augsburgPeaceFestival = s.holidayOptions.augsburgPeaceFestival,
            autoBreakMode = s.autoBreakMode.name,
            autoBreakMinutes = s.autoBreakMinutes,
            autoBreakThresholdMinutes = s.autoBreakThresholdMinutes,
            breakPresets = s.breakPresets,
            flexUpperLimitMinutes = s.flexUpperLimitMinutes,
            flexLowerLimitMinutes = s.flexLowerLimitMinutes,
            capAtUpperLimit = s.capAtUpperLimit,
            employers = s.employers.map { BackupEmployer(it.name, it.start.toString()) },
            remindBreak = s.reminders.breakDue,
            remindMaxHours = s.reminders.maxHours,
            remindClockedIn = s.reminders.stillClockedIn,
            remindTargetReached = s.reminders.targetReached,
            remindUpperLimit = s.reminders.upperLimit,
            trackWorkPlace = s.trackWorkPlace,
            homeOfficeDays = s.homeOfficeDays.map { it.name },
            businessTripCreditsTarget = s.businessTripCreditsTarget,
            vacationDaysPerYear = s.vacationDaysPerYear,
            vacationCarryOverDays = s.vacationCarryOverDays,
            autoCarryOverVacation = s.autoCarryOverVacation,
            trackingStart = s.trackingStart.toString(),
            initialBalanceMinutes = s.initialBalanceMinutes,
        )
    }
}

@Serializable
data class BackupEmployer(val name: String, val start: String)

@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = 1,
    val createdAt: String,
    val settings: BackupSettings,
    val work: List<WorkInterval>,
    val breaks: List<BreakInterval>,
    val absences: List<Absence>,
    /** Missing in backups before work places existed. */
    val places: List<DayPlace> = emptyList(),
) {
    companion object {
        const val FORMAT = "feierabend-backup"

        /** Backups made before the app was renamed from OpenStempel can still be restored. */
        const val LEGACY_FORMAT = "openstempel-backup"
        const val PREFIX = "feierabend-"
        const val LEGACY_PREFIX = "openstempel-"

        fun isBackupName(name: String) =
            (name.startsWith(PREFIX) || name.startsWith(LEGACY_PREFIX)) && name.endsWith(".json")
    }
}

class BackupManager(
    private val timeRepo: TimeRepository,
    private val settingsRepo: SettingsRepository,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun export(): ByteArray {
        val data = timeRepo.snapshot()
        val file = BackupFile(
            createdAt = LocalDateTime.now().toString(),
            settings = BackupSettings.from(settingsRepo.current()),
            work = data.work, breaks = data.breaks, absences = data.absences, places = data.places,
        )
        return json.encodeToString(BackupFile.serializer(), file).toByteArray(Charsets.UTF_8)
    }

    suspend fun import(bytes: ByteArray) {
        val file = json.decodeFromString(BackupFile.serializer(), bytes.toString(Charsets.UTF_8))
        require(file.format == BackupFile.FORMAT || file.format == BackupFile.LEGACY_FORMAT) { Graph.texts.get(R.string.backup_not_a_backup) }
        timeRepo.replaceAll(TimeData(file.work, file.breaks, file.absences, file.places))
        settingsRepo.saveWorkSettings(file.settings.toWorkSettings())
    }

    private fun client(c: WebDavConfig) = WebDavClient(c.url, c.username, c.password)

    fun backupFileName(): String =
        BackupFile.PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".json"

    /** Uploads a backup and deletes old ones beyond [WebDavConfig.keepCount]. Returns the file name. */
    suspend fun uploadToWebDav(config: WebDavConfig? = null): String {
        val c = config ?: settingsRepo.currentWebDav()
        require(c.isConfigured) { Graph.texts.get(R.string.backup_webdav_not_set_up) }
        val bytes = export()
        val dav = client(c)
        dav.mkdirs(c.folder)
        val name = backupFileName()
        dav.put("${c.folder}/$name", bytes)
        if (c.keepCount > 0) {
            dav.list(c.folder)
                .filter { it.name.startsWith(BackupFile.PREFIX) && it.name.endsWith(".json") } // only rotate our own files
                .sortedByDescending { it.name } // the timestamp in the name sorts chronologically
                .drop(c.keepCount)
                .forEach { dav.delete("${c.folder}/${it.name}") }
        }
        return name
    }

    suspend fun listWebDavBackups(config: WebDavConfig? = null): List<String> {
        val c = config ?: settingsRepo.currentWebDav()
        return client(c).list(c.folder)
            .map { it.name }
            .filter(BackupFile::isBackupName)
            .sortedByDescending { it.substringAfter('-') } // newest first, old and new names mixed
    }

    suspend fun restoreFromWebDav(name: String, config: WebDavConfig? = null) {
        val c = config ?: settingsRepo.currentWebDav()
        import(client(c).get("${c.folder}/$name"))
    }

    fun testWebDav(c: WebDavConfig) = client(c).test()
}
