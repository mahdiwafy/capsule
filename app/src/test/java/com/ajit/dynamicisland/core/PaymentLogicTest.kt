package com.ajit.dynamicisland.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentLogicTest {

    @Test fun indonesianWalletsAndBanks() {
        assertEquals("Rp25.000", PaymentLogic.detect("com.gojek.app", "Gojek",
            "Pembayaran berhasil", "Kamu membayar Rp25.000 ke Warung Kopi via GoPay QRIS")?.amount)
        assertEquals("Rp100.000", PaymentLogic.detect("id.dana", "DANA",
            "Top up berhasil", "Isi saldo DANA Rp100.000 berhasil")?.amount)
        assertEquals("Rp50.000", PaymentLogic.detect("ovo.id", "OVO",
            "Transfer berhasil", "Rp50.000 terkirim ke Budi")?.amount)
        assertEquals("Rp138.000", PaymentLogic.detect("com.shopee.id", "Shopee",
            "Pembayaran berhasil", "Pembayaran ShopeePay Rp138.000 untuk pesananmu berhasil")?.amount)
        assertEquals("Rp200.000", PaymentLogic.detect("id.co.seabank", "SeaBank",
            "Uang masuk", "Transfer diterima Rp200.000 dari Agas")?.amount)
        assertEquals("Rp75.500", PaymentLogic.detect("com.jago.digitalbanking", "Jago",
            "Transfer terkirim", "Kamu mentransfer Rp75.500 ke Nazwa")?.amount)
        assertEquals("Rp1.500.000", PaymentLogic.detect("com.bca", "BCA mobile",
            "Transfer berhasil", "Transfer Rp1.500.000 ke rekening tujuan berhasil")?.amount)
        // Unknown package, but strong Indonesian completion wording + amount.
        assertTrue(PaymentLogic.isPayment("com.example.bank", "Bank Contoh",
            "Pembayaran QRIS berhasil", "Sebesar Rp18.000"))
        // Known bank app, strong wording, no amount in the notification.
        assertEquals(null, PaymentLogic.detect("com.bca", "BCA",
            "Transfer berhasil", "Transfer ke Budi berhasil")?.amount)
        assertTrue(PaymentLogic.isPayment("com.bca", "BCA", "Transfer berhasil", "ke Budi"))
    }

    @Test fun originalUpiStillWorks() {
        assertEquals("₹349.00", PaymentLogic.detect("com.google.android.apps.nbu.paisa.user", "Google Pay",
            "Paid to Blinkit", "₹349.00 · UPI payment successful")?.amount)
    }

    @Test fun promoAndRemindersAreNotPayments() {
        // Shopee promo with a price: no completed-transaction wording.
        assertNull(PaymentLogic.detect("com.shopee.id", "Shopee",
            "Flash Sale!", "Sepatu Aerostreet cuma Rp224.016, diskon 50% + gratis ongkir. Belanja sekarang!"))
        assertNull(PaymentLogic.detect("com.shopee.id", "Shopee",
            "Voucher berhasil diklaim", "Cashback hingga Rp20.000 menunggumu, checkout sekarang"))
        assertNull(PaymentLogic.detect("com.gojek.app", "Gojek",
            "Promo GoPay", "Diskon Rp10.000 untuk pembayaran QRIS pertamamu"))
        // Reminders / failures.
        assertNull(PaymentLogic.detect("com.shopee.id", "Shopee",
            "Menunggu pembayaran", "Selesaikan pembayaran Rp138.000 sebelum 23.59"))
        assertNull(PaymentLogic.detect("id.dana", "DANA",
            "Pembayaran gagal", "Pembayaran Rp50.000 gagal, saldo tidak cukup"))
        assertNull(PaymentLogic.detect("com.bca", "BCA",
            "Tagihan kartu kredit", "Tagihan Rp500.000 jatuh tempo besok, segera bayar"))
        // Chat mentioning money is not a payment confirmation.
        assertFalse(PaymentLogic.isPayment("com.whatsapp", "WhatsApp",
            "Budi", "nanti aku transfer Rp50.000 ya"))
    }
}
