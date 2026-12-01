package com.adwd.app.data

/** 보호자 알림 설정 저장소 (08 설정) */
interface SettingsRepository {
    /** 저장한 적 없으면 기본값 (모두 켜짐) */
    fun alertSettings(guardianId: String): AlertSettings
    fun saveAlertSettings(guardianId: String, settings: AlertSettings)
}

class InMemorySettingsRepository : SettingsRepository {
    private val settings = mutableMapOf<String, AlertSettings>()

    override fun alertSettings(guardianId: String): AlertSettings = settings[guardianId] ?: AlertSettings()

    override fun saveAlertSettings(guardianId: String, settings: AlertSettings) {
        this.settings[guardianId] = settings
    }
}
