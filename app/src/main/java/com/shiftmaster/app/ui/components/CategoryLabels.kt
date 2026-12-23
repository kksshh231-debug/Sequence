package com.shiftmaster.app.ui.components

import com.shiftmaster.app.R
import com.shiftmaster.app.shift.ShiftCategory

val ShiftCategory.labelRes: Int
    get() = when (this) {
        ShiftCategory.DAY -> R.string.category_day
        ShiftCategory.EVENING -> R.string.category_evening
        ShiftCategory.NIGHT -> R.string.category_night
        ShiftCategory.DUTY -> R.string.category_duty
        ShiftCategory.SPECIAL -> R.string.category_special
        ShiftCategory.STANDBY -> R.string.category_standby
        ShiftCategory.OFF -> R.string.category_off
        ShiftCategory.ANNUAL_LEAVE -> R.string.category_annual
        ShiftCategory.PAID_LEAVE -> R.string.category_paid
    }
