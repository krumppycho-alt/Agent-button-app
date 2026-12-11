package com.krumppy.agentbutton

import android.app.Activity
import android.os.Bundle

/** 위젯/바로가기 → 이 화면이 잠깐 떴다가 대상 앱을 열고 바로 닫힌다 */
class TriggerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_BUTTON_ID) ?: intent.data?.lastPathSegment
        val b = ButtonStore.get(this, id)
        if (b == null) {
            Trigger.toast(this, "버튼을 찾을 수 없어요. 앱에서 다시 설정해 주세요")
        } else {
            Trigger.fire(this, b)
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_BUTTON_ID = "button_id"
    }
}
