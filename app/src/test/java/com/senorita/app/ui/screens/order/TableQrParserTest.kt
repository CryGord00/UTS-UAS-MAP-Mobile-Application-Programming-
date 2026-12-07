package com.senorita.app.ui.screens.order

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableQrParserTest {

    @Test
    fun parse_officialSenoritaStaticQr_returnsValidTableNumber() {
        assertEquals(TableQrParseResult.Valid("A-01"), TableQrParser.parse("SENORITA:TABLE:A-01"))
        assertEquals(TableQrParseResult.Valid("B-01"), TableQrParser.parse("SENORITA:TABLE:B-01"))
        assertEquals(TableQrParseResult.Valid("A-02"), TableQrParser.parse("senorita:meja:a-02"))
        assertEquals(TableQrParseResult.Valid("VIP-1"), TableQrParser.parse("SENORITA|VIP-1"))
        assertEquals(TableQrParseResult.Valid("08"), TableQrParser.parse("SENORITA:TABLE:08"))
    }

    @Test
    fun parse_plainAndLabelledTableCode_returnsValidTableNumber() {
        assertEquals(TableQrParseResult.Valid("A-01"), TableQrParser.parse("A-01"))
        assertEquals(TableQrParseResult.Valid("B-02"), TableQrParser.parse("b-02"))
        assertEquals(TableQrParseResult.Valid("A12"), TableQrParser.parse("A12"))
        assertEquals(TableQrParseResult.Valid("A-12"), TableQrParser.parse("Meja A-12"))
        assertEquals(TableQrParseResult.Valid("08"), TableQrParser.parse("Meja 08"))
    }

    @Test
    fun parse_urlsAndNonTablePayloads_returnsInvalid() {
        assertTrue(TableQrParser.parse("https://q.me-qr.com/c8luxctj") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse("http://example.com") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse("00020101021126610014ID.CO.QRIS.WWW") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse("WIFI:S:MyWifi;T:WPA;P:pass;;") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse("123456") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse("SENORITA:TABLE:INVALID!!!") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse("") is TableQrParseResult.Invalid)
        assertTrue(TableQrParser.parse(null) is TableQrParseResult.Invalid)
    }

    @Test
    fun formatStaticPayload_roundTripsThroughParser() {
        val payload = TableQrParser.formatStaticPayload("a-01")
        assertEquals("SENORITA:TABLE:A-01", payload)
        assertEquals(TableQrParseResult.Valid("A-01"), TableQrParser.parse(payload))
    }
}
