package com.ajit.dynamicisland.core

/**
 * Pure payment-notification detection (poni28).
 *
 * Before poni28 this only matched Indian UPI apps (Google Pay India, PhonePe,
 * Paytm, BHIM, CRED, Mi Pay) with English words and a ₹/Rs amount, so a real
 * GoPay/DANA/OVO/ShopeePay/SeaBank/Jago/BCA notification in Indonesian with an
 * "Rp…" amount could never trigger the payment confirmation — only the demo did.
 *
 * A notification counts as a payment only when it carries BOTH an amount and
 * wording that a transaction actually completed (berhasil/terkirim/diterima/
 * saldo masuk/…), from a known wallet/bank app or naming one. Promo wording
 * (diskon/voucher/flash sale/…) and payment reminders (menunggu pembayaran,
 * tagihan jatuh tempo, …) are vetoed, so a Shopee promo that merely contains
 * a price never becomes a payment card.
 */
object PaymentLogic {

    data class Result(val amount: String?)

    private val KNOWN_PACKAGES = setOf(
        // Indonesia: e-wallets, banks, e-commerce payment
        "com.gojek.app", "id.dana", "ovo.id", "com.shopee.id",
        "id.co.seabank", "com.seabank", "com.jago.digitalbanking", "com.bca",
        "id.co.bri.brimo", "id.co.bankmandiri.mandirionline", "id.co.bni",
        "com.linkaja", "com.grabtaxi.passenger", "com.tokopedia.tkpd",
        "com.bukalapak.android", "blibli.mobile.commerce", "com.lazada.android",
        // Original UPI / wallet apps (kept working)
        "com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
        "com.dreamplug.androidapp", "com.mipay.wallet.in",
    )
    private val PACKAGE_HINTS = listOf(
        "gopay", "gojek", "dana", "ovo", "shopee", "seabank", "jago", "bca",
        "brimo", "mandiri", "livin", "bni", "linkaja", "grab", "tokopedia",
        "bukalapak", "blibli", "wallet", "paytm", "phonepe", "upi", "bank",
    )
    private val NAME_HINTS = Regex(
        "(?i)\\b(gopay|dana|ovo|shopeepay|seabank|sea bank|bank jago|jago|bca|bri|brimo|" +
            "mandiri|livin|bni|linkaja|qris|gojek|grab|shopee|tokopedia|google pay|phonepe|paytm)\\b"
    )

    /** Rp25.000 / Rp 25.000,00 / IDR 100rb / ₹349.00 / Rs. 499 / $12.50 */
    private val AMOUNT = Regex(
        "(?i)(?:\\b(?:rp|idr)\\.?\\s?\\d{1,3}(?:\\.\\d{3})+(?:,\\d{2})?|" +
            "\\b(?:rp|idr)\\.?\\s?\\d+(?:[.,]\\d+)?\\s?(?:rb|ribu|jt|juta|k)?\\b|" +
            "(?:₹|rs\\.?|inr|\\$|€|£)\\s?[0-9][0-9,]*(?:\\.[0-9]{1,2})?)"
    )

    /** Wording that money actually moved. */
    private val COMPLETED = Regex(
        "(?i)(" +
            "pembayaran\\s+(berhasil|sukses|diterima|lunas)|berhasil\\s+(membayar|bayar|transfer|top\\s?up|isi\\s+saldo|melakukan\\s+(pembayaran|transaksi|transfer))|" +
            "(transfer|top\\s?up|isi\\s+saldo|transaksi|pembayaran|qris)[^.]{0,40}\\b(berhasil|sukses)\\b|" +
            "transfer\\s+(terkirim|diterima|masuk)|uang\\s+(masuk|diterima|terkirim)|dana\\s+(masuk|diterima)|" +
            "saldo\\s+(bertambah|masuk|terisi)|telah\\s+(membayar|mentransfer|menerima)|kamu\\s+(membayar|mentransfer|menerima)|" +
            "pembayaran\\s+ke\\b|dibayar\\s+(sebesar|rp)|terdebet|terkredit|debet\\s+berhasil|kredit\\s+masuk|" +
            "\\b(paid|payment\\s+(successful|received|sent)|successfully\\s+(paid|sent|transferred)|debited|credited)\\b" +
            ")"
    )
    /** Strong enough on its own (with an amount) even from an unknown app. */
    private val STRONG = Regex(
        "(?i)(pembayaran\\s+(berhasil|sukses|diterima|lunas)|berhasil\\s+(membayar|transfer|top\\s?up|isi\\s+saldo)|" +
            "(transfer|top\\s?up|isi\\s+saldo|qris)[^.]{0,40}\\bberhasil\\b|saldo\\s+(bertambah|masuk)|uang\\s+masuk|" +
            "payment\\s+successful|successfully\\s+paid)"
    )
    private val PROMO = Regex(
        "(?i)\\b(promo|diskon|cashback|gratis\\s+ongkir|flash\\s+sale|voucher|kupon|belanja\\s+sekarang|" +
            "checkout|keranjang|klaim|hadiah|giveaway|sale\\s+besar|turun\\s+harga)\\b"
    )
    private val NOT_COMPLETED = Regex(
        "(?i)(menunggu\\s+pembayaran|selesaikan\\s+pembayaran|segera\\s+(bayar|lunasi)|belum\\s+dibayar|" +
            "tagihan[^.]{0,40}jatuh\\s+tempo|jatuh\\s+tempo|pembayaran\\s+gagal|transaksi\\s+gagal|transfer\\s+gagal|" +
            "gagal\\s+(membayar|transfer|top\\s?up)|payment\\s+(failed|pending|due)|pay\\s+now)"
    )

    fun detect(pkg: String, label: String?, title: CharSequence?, text: CharSequence?): Result? {
        val all = "${title ?: ""} ${text ?: ""}".trim()
        if (all.isEmpty()) return null
        if (NOT_COMPLETED.containsMatchIn(all)) return null
        if (!COMPLETED.containsMatchIn(all)) return null
        val amount = AMOUNT.find(all)?.value?.replace(Regex("\\s+"), "")
        val knownApp = pkg in KNOWN_PACKAGES || PACKAGE_HINTS.any { it in pkg.lowercase() }
        val named = NAME_HINTS.containsMatchIn("$label $all")
        // Promo copy that happens to say "berhasil" (voucher berhasil diklaim)
        // is not money moving unless a strong completed-payment phrase is present.
        if (PROMO.containsMatchIn(all) && !STRONG.containsMatchIn(all)) return null
        return when {
            amount != null && (knownApp || named || STRONG.containsMatchIn(all)) -> Result(amount)
            // Known bank/wallet app, unmistakable completion wording, but the
            // notification itself carries no amount.
            amount == null && knownApp && STRONG.containsMatchIn(all) -> Result(null)
            else -> null
        }
    }

    fun isPayment(pkg: String, label: String?, title: CharSequence?, text: CharSequence?): Boolean =
        detect(pkg, label, title, text) != null
}
