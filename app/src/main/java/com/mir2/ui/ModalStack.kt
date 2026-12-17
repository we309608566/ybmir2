package com.mir2.ui

class ModalStack<T> {
    private val stack = ArrayDeque<T>()
    fun push(value: T) = stack.addLast(value)
    fun pop(): T? = if (stack.isEmpty()) null else stack.removeLast()
    fun top(): T? = stack.lastOrNull()
    fun isEmpty() = stack.isEmpty()
    fun clear() = stack.clear()
}
