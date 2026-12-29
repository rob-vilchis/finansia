package app.finansia.ui.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.R
import app.finansia.core.api.Account
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.FormDialog
import app.finansia.ui.GlassInput
import app.finansia.ui.IconAction
import app.finansia.ui.Labeled
import app.finansia.ui.RowLine
import app.finansia.ui.Tokens
import app.finansia.ui.money
import app.finansia.ui.movements.EmptyNote
import app.finansia.ui.movements.ScreenList
import java.math.BigDecimal

private sealed interface Open {
    data object New : Open
    data class Rename(val account: Account) : Open
    data class Delete(val account: Account) : Open
}

@Composable
fun AccountsScreen(model: BookViewModel, book: Book, onAccount: (String) -> Unit, onBack: () -> Unit) {
    var open by remember { mutableStateOf<Open?>(null) }
    // The server can't delete an account that something still points to.
    val inUse = remember(book) {
        (book.all.flatMap { listOf(it.sourceAccountId, it.targetAccountId) } + book.goals.map { it.accountId }).toSet()
    }

    ScreenList(model, title = "Cuentas", onAdd = { open = Open.New }, addLabel = "Agregar cuenta", onBack = onBack) {
        if (book.accounts.isEmpty()) {
            item { EmptyNote("Aún no tienes cuentas", "Agrega la primera con el botón +.") }
        } else {
            item(key = "total") {
                Column(Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                    Text("Saldo total", color = Tokens.InkMuted, fontSize = 17.sp)
                    Text(
                        money(book.accounts.fold(BigDecimal.ZERO) { sum, account -> sum + account.balance }),
                        color = Tokens.Ink,
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        item(key = "accounts") {
            Column {
                book.accounts.forEachIndexed { index, account ->
                    if (index > 0) RowLine()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onAccount(account.name) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                account.name.trim(),
                                color = Tokens.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(money(account.balance), color = Tokens.InkMuted)
                        }
                        IconAction(R.drawable.lucide_pencil, "Cambiar nombre de ${account.name.trim()}", {
                            open = Open.Rename(account)
                        })
                        if (account.id !in inUse) {
                            IconAction(R.drawable.lucide_trash_2, "Eliminar ${account.name.trim()}", {
                                open = Open.Delete(account)
                            }, tint = Tokens.Expense)
                        }
                    }
                }
            }
        }
        if (book.accounts.any { it.id in inUse }) {
            item(key = "note") {
                Text(
                    "Solo se pueden eliminar las cuentas sin movimientos ni metas.",
                    Modifier.fillMaxWidth(),
                    color = Tokens.InkSubtle,
                    fontSize = 14.sp,
                )
            }
        }
    }

    when (val now = open) {
        null -> Unit
        is Open.New -> AccountForm(model, book, null) { open = null }
        is Open.Rename -> AccountForm(model, book, now.account) { open = null }
        is Open.Delete -> FormDialog(
            title = "¿Eliminar esta cuenta?",
            confirm = "Eliminar",
            onClose = { open = null },
            submit = { model.change { deleteAccount(now.account.id) } },
            destructive = true,
        ) {
            Text(
                "Se elimina «${now.account.name.trim()}» y no se puede deshacer. Si un recurrente la usa, cámbialo primero.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun AccountForm(model: BookViewModel, book: Book, account: Account?, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    FormDialog(
        title = if (account == null) "Nueva cuenta" else "Cambiar nombre",
        confirm = "Guardar",
        onClose = onClose,
        submit = {
            when {
                name.isBlank() -> "Escribe un nombre."
                book.accounts.any { it.id != account?.id && Ledger.sameName(it.name, name) } ->
                    "Ya tienes una cuenta con ese nombre."
                else -> model.change {
                    if (account == null) createAccount(name.trim()) else renameAccount(account.id, name.trim())
                }
            }
        },
    ) {
        Labeled("Nombre") {
            GlassInput(
                name,
                { name = it },
                "Ej. Tarjeta BBVA",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
    }
}
