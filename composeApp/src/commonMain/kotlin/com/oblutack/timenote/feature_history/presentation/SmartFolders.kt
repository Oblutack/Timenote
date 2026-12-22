package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_history.domain.MAX_SAVED_SEARCHES
import com.oblutack.timenote.feature_history.domain.SavedSearch
import com.oblutack.timenote.feature_history.domain.SearchSuggestion
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/**
 * Under the search field: "Save this search" when there are words in it, then what could come next (operators, tag and folder names).
 * Nothing shows while the field is empty.
 */
@Composable
fun SearchHelperRow(suggestions: List<SearchSuggestion>, canSave: Boolean, onSuggestion: (SearchSuggestion) -> Unit, onSave: () -> Unit) {
    if (!canSave && suggestions.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        if (canSave) item(key = "save") { FilterPill("Save this search", selected = true, onClick = onSave) }
        items(suggestions, key = { it.newQuery }) { s -> FilterPill(s.label, selected = false, onClick = { onSuggestion(s) }) }
    }
}

/** The saved searches in the Folders tab: a card with the name, how many sessions match now, and a cross to remove it. */
@Composable
fun SmartFoldersRow(searches: List<SavedSearch>, countOf: (SavedSearch) -> Int, onOpen: (SavedSearch) -> Unit, onRemove: (SavedSearch) -> Unit) {
    if (searches.isEmpty()) return
    Text("SMART FOLDERS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(searches, key = { it.id }) { search ->
            val count = countOf(search)
            Box(modifier = Modifier.width(190.dp).clip(TnShape.Card).background(SurfaceDark).clickable(role = Role.Button) { onOpen(search) }.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
                Column(modifier = Modifier.padding(end = 36.dp)) {
                    Text(search.name, color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(search.query, color = TextSecondary, fontSize = TnType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(if (count == 1) "1 session" else "$count sessions", color = TnTheme.colors.accent, fontSize = TnType.Label, fontWeight = FontWeight.Medium)
                }
                IconButton(onClick = { onRemove(search) }, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Default.Close, contentDescription = "Remove smart folder ${search.name}", tint = TextSecondary)
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(20.dp))
}

/** Asks for a name for the search being saved. */
@Composable
fun SaveSearchDialog(query: String, existingCount: Int, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val full = existingCount >= MAX_SAVED_SEARCHES
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = TnShape.Large,
        title = { Text("Save this search", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(query, color = TextSecondary, fontSize = TnType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(12.dp))
                if (full) {
                    Text("You can keep up to $MAX_SAVED_SEARCHES smart folders. Remove one first.", color = TnTheme.colors.danger, fontSize = TnType.Body)
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        placeholder = { Text("Name (optional)", color = TextSecondary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        shape = TnShape.Medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = TnTheme.colors.surfaceRaised, unfocusedContainerColor = TnTheme.colors.surfaceRaised,
                            focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("It shows next to your folders. It lives on this phone only.", color = TextSecondary, fontSize = TnType.Caption)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim().ifBlank { query.take(40) }) }, enabled = !full) { Text("Save", color = TnTheme.colors.accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}
