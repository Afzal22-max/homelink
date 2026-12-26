package com.example.platform

import android.net.Uri
import java.security.SecureRandom

/**
 * Cryptographically strong six-digit pairing PIN and household invite code generator.
 */
object PairingPinGenerator {
    private val secureRandom = SecureRandom()
    private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** Generates a uniform 6-digit numeric PIN (100000..999999). */
    fun generateSixDigitPin(excludePin: String? = null): String {
        var candidate: String
        do {
            val number = 100_000 + secureRandom.nextInt(900_000)
            candidate = number.toString()
        } while (excludePin != null && candidate == excludePin)
        return candidate
    }

    /** Generates an unambiguous 8-character household invite code prefixed with "HL". */
    fun generateInviteCode(): String = buildString {
        append("HL")
        repeat(6) {
            append(INVITE_ALPHABET[secureRandom.nextInt(INVITE_ALPHABET.length)])
        }
    }

    /** Formats a 6-digit PIN cleanly as "123 456" for readability. */
    fun formatGrouped(pin: String): String {
        val digits = pin.filter(Char::isDigit).take(6)
        return if (digits.length == 6) "${digits.substring(0, 3)} ${digits.substring(3, 6)}" else digits
    }

    /** Encodes household pairing payload for the ZXing QR matrix. */
    fun buildPairingUri(inviteCode: String, pairingPin: String, householdName: String): String =
        "homelink://join?code=${Uri.encode(inviteCode)}&pin=${Uri.encode(pairingPin)}&name=${Uri.encode(householdName)}"

    data class ParsedPairingInvite(
        val inviteCode: String,
        val pairingPin: String,
        val householdName: String? = null
    )

    /** Parses a scanned HomeLink pairing QR URI or fallback CODE:PIN format. */
    fun parsePairingUri(raw: String): ParsedPairingInvite? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Standard URI format: homelink://join?code=HLXXXXXX&pin=123456&name=...
        runCatching {
            val uri = Uri.parse(trimmed)
            if (uri.scheme.equals("homelink", ignoreCase = true) || uri.getQueryParameter("code") != null) {
                val code = uri.getQueryParameter("code")?.trim()?.uppercase()?.filter { it.isLetterOrDigit() }.orEmpty()
                val pin = uri.getQueryParameter("pin")?.trim()?.filter(Char::isDigit).orEmpty()
                val name = uri.getQueryParameter("name")?.trim()?.takeIf { it.isNotEmpty() }
                if (code.length in 6..16 && pin.length == 6) {
                    return ParsedPairingInvite(inviteCode = code, pairingPin = pin, householdName = name)
                }
            }
        }

        // Fallback plain-text pattern: "CODE: HLXXXXXX | PIN: 123456" or "HLXXXXXX:123456"
        val codeMatch = Regex("""\b(HL[A-Z0-9]{4,14})\b""", RegexOption.IGNORE_CASE).find(trimmed)
        val pinMatch = Regex("""\b(\d{6})\b""").find(trimmed)
        if (codeMatch != null && pinMatch != null) {
            return ParsedPairingInvite(
                inviteCode = codeMatch.groupValues[1].uppercase(),
                pairingPin = pinMatch.groupValues[1]
            )
        }
        return null
    }
}

