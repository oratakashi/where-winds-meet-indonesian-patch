package com.oratakashi.wwm.guard.data.adb

import java.security.PrivateKey
import java.security.cert.X509Certificate

internal class AdbIdentity(val privateKey: PrivateKey, val certificate: X509Certificate)
