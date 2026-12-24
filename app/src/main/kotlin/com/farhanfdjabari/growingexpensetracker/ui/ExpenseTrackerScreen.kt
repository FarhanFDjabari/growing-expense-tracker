package com.farhanfdjabari.growingexpensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.farhanfdjabari.growingexpensetracker.R
import com.farhanfdjabari.growingexpensetracker.data.Book
import java.time.LocalDate

/** A fixed layout to try the components. The renderer will replace it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseTrackerScreen(book: Book, money: Money, today: LocalDate, actions: FormActions) {
    var showForm by rememberSaveable { mutableStateOf(false) }
    BackHandler(showForm) { showForm = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (showForm) R.string.add_expense else R.string.app_name)) },
                actions = {
                    if (showForm) TextButton({ showForm = false }) { Text(stringResource(R.string.cancel)) }
                },
            )
        },
    ) { insets ->
        if (showForm) {
            ExpenseForm(
                book, money, today, actions,
                onSaved = { showForm = false },
                modifier = Modifier.padding(insets).consumeWindowInsets(insets).imePadding()
                    .verticalScroll(rememberScrollState()).padding(16.dp),
            )
        } else {
            Home(book, money, today, insets, onAddExpense = { showForm = true })
        }
    }
}

@Composable
private fun Home(book: Book, money: Money, today: LocalDate, insets: PaddingValues, onAddExpense: () -> Unit) {
    val summaryLabel = stringResource(R.string.this_month)
    val sourcesLabel = stringResource(R.string.sources)
    val transactionsLabel = stringResource(R.string.transactions)
    LazyColumn(
        Modifier.fillMaxSize().padding(insets),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { IncomeExpenseSummary(book, money, summaryLabel, today) }
        item { SourceList(book, money, sourcesLabel) }
        item { Button(onAddExpense, Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_expense)) } }
        transactionList("transactions", book, money, transactionsLabel, today)
    }
}
