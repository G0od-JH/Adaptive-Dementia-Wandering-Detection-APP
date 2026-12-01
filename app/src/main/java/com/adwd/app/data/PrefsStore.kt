package com.adwd.app.data

import android.content.SharedPreferences

/**
 * 기기 안 저장 (SharedPreferences). 앱을 껐다 켜도 계정·연결·장소·설정·로그인 상태가 남는다.
 * 앱 데이터를 지우거나 앱을 지우면 처음 상태(데모 계정)로 돌아간다.
 */
class PrefsStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun get(key: String): String? = prefs.getString(key, null)

    override fun put(key: String, value: String?) {
        // commit(): 바로 디스크에 씀. 값이 작아서 화면이 멈출 일은 없다
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.commit()
    }
}
