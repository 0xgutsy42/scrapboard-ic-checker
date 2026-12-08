@file:OptIn(ExperimentalMaterial3Api::class)

package com.scrapboard.icchecker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.scrapboard.icchecker.data.Decoded
import com.scrapboard.icchecker.data.IcChip
import com.scrapboard.icchecker.data.PartDecoder
import com.scrapboard.icchecker.data.RomClassifier
import com.scrapboard.icchecker.data.RomGroup

@Composable
fun MainScreen(vm: IcViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showLegend by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.dismissMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Mobile Scrapboard", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("IC Checker", fontSize = 13.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { showLegend = true }) {
                        Icon(Icons.Filled.Info, contentDescription = "Grade table")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            SearchBox(
                query = state.query,
                onQueryChange = vm::onQueryChange,
                onSubmit = vm::onSubmit,
            )
            FilterRow(state, vm::onFilterChange)

            val decoded = state.decoded
            when {
                state.loading -> Centered { CircularProgressIndicator() }
                state.results.isEmpty() && decoded == null ->
                    EmptyState(state, onSearchOnline = { vm.searchOnline(state.query.trim()) })
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        decoded?.let { d -> item(key = "decoded") { DecodedCard(d) } }
                        items(state.results, key = { it.icCode }) { chip -> ResultCard(chip) }
                        if (state.results.isEmpty()) {
                            item(key = "online") {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "Not in your list yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (state.onlineSearching) {
                                        CircularProgressIndicator(Modifier.padding(8.dp))
                                    } else {
                                        TextButton(onClick = { vm.searchOnline(state.query.trim()) }) {
                                            Text("Search online (Fusion Worldwide)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLegend) LegendDialog(onDismiss = { showLegend = false })
}

@Composable
private fun SearchBox(query: String, onQueryChange: (String) -> Unit, onSubmit: () -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp),
        placeholder = { Text("Enter IC code, e.g. KLMAG1JETD or A3") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear")
                }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search,
        ),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSubmit() }),
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
private fun FilterRow(state: UiState, onFilter: (GroupFilter) -> Unit) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(state.filter == GroupFilter.ALL, { onFilter(GroupFilter.ALL) }, { Text("All") })
        FilterChip(state.filter == GroupFilter.CODED, { onFilter(GroupFilter.CODED) }, { Text("Coded") })
        FilterChip(state.filter == GroupFilter.NC, { onFilter(GroupFilter.NC) }, { Text("NC") })
    }
}

@Composable
private fun ResultCard(chip: IcChip) {
    var expanded by rememberSaveable(chip.icCode) { mutableStateOf(false) }
    val rom = chip.rom

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    chip.icCode,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f),
                )
                RomBadge(rom.group, rom.badge)
            }
            val conflicts = remember(chip) { PartDecoder.conflicts(chip) }
            conflicts.forEach {
                Text(
                    "⚠ $it",
                    color = BadgeColors.CodedFg,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            InfoLine("ROM", if (rom.group == null) chip.storage else "${rom.group.label} · ${chip.storage}")
            InfoLine("Memory Type", chip.memoryType)
            InfoLine("Manufacturer", chip.manufacturer)

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(Modifier.padding(bottom = 8.dp))
                    DetailTable(chip)
                }
            }

            OutlinedButton(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(if (expanded) "Show less" else "Show all")
                Spacer(Modifier.width(4.dp))
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DecodedCard(d: Decoded) {
    val uri = LocalUriHandler.current
    val rom = d.rom
    val badge = when {
        d.group != null -> rom.badge
        d.storageGb != null -> "${d.storageGb}GB"
        else -> "?"
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Decoded from part number",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    d.code,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f),
                )
                RomBadge(d.group, badge)
            }
            Spacer(Modifier.height(8.dp))
            InfoLine("Manufacturer", d.manufacturer)
            InfoLine("Type", d.family ?: "Not in the code")
            InfoLine("Capacity", d.storageGb?.let { "${it}GB" } ?: "Not in the code")
            d.ramText?.let { InfoLine("RAM", it) }
            Text(
                "How it was read",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
            )
            d.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            d.lookupUrl?.let { link ->
                OutlinedButton(
                    onClick = { uri.openUri(link) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    shape = RoundedCornerShape(8.dp),
                ) { Text("Look up on Micron's decoder") }
            }
        }
    }
}

@Composable
private fun RomBadge(group: RomGroup?, text: String) {
    val (bg, fg) = when (group) {
        RomGroup.CODED -> BadgeColors.CodedBg to BadgeColors.CodedFg
        RomGroup.NC -> BadgeColors.NcBg to BadgeColors.NcFg
        null -> BadgeColors.NoneBg to BadgeColors.NoneFg
    }
    Text(
        text,
        color = fg,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp,
        modifier = Modifier
            .background(bg, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(110.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailTable(chip: IcChip) {
    val uri = LocalUriHandler.current
    val rows = listOf(
        "Storage" to chip.storage,
        "Family" to chip.family,
        "RAM" to chip.ram,
        "RAM Type" to chip.ramType,
        "Package" to chip.packageType,
        "Pin Count" to chip.pinCount?.let { "$it pins" },
        "Interface / Speed" to chip.interfaceSpeed,
        "NAND Type" to chip.nandType,
        "Voltage" to chip.voltage,
        "Temperature" to chip.temperatureRange,
        "Dimensions" to chip.dimensions,
        "Verified" to if (chip.verified) "Yes" else "No",
        "Source" to if (chip.source == IcChip.SOURCE_FUSION) "Fusion Worldwide (online)" else "Built-in list",
    )
    rows.forEach { (k, v) -> InfoLine(k, v ?: "–") }
    chip.description?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    chip.url?.let { link ->
        TextButton(onClick = { uri.openUri(link) }, contentPadding = PaddingValues(0.dp)) {
            Text(if (chip.source == IcChip.SOURCE_FUSION) "Open on fusionww.com" else "Open on getinmobiles.com")
        }
    }
}

@Composable
private fun EmptyState(state: UiState, onSearchOnline: () -> Unit) {
    Centered {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            when {
                state.onlineSearching -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Searching online…")
                }
                state.query.isBlank() -> Text("No IC codes loaded.")
                else -> {
                    Text(
                        "No match for \"${state.query.trim()}\"" +
                            if (state.filter != GroupFilter.ALL) " in this filter." else ".",
                        textAlign = TextAlign.Center,
                    )
                    if (state.matches.isEmpty() && state.query.trim().length >= 4) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Not in your list yet. Check Fusion Worldwide's catalog:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = onSearchOnline) { Text("Search online (Fusion Worldwide)") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun LegendDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("ROM grades") },
        text = {
            Column {
                Text("CODED = eMCP / uMCP", fontWeight = FontWeight.Bold)
                RomClassifier.CODED_GRADES.forEach { (gb, g) -> InfoLine(g, "${gb}GB") }
                Spacer(Modifier.height(10.dp))
                Text("NC (None Coded) = eMMC / UFS", fontWeight = FontWeight.Bold)
                RomClassifier.NC_GRADES.forEach { (gb, g) -> InfoLine(g, "${gb}GB") }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Chips smaller than 16GB have no grade and show their size, e.g. \"NC 8GB\". " +
                        "Search by grade too: type A3 or NC64.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
    )
}
