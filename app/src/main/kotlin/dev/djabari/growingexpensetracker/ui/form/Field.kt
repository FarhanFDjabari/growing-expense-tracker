package dev.djabari.growingexpensetracker.ui.form

/** The form fields of the component catalog in SPEC_FORMAT.md. */
enum class Field {
    // Transactions
    AMOUNT, DIRECTION, KIND, CATEGORY, SOURCE, DESTINATION, ARRIVED, BUDGET, DATE, DUE_DATE, REPEAT, PERSON, LOAN, NOTES,

    // Sources, categories and budget posts
    NAME, CURRENCY, STARTING_BALANCE, SPENDING_LIMIT, BUDGET_PERIOD, DATE_RANGE, CATEGORY_RULES,
}

/** One line of a form: a field, with its own label or the usual one, or a heading. */
sealed interface FormItem {
    data class Input(val field: Field, val label: String? = null) : FormItem
    data class Header(val label: String) : FormItem
}

/** A valid item ready to save, or the fields the user still has to correct. */
sealed interface Built<out T> {
    data class Ready<T>(val item: T) : Built<T>
    data class Incomplete(val fields: Set<Field>) : Built<Nothing>
}
