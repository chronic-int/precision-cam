package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class CodeTextTest {
    @Test fun anAddressShowsWhereItLeads() {
        assertEquals("exemplo.co.mz", CodeText.of("https://Exemplo.co.mz/menu?a=1")!!.title)
        assertEquals("What stands before the @ must not pass for the host", "mau.example", CodeText.of("https://banco.co.mz@mau.example/entrar")!!.title)
        assertEquals("mau.example", CodeText.of("https://banco.co.mz%2F@mau.example:8080")!!.title)
    }
    @Test fun whatIsNoAddressStaysText() {
        assertTrue(CodeText.of("https://a b.com") is CodeText.Words); assertTrue(CodeText.of("https://banco.co.mz\\@mau.example") is CodeText.Words)
        assertTrue(CodeText.of("javascript:alert(1)") is CodeText.Words); assertTrue(CodeText.of("intent://x#Intent;end") is CodeText.Words); assertNull(CodeText.of("   "))
    }
    @Test fun aNetworkIsReadWithItsEscapes() { val it = CodeText.of("WIFI:T:WPA;S:Casa\\;Nova;P:a\\\\b\\:c;;") as CodeText.Network; assertEquals("Casa;Nova", it.title); assertEquals("a\\b:c", it.password) }
    @Test fun numbersAndLongWords() { assertEquals("+258841234567", (CodeText.of("tel:+258841234567") as CodeText.Contact).title); assertEquals(40, CodeText.of("x".repeat(90))!!.title.length) }
}
