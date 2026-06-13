package com.semyon.universityapp.core.data.util

interface AppLogger {
    fun warn(message: String, throwable: Throwable? = null)
}
