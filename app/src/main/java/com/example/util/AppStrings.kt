package com.example.util

object AppStrings {
    fun get(isUrdu: Boolean, en: String, ur: String): String = if (isUrdu) ur else en

    fun dashboard(isUrdu: Boolean) = if (isUrdu) "ڈیش بورڈ" else "Dashboard"
    fun posSale(isUrdu: Boolean) = if (isUrdu) "بل / فروخت" else "POS Sale"
    fun stock(isUrdu: Boolean) = if (isUrdu) "اسٹاک" else "Stock"
    fun purchases(isUrdu: Boolean) = if (isUrdu) "خریداری" else "Purchases"
    fun khata(isUrdu: Boolean) = if (isUrdu) "کھاتہ" else "Khata"
    fun cashBank(isUrdu: Boolean) = if (isUrdu) "نقد و بینک" else "Cash & Bank"
    fun expenses(isUrdu: Boolean) = if (isUrdu) "اخراجات" else "Expenses"
    fun reports(isUrdu: Boolean) = if (isUrdu) "رپورٹس" else "Reports"
    fun auditRoles(isUrdu: Boolean) = if (isUrdu) "رولز و آڈٹ" else "Roles & Audit"
    fun syncBackup(isUrdu: Boolean) = if (isUrdu) "سنک و بیک اپ" else "Sync & Backup"
    fun settings(isUrdu: Boolean) = if (isUrdu) "سیٹنگز" else "Settings"
    fun recycleBin(isUrdu: Boolean) = if (isUrdu) "ری سائیکل بن" else "Recycle Bin"
    fun multiDevice(isUrdu: Boolean) = if (isUrdu) "ملٹی ڈیوائس" else "Multi-Device"

    fun today(isUrdu: Boolean) = if (isUrdu) "آج" else "Today"
    fun yesterday(isUrdu: Boolean) = if (isUrdu) "کل" else "Yesterday"
    fun thisWeek(isUrdu: Boolean) = if (isUrdu) "اس ہفتے" else "This Week"
    fun thisMonth(isUrdu: Boolean) = if (isUrdu) "اس مہینے" else "This Month"
    fun customRange(isUrdu: Boolean) = if (isUrdu) "تاریخ منتخب" else "Custom Range"
    fun allTime(isUrdu: Boolean) = if (isUrdu) "مکمل" else "All Time"

    fun onlineLabel(isUrdu: Boolean) = if (isUrdu) "آن لائن" else "Online"
    fun offlineLabel(isUrdu: Boolean) = if (isUrdu) "آف لائن" else "Offline"
    fun save(isUrdu: Boolean) = if (isUrdu) "محفوظ کریں" else "Save"
    fun cancel(isUrdu: Boolean) = if (isUrdu) "منسوخ" else "Cancel"
}
