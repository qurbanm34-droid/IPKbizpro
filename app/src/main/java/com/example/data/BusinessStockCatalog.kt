package com.example.data

import com.example.data.entity.ProductItem
import com.example.data.entity.SyncStatus

enum class BusinessTrade(
    val displayTitle: String,
    val urduTitle: String
) {
    CROCKERY("Crockery & Utensils (Bartan)", "کراکری اور برتن"),
    MOBILE_REPAIR("Mobile Repairing & Accessories", "موبائل ریپئرنگ و اسیسریز"),
    MOBILE_SHOP("Mobile Shop & Telecom", "موبائل شاپ"),
    PHOTOSTATE("Photostate, Printing & Composing", "فوٹو اسٹیٹ و پرنٹنگ"),
    HARDWARE("Hardware, Sanitary & Paints", "ہارڈویئر، سینٹری و پینٹ"),
    GARMENTS("Cloth House & Garments", "کپڑا و گارمنٹس"),
    PHARMACY("Pharmacy & Medical Store", "میڈیکل اسٹور / فارمیسی"),
    ELECTRONICS("Electronics & Electrical", "الیکٹرونکس و الیکٹریکل"),
    AUTO_PARTS("Auto Parts & Workshop", "آٹو پارٹس و ورکشاپ"),
    BAKERY("Bakery, Sweets & Cafe", "بیکری و مٹھائی"),
    GROCERY("Grocery / Karyana Mart", "کریانہ و جنرل مرچنٹ"),
    GENERAL("General Business", "جنرل کاروبار");
}

data class StarterCatalogEntry(
    val name: String,
    val category: String,
    val purchasePrice: Double,
    val salePrice: Double,
    val stockQuantity: Int,
    val lowStockAlert: Int,
    val unit: String,
    val skuPrefix: String
)

object BusinessStockCatalog {

    val DEFAULT_GROCERY_SAMPLE_NAMES: Set<String> = setOf(
        "Dalda Cooking Oil 1L",
        "Basmati Super Rice 5kg",
        "Fine Wheat Flour (Atta) 10kg",
        "White Sugar (Cheeni) 1kg",
        "Tapal Danedar Tea 400g",
        "Nestle MilkPak 1L",
        "Olper's Full Cream Milk 1L",
        "Lipton Yellow Label 200g",
        "Surf Excel 1kg Detergent",
        "Lifebuoy Total Soap 115g",
        "Colgate Total Toothpaste 140g",
        "Pepsi 1.5L Bottle"
    )

    fun detectBusinessTrade(businessName: String, businessType: String): BusinessTrade {
        val text = "${businessName.trim()} ${businessType.trim()}".lowercase()

        if (containsAny(text, "repair", "riparing", "repar", "technician", "care", "fixing", "phosh", "pouch", "accessori")) {
            return BusinessTrade.MOBILE_REPAIR
        }
        if (containsAny(text, "photostat", "photostate", "photo state", "fotu", "print", "compos", "copy", "xerox", "laminat", "binding", "stationer")) {
            return BusinessTrade.PHOTOSTATE
        }
        if (containsAny(text, "crockery", "karakri", "karkari", "crakery", "barten", "bartan", "utensil", "kitchenware", "melamine", "dinner set", "steelware")) {
            return BusinessTrade.CROCKERY
        }
        if (containsAny(text, "hardware", "hardwear", "sanitary", "paint", "pipe", "tile", "marble", "timber", "cement", "iron", "steel", "saria", "tool")) {
            return BusinessTrade.HARDWARE
        }
        if (containsAny(text, "mobile", "phone", "cell", "telecom", "sim ", "simcard", "smartphone", "iphone")) {
            return BusinessTrade.MOBILE_SHOP
        }
        if (containsAny(text, "cloth", "garment", "kapra", "fabric", "tailor", "boutique", "fashion", "suit", "shoe", "footwear")) {
            return BusinessTrade.GARMENTS
        }
        if (containsAny(text, "pharmacy", "medical", "chemist", "clinic", "hospital", "medicine", "dawa", "drug")) {
            return BusinessTrade.PHARMACY
        }
        if (containsAny(text, "electri", "electron", "solar", "ups", "inverter", "fan", "fridge", "cable", "led")) {
            return BusinessTrade.ELECTRONICS
        }
        if (containsAny(text, "auto", "spare", "workshop", "garage", "bike", "car", "tyre", "oil change", "mechanic", "tractor")) {
            return BusinessTrade.AUTO_PARTS
        }
        if (containsAny(text, "bakery", "sweet", "mithai", "cake", "hotel", "restaurant", "cafe", "tea stall", "chai", "fast food")) {
            return BusinessTrade.BAKERY
        }
        if (containsAny(text, "grocery", "karyana", "kiryana", "kirana", "superstore", "mart", "departmental", "rashan")) {
            return BusinessTrade.GROCERY
        }
        return BusinessTrade.GENERAL
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean {
        return needles.any { haystack.contains(it) }
    }

    fun catalogEntriesForTrade(trade: BusinessTrade): List<StarterCatalogEntry> = when (trade) {
        BusinessTrade.CROCKERY -> listOf(
            StarterCatalogEntry("Dinner Set 32-Pcs Melamine", "Dinner Sets", 3800.0, 4600.0, 8, 2, "set", "CRK"),
            StarterCatalogEntry("Non-Stick Fry Pan 26cm", "Cookware", 1150.0, 1550.0, 14, 3, "pcs", "CRK"),
            StarterCatalogEntry("Stainless Steel Handi / Patila Set", "Utensils (Bartan)", 2400.0, 3100.0, 10, 2, "set", "CRK"),
            StarterCatalogEntry("Tea Cup & Saucer Set (12-Pcs)", "Tea Sets", 1350.0, 1750.0, 15, 3, "set", "CRK"),
            StarterCatalogEntry("Glass Water Jug + 6 Glasses Set", "Glassware", 950.0, 1300.0, 16, 4, "set", "CRK"),
            StarterCatalogEntry("Pressure Cooker 5-Litre Heavy", "Cookware", 3600.0, 4400.0, 6, 2, "pcs", "CRK"),
            StarterCatalogEntry("Hot Pot Casserole Set (3-Pcs)", "Serving", 1900.0, 2450.0, 10, 2, "set", "CRK"),
            StarterCatalogEntry("Steel Spoon & Fork Cutlery Set (24-Pcs)", "Cutlery", 750.0, 1050.0, 20, 5, "box", "CRK"),
            StarterCatalogEntry("Vacuum Thermos Flask 1L", "Flasks", 880.0, 1200.0, 12, 3, "pcs", "CRK"),
            StarterCatalogEntry("Serving Tray Fancy Set (3-Pcs)", "Serving", 820.0, 1150.0, 12, 3, "set", "CRK")
        )

        BusinessTrade.MOBILE_REPAIR -> listOf(
            StarterCatalogEntry("Silicone / Shockproof Back Cover", "Covers & Cases", 120.0, 300.0, 45, 10, "pcs", "MREP"),
            StarterCatalogEntry("Leather / Fancy Mobile Pouch (Phosh)", "Pouches (Phosh)", 180.0, 400.0, 35, 8, "pcs", "MREP"),
            StarterCatalogEntry("9D Full Glue Tempered Glass", "Screen Protectors", 70.0, 200.0, 60, 15, "pcs", "MREP"),
            StarterCatalogEntry("Fast Charger 20W / 33W Adapter + Cable", "Chargers", 550.0, 950.0, 25, 5, "pcs", "MREP"),
            StarterCatalogEntry("Type-C / Lightning Fast Data Cable", "Cables", 140.0, 350.0, 40, 10, "pcs", "MREP"),
            StarterCatalogEntry("Wired Handsfree / Earphones Pro", "Audio Accessories", 220.0, 450.0, 30, 8, "pcs", "MREP"),
            StarterCatalogEntry("Charging Jack / Base Replacement", "Repair Service & Parts", 250.0, 600.0, 20, 5, "pcs", "MREP"),
            StarterCatalogEntry("LCD / Display Unit Replacement", "Repair Service & Parts", 2500.0, 3800.0, 8, 2, "pcs", "MREP"),
            StarterCatalogEntry("Mobile Replacement Battery 5000mAh", "Batteries", 950.0, 1500.0, 12, 3, "pcs", "MREP"),
            StarterCatalogEntry("Software / Flash / Unlocking Service", "Repair Service & Parts", 0.0, 500.0, 99, 5, "service", "MREP")
        )

        BusinessTrade.MOBILE_SHOP -> listOf(
            StarterCatalogEntry("Android Smartphone 4GB/64GB", "Smartphones", 23500.0, 26500.0, 6, 2, "pcs", "MOB"),
            StarterCatalogEntry("Keypad Feature Phone Dual SIM", "Feature Phones", 3200.0, 3800.0, 12, 3, "pcs", "MOB"),
            StarterCatalogEntry("Original Fast Charger 33W", "Chargers", 750.0, 1250.0, 24, 5, "pcs", "MOB"),
            StarterCatalogEntry("TWS Wireless Bluetooth Earbuds", "Audio", 1650.0, 2400.0, 14, 3, "box", "MOB"),
            StarterCatalogEntry("Power Bank 10000mAh Fast Charge", "Power", 1900.0, 2600.0, 10, 2, "pcs", "MOB"),
            StarterCatalogEntry("Back Cover & Silicone Pouch (Phosh)", "Covers & Pouches", 140.0, 350.0, 40, 10, "pcs", "MOB"),
            StarterCatalogEntry("MicroSD Memory Card 64GB", "Storage", 850.0, 1250.0, 18, 4, "pcs", "MOB"),
            StarterCatalogEntry("9D Tempered Glass Screen Guard", "Protection", 80.0, 250.0, 50, 10, "pcs", "MOB"),
            StarterCatalogEntry("Type-C Braided Data Cable", "Cables", 180.0, 400.0, 35, 8, "pcs", "MOB")
        )

        BusinessTrade.PHOTOSTATE -> listOf(
            StarterCatalogEntry("Photocopy Black & White (A4 Single)", "B&W Copy", 4.0, 10.0, 1000, 100, "page", "PRT"),
            StarterCatalogEntry("Photocopy Black & White (Double Side)", "B&W Copy", 6.0, 15.0, 1000, 100, "page", "PRT"),
            StarterCatalogEntry("Color Photocopy / Color Print (A4)", "Color Copy & Print", 18.0, 40.0, 500, 50, "page", "PRT"),
            StarterCatalogEntry("Laser Printout Black & White (A4)", "B&W Print", 6.0, 15.0, 1000, 100, "page", "PRT"),
            StarterCatalogEntry("Passport / 4x6 Color Photo Print (Glossy)", "Photo Print", 40.0, 120.0, 200, 25, "sheet", "PRT"),
            StarterCatalogEntry("CNIC / ID Card Lamination + Copy", "Lamination", 15.0, 50.0, 300, 30, "pcs", "PRT"),
            StarterCatalogEntry("Document Spiral Binding (Standard)", "Binding", 45.0, 120.0, 100, 15, "book", "PRT"),
            StarterCatalogEntry("Legal Size Photocopy / Print", "Legal Print", 7.0, 15.0, 500, 50, "page", "PRT"),
            StarterCatalogEntry("A4 Paper Rim 80gsm (500 Sheets)", "Paper Stock", 1050.0, 1300.0, 20, 4, "rim", "PRT"),
            StarterCatalogEntry("Urdu / English Composing & CV Typing", "Composing", 20.0, 150.0, 100, 10, "page", "PRT")
        )

        BusinessTrade.HARDWARE -> listOf(
            StarterCatalogEntry("PVC Pipe 4-Inch Heavy (10ft)", "Pipes & Sanitary", 1250.0, 1550.0, 25, 5, "length", "HRD"),
            StarterCatalogEntry("Heavy Duty Brass Door Lock Set", "Locks & Fittings", 1450.0, 1950.0, 15, 3, "set", "HRD"),
            StarterCatalogEntry("Stainless Steel Hinges / Kabza Pair", "Locks & Fittings", 160.0, 240.0, 40, 10, "pair", "HRD"),
            StarterCatalogEntry("Plastic Emulsion Paint 4L Bucket", "Paints", 1850.0, 2350.0, 12, 3, "gallon", "HRD"),
            StarterCatalogEntry("Paint Brush 3-Inch Pro", "Paints", 180.0, 280.0, 24, 5, "pcs", "HRD"),
            StarterCatalogEntry("Iron Wood Screws Box 1.5-Inch", "Fasteners", 260.0, 380.0, 30, 6, "box", "HRD"),
            StarterCatalogEntry("Steel Nails (Keel) Mixed 1kg", "Fasteners", 360.0, 460.0, 25, 5, "kg", "HRD"),
            StarterCatalogEntry("Teflon Tape + PVC Pipe Solution", "Plumbing", 95.0, 160.0, 40, 10, "pcs", "HRD"),
            StarterCatalogEntry("Measuring Tape 5m Steel", "Hand Tools", 240.0, 350.0, 18, 4, "pcs", "HRD"),
            StarterCatalogEntry("Adjustable Wrench / Plier Set", "Hand Tools", 550.0, 780.0, 12, 3, "pcs", "HRD")
        )

        BusinessTrade.GARMENTS -> listOf(
            StarterCatalogEntry("Men's Wash & Wear Suit (4 Meter)", "Unstitched", 1800.0, 2500.0, 20, 4, "suit", "GRM"),
            StarterCatalogEntry("Ladies 3-Piece Lawn Embroidered Suit", "Unstitched", 2400.0, 3300.0, 18, 4, "suit", "GRM"),
            StarterCatalogEntry("Stitched Cotton Shalwar Kameez", "Ready-to-Wear", 2100.0, 2850.0, 15, 3, "suit", "GRM"),
            StarterCatalogEntry("Men's Cotton Polo T-Shirt", "Shirts", 650.0, 980.0, 30, 6, "pcs", "GRM"),
            StarterCatalogEntry("Denim Jeans Trouser", "Bottoms", 1150.0, 1650.0, 22, 5, "pcs", "GRM"),
            StarterCatalogEntry("Kids Casual 2-Piece Suit", "Kids Wear", 780.0, 1150.0, 24, 5, "suit", "GRM"),
            StarterCatalogEntry("Fancy Dupatta / Winter Shawl", "Accessories", 850.0, 1250.0, 16, 4, "pcs", "GRM")
        )

        BusinessTrade.PHARMACY -> listOf(
            StarterCatalogEntry("Paracetamol 500mg Tablets (Box)", "Pain & Fever", 240.0, 310.0, 35, 8, "box", "MED"),
            StarterCatalogEntry("Cough & Cold Syrup 120ml", "Syrups", 145.0, 195.0, 28, 6, "bottle", "MED"),
            StarterCatalogEntry("Multivitamin + Zinc Capsules 30s", "Supplements", 420.0, 560.0, 20, 5, "pack", "MED"),
            StarterCatalogEntry("ORS Rehydration Sachet Pack (10s)", "General Care", 180.0, 250.0, 30, 6, "box", "MED"),
            StarterCatalogEntry("Antiseptic Solution 100ml + Cotton", "First Aid", 150.0, 220.0, 25, 5, "pcs", "MED"),
            StarterCatalogEntry("Digital Clinical Thermometer", "Devices", 380.0, 550.0, 12, 3, "pcs", "MED"),
            StarterCatalogEntry("Crepe Bandage + Medical Tape", "First Aid", 95.0, 150.0, 35, 8, "pcs", "MED")
        )

        BusinessTrade.ELECTRONICS -> listOf(
            StarterCatalogEntry("LED Bulb 12W Warm/Cool (1-Yr Warranty)", "Lighting", 240.0, 350.0, 45, 10, "pcs", "ELC"),
            StarterCatalogEntry("Heavy Duty Extension Board 4-Socket", "Accessories", 650.0, 950.0, 18, 4, "pcs", "ELC"),
            StarterCatalogEntry("Electric Iron Heavy Weight", "Appliances", 2800.0, 3600.0, 8, 2, "pcs", "ELC"),
            StarterCatalogEntry("Copper Electrical Wire 3/29 Coil", "Wiring", 3200.0, 3900.0, 10, 2, "coil", "ELC"),
            StarterCatalogEntry("Solar LED Emergency Recharge Light", "Solar & Backup", 1150.0, 1600.0, 14, 3, "pcs", "ELC"),
            StarterCatalogEntry("Multi-Pin Switch Socket Plate 6-Gang", "Switchgear", 420.0, 620.0, 20, 5, "pcs", "ELC")
        )

        BusinessTrade.AUTO_PARTS -> listOf(
            StarterCatalogEntry("20W-50 Engine Oil 1L Bottle", "Lubricants", 820.0, 1050.0, 30, 6, "ltr", "AUT"),
            StarterCatalogEntry("70cc / 125cc Bike Spark Plug Original", "Ignition", 220.0, 350.0, 40, 10, "pcs", "AUT"),
            StarterCatalogEntry("Motorcycle Brake Shoe Set", "Brakes", 260.0, 420.0, 25, 5, "set", "AUT"),
            StarterCatalogEntry("Air Filter & Oil Filter Kit", "Filters", 340.0, 520.0, 20, 5, "set", "AUT"),
            StarterCatalogEntry("Motorcycle Chain Sprocket Kit", "Transmission", 1350.0, 1850.0, 10, 2, "set", "AUT"),
            StarterCatalogEntry("Bike Tube & Puncture Repair Kit", "Tyres & Tubes", 480.0, 700.0, 18, 4, "pcs", "AUT")
        )

        BusinessTrade.BAKERY -> listOf(
            StarterCatalogEntry("Fresh Cream Birthday Cake (2 Pound)", "Cakes", 1100.0, 1650.0, 8, 2, "pcs", "BAK"),
            StarterCatalogEntry("Mix Mithai / Gulab Jamun Box 1kg", "Sweets", 780.0, 1100.0, 15, 3, "kg", "BAK"),
            StarterCatalogEntry("Crispy Bakery Rusk / Cake Rusk Pack", "Bakery", 220.0, 320.0, 30, 6, "pack", "BAK"),
            StarterCatalogEntry("Plain Milky Bread (Large)", "Bread", 125.0, 160.0, 35, 8, "loaf", "BAK"),
            StarterCatalogEntry("Chicken Patties / Samosa Box", "Savory", 35.0, 70.0, 50, 10, "pcs", "BAK"),
            StarterCatalogEntry("Special Masala Chai Cup / Cold Drink", "Beverages", 45.0, 90.0, 100, 15, "cup", "BAK")
        )

        BusinessTrade.GROCERY -> listOf(
            StarterCatalogEntry("Dalda Cooking Oil 1L Pouch", "Groceries", 480.0, 540.0, 35, 8, "ltr", "GRC"),
            StarterCatalogEntry("Super Kernel Basmati Rice 5kg", "Groceries", 1350.0, 1600.0, 20, 5, "pack", "GRC"),
            StarterCatalogEntry("Fine Wheat Flour (Atta) 10kg", "Groceries", 1100.0, 1250.0, 15, 4, "pack", "GRC"),
            StarterCatalogEntry("White Sugar (Cheeni) 1kg", "Groceries", 130.0, 150.0, 60, 10, "kg", "GRC"),
            StarterCatalogEntry("Tapal Danedar Tea 400g", "Beverages", 520.0, 590.0, 25, 6, "pack", "GRC"),
            StarterCatalogEntry("Full Cream Milk 1L Carton", "Dairy", 250.0, 285.0, 36, 8, "pack", "GRC"),
            StarterCatalogEntry("Surf Excel Washing Powder 1kg", "Household", 490.0, 570.0, 14, 4, "pack", "GRC"),
            StarterCatalogEntry("Bath Soap Bar 115g", "Personal Care", 95.0, 125.0, 45, 10, "pcs", "GRC")
        )

        BusinessTrade.GENERAL -> listOf(
            StarterCatalogEntry("Standard Product / Item A", "General", 200.0, 260.0, 20, 5, "pcs", "GEN"),
            StarterCatalogEntry("Standard Service / Item B", "General", 400.0, 520.0, 15, 5, "pcs", "GEN"),
            StarterCatalogEntry("Economy Bundle Pack", "General", 650.0, 820.0, 10, 3, "pack", "GEN"),
            StarterCatalogEntry("Carry Bag / Packaging Box", "Packaging", 30.0, 50.0, 50, 10, "pack", "GEN")
        )
    }

    fun buildMissingStarterProducts(
        businessId: Long,
        businessSyncId: String,
        businessName: String,
        businessType: String,
        existingProductNames: Set<String>
    ): List<ProductItem> {
        val trade = detectBusinessTrade(businessName, businessType)
        return buildStarterProductsForTrade(
            trade = trade,
            businessId = businessId,
            businessSyncId = businessSyncId,
            existingProductNames = existingProductNames,
            selectedEntryNames = null
        )
    }

    fun buildStarterProductsForTrade(
        trade: BusinessTrade,
        businessId: Long,
        businessSyncId: String,
        existingProductNames: Set<String>,
        selectedEntryNames: Set<String>? = null,
        stockListName: String = "Main Stock"
    ): List<ProductItem> {
        val entries = catalogEntriesForTrade(trade)
        val normalizedExisting = existingProductNames.map { it.trim().lowercase() }.toSet()
        val normalizedSelected = selectedEntryNames?.map { it.trim().lowercase() }?.toSet()
        val now = System.currentTimeMillis()
        val codeBase = (8964100000L + (businessId * 100L))
        val targetListName = stockListName.trim().ifBlank { "Main Stock" }

        val safeBizSync = businessSyncId.ifBlank { "biz_$businessId" }
            .lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .take(24)

        return entries
            .mapIndexedNotNull { idx, entry ->
                val normName = entry.name.trim().lowercase()
                if (normName in normalizedExisting) return@mapIndexedNotNull null
                if (normalizedSelected != null && normName !in normalizedSelected) return@mapIndexedNotNull null
                val deterministicSyncId = "prd_starter_${safeBizSync}_${trade.name.lowercase()}_${idx + 1}"
                ProductItem(
                    businessId = businessId,
                    businessSyncId = businessSyncId,
                    name = entry.name,
                    category = entry.category,
                    skuCode = "${entry.skuPrefix}-${businessId}-${idx + 1}",
                    barcode = "${codeBase + idx + 1}",
                    purchasePrice = entry.purchasePrice,
                    salePrice = entry.salePrice,
                    stockQuantity = entry.stockQuantity,
                    lowStockAlert = entry.lowStockAlert,
                    unit = entry.unit,
                    description = "Added for ${trade.displayTitle}",
                    createdAt = now,
                    updatedAt = now,
                    syncId = deterministicSyncId,
                    syncStatus = SyncStatus.PENDING,
                    revision = 1,
                    stockListName = targetListName
                )
            }
    }

    fun catalogEntriesForTrades(trades: Set<BusinessTrade>): List<StarterCatalogEntry> {
        val targetTrades = if (trades.isEmpty()) BusinessTrade.entries else trades.toList()
        val seen = linkedSetOf<String>()
        val combined = mutableListOf<StarterCatalogEntry>()
        for (trade in targetTrades) {
            for (entry in catalogEntriesForTrade(trade)) {
                val key = entry.name.trim().lowercase()
                if (seen.add(key)) {
                    combined.add(entry)
                }
            }
        }
        return combined
    }

    fun buildStarterProductsForTrades(
        trades: Set<BusinessTrade>,
        businessId: Long,
        businessSyncId: String,
        existingProductNames: Set<String>,
        selectedEntryNames: Set<String>? = null,
        stockListName: String = "Main Stock"
    ): List<ProductItem> {
        val targetTrades = if (trades.isEmpty()) BusinessTrade.entries.toSet() else trades
        val normalizedExisting = existingProductNames.map { it.trim().lowercase() }.toSet()
        val normalizedSelected = selectedEntryNames?.map { it.trim().lowercase() }?.toSet()
        val entries = catalogEntriesForTrades(targetTrades)
        val now = System.currentTimeMillis()
        val codeBase = (8964200000L + (businessId * 1000L))
        val targetListName = stockListName.trim().ifBlank { "Main Stock" }
        val safeBizSync = businessSyncId.ifBlank { "biz_$businessId" }
            .lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .take(24)

        return entries.mapIndexedNotNull { idx, entry ->
            val normName = entry.name.trim().lowercase()
            if (normName in normalizedExisting) return@mapIndexedNotNull null
            if (normalizedSelected != null && normName !in normalizedSelected) return@mapIndexedNotNull null
            val slug = normName.replace(Regex("[^a-z0-9]+"), "_").take(20)
            val deterministicSyncId = "prd_multi_${safeBizSync}_${slug}_${idx + 1}"
            ProductItem(
                businessId = businessId,
                businessSyncId = businessSyncId,
                name = entry.name,
                category = entry.category,
                skuCode = "${entry.skuPrefix}-${businessId}-${idx + 1}",
                barcode = "${codeBase + idx + 1}",
                purchasePrice = entry.purchasePrice,
                salePrice = entry.salePrice,
                stockQuantity = entry.stockQuantity,
                lowStockAlert = entry.lowStockAlert,
                unit = entry.unit,
                description = "Added via Superstore / Multi-Trade Selection",
                createdAt = now,
                updatedAt = now,
                syncId = deterministicSyncId,
                syncStatus = SyncStatus.PENDING,
                revision = 1,
                stockListName = targetListName
            )
        }
    }
}
