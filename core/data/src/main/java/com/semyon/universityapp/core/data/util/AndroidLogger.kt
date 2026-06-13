package com.semyon.universityapp.core.data.util

import android.util.Log
import javax.inject.Inject

class AndroidLogger @Inject constructor() : AppLogger {
    override fun warn(message: String, throwable: Throwable?) {
        Log.w(TAG, message, throwable)
    }

    private companion object {
        const val TAG = "UniversityApp"
    }
}
