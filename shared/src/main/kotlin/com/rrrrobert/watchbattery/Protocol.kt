package com.rrrrobert.watchbattery

/** Wire format shared by the phone and watch apps (compiled into both). */
object Protocol {
    /** DataItem the watch writes; the phone listens for changes on it. */
    const val PATH_BATTERY = "/battery"

    /** Message the phone sends to ask the watch to push a fresh reading. */
    const val PATH_REQUEST = "/battery/request"

    const val KEY_PERCENT = "percent"     // Int 0..100
    const val KEY_CHARGING = "charging"   // Boolean
    const val KEY_TIME = "time"           // Long, epoch millis on the watch (also forces a "change" every push)
}
