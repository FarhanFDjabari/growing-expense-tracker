package dev.djabari.growingexpensetracker

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.view.ContextThemeWrapper
import androidx.annotation.StringRes
import androidx.core.content.edit

/**
 * The languages the app is translated into, each with the name it has in itself.
 *
 * From Android 13 on, the phone keeps the choice, and also offers it in its own settings. Before that, the app does. Nothing
 * needs to be done for a screen, but a context that isn't one has to go through [localized].
 */
enum class Language(val tag: String, val ownName: String) {
    ENGLISH("en", "English"),
    INDONESIAN("id", "Bahasa Indonesia"),
    ;

    companion object {
        private const val STORE = "language"
        private const val TAG = "tag"
        private val phoneKeepsIt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        private fun stored(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

        /** Null means that of the phone. */
        fun chosen(context: Context): Language? {
            val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag()
            } else stored(context).getString(TAG, null)
            return entries.find { tag?.substringBefore('-') == it.tag }
        }

        /** The one the texts are in now, whoever chose it. */
        fun shown(context: Context): Language = context.getString(R.string.language_tag).let { tag -> entries.first { it.tag == tag } }

        /** Starts [activity] again in the [new] language. Null follows the phone. */
        fun choose(activity: Activity, new: Language?) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.getSystemService(LocaleManager::class.java).applicationLocales = new?.let { LocaleList.forLanguageTags(it.tag) } ?: LocaleList.getEmptyLocaleList()
                return
            }
            stored(activity).edit(commit = true) { if (new == null) remove(TAG) else putString(TAG, new.tag) }
            start(activity)
            activity.recreate()
        }

        /** For everything that formats without a context, such as amounts. Has to be done again whenever the phone's configuration changes. */
        fun start(context: Context) {
            if (!phoneKeepsIt) return LocaleList.setDefault(wanted(context))
            // The phone was updated to Android 13 after the user had chosen one.
            val tag = stored(context).getString(TAG, null) ?: return
            stored(context).edit { remove(TAG) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
            }
        }

        /** For `attachBaseContext` of an activity, after the call of `super`. */
        fun attach(activity: ContextThemeWrapper) {
            if (phoneKeepsIt) return
            activity.applyOverrideConfiguration(configuration(activity))
            start(activity)
        }

        /** For texts outside a screen, such as in a widget or a notification. */
        fun localized(context: Context): Context = if (phoneKeepsIt) context else context.createConfigurationContext(configuration(context))

        private fun wanted(context: Context): LocaleList =
            chosen(context)?.let { LocaleList.forLanguageTags(it.tag) } ?: Resources.getSystem().configuration.locales

        /** Only the language. A new configuration would otherwise also set the font size back. */
        private fun configuration(context: Context) = Configuration().apply {
            fontScale = 0f
            setLocales(wanted(context))
        }

        /**
         * What the app itself writes into a layout. These texts follow the language, while titles that come from the user or the
         * AI stay. Where two of them are the same in one language, the first is the one that is translated back.
         */
        @StringRes
        internal val IN_LAYOUTS = listOf(
            R.string.home, R.string.history, R.string.budget_posts, R.string.accounts, R.string.charts, R.string.bills, R.string.add_transaction,
            R.string.add_expense, R.string.add_income, R.string.add_bill, R.string.add_subscription, R.string.this_month, R.string.widget_month,
            R.string.recent, R.string.next_bills, R.string.to_pay, R.string.paid_from, R.string.pay_from, R.string.received_in, R.string.next_payment,
            R.string.categories, R.string.by_category, R.string.loans, R.string.income, R.string.spending, R.string.sources,
        )

        /** Each text of [IN_LAYOUTS] in any language, to the one shown now. */
        fun wordsOfLayouts(context: Context): Map<String, String> = buildMap {
            Language.entries.forEach { language ->
                val other = context.createConfigurationContext(
                    Configuration().apply {
                        fontScale = 0f
                        setLocales(LocaleList.forLanguageTags(language.tag))
                    },
                )
                IN_LAYOUTS.forEach { putIfAbsent(other.getString(it), context.getString(it)) }
            }
        }
    }
}
