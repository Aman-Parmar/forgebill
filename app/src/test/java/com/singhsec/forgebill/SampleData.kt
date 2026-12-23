package com.singhsec.forgebill

import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.AppSettings
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.CatalogItem
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Expense
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Mileage
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.TimeEntry
import com.singhsec.forgebill.ui.AppState

/** Fictional seeded data for screenshots only. */
fun sampleState(): AppState {
    val today = todayEpochDay()
    val profile = BusinessProfile(name = "Rivera Electric LLC",
        email = "alex@riveraelectric.example", phone = "(555) 010-2840",
        address = "12 Depot St, Springfield", currency = "USD",
        defaultTaxName = "Sales tax", defaultTaxBps = 825,
        paymentInstructions = "Bank transfer — details on request.",
        nextInvoiceNumber = 1043)
    val clients = listOf(
        Client(1, "Maple Street Bakery", "ops@maplebakery.example"),
        Client(2, "J. Thompson (homeowner)"),
        Client(3, "Northgate Property Group"),
        Client(4, "Café Lumen"),
    )
    val docs = listOf(
        Document(1, DocKind.INVOICE, "INV-1042", 1, "Maple Street Bakery",
            DocStatus.SENT, today - 9, today + 5, jobLabel = "Panel upgrade"),
        Document(2, DocKind.INVOICE, "INV-1041", 3, "Northgate Property Group",
            DocStatus.SENT, today - 24, today - 10, jobLabel = "Lobby lighting"),
        Document(3, DocKind.INVOICE, "INV-1040", 2, "J. Thompson (homeowner)",
            DocStatus.PAID, today - 30, today - 16, jobLabel = "Kitchen rewire"),
        Document(4, DocKind.ESTIMATE, "EST-0218", 4, "Café Lumen",
            DocStatus.SENT, today - 2, today + 12, jobLabel = "Espresso bar circuits"),
        Document(5, DocKind.INVOICE, "INV-1039", 1, "Maple Street Bakery",
            DocStatus.PAID, today - 45, today - 31, jobLabel = "Oven circuit"),
    )
    val lines = listOf(
        LineItem(1, 1, "200A panel upgrade — labor", 8000, 9500, taxBps = 825, sortOrder = 0),
        LineItem(2, 1, "Panel, breakers & materials", 1000, 61240, taxBps = 825, sortOrder = 1),
        LineItem(3, 1, "Permit & inspection", 1000, 18500, taxBps = 0, sortOrder = 2),
        LineItem(4, 2, "LED retrofit — 24 fixtures", 24000, 6850, taxBps = 825, sortOrder = 0),
        LineItem(5, 2, "Lift rental (1 day)", 1000, 32000, taxBps = 825, sortOrder = 1),
        LineItem(6, 3, "Kitchen rewire — labor", 14000, 8500, taxBps = 825, sortOrder = 0),
        LineItem(7, 3, "Copper, boxes & devices", 1000, 42875, taxBps = 825, sortOrder = 1),
        LineItem(8, 4, "Dedicated 20A circuits ×3", 3000, 47500, taxBps = 825, sortOrder = 0),
        LineItem(9, 4, "GFCI protection & labeling", 1000, 21000, taxBps = 825, sortOrder = 1),
        LineItem(10, 5, "Oven circuit install", 1000, 89000, taxBps = 825, sortOrder = 0),
    )
    val payments = listOf(
        Payment(1, 3, 175230, today - 18, "Bank transfer"),
        Payment(2, 5, 96343, today - 33, "Check"),
        Payment(3, 1, 50000, today - 3, "Bank transfer", "Deposit"),
    )
    val now = System.currentTimeMillis()
    val time = listOf(
        TimeEntry(1, 1, "Maple Street Bakery", "Panel upgrade",
            startMs = now - 2 * 3600_000, runningSinceMs = now - 47 * 60_000,
            accumulatedSeconds = 3600, rateCents = 9500),
        TimeEntry(2, 4, "Café Lumen", "Site survey",
            startMs = now - 86_400_000, endMs = now - 86_400_000 + 3900_000,
            accumulatedSeconds = 3900, rateCents = 9500),
        TimeEntry(3, 2, "J. Thompson (homeowner)", "Kitchen rewire",
            startMs = now - 2 * 86_400_000, endMs = now - 2 * 86_400_000 + 5 * 3600_000,
            accumulatedSeconds = 5 * 3600, rateCents = 8500, billedDocId = 3),
    )
    return AppState(
        profile = profile,
        settings = AppSettings(onboarded = true, hourlyRateCents = 9500),
        clients = clients,
        catalog = listOf(
            CatalogItem(1, "Call-out fee", rateCents = 12500, unit = "job"),
            CatalogItem(2, "Electrician — hourly", rateCents = 9500, unit = "hour", taxBps = 825),
            CatalogItem(3, "LED fixture install", rateCents = 6850, unit = "each", taxBps = 825),
        ),
        documents = docs, lines = lines, payments = payments, timeEntries = time,
        expenses = listOf(
            Expense(1, today - 8, 61240, "Materials", "City Electrical Supply",
                jobLabel = "Panel upgrade"),
            Expense(2, today - 23, 32000, "Tools", "Rent-All", jobLabel = "Lobby lighting"),
            Expense(3, today - 5, 8640, "Fuel", "Shell", jobLabel = "Panel upgrade"),
        ),
        mileage = listOf(
            Mileage(1, today - 8, 1, "Maple Street Bakery", "Panel upgrade",
                milesMilli = 18400, ratePerMileCents = 70),
            Mileage(2, today - 2, 4, "Café Lumen", "Site survey",
                milesMilli = 9200, ratePerMileCents = 70),
        ),
        isPro = true, loaded = true,
    )
}
