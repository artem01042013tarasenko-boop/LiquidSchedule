package com.artem.liquidschedule.domain

object ScheduleEngine {
    fun formatMinutes(mins: Int): String {
        val h = mins / 60
        val m = mins % 60
        return if (h > 0) "${h}ч ${m}м" else "$m мин"
    }
}
