package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import calculation.Direction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.sumOrNull
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import java.io.Serializable
import java.time.LocalDate
import kotlin.math.abs

/** One of the user's items that transactions are about. */
data class Subject(val entity: Entity, val id: Long) : Serializable

/** What [HistoryContent] is called. */
@Composable
internal fun historyTitle(filter: TransactionFilter, about: Subject?, book: Book): String = when {
    about != null -> when (about.entity) {
        Entity.SOURCE -> book.sourceNames[about.id]
        Entity.CATEGORY -> book.categoryNames[about.id]
        else -> book.budgetPostNames[about.id]
    }.orEmpty()
    filter.categoryId == TransactionFilter.UNCATEGORIZED -> stringResource(R.string.uncategorized)
    filter.direction == Direction.INCOME -> stringResource(R.string.income)
    filter.direction == Direction.EXPENSE -> stringResource(R.string.expenses)
    else -> stringResource(R.string.transactions)
}

/**
 * The transactions behind something that was tapped, such as a category in a chart: first the same amount as there, then
 * what it is made of. The app has this for every interface, even one without a history of its own. The filters start
 * with what was tapped and can be changed.
 */
@Composable
internal fun HistoryContent(
    start: TransactionFilter, about: Subject?, book: Book, money: Money, today: LocalDate, modifier: Modifier,
    /** How much of the bottom is under the tabs. */
    covered: Dp, onOpen: (Long) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(start) }
    val found = remember(book.ledger, filter, today) { filter.apply(book.ledger, today) }
    val balance = about?.takeIf { it.entity == Entity.SOURCE }?.let { source -> remember(book.ledger, source) { book.balanceOrNull(source.id) } }
    val sum = remember(found) { found.sumOrNull() ?: 0 }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = LIST_END + covered)) {
        item("total") {
            Column(Modifier.padding(horizontal = Space.edge + 4.dp).padding(bottom = Space.gap)) {
                // Everything goes one way, so a sign would say nothing new.
                val oneWay = filter.direction != null || filter.budgetPostId != null
                BigAmount(
                    money.format(balance ?: if (oneWay) abs(sum) else sum), MaterialTheme.typography.headlineMedium, Modifier.fillMaxWidth(),
                )
                val count = pluralStringResource(R.plurals.transaction_count, found.size, found.size)
                Text(
                    if (balance != null) "${stringResource(R.string.balance)} · $count" else count,
                    color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item("filters") { FilterBar(book, filter, { filter = it }, Modifier.padding(bottom = Space.gap)) }
        transactionList("list", book, money, NO_LABEL, today, filter, isLast = true, onOpen = onOpen)
    }
}

/** Null right after the source was deleted, while this is still on its way out. */
private fun Book.balanceOrNull(id: Long): Long? = if (id in sourceNames) ledger.balance(id) else null
