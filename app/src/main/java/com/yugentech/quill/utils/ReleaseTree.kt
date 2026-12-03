package com.yugentech.quill.utils

import android.util.Log
import timber.log.Timber

class ReleaseTree : Timber.Tree() {

    override fun log(
        priority: Int,
        tag: String?,
        message: String,
        t: Throwable?
    ) {
        if (priority == Log.VERBOSE || priority == Log.DEBUG || priority == Log.INFO) {
            return
        }
        Log.println(priority, tag ?: "Quill", if (t != null) "$message\n${Log.getStackTraceString(t)}" else message)
    }
}