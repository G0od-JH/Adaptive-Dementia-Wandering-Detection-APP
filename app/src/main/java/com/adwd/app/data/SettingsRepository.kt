package com.adwd.app.data

/** 보호자 알림 설정 저장소 (08 설정) */
interface SettingsRepository {
    /** 저장한 적 없으면 기본값 (모두 켜짐) */
    fun alertSettings(guardianId: String): AlertSettings
    fun saveAlertSettings(guardianId: String, settings: AlertSettings)
}

/** 기기 안 저장 구현 */
class LocalSettingsRepository(private val store: KeyValueStore = MemoryStore()) : SettingsRepository {

    private val settings: MutableMap<String, AlertSettings> =
        Rows.decode(store.get(KEY)).filter { it.size >= 4 }.associate {
            it[0] to AlertSettings(it[1] == "1", it[2] == "1", it[3] == "1")
        }.toMutableMap()

    override fun alertSettings(guardianId: String): AlertSettings = settings[guardianId] ?: AlertSettings()

    override fun saveAlertSettings(guardianId: String, settings: AlertSettings) {
        this.settings[guardianId] = settings
        store.put(KEY, Rows.encode(this.settings.map { (id, s) -> listOf(id, s.notifyCaution.bit, s.notifyWarning.bit, s.notifyEmergency.bit) }))
    }

    private companion object {
        const val KEY = "settings"
        val Boolean.bit: String get() = if (this) "1" else "0"
    }
}
