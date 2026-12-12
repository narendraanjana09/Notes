@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.nsa.notes.crypto

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecRandomDefault
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

actual fun secureRandom(n: Int): ByteArray {
    val out = ByteArray(n)
    out.usePinned { SecRandomCopyBytes(kSecRandomDefault, n.toULong(), it.addressOf(0)) }
    return out
}

private fun query() = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr).also {
    CFDictionaryAddValue(it, kSecClass, kSecClassGenericPassword)
    CFDictionaryAddValue(it, kSecAttrService, CFBridgingRetain("com.nsa.notes.vault"))
    CFDictionaryAddValue(it, kSecAttrAccount, CFBridgingRetain("master-key"))
}

actual fun loadOrCreateMasterKey(): ByteArray {
    memScoped {
        val q = query()
        CFDictionaryAddValue(q, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(q, kSecMatchLimit, kSecMatchLimitOne)
        val result = alloc<CFTypeRefVar>()
        if (SecItemCopyMatching(q, result.ptr) == errSecSuccess) {
            val data = CFBridgingRelease(result.value) as? NSData
            if (data != null && data.length.toInt() == 32) {
                val out = ByteArray(32); out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }; return out
            }
        }
    }
    val mk = secureRandom(32)
    val q = query()
    val nsData = mk.usePinned { NSData.create(bytes = it.addressOf(0), length = 32u) }
    CFDictionaryAddValue(q, kSecValueData, CFBridgingRetain(nsData))
    CFDictionaryAddValue(q, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlock)
    SecItemAdd(q, null)
    return mk
}
