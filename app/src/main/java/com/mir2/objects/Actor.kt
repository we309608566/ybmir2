package com.mir2.objects

data class Actor(
    val id: Long,
    var name: String,
    var x: Int,
    var y: Int,
    var direction: Int = 0,
    var action: Action = Action.STAND,
    var frame: Int = 0,
    var hp: Int = 100,
    var maxHp: Int = 100
) {
    enum class Action { STAND, WALK, RUN, ATTACK, HURT, DIE }
}
