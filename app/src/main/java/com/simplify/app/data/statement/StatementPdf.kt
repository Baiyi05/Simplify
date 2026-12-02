package com.simplify.app.data.statement

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

/** What opening a statement PDF on the phone gave. */
sealed interface PdfOpen {
    /** The text of each page. */
    data class Opened(val pages: List<String>) : PdfOpen
    /** Password-protected and no password given yet (TNG statements always are). */
    data object Locked : PdfOpen
    data object WrongPassword : PdfOpen
    /** Not a PDF, or broken. */
    data object Unreadable : PdfOpen
}

/**
 * Opens (and if needed decrypts) a statement PDF on the phone with PdfBox-Android.
 * Android's PdfRenderer can't open password-protected PDFs below API 35.
 *
 * The password is used for this one call: never kept, logged or sent anywhere. Errors are
 * mapped to [PdfOpen] without logging (their messages could describe the file).
 */
object StatementPdf {
    @Volatile private var ready = false

    fun init(context: Context) {
        if (!ready) synchronized(this) {
            if (!ready) PDFBoxResourceLoader.init(context.applicationContext)
            ready = true
        }
    }

    fun open(bytes: ByteArray, password: String?): PdfOpen = try {
        PDDocument.load(bytes, password ?: "").use { doc ->
            val count = doc.numberOfPages
            if (count == 0) return PdfOpen.Unreadable
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            PdfOpen.Opened((1..count).map { page ->
                stripper.startPage = page
                stripper.endPage = page
                stripper.getText(doc)
            })
        }
    } catch (e: InvalidPasswordException) {
        if (password == null) PdfOpen.Locked else PdfOpen.WrongPassword
    } catch (e: Exception) {
        PdfOpen.Unreadable
    } catch (e: OutOfMemoryError) {
        PdfOpen.Unreadable
    }
}
