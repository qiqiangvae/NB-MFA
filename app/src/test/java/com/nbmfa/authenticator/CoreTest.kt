package com.nbmfa.authenticator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class CoreTest {
    private val seed1 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
    private val seed256 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZA"
    private val seed512 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNA"
    private val tok = "ORSXG5A"

    private fun acc(secret: String, algorithm: String = "SHA1", digits: Int = 8, period: Int = 30) =
        Account("id", "Test", "user", secret, algorithm, digits, period)

    @Test
    fun rfc6238Vectors() {
        assertEquals("94287082", totpCode(seed1, "SHA1", 8, 30, 59))
        assertEquals("46119246", totpCode(seed256, "SHA256", 8, 30, 59))
        assertEquals("90693936", totpCode(seed512, "SHA512", 8, 30, 59))
        assertEquals("07081804", totpCode(seed1, "SHA1", 8, 30, 1111111109))
    }

    @Test
    fun boundaryAtPeriodEnd() {
        val a = acc(seed1, digits = 6)
        assertEquals("755224", totpCode(a.secret, "SHA1", 6, 30, 0))
        val s = codeAt(a, 29_000)
        assertEquals("755224", s.code)
        assertEquals(0L, s.step)
        assertEquals(1, s.left)
        val s2 = codeAt(a, 60_000)
        assertEquals("359152", s2.code)
        assertEquals(2L, s2.step)
        assertEquals(30, s2.left)
    }

    @Test
    fun base64ToBase32Works() {
        assertEquals("MZXW6YTBOI", base64ToBase32("foobar".toByteArray()))
    }

    @Test
    fun parseOtpauthUri() {
        val a = parseUri("otpauth://totp/GitHub:alice?secret=ORSXG5A&algorithm=SHA256&digits=8&period=60")
        assertEquals("GitHub", a.issuer)
        assertEquals("alice", a.account)
        assertEquals("SHA256", a.algorithm)
        assertEquals(8, a.digits)
        assertEquals(60, a.period)
        assertEquals(tok, a.secret)
        val uri = toUri(a)
        assertTrue(uri.startsWith("otpauth://totp/GitHub:alice?"))
        assertEquals("alice", parseUri(uri).account)
    }

    @Test
    fun parseTextFormats() {
        val csv = "issuer,account,secret\nGitHub,alice@example.com,ORSXG5A\n"
        val list = parseText(csv)
        assertEquals(1, list.size)
        assertEquals("alice@example.com", list[0].account)

        val json = """{"accounts":[{"issuer":"Acme","account":"bob","secret":"ORSXG5A"}]}"""
        assertEquals("Acme", parseText(json)[0].issuer)

        val lines = "<?xml version=\"1.0\"?>\notpauth://totp/Acme:bob?secret=ORSXG5A"
        assertEquals("bob", parseText(lines)[0].account)
    }

    @Test
    fun migrationCode() {
        fun varint(v: Int): ByteArray {
            val out = ArrayList<Byte>()
            var x = v
            while (true) {
                if (x < 128) { out.add(x.toByte()); break }
                out.add(((x and 127) or 128).toByte()); x = x ushr 7
            }
            return out.toByteArray()
        }
        fun fieldBytes(field: Int, bytes: ByteArray): ByteArray =
            varint((field shl 3) or 2) + varint(bytes.size) + bytes
        fun fieldVarint(field: Int, v: Int): ByteArray = varint((field shl 3) or 0) + varint(v)

        val secretBytes = byteArrayOf(0x41, 0x42, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49, 0x4a)
        val params = fieldBytes(1, secretBytes) +
            fieldBytes(2, "bob".toByteArray()) +
            fieldBytes(3, "Acme".toByteArray()) +
            fieldVarint(4, 2) + fieldVarint(5, 2) + fieldVarint(6, 2)
        val buf = fieldBytes(1, params)
        val data = Base64.getUrlEncoder().withoutPadding().encodeToString(buf)
        val list = parseMigration("otpauth-migration://offline?data=$data")
        assertEquals(1, list.size)
        assertEquals("Acme", list[0].issuer)
        assertEquals("SHA256", list[0].algorithm)
        assertEquals(8, list[0].digits)
        assertEquals(base64ToBase32(secretBytes), list[0].secret)
    }

    @Test
    fun backupRoundTrip() {
        val accounts = listOf(acc(tok, digits = 6))
        val encrypted = makeBackup(accounts, "password123")
        val opened = readBackup(encrypted.toText(), "password123")
        assertEquals(accounts[0], opened[0])
        try {
            readBackup(encrypted.toText(), "wrong-password")
            throw AssertionError("should fail")
        } catch (e: IllegalArgumentException) {
            assertEquals("密码不对，或文件已损坏", e.message)
        }
        val plain = makeBackup(accounts, null)
        assertFalse(plain.encrypted)
        assertEquals(1, readBackup(plain.toText(), null).size)
        assertTrue(isBackup(plain.toText()))
    }

    @Test
    fun newAccountValidatesSecret() {
        assertEquals(tok, newAccount("A", "b", " " + tok.lowercase() + " = ").secret)
        assertEquals(tok, newAccount("A", "b", "ORSXG5A=====").secret)
        try {
            newAccount("A", "b", "not-secret!")
            throw AssertionError("should fail")
        } catch (e: IllegalArgumentException) {
            assertEquals("密钥只能是 A-Z 和 2-7", e.message)
        }
    }
}
