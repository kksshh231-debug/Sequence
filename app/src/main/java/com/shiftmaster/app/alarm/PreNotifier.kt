package com.shiftmaster.app.alarm

/**
 * v0.2.0 이식 지점: 알람 전 미리알림.
 * [AlarmCoordinator]가 알람을 다시 예약할 때마다 새 계획 전체를 넘긴다.
 */
fun interface PreNotifier {
    /** 이전 미리알림을 모두 버리고 [plan] 기준으로 다시 잡는다. */
    fun replaceAll(plan: List<AlarmEvent>)

    object None : PreNotifier {
        override fun replaceAll(plan: List<AlarmEvent>) = Unit
    }
}
