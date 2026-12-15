package com.fiqsky.catcontact.data.model

enum class SpamCategory(val label: String) {
    PENIPUAN("Penipuan"),
    SPAM("Spam"),
    TIDAK_DIKENAL("Tidak Dikenal"),
    TELEMARKETER("Telemarketer"),
    PINJOL_DEBT_COLLECTOR("Pinjol / Debt Collector"),
    LAINNYA("Lainnya");

    companion object {
        fun allLabels(): Array<String> = entries.map { it.label }.toTypedArray()

        fun fromLabel(label: String): SpamCategory {
            return entries.firstOrNull { it.label.equals(label.trim(), ignoreCase = true) }
                ?: LAINNYA
        }
    }
}
