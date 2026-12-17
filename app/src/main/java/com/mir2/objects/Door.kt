package com.mir2.objects

data class Door(
    val id: Int,
    val tileX: Int,
    val tileY: Int,
    val open: Boolean,
    val frameHandle: Int
) {
    val sortY: Int get() = tileY
}
