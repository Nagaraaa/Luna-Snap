package me.rhunk.snapenhance.common.config.impl

import me.rhunk.snapenhance.common.config.ConfigContainer

class StreaksReminderConfig : ConfigContainer(hasGlobalState = true) {
    val interval = integer("interval", 1) { inputCheck = { (it.toIntOrNull() ?: 0) > 0 } }
    val remainingHours = integer("remaining_hours", 13) { inputCheck = { (it.toIntOrNull() ?: 0) > 0 } }
    val groupNotifications = boolean("group_notifications", true)
}
