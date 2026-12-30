package dev.djabari.growingexpensetracker

import dev.djabari.growingexpensetracker.spec.Feature

/** What something outside the app can open in it, such as a reminder or an assistant. A [feature] is wherever the layout has it. */
enum class Destination(val feature: Feature? = null) {
    HISTORY(Feature.HISTORY),
    BILLS(Feature.BILLS),
    BUDGETS(Feature.BUDGETS),
    ACCOUNTS(Feature.SOURCES),
    LOANS(Feature.LOANS),
    CHARTS(Feature.NET_WORTH),
    CATEGORIES(Feature.CATEGORIES),
    PAYMENTS_TO_CHECK,
    SETTINGS,
    REMINDERS,
    CURRENCIES,
    PAYMENT_NOTIFICATIONS,
}
