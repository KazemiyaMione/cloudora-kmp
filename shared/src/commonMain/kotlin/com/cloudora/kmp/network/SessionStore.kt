package com.cloudora.kmp.network

interface SessionStore {
    var disclaimerAccepted: Boolean
    var token: String
    var uid: String
    var eid: String
    var phone: String
    var baseUrl: String
    var serveTime: Long
    var localTime: Long

    fun clearAuth()
}
