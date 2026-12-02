package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("IPKbizpro", appName)
  }

  @Test
  fun `backup export and parse integrity`() {
    val originalContent = com.example.data.BackupContent(
      settings = com.example.data.entity.BusinessSettings(shopName = "Israr Business", ownerName = "Israr"),
      products = listOf(
        com.example.data.entity.ProductItem(id = 1, name = "Cooking Oil", purchasePrice = 400.0, salePrice = 500.0, stockQuantity = 10)
      ),
      parties = listOf(
        com.example.data.entity.CustomerParty(id = 1, name = "Rashid", phone = "03001234567", partyType = "CUSTOMER", currentBalance = 1500.0)
      ),
      sales = emptyList(),
      saleItems = emptyList(),
      transactions = emptyList(),
      expenses = emptyList()
    )

    val json = com.example.data.BackupManager.generateBackupJson(originalContent)
    org.junit.Assert.assertTrue(json.contains("Israr Business"))
    org.junit.Assert.assertTrue(json.contains("Cooking Oil"))
    org.junit.Assert.assertTrue(json.contains("Rashid"))

    val parsed = com.example.data.BackupManager.parseBackupJson(json)
    assertEquals("Israr Business", parsed.settings.shopName)
    assertEquals(1, parsed.products.size)
    assertEquals("Cooking Oil", parsed.products[0].name)
    assertEquals(500.0, parsed.products[0].salePrice, 0.001)
    assertEquals(1, parsed.parties.size)
    assertEquals("Rashid", parsed.parties[0].name)
    assertEquals(1500.0, parsed.parties[0].currentBalance, 0.001)
  }

  @Test
  fun `laptop web dashboard generation contains html structure`() {
    val content = com.example.data.BackupContent(
      settings = com.example.data.entity.BusinessSettings(shopName = "Israr Business", ownerName = "Israr"),
      products = listOf(
        com.example.data.entity.ProductItem(id = 1, name = "Wheat Flour", purchasePrice = 800.0, salePrice = 950.0, stockQuantity = 5)
      ),
      parties = emptyList(),
      sales = emptyList(),
      saleItems = emptyList(),
      transactions = emptyList(),
      expenses = emptyList()
    )

    val html = com.example.data.BackupManager.generateLaptopWebDashboard(content)
    org.junit.Assert.assertTrue(html.contains("<!DOCTYPE html>"))
    org.junit.Assert.assertTrue(html.contains("Israr Business"))
    org.junit.Assert.assertTrue(html.contains("Wheat Flour"))
    org.junit.Assert.assertTrue(html.contains("Laptop & PC Dashboard"))
  }

  @Test
  fun `report print helper generates valid profit and loss html`() {
    val settings = com.example.data.entity.BusinessSettings(shopName = "Israr Business", currencySymbol = "Rs")
    val pnlHtml = com.example.util.ReportPrintHelper.buildProfitAndLossReportHtml(
      settings = settings,
      period = com.example.ui.ReportPeriod.TODAY,
      periodSales = emptyList(),
      periodSaleItems = emptyList(),
      periodExpenses = emptyList(),
      topProducts = emptyList()
    )
    org.junit.Assert.assertTrue(pnlHtml.contains("<!DOCTYPE html>"))
    org.junit.Assert.assertTrue(pnlHtml.contains("Israr Business"))
    org.junit.Assert.assertTrue(pnlHtml.contains("Profit & Loss Statement"))
    org.junit.Assert.assertTrue(pnlHtml.contains("صافی منافع"))
  }

  @Test
  fun `report print helper generates valid stock valuation html`() {
    val settings = com.example.data.entity.BusinessSettings(shopName = "Israr Business", currencySymbol = "Rs")
    val products = listOf(
      com.example.data.entity.ProductItem(id = 1, name = "Basmati Rice", purchasePrice = 250.0, salePrice = 320.0, stockQuantity = 20)
    )
    val stockHtml = com.example.util.ReportPrintHelper.buildStockInventoryReportHtml(settings, products)
    org.junit.Assert.assertTrue(stockHtml.contains("Basmati Rice"))
    org.junit.Assert.assertTrue(stockHtml.contains("Stock Valuation & Inventory Report"))
    org.junit.Assert.assertTrue(stockHtml.contains("Rs"))
  }

  @Test
  fun `report print helper generates valid khata udhar report html`() {
    val settings = com.example.data.entity.BusinessSettings(shopName = "Israr Business", currencySymbol = "Rs")
    val parties = listOf(
      com.example.data.entity.CustomerParty(id = 1, name = "Akram Khan", phone = "03019876543", partyType = "CUSTOMER", currentBalance = 5400.0)
    )
    val khataHtml = com.example.util.ReportPrintHelper.buildKhataUdharReportHtml(settings, parties)
    org.junit.Assert.assertTrue(khataHtml.contains("Akram Khan"))
    org.junit.Assert.assertTrue(khataHtml.contains("Khata / Udhar Ledger Report"))
    org.junit.Assert.assertTrue(khataHtml.contains("5,400"))
  }

  @Test
  fun `auto backup manager preference settings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.AutoBackupManager.setAutoBackupEnabled(context, true)
    org.junit.Assert.assertTrue(com.example.data.AutoBackupManager.isAutoBackupEnabled(context))

    com.example.data.AutoBackupManager.setIntervalHours(context, 8)
    assertEquals(8, com.example.data.AutoBackupManager.getIntervalHours(context))

    com.example.data.AutoBackupManager.setIntervalHours(context, 12)
    assertEquals(12, com.example.data.AutoBackupManager.getIntervalHours(context))
  }

  @Test
  fun `auto backup directory creation and snapshot listing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dir = com.example.data.AutoBackupManager.getAutoBackupsDirectory(context)
    org.junit.Assert.assertTrue(dir.exists())

    val testFile = java.io.File(dir, "auto_backup_20261027_120000.json")
    testFile.writeText("{\"app\": \"Israr Business\"}")

    val list = com.example.data.AutoBackupManager.listAutoBackupFiles(context)
    org.junit.Assert.assertTrue(list.isNotEmpty())
    org.junit.Assert.assertTrue(list.any { it.name.startsWith("auto_backup_") })

    testFile.delete()
  }
}

