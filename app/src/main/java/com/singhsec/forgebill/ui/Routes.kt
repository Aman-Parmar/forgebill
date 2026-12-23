package com.singhsec.forgebill.ui

sealed interface Route {
    data object Home : Route
    data object Documents : Route
    data object Timer : Route
    data object Clients : Route
    data object More : Route
    data class DocDetail(val id: Long) : Route
    data class DocEdit(val id: Long, val kind: String) : Route // id 0 = new
    data class ClientEdit(val id: Long) : Route
    data object Expenses : Route
    data object Mileage : Route
    data object Catalog : Route
    data object Recurring : Route
    data object Reports : Route
    data object Settings : Route
    data object Profile : Route
    data object Paywall : Route
    data object Onboarding : Route
}
