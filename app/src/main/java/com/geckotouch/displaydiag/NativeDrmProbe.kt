package com.geckotouch.displaydiag

object NativeDrmProbe {
    init { System.loadLibrary("drmprobe") }
    external fun runNative(): String
}
