package com.campusglass.ui.settings

import java.math.BigInteger

/**
 * 纯 Kotlin 的 Ed25519 签名验证（只做 verify，不含签名）。
 *
 * 为什么不用 java.security 的现成实现？
 * ---------------------------------------------------------------------------
 * Android 上根本走不通。实测（模拟器 API 35 / Android 15）：
 *   Security.getProviders().filter { it.getService("KeyFactory", "Ed25519") != null }
 *     -> 只有 [AndroidKeyStore]
 *   Security.getProviders().filter { it.getService("Signature", "Ed25519") != null }
 *     -> 只有 [AndroidKeyStoreBCWorkaround]
 * 也就是说：系统里没有任何 provider 能从一段 X.509(SPKI) 公钥字节构造出 Ed25519 公钥对象。
 * KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec) 必抛
 *   InvalidKeySpecException: To generate a key pair in Android Keystore, use KeyPairGenerator ...
 * Signature 也只接受 Keystore 里的 key（自建 PublicKey 实现会被拒：
 *   InvalidKeyException: No installed provider supports this key）。
 *
 * 结果就是：v4.11 起内置的「直接下载安装」验签在真机上 100% 返回 false，用户只会看到
 * 「签名验证没通过」——功能形同虚设。这里用 BigInteger 自己算曲线点，不依赖任何 provider，
 * 行为在所有设备上一致，也便于写单元测试（用 JDK 的 Ed25519 与 RFC 8032 向量交叉验证）。
 *
 * 性能：一次验签约几十毫秒（extended 坐标 + 双倍加法，无需求逆），对大 APK 无压力。
 *
 * 参考：RFC 8032 §5.1.7（Verify）、Hisil-Wong-Carter-Dawson 扩展坐标公式。
 */
internal object Ed25519 {

    private val TWO = BigInteger.valueOf(2)
    private val P = TWO.pow(255).subtract(BigInteger.valueOf(19))                       // 2^255 - 19
    private val L = TWO.pow(252).add(BigInteger("27742317777372353535851937790883648493")) // 群阶

    /** d = -121665 / 121666 mod p */
    private val D = BigInteger.valueOf(-121665).mod(P)
        .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val D2 = D.shiftLeft(1).mod(P)

    /** sqrt(-1) mod p = 2^((p-1)/4) */
    private val SQRT_M1 = TWO.modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)
    private val P58 = P.subtract(BigInteger.valueOf(5)).shiftRight(3)   // (p-5)/8

    /** 标准基点 B（RFC 8032 里的定义值） */
    private val BX = BigInteger("15112221349535400772501151409588531511454012693041857206046113283949847762202")
    private val BY = BigInteger("46316835694926478169428394003475163141307993866256225615783033603165251855960")
    private val BASE = Pt(BX, BY, BigInteger.ONE, BX.multiply(BY).mod(P))
    private val IDENT = Pt(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    /** 扩展坐标点 (X : Y : Z : T)，x = X/Z，y = Y/Z，T = XY/Z */
    private class Pt(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

    /**
     * 验证签名。
     *
     * @param rawPub 32 字节原始公钥（= SPKI DER 的最后 32 字节）
     * @param sig    64 字节签名（前 32 字节 R，后 32 字节 S）
     * @param h512   SHA-512(R || rawPub || message) 的 64 字节摘要，由调用方流式计算（APK 可能很大）
     */
    fun verify(rawPub: ByteArray, sig: ByteArray, h512: ByteArray): Boolean {
        if (rawPub.size != 32 || sig.size != 64 || h512.size != 64) return false
        val s = leToBig(sig, 32, 32)
        if (s >= L) return false                                  // RFC 8032 要求 S < L
        val a = decode(rawPub, 0) ?: return false
        val r = decode(sig, 0) ?: return false
        val k = leToBig(h512, 0, 64).mod(L)
        // 校验 [S]B == R + [k]A
        val lhs = mul(BASE, s)
        val rhs = add(r, mul(a, k))
        return samePoint(lhs, rhs)
    }

    /** 小端字节串 → 非负 BigInteger */
    private fun leToBig(b: ByteArray, off: Int, len: Int): BigInteger {
        val r = ByteArray(len)
        for (i in 0 until len) r[i] = b[off + len - 1 - i]
        return BigInteger(1, r)
    }

    /** 按 RFC 8032 解码点：y 的 32 字节小端 + 最高位是 x 的奇偶标志 */
    private fun decode(b: ByteArray, off: Int): Pt? {
        val yb = b.copyOfRange(off, off + 32)
        val sign = (yb[31].toInt() shr 7) and 1
        yb[31] = (yb[31].toInt() and 0x7f).toByte()
        val y = leToBig(yb, 0, 32)
        if (y >= P) return null
        val y2 = y.multiply(y).mod(P)
        val u = y2.subtract(BigInteger.ONE).mod(P)
        val v = D.multiply(y2).add(BigInteger.ONE).mod(P)
        // x = (u/v)^((p+3)/8) = u*v^3*(u*v^7)^((p-5)/8)
        val uv3 = u.multiply(v.pow(3).mod(P)).mod(P)
        val uv7 = u.multiply(v.pow(7).mod(P)).mod(P)
        var x = uv3.multiply(uv7.modPow(P58, P)).mod(P)
        val vx2 = v.multiply(x.multiply(x).mod(P)).mod(P)
        if (vx2 != u) {
            if (vx2 != P.subtract(u).mod(P)) return null           // 不是曲线上的点
            x = x.multiply(SQRT_M1).mod(P)
        }
        if (x.signum() == 0 && sign == 1) return null
        if (x.testBit(0) != (sign == 1)) x = P.subtract(x).mod(P)  // 按符号位翻转奇偶
        return Pt(x, y, BigInteger.ONE, x.multiply(y).mod(P))
    }

    private fun add(p: Pt, q: Pt): Pt {
        val a = p.y.subtract(p.x).multiply(q.y.subtract(q.x)).mod(P)
        val b = p.y.add(p.x).multiply(q.y.add(q.x)).mod(P)
        val c = p.t.multiply(D2).multiply(q.t).mod(P)
        val d = p.z.multiply(TWO).multiply(q.z).mod(P)
        val e = b.subtract(a)
        val f = d.subtract(c)
        val g = d.add(c)
        val h = b.add(a)
        return Pt(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
    }

    private fun dbl(p: Pt): Pt {
        val a = p.x.multiply(p.x).mod(P)
        val b = p.y.multiply(p.y).mod(P)
        val c = TWO.multiply(p.z.multiply(p.z).mod(P)).mod(P)
        val d = a.negate().mod(P)                                  // 曲线 a = -1
        val e = p.x.add(p.y).pow(2).subtract(a).subtract(b).mod(P)
        val g = d.add(b)
        val f = g.subtract(c)
        val h = d.subtract(b)
        return Pt(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
    }

    /** 标量乘（双倍-加法，不需要求逆） */
    private fun mul(p: Pt, k: BigInteger): Pt {
        var acc = IDENT
        var base = p
        var n = k
        while (n.signum() > 0) {
            if (n.testBit(0)) acc = add(acc, base)
            base = dbl(base)
            n = n.shiftRight(1)
        }
        return acc
    }

    /** 投影坐标下比较两点是否相同（忽略 Z 的缩放） */
    private fun samePoint(a: Pt, b: Pt): Boolean =
        a.x.multiply(b.z).mod(P) == b.x.multiply(a.z).mod(P) &&
            a.y.multiply(b.z).mod(P) == b.y.multiply(a.z).mod(P)
}
