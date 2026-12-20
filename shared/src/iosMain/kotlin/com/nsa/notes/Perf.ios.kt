package com.nsa.notes

import platform.Foundation.NSProcessInfo

actual fun perfNowNanos(): Long = (NSProcessInfo.processInfo.systemUptime * 1_000_000_000.0).toLong()
actual fun perfBegin(name: String) {}
actual fun perfEnd(name: String) {}
actual fun perfAppReady() {}
