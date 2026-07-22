package com.localbuzz.app.data.dto

/**
 * Firestore POJO mapping requires a public no-arg constructor and
 * getter/setter pairs — `@JvmOverloads` + all-defaulted `var` properties is
 * the standard way to get both from a Kotlin data class. Every DTO in this
 * package follows the same shape.
 */
data class AddressDto @JvmOverloads constructor(
    var line1: String = "",
    var line2: String? = null,
    var city: String = "",
    var state: String = "",
    var postalCode: String = "",
    var country: String = "",
)
