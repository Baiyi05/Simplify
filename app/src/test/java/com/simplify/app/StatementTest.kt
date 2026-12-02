package com.simplify.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.statement.PdfOpen
import com.simplify.app.data.statement.StatementPassword
import com.simplify.app.data.statement.StatementPdf
import com.simplify.app.data.statement.StatementText
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

/** Locked TNG statements: the password, opening the PDF on the phone, and what may be sent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatementTest {
    private val statement = listOf(
        "Touch 'n Go eWallet Transaction History",
        "Name: AIMAN BIN ABDULLAH",
        "Wallet ID: 1234567890123456",
        "Mobile No: +6011-2345 6789",
        "Statement Period: 01/10/2026 - 31/10/2026",
        "Date Status Transaction Type Description Amount (RM) Balance (RM)",
        "18/10/2026 Success Payment Grab 16.50 120.00",
        "19/10/2026 Success Payment 7-Eleven Jalan SS15 8.90 111.10",
        "20/10/2026 Success DuitNow Transfer to AIMAN BIN ABDULLAH 011-2345 6789 35.00 76.10",
        "Page 1 of 1",
    )

    @Before fun setUp() = StatementPdf.init(ApplicationProvider.getApplicationContext<Context>())

    // --- The password: TNG's registered mobile number, typed any way ---

    @Test fun password_isNormalisedToTngsFormat() {
        assertEquals("1123456789", StatementPassword.normalise("011-2345 6789"))
        assertEquals("1123456789", StatementPassword.normalise("+60 11 2345 6789"))
        assertEquals("1123456789", StatementPassword.normalise("+6011-2345 6789"))
        assertEquals("1123456789", StatementPassword.normalise("1123456789"))
        assertEquals("112345678", StatementPassword.normalise("60112345678"))
    }

    @Test fun password_triesTheNormalisedNumberFirst_thenExactlyWhatWasTyped() {
        assertEquals(listOf("1123456789", "011-2345 6789"), StatementPassword.candidates("011-2345 6789"))
        assertEquals(listOf("1123456789"), StatementPassword.candidates("1123456789"))
        assertEquals(listOf("abc"), StatementPassword.candidates("abc"))
        assertEquals(emptyList<String>(), StatementPassword.candidates(""))
    }

    // --- Opening the PDF on the phone (PdfBox) ---

    @Test fun lockedPdf_asksForThePassword_thenOpensWithTheMobileNumberTypedAnyWay() {
        val pdf = pdf(statement, password = "1123456789")
        assertEquals(PdfOpen.Locked, StatementPdf.open(pdf, null))
        assertEquals(PdfOpen.WrongPassword, StatementPassword.unlock(pdf, "012-999 9999"))
        val opened = StatementPassword.unlock(pdf, "+60 11-2345 6789") as PdfOpen.Opened
        assertEquals(1, opened.pages.size)
        assertTrue(opened.pages[0].contains("7-Eleven Jalan SS15"))
    }

    @Test fun passwordThatIsNotANumber_isTriedExactlyAsTyped() {
        val pdf = pdf(statement, password = "Secret-1")
        assertEquals(PdfOpen.WrongPassword, StatementPassword.unlock(pdf, "secret-1"))
        assertTrue(StatementPassword.unlock(pdf, "Secret-1") is PdfOpen.Opened)
    }

    @Test fun unlockedPdf_opensWithoutAsking_andJunkIsUnreadable() {
        assertTrue(StatementPdf.open(pdf(statement, password = null), null) is PdfOpen.Opened)
        assertEquals(PdfOpen.Unreadable, StatementPdf.open("hello".toByteArray(), null))
    }

    // --- What leaves the phone ---

    @Test fun onlyTransactionLinesAreSent_withoutNameWalletIdOrPhone() {
        val text = StatementText.prepare(listOf(statement.joinToString("\n")))!!
        val lines = text.lines()
        assertEquals("Date Status Transaction Type Description Amount (RM) Balance (RM)", lines.first())
        assertEquals(4, lines.size) // header + 3 rows; title, period and footer dropped
        assertTrue(lines[1].startsWith("18/10/2026") && lines[1].contains("Grab 16.50"))
        assertEquals("20/10/2026 Success DuitNow Transfer to [removed] [removed] 35.00 76.10", lines[3])
        listOf("AIMAN", "ABDULLAH", "1234567890123456", "2345", "Wallet ID", "Mobile", "Statement Period").forEach {
            assertFalse("still contains $it", text.contains(it, ignoreCase = true))
        }
    }

    @Test fun signedInName_andLabelOnItsOwnLine_areRemovedToo() {
        val page = listOf(
            "Name", "Siti Aminah", "Wallet ID", "9876543210987",
            "Date Description Amount",
            "02/11/2026 Reload from Siti Aminah 50.00",
            "03/11/2026 Payment Tealive SS15 10.90",
            "04/11/2026 Transfer to Aiman 20.00",
        ).joinToString("\n")
        val text = StatementText.prepare(listOf(page), knownNames = listOf("Aiman"))!!
        assertFalse(text.contains("Siti") || text.contains("Aiman") || text.contains("9876543210987"))
        assertTrue(text.contains("Tealive SS15 10.90"))
    }

    @Test fun noTransactions_meansCouldntRead() {
        assertNull(StatementText.prepare(listOf("")))                                   // scanned image: no text
        assertNull(StatementText.prepare(listOf("Meeting notes\nAgenda for 12/10/2026")))  // not a TNG statement
    }

    @Test fun phoneNumbers_emailsAndIcNumbers_inRows_areRemoved() {
        val text = StatementText.prepare(listOf("05/11/2026 Transfer 012-3456789 a@b.com 900101-14-5678 12.00"))!!
        assertEquals("05/11/2026 Transfer [removed] [removed] [removed] 12.00", text)
    }

    private fun pdf(lines: List<String>, password: String?): ByteArray = PDDocument().use { doc ->
        val page = PDPage()
        doc.addPage(page)
        PDPageContentStream(doc, page).use { cs ->
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 9f)
            cs.newLineAtOffset(40f, 740f)
            lines.forEach { cs.showText(it); cs.newLineAtOffset(0f, -14f) }
            cs.endText()
        }
        if (password != null) {
            doc.protect(StandardProtectionPolicy("owner-$password", password, AccessPermission()).apply { encryptionKeyLength = 128 })
        }
        ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
    }
}
