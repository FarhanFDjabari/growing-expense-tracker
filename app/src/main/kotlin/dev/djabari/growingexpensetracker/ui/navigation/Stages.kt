package dev.djabari.growingexpensetracker.ui.navigation

/** What covers the personal interface. */
internal enum class Cover(val stage: Stage.Name) {
    CHAT(Stage.Name.CHAT), CONNECT(Stage.Name.CONNECT), SETTINGS(Stage.Name.SETTINGS), LAYOUTS(Stage.Name.LAYOUTS), PICK(Stage.Name.PICK),
    ABOUT(Stage.Name.ABOUT), REMINDERS(Stage.Name.REMINDERS), CURRENCIES(Stage.Name.CURRENCIES), CLOUD(Stage.Name.CLOUD),
    PAYMENT_SETTINGS(Stage.Name.PAYMENT_SETTINGS), PAYMENTS(Stage.Name.PAYMENTS), SUMMARY(Stage.Name.SUMMARY),
}

/** What fills the whole screen. [depth] says whether the next one comes from the right or the left. */
internal data class Stage(val name: Name, val depth: Int) {
    enum class Name { WELCOME, CURRENCY, PICK, IMPORT, LAYOUTS, SETTINGS, ABOUT, CHAT, CONNECT, REMINDERS, CURRENCIES, CLOUD, PAYMENT_SETTINGS, PAYMENTS, SUMMARY, INTERFACE }
}

/** Everything that is open, up to what is seen. Back leads down to the first one, and from there out of the app. */
internal fun stages(covers: List<Cover>, imports: Boolean, welcomed: Boolean, hasCurrency: Boolean, hasLayout: Boolean): List<Stage> = buildList {
    add(
        when {
            !hasCurrency -> if (welcomed) Stage(Stage.Name.CURRENCY, 1) else Stage(Stage.Name.WELCOME, 0)
            !hasLayout -> Stage(Stage.Name.PICK, 2)
            else -> Stage(Stage.Name.INTERFACE, 1)
        },
    )
    covers.forEachIndexed { index, cover ->
        val isThere = when {
            // A backup can be restored right at the first start, on a new phone. Everything else needs a currency.
            !hasCurrency -> cover == Cover.CLOUD
            // Without a layout and a key, the chat has nothing to offer, so there is no way back to it.
            else -> hasLayout || cover != Cover.CHAT || covers.getOrNull(index + 1) != Cover.CONNECT
        }
        if (isThere) add(Stage(cover.stage, index + 3))
    }
    if (imports) add(Stage(Stage.Name.IMPORT, covers.size + 3))
}
