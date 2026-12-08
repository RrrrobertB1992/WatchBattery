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

    /** DataItem with the watch's per-app battery estimate (sent about once an hour). */
    const val PATH_USAGE = "/usage"

    const val KEY_USAGE_NAMES = "usageNames"      // String[] app labels, biggest first
    const val KEY_USAGE_MAH = "usageMah"          // Float[] estimated mAh per app, same order
    const val KEY_USAGE_CAPACITY = "usageCap"     // Float, battery capacity in mAh
    const val KEY_USAGE_DRAIN = "usageDrain"      // Float, total drain since last charge in mAh
    const val KEY_USAGE_TIME = "usageTime"        // Long, epoch millis
}
