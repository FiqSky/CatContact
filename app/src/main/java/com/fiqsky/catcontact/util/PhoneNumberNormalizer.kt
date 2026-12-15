package com.fiqsky.catcontact.util

object PhoneNumberNormalizer {

    private const val MIN_DIGITS = 8
    private const val MAX_DIGITS = 16
    private val NON_DIGIT_REGEX = Regex("[^0-9]")

    /**
     * Menormalisasi nomor telepon agar konsisten di database:
     * - Mengabaikan nomor berawalan '*' atau '#' (USSD / short code)
     * - Menghapus spasi dan simbol (-, (, ), +, titik, dll)
     * - Mengabaikan nomor dengan panjang kurang dari 8 digit
     * - Mengubah awalan '08' menjadi '628'
     * - Mempertahankan kode negara jika sudah diawali '62' atau kode internasional lain
     */
    fun normalize(rawNumber: String?): String? {
        if (rawNumber.isNullOrBlank()) return null

        val trimmed = rawNumber.trim()
        if (trimmed.startsWith("*") || trimmed.startsWith("#")) {
            return null
        }

        val digitsOnly = trimmed.replace(NON_DIGIT_REGEX, "")
        if (digitsOnly.length < MIN_DIGITS || digitsOnly.length > MAX_DIGITS) {
            return null
        }

        val normalized = when {
            digitsOnly.startsWith("08") -> "62" + digitsOnly.substring(1)
            else -> digitsOnly
        }

        return if (normalized.length in MIN_DIGITS..MAX_DIGITS) normalized else null
    }

    fun isValidContactName(name: String?): Boolean {
        return !name.isNullOrBlank()
    }

    fun formatForDisplay(normalizedPhone: String): String {
        return if (normalizedPhone.startsWith("+")) {
            normalizedPhone
        } else {
            "+$normalizedPhone"
        }
    }
}
