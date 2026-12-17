package com.mir2.objects

data class Monster(
    val id: Long,
    val templateId: Int,
    var x: Int,
    var y: Int,
    var direction: Int = 0,
    var hp: Int = 1,
    var maxHp: Int = 1
)
