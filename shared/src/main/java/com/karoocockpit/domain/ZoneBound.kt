package com.karoocockpit.domain

/**
 * Inclusive lower and upper bounds for a single Heart Rate or Power training zone.
 */
data class ZoneBound(
    val min: Int,
    val max: Int,
)
