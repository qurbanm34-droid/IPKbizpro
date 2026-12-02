package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.entity.BusinessExpense
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessText
import com.example.util.GlobalSearchEngine
import com.example.util.GlobalSearchResult
import com.example.util.SearchCategory

@Composable
fun GlobalSearchBarTrigger(
    onClick: () -> Unit,
    placeholder: String = "تلاش کریں: گاہک، رقم، ڈائری نوٹس، کھاتہ، اسٹاک، بل...",
    badgeText: String = "Search All",
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val metrics = LocalAppDisplayMetrics.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDark) BrandGoldDark.copy(alpha = 0.55f) else Color(0xFFCBD5E1)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = metrics.searchBarHorizontalPaddingDp.dp, vertical = metrics.searchBarVerticalPaddingDp.dp)
            .heightIn(min = metrics.searchBarHeightDp.dp)
            .clickable(onClick = onClick)
            .testTag("global_search_bar_trigger")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "تلاش کریں",
                tint = adaptiveBrandAccent(),
                modifier = Modifier.size(metrics.searchBarIconDp.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = placeholder,
                fontSize = metrics.searchBarTextSp.sp,
                color = adaptiveSecondaryText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = adaptiveBrandContainer(),
                border = if (isDark) BorderStroke(0.8.dp, adaptiveBrandBorder()) else null
            ) {
                Text(
                    text = badgeText,
                    fontSize = (metrics.searchBarTextSp - 2f).coerceAtLeast(9.5f).sp,
                    fontWeight = FontWeight.Bold,
                    color = adaptiveBrandAccent(),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun GlobalSearchOverlay(
    currencySymbol: String,
    parties: List<CustomerParty>,
    diaryEntries: List<DiaryEntry>,
    khataTransactions: List<KhataTransaction>,
    products: List<ProductItem>,
    sales: List<SaleInvoice>,
    saleItems: List<SaleInvoiceItem>,
    expenses: List<BusinessExpense>,
    purchases: List<PurchaseInvoice>,
    cashBankAccounts: List<CashBankAccount>,
    initialCategory: SearchCategory = SearchCategory.ALL,
    onDismiss: () -> Unit,
    onResultClick: (GlobalSearchResult) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    val allResults = remember(
        query,
        currencySymbol,
        parties,
        diaryEntries,
        khataTransactions,
        products,
        sales,
        saleItems,
        expenses,
        purchases,
        cashBankAccounts
    ) {
        GlobalSearchEngine.searchEverything(
            query = query,
            currencySymbol = currencySymbol,
            parties = parties,
            diaryEntries = diaryEntries,
            khataTransactions = khataTransactions,
            products = products,
            sales = sales,
            saleItems = saleItems,
            expenses = expenses,
            purchases = purchases,
            cashBankAccounts = cashBankAccounts
        )
    }

    val countsByCategory = remember(allResults) {
        allResults.groupingBy { it.category }.eachCount()
    }

    val filteredResults = remember(allResults, selectedCategory) {
        if (selectedCategory == SearchCategory.ALL) allResults
        else allResults.filter { it.category == selectedCategory }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("global_search_overlay"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header with Back Arrow & Input Field
                Surface(
                    color = NavyPrimary,
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("global_search_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = {
                                    Text(
                                        text = "ایک لفظ یا رقم لکھیں (مثلاً a, 500, Rashid, بل)...",
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = BrandGoldDark
                                    )
                                },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(
                                            onClick = { query = "" },
                                            modifier = Modifier.testTag("global_search_clear_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = BrandGoldDark,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                                    cursorColor = BrandGoldDark,
                                    focusedContainerColor = Color.White.copy(alpha = 0.08f),
                                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester)
                                    .testTag("global_search_input")
                            )
                        }

                        if (query.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "کل نتائج: ${allResults.size} (گاہک، ڈائری، کھاتہ، اسٹاک، بل اور اخراجات)",
                                fontSize = 11.sp,
                                color = if (isDark) BrandGoldDark else Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp)
                            )
                        }
                    }
                }

                // Category Filter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SearchCategory.entries) { cat ->
                        val count = if (cat == SearchCategory.ALL) allResults.size else (countsByCategory[cat] ?: 0)
                        val isSelected = selectedCategory == cat
                        val labelText = if (query.isNotBlank()) "${cat.urduLabel} ($count)" else "${cat.urduLabel} • ${cat.label}"
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    text = labelText,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = adaptiveBrandAccent(),
                                selectedLabelColor = if (isDark) Color.Black else Color.White
                            ),
                            modifier = Modifier.testTag("global_search_filter_${cat.name}")
                        )
                    }
                }

                // Results Body
                if (query.isBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = adaptiveBrandContainer(),
                            border = BorderStroke(1.dp, adaptiveBrandBorder()),
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = adaptiveBrandAccent(),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "ایپ کی ہر چیز فوراً تلاش کریں",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "صرف ایک حرف یا رقم درج کریں — گاہک کا نام، بیلنس/ادھار رقم، ڈائری نوٹس، کھاتہ انٹری، پروڈکٹ/بارکوڈ، سیل بل، اخراجات اور بینک اکاؤنٹ سب سامنے آ جائیں گے۔",
                            fontSize = 13.sp,
                            color = adaptiveSecondaryText(),
                            lineHeight = 20.sp
                        )
                    }
                } else if (filteredResults.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "کوئی ریکارڈ نہیں ملا",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "\"$query\" کے لیے اس کیٹیگری میں کوئی نتیجہ موجود نہیں۔",
                            fontSize = 13.sp,
                            color = adaptiveSecondaryText()
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("global_search_results_list")
                    ) {
                        items(filteredResults, key = { it.id }) { item ->
                            GlobalSearchResultCard(
                                result = item,
                                onClick = { onResultClick(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchResultCard(
    result: GlobalSearchResult,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val categoryIcon = when (result.category) {
        SearchCategory.CUSTOMER, SearchCategory.SUPPLIER -> Icons.Default.Person
        SearchCategory.DIARY -> Icons.AutoMirrored.Filled.EventNote
        SearchCategory.KHATA -> Icons.AutoMirrored.Filled.MenuBook
        SearchCategory.PRODUCT -> Icons.Default.Inventory2
        SearchCategory.SALE -> Icons.Default.PointOfSale
        SearchCategory.EXPENSE -> Icons.AutoMirrored.Filled.ReceiptLong
        SearchCategory.PURCHASE -> Icons.Default.LocalShipping
        SearchCategory.CASH_BANK, SearchCategory.ALL -> Icons.Default.AccountBalance
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDark) BrandGoldDark.copy(alpha = 0.35f) else Color(0xFFE2E8F0)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .testTag("global_search_result_${result.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = adaptiveBrandContainer(),
                border = if (isDark) BorderStroke(1.dp, adaptiveBrandBorder()) else null,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = result.badgeText,
                        tint = adaptiveBrandAccent(),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = result.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
                    ) {
                        Text(
                            text = result.badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) BrandGoldDark else NavyPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (result.subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = result.subtitle,
                        fontSize = 12.sp,
                        color = adaptiveSecondaryText(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = result.amountDisplay,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                color = if (result.category == SearchCategory.EXPENSE) Color(0xFFEF4444) else adaptiveSuccessText(),
                maxLines = 1
            )
        }
    }
}
