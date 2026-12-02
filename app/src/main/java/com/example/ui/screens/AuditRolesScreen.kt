package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.StaffRoleProfile
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatDateTime
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditRolesScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val allRoles by viewModel.allStaffRoles.collectAsStateWithLifecycle()
    val currentRole by viewModel.currentRoleProfile.collectAsStateWithLifecycle()
    val auditLogs by viewModel.allAuditLogs.collectAsStateWithLifecycle()
    val isUrdu = erpConfig.isUrdu

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Staff Roles & Permissions, 1 = Audit Trail
    var searchAudit by remember { mutableStateOf("") }
    var filterRecordType by remember { mutableStateOf("ALL") }

    Column(modifier = modifier.fillMaxSize().testTag("audit_roles_screen")) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(if (isUrdu) "🔐 اسٹاف رولز" else "🔐 Staff Roles", fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(if (isUrdu) "📜 آڈٹ لاگ (${auditLogs.size})" else "📜 Audit Trail (${auditLogs.size})", fontWeight = FontWeight.Bold) }
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = adaptiveBrandAccent())
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Active Staff Role: ${erpConfig.activeStaffRole}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Text("Switch role to enforce operational permissions", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                allRoles.forEach { role ->
                                    FilterChip(
                                        selected = erpConfig.activeStaffRole == role.roleName,
                                        onClick = { viewModel.setActiveStaffRole(role.roleName) },
                                        label = { Text(role.roleName, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                items(allRoles, key = { it.roleName }) { role ->
                    RolePermissionCard(
                        role = role,
                        isActive = erpConfig.activeStaffRole == role.roleName,
                        onUpdate = { updated -> viewModel.updateStaffRolePermission(updated) }
                    )
                }
            }
        } else {
            val recordTypes = listOf("ALL", "SALE", "PURCHASE", "PRODUCT", "KHATA", "EXPENSE", "CASH_BANK", "BUSINESS")
            val filteredLogs = auditLogs.filter { log ->
                val typeOk = filterRecordType == "ALL" || log.recordType.equals(filterRecordType, ignoreCase = true)
                val qOk = searchAudit.isBlank() ||
                    log.action.contains(searchAudit, ignoreCase = true) ||
                    log.actorName.contains(searchAudit, ignoreCase = true) ||
                    log.newValue.contains(searchAudit, ignoreCase = true)
                typeOk && qOk
            }
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VyaparSearchBar(
                    query = searchAudit,
                    onQueryChange = { searchAudit = it },
                    placeholder = "Search action, staff/device, or detail..."
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    recordTypes.forEach { t ->
                        FilterChip(selected = filterRecordType == t, onClick = { filterRecordType = t }, label = { Text(t, fontSize = 11.sp) })
                    }
                }
                if (filteredLogs.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.History,
                        title = "No audit logs found",
                        description = "Every sale, purchase, edit, deletion, and restoration is recorded here."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredLogs.take(120), key = { it.id }) { log ->
                            OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${log.action} (${log.recordType})", fontWeight = FontWeight.Bold, color = adaptiveBrandAccent(), fontSize = 13.sp)
                                        Text(formatDateTime(log.timestamp), style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                                    }
                                    Text("By: ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    if (log.previousValue.isNotBlank()) {
                                        Text("Before: ${log.previousValue}", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                                    }
                                    if (log.newValue.isNotBlank()) {
                                        Text("Details: ${log.newValue}", style = MaterialTheme.typography.bodySmall, color = adaptiveSuccessText())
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

@Composable
private fun RolePermissionCard(
    role: StaffRoleProfile,
    isActive: Boolean,
    onUpdate: (StaffRoleProfile) -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(role.roleName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (isActive) {
                    Text("Active Role", color = adaptiveSuccessText(), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
            HorizontalDivider()
            PermissionToggleRow("POS Sales & Returns", role.canSell) { onUpdate(role.copy(canSell = it)) }
            PermissionToggleRow("Purchases & Supplier Returns", role.canPurchase) { onUpdate(role.copy(canPurchase = it)) }
            PermissionToggleRow("Add / Edit / Adjust Stock", role.canEditStock) { onUpdate(role.copy(canEditStock = it)) }
            PermissionToggleRow("Khata Credit & Collections", role.canAdjustKhata) { onUpdate(role.copy(canAdjustKhata = it)) }
            PermissionToggleRow("Expenses & Cash/Bank", role.canEditExpense) { onUpdate(role.copy(canEditExpense = it)) }
            PermissionToggleRow("View Profit & Loss Reports", role.canViewProfitReports) { onUpdate(role.copy(canViewProfitReports = it)) }
            PermissionToggleRow("Inter-Business Stock Transfer", role.canTransferBusinessStock) { onUpdate(role.copy(canTransferBusinessStock = it)) }
            PermissionToggleRow("Recover Deleted Records", role.canRecoverDeleted) { onUpdate(role.copy(canRecoverDeleted = it)) }
            PermissionToggleRow("Manage Business Settings", role.canManageSettings) { onUpdate(role.copy(canManageSettings = it)) }
        }
    }
}

@Composable
private fun PermissionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
