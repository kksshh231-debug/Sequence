package com.shiftmaster.app.alarm

/**
 * v0.2.0 이식 지점: 웨이크미의 상단 고정 알약 오버레이와 이어폰 더블탭 종료.
 * [AlarmService]가 울림 시작/종료 때 호출한다.
 */
interface AlarmOverlay {
    fun show(payload: AlarmPayload)

    fun dismiss()

    object None : AlarmOverlay {
        override fun show(payload: AlarmPayload) = Unit

        override fun dismiss() = Unit
    }
}
