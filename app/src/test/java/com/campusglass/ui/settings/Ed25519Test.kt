package com.campusglass.ui.settings

import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ed25519.verify 的单测。
 *
 * 为什么需要这些测试：Android 系统没有可用的 Ed25519 KeyFactory（详见 Ed25519.kt 顶部说明），
 * 所以验签是自带的纯 Kotlin 实现——必须用 RFC 8032 官方测试向量 + JDK 的实现交叉验证，
 * 否则一旦算错，用户会看到「签名验证没通过」而装不上更新。
 */
class Ed25519Test {

    private fun hexToBytes(s: String): ByteArray =
        ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    /** RFC 8032 §7.1 TEST 1：空消息 */
    @Test
    fun rfc8032_test1_emptyMessage() {
        val pub = hexToBytes("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val sig = hexToBytes(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"
        )
        val msg = ByteArray(0)
        assertTrue(Ed25519.verify(pub, sig, sha512(pub, sig, msg)))
    }

    /** RFC 8032 §7.1 TEST 2：单字节消息 0x72 */
    @Test
    fun rfc8032_test2_oneByteMessage() {
        val pub = hexToBytes("3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c")
        val sig = hexToBytes(
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
                "085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"
        )
        val msg = hexToBytes("72")
        assertTrue(Ed25519.verify(pub, sig, sha512(pub, sig, msg)))
    }

    /** 与 JDK 自带的 Ed25519 交叉验证：合法签名通过，改一位就不过 */
    @Test
    fun matchesJdkAndRejectsTampering() {
        val kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val msg = "农小助 APK 的字节流".toByteArray()
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(kp.private)
        signer.update(msg)
        val sig = signer.sign()
        // SPKI 末尾 32 字节即原始公钥
        val enc = kp.public.encoded
        val pub = enc.copyOfRange(enc.size - 32, enc.size)
        assertTrue(Ed25519.verify(pub, sig, sha512(pub, sig, msg)))

        // 签名最后一位翻转 → 必须失败
        val badSig = sig.copyOf()
        badSig[63] = (badSig[63].toInt() xor 1).toByte()
        assertFalse(Ed25519.verify(pub, badSig, sha512(pub, badSig, msg)))

        // 消息被改 → 用原 sig 必须失败
        val otherMsg = "农小助 APK 的字节流!".toByteArray()
        assertFalse(Ed25519.verify(pub, sig, sha512(pub, sig, otherMsg)))

        // 公钥换掉 → 必须失败
        val otherPub = ByteArray(32) { (it + 1).toByte() }
        assertFalse(Ed25519.verify(otherPub, sig, sha512(otherPub, sig, msg)))
    }

    /** 长度不对的输入直接判失败，不能崩 */
    @Test
    fun rejectsWrongLengths() {
        assertFalse(Ed25519.verify(ByteArray(31), ByteArray(64), ByteArray(64)))
        assertFalse(Ed25519.verify(ByteArray(32), ByteArray(63), ByteArray(64)))
        assertFalse(Ed25519.verify(ByteArray(32), ByteArray(64), ByteArray(63)))
    }

    /** h = SHA-512(R || A || M)，与 UpdateVerify 里的流式算法一致 */
    private fun sha512(pub: ByteArray, sig: ByteArray, msg: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-512")
        md.update(sig, 0, 32)
        md.update(pub)
        md.update(msg)
        return md.digest()
    }
}
